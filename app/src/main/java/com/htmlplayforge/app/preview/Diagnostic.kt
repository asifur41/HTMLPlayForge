package com.htmlplayforge.app.preview

/**
 * One reported problem, however it was found, shown the same way everywhere:
 * an underlined "file:line: error: message" header with a lightbulb tip under it.
 */
data class Diagnostic(
    val file: String,
    val line: Int,
    val column: Int,
    val message: String,
    val tip: String,
    val source: Source
) {
    enum class Source { HTML, CSS, RUNTIME, CONSOLE }
}
