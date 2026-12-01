package dev.knshell.app.core.format

/** A `{name}` placeholder of a widget's `format`. */
private val PLACEHOLDER = Regex("""\{([a-z-]+)\}""")

/** The placeholders in [format] that are not among [known]. */
fun unknownPlaceholders(format: String, known: Collection<String>): List<String> =
    PLACEHOLDER.findAll(format).map { it.groupValues[1] }.filter { it !in known }.distinct().toList()

/** [format] with each placeholder replaced by [value] of its name; a missing value shows as `–`. */
fun fillPlaceholders(format: String, value: (String) -> String?): String =
    PLACEHOLDER.replace(format) { value(it.groupValues[1]) ?: "–" }

/** Throws [IllegalArgumentException] (bad params of a widget) for a placeholder not in [known]. */
fun requireKnownPlaceholders(format: String, known: Collection<String>) {
    val unknown = unknownPlaceholders(format, known)
    require(unknown.isEmpty()) {
        "unknown placeholder ${unknown.joinToString { "{$it}" }}; known: ${known.joinToString { "{$it}" }}"
    }
}

/** This text cut to [max] characters with `…`; 0 cuts nothing. */
fun String.ellipsize(max: Int): String = if (max == 0 || length <= max) this else take(max - 1).trimEnd() + "…"
