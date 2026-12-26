package com.htmlplayforge.app.editor

import com.htmlplayforge.app.preview.Diagnostic

data class LintIssue(
    val line: Int,
    val column: Int,
    val message: String,
    val tip: String = "",
    val source: Diagnostic.Source = Diagnostic.Source.HTML
)

/** Simple HTML and (inside <style>) CSS checker. Every message says what to do, every issue has a tip. */
object HtmlLint {
    private val OPTIONAL_END = setOf(
        "p", "li", "dt", "dd", "tr", "td", "th", "thead", "tbody", "tfoot",
        "option", "optgroup", "colgroup", "rp", "rt"
    )

    // A conservative, known-property list, so the CSS check below only ever flags lines that
    // start with something that is unmistakably a CSS property (kept separate from CodeHints'
    // own list on purpose, to avoid coupling the two features).
    private val KNOWN_CSS_PROPS = setOf(
        "color", "background", "background-color", "border", "border-radius", "margin", "padding",
        "width", "height", "max-width", "min-height", "display", "flex", "flex-direction",
        "justify-content", "align-items", "gap", "font-size", "font-family", "font-weight",
        "text-align", "position", "top", "left", "right", "bottom", "z-index", "opacity", "overflow",
        "box-shadow", "transition", "transform", "cursor", "line-height"
    )

    fun lint(text: String): List<LintIssue> {
        val issues = ArrayList<LintIssue>()
        if (text.isBlank()) return issues
        return try {
            run(text, issues)
            issues.sortedBy { it.line * 10000 + it.column }
        } catch (t: Throwable) {
            issues
        }
    }

    /** [lint] converted to the shared diagnostic shape, for the Run error panel. */
    fun diagnostics(text: String, file: String): List<Diagnostic> =
        lint(text).map { Diagnostic(file, it.line, it.column, it.message, it.tip, it.source) }

    private fun run(text: String, issues: MutableList<LintIssue>) {
        val idx = LineIndex(text)
        val tags = HtmlScanner.scan(text)
        fun add(offset: Int, msg: String, tip: String) = issues.add(LintIssue(idx.lineOf(offset), idx.colOf(offset), msg, tip))

        val hasHtml = tags.any { it.name == "html" && !it.closing }
        if (hasHtml) {
            if (text.indexOf("<!doctype", ignoreCase = true) < 0)
                issues.add(LintIssue(1, 1, "Missing <!DOCTYPE html>. Add it as the very first line of the page.",
                    "Browsers need this on the very first line to show your page in standards mode."))
            if (tags.none { it.name == "title" && !it.closing })
                issues.add(LintIssue(1, 1, "Missing <title>. Add <title>My page</title> inside <head>.",
                    "Every page should have a <title> so it's useful in tabs, history and search."))
        }

        val stack = ArrayList<HtmlTag>()
        val ids = HashMap<String, Int>()
        for (t in tags) {
            if (t.badQuote) add(t.start, "Unclosed quote in <${t.name}>. Add the missing quote character.",
                "An attribute value is missing its closing quote (\" or '). Check the attributes on this line.")
            if (t.missingEqualsAt >= 0) add(t.missingEqualsAt, "Missing \"=\" before a quoted value in <${t.name}>.",
                "HTML attributes need an \"=\" sign before their value (for example, class=\"box\").")
            if (!t.closing) {
                val id = t.attrs.firstOrNull { it.first == "id" }?.second
                if (id != null && id.isNotEmpty()) {
                    val first = ids[id]
                    if (first != null) add(t.start, "Duplicate id \"$id\" (first used on line $first). Each id must be unique.",
                        "Each id must be unique in the page, or CSS and scripts using #$id may hit the wrong element.")
                    else ids[id] = idx.lineOf(t.start)
                }
                if (t.name == "img" && t.attrs.none { it.first == "alt" })
                    add(t.start, "<img> has no alt text. Add alt=\"short description\".",
                        "Alt text describes the image for screen readers and shows if the image fails to load.")
                if (t.name in HtmlScanner.VOID || t.selfClosing) continue
                stack.add(t)
            } else {
                if (t.name in HtmlScanner.VOID) continue
                val pos = stack.indexOfLast { it.name == t.name }
                if (pos < 0) {
                    add(t.start, "Unexpected </${t.name}> with no matching opening tag. Remove it or add <${t.name}>.",
                        "Check whether a tag above this line is missing its closing tag or closed out of order, or remove this closing tag.")
                } else {
                    for (k in stack.size - 1 downTo pos + 1) {
                        val u = stack[k]
                        if (u.name !in OPTIONAL_END)
                            add(u.start, "Unclosed <${u.name}>. Add </${u.name}> before </${t.name}> on line ${idx.lineOf(t.start)}.",
                                "This <${u.name}> was opened here but never closed. Add </${u.name}> where the element should end.")
                    }
                    while (stack.size > pos) stack.removeAt(stack.size - 1)
                }
            }
        }
        for (u in stack) {
            if (u.name !in OPTIONAL_END) add(u.start, "Unclosed <${u.name}>. Add </${u.name}> where it should end.",
                "This <${u.name}> was opened here but never closed. Add </${u.name}> where the element should end.")
        }

        cssInStyleBlocks(text, idx, issues)
    }

