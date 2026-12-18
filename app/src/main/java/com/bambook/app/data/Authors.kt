package com.bambook.app.data

/** Books of one author. [name] is empty for the books whose author is not known. */
class AuthorGroup<T>(val key: String, val name: String, val books: List<T>)

/** Groups books by author. Different spellings of one name count as one author. Pure Kotlin, so it can be tested without Android. */
object Authors {
    private val TITLE = Regex("^(?:(?:أ\\s*\\.\\s*)?د\\s*\\.|دكتور(?=\\s)|الدكتور(?=\\s)|dr\\.?(?=\\s)|prof\\.?(?=\\s))\\s*", RegexOption.IGNORE_CASE)
    private val BREAK = Regex("\\s*[;&،؛]\\s*|\\s+and\\s+", RegexOption.IGNORE_CASE)
    private val OTHER = Regex("[^\\p{L}\\p{N}]")

    fun split(author: String): List<String> = author.split(BREAK).flatMap { part ->
        // "First Last, First Last" is two people, "Last, First" is one.
        val names = part.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        if (names.size > 1 && names.all { it.contains(' ') }) names else listOf(part.trim())
    }.filter { it.isNotEmpty() }

    /** "د. أحمد خالد" and "احمد خالد", or "J.K. Rowling" and "J. K. Rowling", give the same key. */
    fun key(name: String): String {
        val n = name.trim()
        val turned = n.split(',').map { it.trim() }.let { if (it.size == 2 && it.all { p -> p.isNotEmpty() }) it[1] + " " + it[0] else n }
        return MetaMatch.normal(turned.replace(TITLE, "")).replace(OTHER, "")
    }

    fun <T> group(books: List<T>, authorOf: (T) -> String): List<AuthorGroup<T>> {
        val found = LinkedHashMap<String, MutableList<Pair<String, T>>>()
        for (b in books) {
            val people = split(authorOf(b)).map { key(it) to it }.filter { it.first.isNotEmpty() }.distinctBy { it.first }
            (people.ifEmpty { listOf("" to "") }).forEach { (k, name) -> found.getOrPut(k) { mutableListOf() }.add(name to b) }
        }
        return found.map { (k, list) -> AuthorGroup(k, list.map { it.first }.mostUsed().firstOrNull().orEmpty(), list.map { it.second }) }
            .sortedWith(compareBy({ it.key.isEmpty() }, { it.key.removePrefix("ال") }))
    }
}

/** Names to offer while typing, the most used first. */
fun List<String>.mostUsed(): List<String> = filter { it.isNotBlank() }.groupingBy { it.trim() }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
