package com.bambook.app.playback

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.core.content.FileProvider
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaConstants
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSession.MediaItemsWithStartPosition
import androidx.media3.session.SessionError
import com.bambook.app.BambookApp
import com.bambook.app.data.AudioBook
import com.bambook.app.data.MetaMatch
import com.bambook.app.security.AppLock
import com.bambook.app.ui.i18n.Strings
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.withContext
import java.io.File

/**
 * What Android Auto sees: two lists of audiobooks, search by voice, and "go on" from the saved place.
 * Books with their own lock are left out. Only the car, the assistant and Pickbook itself may look inside.
 */
@UnstableApi
class CarLibrary(private val context: Context, private val scope: CoroutineScope) : MediaLibrarySession.Callback {
    private val box get() = (context.applicationContext as BambookApp).container
    private val s get() = Strings(box.settings.lang.value)

    private fun allowed(session: MediaSession, who: MediaSession.ControllerInfo) =
        who.packageName == context.packageName || who.packageName in FRIENDS || session.isAutoCompanionController(who) || session.isAutomotiveController(who)

    private suspend fun books(): List<AudioBook> = withContext(Dispatchers.IO) {
        AppLock.load(context)
        val hidden = AppLock.books.value
        box.database.audioDao().allBooks().filter { "a${it.id}" !in hidden }
    }

    private suspend fun list(parent: String): List<AudioBook>? = when (parent) {
        RECENT -> books().filter { it.lastPlayedAt > 0 && it.progress < 0.999f }.sortedByDescending { it.lastPlayedAt }.take(MOST_RECENT)
        ALL -> books().sortedWith(compareBy({ it.series.isBlank() }, { it.series.lowercase() }, { it.seriesIndex ?: Float.MAX_VALUE }, { it.title.lowercase() }))
        else -> null
    }