    // ------------------------------------------------------------------ CSS
    /** Lightweight, high-confidence-only checks inside every <style>...</style> block. */
    private fun cssInStyleBlocks(text: String, idx: LineIndex, issues: MutableList<LintIssue>) {
        var from = 0
        while (true) {
            val os = text.indexOf("<style", from, ignoreCase = true)
            if (os < 0) return
            val gt = text.indexOf('>', os)
            if (gt < 0) return
            val close = text.indexOf("</style", gt, ignoreCase = true)
            val bodyStart = gt + 1
            val bodyEnd = if (close < 0) text.length else close
            checkCss(text.substring(bodyStart, bodyEnd), bodyStart, idx, issues)
            from = if (close < 0) text.length else close + 1
        }
    }

    private fun checkCss(css: String, offset: Int, idx: LineIndex, issues: MutableList<LintIssue>) {
        fun add(localOffset: Int, msg: String, tip: String) =
            issues.add(LintIssue(idx.lineOf(offset + localOffset), idx.colOf(offset + localOffset), msg, tip, Diagnostic.Source.CSS))

        // Brace balance.
        var depth = 0
        var firstUnmatchedClose = -1
        for (i in css.indices) {
            when (css[i]) {
                '{' -> depth++
                '}' -> { depth--; if (depth < 0 && firstUnmatchedClose < 0) firstUnmatchedClose = i }
            }
        }
        if (firstUnmatchedClose >= 0)
            add(firstUnmatchedClose, "Unexpected \"}\" with no matching \"{\" in this <style> block.",
                "Every { inside <style> needs a matching }. Count them to find where one is missing.")
        else if (depth > 0)
            add(css.length - 1, "A \"{\" in this <style> block is never closed with a matching \"}\".",
                "Every { inside <style> needs a matching }. Count them to find where one is missing.")

        // Missing ":" on a line that clearly starts with a known property name, only inside a rule body.
        var braceDepth = 0
        var lineStart = 0
        var k = 0
        val n = css.length
        while (k <= n) {
            if (k == n || css[k] == '\n') {
                val lineText = css.substring(lineStart, k)
                if (braceDepth > 0) checkCssLine(lineText, lineStart, idx, offset, issues)
                lineStart = k + 1
            }
            if (k < n) when (css[k]) { '{' -> braceDepth++; '}' -> braceDepth = maxOf(0, braceDepth - 1) }
            k++
        }
    }

    private fun checkCssLine(lineText: String, localOffset: Int, idx: LineIndex, offset: Int, issues: MutableList<LintIssue>) {
        val t = lineText.trim()
        if (t.isEmpty() || t.contains(':') || t.contains('{') || t.contains('}') || t.startsWith("//") || t.startsWith("/*")) return
        val firstWord = t.takeWhile { it.isLetter() || it == '-' }
        if (firstWord.lowercase() !in KNOWN_CSS_PROPS) return
        val rest = t.removePrefix(firstWord).trim()
        if (rest.isEmpty() || rest == ";") return // a bare property name alone is not this mistake
        val at = localOffset + lineText.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)
        issues.add(LintIssue(idx.lineOf(offset + at), idx.colOf(offset + at),
            "Missing \":\" after \"$firstWord\" in this CSS rule.",
            "CSS declarations need a colon between the property and its value, like color: red;", Diagnostic.Source.CSS))
    }
}
