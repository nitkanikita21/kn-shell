package dev.knshell.app.core.commands

/**
 * Splits a command line into tokens. Words are separated by whitespace; `"…"` and `'…'` quote a word
 * (the quotes are removed, the spaces kept); a backslash escapes the next character outside single quotes.
 * An empty quoted word is a token. Throws [IllegalArgumentException] for an unterminated quote.
 */
fun tokenize(line: String): List<String> {
    val tokens = mutableListOf<String>()
    val current = StringBuilder()
    var inToken = false
    var quote: Char? = null
    var i = 0
    while (i < line.length) {
        val c = line[i]
        when {
            quote == '\'' -> if (c == '\'') quote = null else current.append(c)
            c == '\\' && i + 1 < line.length -> {
                current.append(line[i + 1])
                inToken = true
                i++
            }
            quote == '"' -> if (c == '"') quote = null else current.append(c)
            c == '"' || c == '\'' -> {
                quote = c
                inToken = true
            }
            c.isWhitespace() -> if (inToken) {
                tokens += current.toString()
                current.clear()
                inToken = false
            }
            else -> {
                current.append(c)
                inToken = true
            }
        }
        i++
    }
    if (quote != null) throw IllegalArgumentException("Unterminated quote")
    if (inToken) tokens += current.toString()
    return tokens
}
