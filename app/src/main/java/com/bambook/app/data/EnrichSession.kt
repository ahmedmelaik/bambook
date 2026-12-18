package com.bambook.app.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class EnrichScope { NO_COVER, NO_AUTHOR, ALL }
enum class MetaField { AUTHOR, DESCRIPTION, GENRE, YEAR, SERIES }
enum class ItemState { WAITING, FOUND, NONE, SAVED }

/** One library book in the review list, with what was found for it. */
data class EnrichItem(
    val id: Long, val audio: Boolean, val title: String, val author: String, val coverPath: String?,
    val state: ItemState = ItemState.WAITING,
    val hit: CoverHit? = null,
    /** False when the match is only a guess; nothing is ticked then. */
    val sure: Boolean = false,
    /** Empty fields that would be filled. */
    val fills: List<MetaField> = emptyList(),
    /** Series the user (or the file) already set; it is never changed. */
    val keepsSeries: String = "",
    val useCover: Boolean = false,
    val useMeta: Boolean = false,
) {
    val key get() = if (audio) "a$id" else "b$id"
    val chosen get() = state == ItemState.FOUND && (useCover || useMeta)
}

data class EnrichState(
    val items: List<EnrichItem> = emptyList(), val running: Boolean = false, val saving: Boolean = false, val offline: Boolean = false, val saved: Int = 0,
) {
    val done get() = items.count { it.state != ItemState.WAITING }
}

