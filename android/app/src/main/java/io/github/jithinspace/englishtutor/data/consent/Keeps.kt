package io.github.jithinspace.englishtutor.data.consent

import io.github.jithinspace.englishtutor.data.api.KeepsDto

/** The notice's words as the server gave them (#261). `{tutor}` is still in the text; the screen fills in the name. */
data class Keeps(
    val version: Int,
    val items: List<KeepItem>,
    val whoSees: List<WhoSees>,
    val always: String,
)

/** One kind of data kept. [icon] is the server's name for the picture; [operatorSees] says who else can see it. */
data class KeepItem(
    val id: String,
    val icon: String,
    val title: String,
    val text: String,
    val operatorSees: Boolean,
)

data class WhoSees(
    val title: String,
    val text: String,
)

internal fun KeepsDto.toKeeps(): Keeps =
    Keeps(
        version = version,
        items = items.map { KeepItem(it.id, it.icon, it.title, it.text, operatorSees = it.sees == "operator") },
        whoSees = whoSees.map { WhoSees(it.title, it.text) },
        always = always,
    )

/** The tutor's name in the server's words. */
fun String.withTutor(name: String): String = replace("{tutor}", name)