    private fun folder(id: String, title: String) = MediaItem.Builder().setMediaId(id).setMediaMetadata(
        MediaMetadata.Builder().setTitle(title).setIsBrowsable(true).setIsPlayable(false).setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_AUDIO_BOOKS)
            .setExtras(Bundle().apply { putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_PLAYABLE, MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM) }).build(),
    ).build()

    /** The cover as a link that [reader] may open; the files themselves are private to the app. */
    private fun cover(path: String?, reader: String): Uri? {
        val f = path?.let { File(it) }?.takeIf { it.isFile } ?: return null
        return runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.files", f).also {
                if (reader != context.packageName) context.grantUriPermission(reader, it, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }.getOrNull()
    }

    private fun entry(b: AudioBook, reader: String) = MediaItem.Builder().setMediaId("$BOOK${b.id}").setMediaMetadata(
        MediaMetadata.Builder().setTitle(b.title).setArtist(b.author.ifBlank { b.narrator }).setArtworkUri(cover(b.coverPath, reader))
            .setIsBrowsable(false).setIsPlayable(true).setMediaType(MediaMetadata.MEDIA_TYPE_AUDIO_BOOK)
            .setExtras(
                Bundle().apply {
                    putInt(
                        MediaConstants.EXTRAS_KEY_COMPLETION_STATUS,
                        when {
                            b.progress >= 0.98f -> MediaConstants.EXTRAS_VALUE_COMPLETION_STATUS_FULLY_PLAYED
                            b.progress > 0.001f -> MediaConstants.EXTRAS_VALUE_COMPLETION_STATUS_PARTIALLY_PLAYED
                            else -> MediaConstants.EXTRAS_VALUE_COMPLETION_STATUS_NOT_PLAYED
                        },
                    )
                    putDouble(MediaConstants.EXTRAS_KEY_COMPLETION_PERCENTAGE, b.progress.toDouble().coerceIn(0.0, 1.0))
                },
            ).build(),
    ).build()

    private fun <T : Any> no(): LibraryResult<T> = LibraryResult.ofError(SessionError.ERROR_PERMISSION_DENIED)

    /** Must be ready at once: an old-style browser holds the main thread until it has the answer. */
    override fun onGetLibraryRoot(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, params: LibraryParams?): ListenableFuture<LibraryResult<MediaItem>> =
        // "Recent" asks for a card that stays in quick settings after the book was closed; nobody asked for that.
        Futures.immediateFuture(if (!allowed(session, browser) || params?.isRecent == true) no() else LibraryResult.ofItem(folder(ROOT, "Pickbook"), params))

    override fun onGetChildren(
        session: MediaLibrarySession, browser: MediaSession.ControllerInfo, parentId: String, page: Int, pageSize: Int, params: LibraryParams?,
    ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = scope.future {
        if (!allowed(session, browser)) return@future no()
        val all = if (parentId == ROOT) listOf(folder(RECENT, s.t("متابعة الاستماع", "Keep listening")), folder(ALL, s.t("كل الكتب الصوتية", "All audiobooks")))
        else list(parentId)?.map { entry(it, browser.packageName) } ?: return@future LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
        LibraryResult.ofItemList(cut(all, page, pageSize), params)
    }

    override fun onGetItem(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, mediaId: String): ListenableFuture<LibraryResult<MediaItem>> = scope.future {
        if (!allowed(session, browser)) return@future no()
        val b = bookOf(mediaId) ?: return@future LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
        LibraryResult.ofItem(entry(b, browser.packageName), null)
    }

    override fun onSearch(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, query: String, params: LibraryParams?): ListenableFuture<LibraryResult<Void>> = scope.future {
        if (!allowed(session, browser)) return@future no()
        session.notifySearchResultChanged(browser, query, find(query).size, params)
        LibraryResult.ofVoid()
    }

    override fun onGetSearchResult(
        session: MediaLibrarySession, browser: MediaSession.ControllerInfo, query: String, page: Int, pageSize: Int, params: LibraryParams?,
    ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = scope.future {
        if (!allowed(session, browser)) return@future no()
        LibraryResult.ofItemList(cut(find(query).map { entry(it, browser.packageName) }, page, pageSize), params)
    }

    private fun cut(all: List<MediaItem>, page: Int, size: Int) = ImmutableList.copyOf(all.drop((page.toLong() * size).coerceIn(0, all.size.toLong()).toInt()).take(size))

    private suspend fun bookOf(mediaId: String) = mediaId.removePrefix(BOOK).takeIf { mediaId.startsWith(BOOK) }?.toLongOrNull()?.let { id -> books().firstOrNull { it.id == id } }

    /** Books that share words with what was said, the closest first. */
    private suspend fun find(query: String): List<AudioBook> {
        val said = MetaMatch.words(query)
        if (said.isEmpty()) return emptyList()
        return books().map { b -> b to MetaMatch.words("${b.title} ${b.author} ${b.series}").count { it in said } }.filter { it.second > 0 }
            .sortedWith(compareByDescending<Pair<AudioBook, Int>> { it.second }.thenByDescending { it.first.lastPlayedAt }).map { it.first }
    }

    private suspend fun last() = books().filter { it.lastPlayedAt > 0 }.maxByOrNull { it.lastPlayedAt }

    /** A book chosen in the car, as its chapters from the saved place. */
    private suspend fun open(session: MediaSession, b: AudioBook): MediaItemsWithStartPosition {
        val items = bookItems(b, box.audio.getTracks(b.id))
        val (track, at) = placeIn(b, items.size)
        AudioFx.boostDb.value = b.boostDb
        session.player.playbackParameters = PlaybackParameters(b.playbackSpeed)
        return MediaItemsWithStartPosition(items, track, at)
    }

    /** The app sends whole chapters; the car sends only the name of a book, or the words that were said. */
    private suspend fun wanted(items: List<MediaItem>): AudioBook? {
        val one = items.firstOrNull() ?: return null
        if (one.localConfiguration != null) return null
        val said = one.requestMetadata.searchQuery
        return bookOf(one.mediaId) ?: if (said != null) (if (said.isBlank()) last() else find(said).firstOrNull()) else null
    }

    override fun onSetMediaItems(
        mediaSession: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: MutableList<MediaItem>, startIndex: Int, startPositionMs: Long,
    ): ListenableFuture<MediaItemsWithStartPosition> {
        if (mediaItems.all { it.localConfiguration != null }) return super.onSetMediaItems(mediaSession, controller, mediaItems, startIndex, startPositionMs)
        return scope.future { open(mediaSession, wanted(mediaItems) ?: throw UnsupportedOperationException("unknown book")) }
    }

    override fun onAddMediaItems(mediaSession: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: MutableList<MediaItem>): ListenableFuture<MutableList<MediaItem>> {
        if (mediaItems.all { it.localConfiguration != null }) return super.onAddMediaItems(mediaSession, controller, mediaItems)
        return scope.future { open(mediaSession, wanted(mediaItems) ?: throw UnsupportedOperationException("unknown book")).mediaItems.toMutableList() }
    }

    /** "Play" with nothing loaded: the last audiobook goes on. */
    override fun onPlaybackResumption(mediaSession: MediaSession, controller: MediaSession.ControllerInfo): ListenableFuture<MediaItemsWithStartPosition> =
        scope.future { open(mediaSession, last() ?: throw UnsupportedOperationException("nothing to resume")) }

    companion object {
        const val ROOT = "root"
        const val RECENT = "recent"
        const val ALL = "all"
        const val BOOK = "book:"
        private const val MOST_RECENT = 12

        /** Android Auto, the assistant that hears "play…", and the car's own system. */
        private val FRIENDS = setOf("com.google.android.projection.gearhead", "com.google.android.googlequicksearchbox", "com.google.android.carassistant")
    }
}