/** Looks up many books one after the other and keeps the suggestions until the user approves them. Survives leaving the screen. */
class EnrichSession(
    private val context: Context, private val books: BookRepository, private val audio: AudioRepository, private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(EnrichState())
    val state: StateFlow<EnrichState> = _state
    private var job: Job? = null

    suspend fun count(which: EnrichScope): Int = candidates(which).size

    private suspend fun candidates(which: EnrichScope): List<EnrichItem> {
        fun wanted(cover: String?, author: String) = when (which) {
            EnrichScope.NO_COVER -> cover == null
            EnrichScope.NO_AUTHOR -> author.isBlank()
            EnrichScope.ALL -> true
        }
        return books.observeAll().first().filter { wanted(it.coverPath, it.author) }.map { EnrichItem(it.id, false, it.title, it.author, it.coverPath) } +
            audio.observeBooks().first().filter { wanted(it.coverPath, it.author) }.map { EnrichItem(it.id, true, it.title, it.author, it.coverPath) }
    }

    fun start(which: EnrichScope) {
        stop()
        job = scope.launch {
            _state.value = EnrichState(candidates(which), running = true)
            var failures = 0
            for (item in _state.value.items) {
                val hits = runCatching { CoverSearch.lookup(item.title, item.author, item.audio) }
                if (hits.isFailure) {
                    hits.exceptionOrNull()?.let { if (it is kotlinx.coroutines.CancellationException) throw it }
                    // Three in a row without any answer: the connection is gone, keep the rest for later.
                    if (++failures >= 3) { _state.update { it.copy(running = false, offline = true) }; return@launch }
                } else failures = 0
                val next = judge(item, hits.getOrDefault(emptyList()))
                edit(item.key) { next }
            }
            _state.update { it.copy(running = false) }
        }
    }

    fun stop() { job?.cancel(); _state.update { it.copy(running = false) } }
    fun reset() { stop(); _state.value = EnrichState() }
    fun edit(key: String, change: (EnrichItem) -> EnrichItem) = _state.update { st -> st.copy(items = st.items.map { if (it.key == key) change(it) else it }) }

    private suspend fun judge(item: EnrichItem, hits: List<CoverHit>): EnrichItem {
        val ranked = hits.map { it to MetaMatch.score(item.title, item.author, it.title, it.author) }.filter { it.second >= MetaMatch.MAYBE }.sortedByDescending { it.second }
        val first = ranked.firstOrNull() ?: return item.copy(state = ItemState.NONE)
        // With no known author, go by the author most of the equally good results agree on.
        val equal = ranked.filter { it.second >= first.second - 0.1f && it.first.author.isNotBlank() }
        fun votes(h: CoverHit) = equal.count { MetaMatch.sameAuthor(it.first.author, h.author) }
        val known = MetaMatch.knowsAuthor(item.title, item.author, first.first.author)
        val (top, score) = if (known) first else equal.maxByOrNull { votes(it.first) } ?: first
        val sure = score >= MetaMatch.STRONG && (known || votes(top) * 2 > equal.size)
        // Other results for the same book fill what the best one lacks.
        val same = ranked.filter { (h, n) -> h === top || (n >= maxOf(score - 0.1f, if (sure) MetaMatch.STRONG else 0f) && MetaMatch.sameAuthor(h.author, top.author)) }.map { it.first }
        fun pick(f: (CoverHit) -> String) = f(top).ifBlank { same.firstOrNull { f(it).isNotBlank() }?.let(f).orEmpty() }
        val art = if (top.full.isNotEmpty()) top else same.firstOrNull { it.full.isNotEmpty() }
        val series = same.firstOrNull { it.series.isNotBlank() }
        val hit = top.copy(
            thumb = art?.thumb.orEmpty(), full = art?.full.orEmpty(), author = pick { it.author }, description = pick { it.description }, genre = pick { it.genre },
            // Shops give the year of their own edition; the earliest one is closest to the real book.
            year = same.map { it.year }.filter { it.isNotBlank() }.minOrNull().orEmpty(), series = series?.series.orEmpty(), seriesIndex = series?.seriesIndex,
        )
        val (fills, kept) = missing(item, hit) ?: return item.copy(state = ItemState.NONE)
        if (hit.full.isEmpty() && fills.isEmpty()) return item.copy(state = ItemState.NONE)
        return item.copy(
            state = ItemState.FOUND, hit = hit, sure = sure, fills = fills, keepsSeries = kept,
            useCover = sure && hit.full.isNotEmpty() && item.coverPath == null, useMeta = sure && fills.isNotEmpty(),
        )
    }

    private suspend fun missing(item: EnrichItem, hit: CoverHit): Pair<List<MetaField>, String>? {
        val now: List<String> = if (item.audio) audio.getBook(item.id)?.let { listOf(it.author, it.description, it.genre, it.year, it.series) } ?: return null
        else books.get(item.id)?.let { listOf(it.author, it.description, it.genre, it.year, it.series) } ?: return null
        val new = listOf(hit.author, hit.description, hit.genre, hit.year, hit.series)
        return MetaField.entries.filterIndexed { i, _ -> now[i].isBlank() && new[i].isNotBlank() } to now[4]
    }

    /** Write everything ticked. Text only goes into empty fields, and a series that is already set stays. */
    fun save() {
        if (_state.value.saving) return
        scope.launch {
            _state.update { it.copy(saving = true) }
            for (item in _state.value.items.filter { it.chosen }) {
                val hit = item.hit ?: continue
                if (item.useMeta) if (item.audio) audio.fillMeta(item.id, hit) else books.fillMeta(item.id, hit)
                val pic = if (item.useCover) CoverSearch.fetch(context, hit) else null
                if (pic != null) {
                    if (item.audio) audio.getBook(item.id)?.let { audio.setCover(it, pic) } else books.get(item.id)?.let { books.setCover(it, pic) }
                }
                if (item.useCover && pic == null) {
                    // The text is in; the picture can be retried or replaced by hand.
                    edit(item.key) { it.copy(useMeta = false, useCover = false, fills = emptyList(), sure = false) }
                } else {
                    edit(item.key) { it.copy(state = ItemState.SAVED) }
                    _state.update { it.copy(saved = it.saved + 1) }
                }
            }
            _state.update { it.copy(saving = false) }
        }
    }
}
