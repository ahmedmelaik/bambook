package com.bambook.app.data

/** Details that several books can share and that can be edited for all of them at once. */
enum class SharedField { AUTHOR, NARRATOR, GENRE, YEAR }

fun Book.shared(f: SharedField) = when (f) {
    SharedField.AUTHOR -> author
    SharedField.GENRE -> genre
    SharedField.YEAR -> year
    SharedField.NARRATOR -> ""
}

fun AudioBook.shared(f: SharedField) = when (f) {
    SharedField.AUTHOR -> author
    SharedField.NARRATOR -> narrator
    SharedField.GENRE -> genre
    SharedField.YEAR -> year
}

/** Names to offer while typing, the most used first. */
fun List<String>.mostUsed(): List<String> = filter { it.isNotBlank() }.groupingBy { it.trim() }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
