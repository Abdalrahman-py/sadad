package com.sadad.app.ui.components

/** The first letters of a name's first two words, for a row's leading circle. */
fun nameInitials(name: String): String =
    name.trim().split(Regex("\\s+")).take(2).mapNotNull { it.firstOrNull() }.joinToString("")
