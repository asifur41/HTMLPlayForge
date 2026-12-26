package com.htmlplayforge.app.editor

import com.htmlplayforge.app.preview.Diagnostic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LintTest {
    private val good = "<!DOCTYPE html><html lang=\"en\"><head><meta charset=\"UTF-8\"><title>T</title></head><body><h1>Hi</h1></body></html>"

    @Test fun cleanPageHasNoIssues() {
        assertEquals(0, HtmlLint.lint(good).size)
    }

    @Test fun unclosedTagIsFound() {
        val r = HtmlLint.lint("<div><span>text</div>")
        assertTrue(r.any { it.message.contains("Unclosed <span>") })
    }

    @Test fun unexpectedClosingTag() {
        assertTrue(HtmlLint.lint("<p>a</p></div>").any { it.message.contains("Unexpected </div>") })
    }

    @Test fun missingDoctypeAndTitle() {
        val r = HtmlLint.lint("<html><head></head><body></body></html>")
        assertTrue(r.any { it.message.contains("DOCTYPE") })
        assertTrue(r.any { it.message.contains("<title>") })
    }

    @Test fun duplicateIdAndMissingAlt() {
        val r = HtmlLint.lint("<p id=\"a\"></p><p id=\"a\"></p><img src=\"x.png\">")
        assertTrue(r.any { it.message.contains("Duplicate id") })
        assertTrue(r.any { it.message.contains("alt") })
    }

    @Test fun unclosedQuote() {
        assertTrue(HtmlLint.lint("<a href=\"x>text</a>").any { it.message.contains("quote") })
    }

    @Test fun lineNumbersAreRight() {
        val r = HtmlLint.lint("<div>\n<span>\n</div>")
        assertEquals(2, r.first { it.message.contains("Unclosed <span>") }.line)
    }

    @Test fun blankTextGivesNothing() {
        assertEquals(0, HtmlLint.lint("   ").size)
    }

    @Test fun everyIssueHasATip() {
        val r = HtmlLint.lint("<div><span>text</div>")
        assertTrue(r.isNotEmpty())
        assertTrue(r.all { it.tip.isNotEmpty() })
    }

    @Test fun missingEqualsIsFound() {
        val r = HtmlLint.lint("<a href \"https://example.com\">text</a>")
        assertTrue(r.any { it.message.contains("Missing \"=\"") })
        assertTrue(r.any { it.tip.contains("=\" sign") })
    }

    @Test fun diagnosticsCarryTheGivenFileName() {
        val d = HtmlLint.diagnostics("<div><span>text</div>", "about.html")
        assertTrue(d.isNotEmpty())
        assertEquals("about.html", d.first().file)
        assertEquals(Diagnostic.Source.HTML, d.first().source)
    }

    @Test fun cssBraceMismatchIsFound() {
        val style = "<style>\na {\n  color: red;\n</style>" // the rule's "}" is missing
        val r = HtmlLint.lint(good.replace("</head>", style + "</head>"))
        assertTrue(r.any { it.source == Diagnostic.Source.CSS && it.message.contains("{") })
    }

    @Test fun cssMissingColonOnKnownPropertyIsFound() {
        val style = "<style>\na {\n  color red;\n}\n</style>" // missing ":" after a known property
        val r = HtmlLint.lint(good.replace("</head>", style + "</head>"))
        assertTrue(r.any { it.source == Diagnostic.Source.CSS && it.message.contains("\":\"") })
    }

    @Test fun cssValidRuleHasNoFalseAlarm() {
        val style = "<style>\na {\n  color: red;\n  margin: 0 auto;\n}\n</style>"
        val r = HtmlLint.lint(good.replace("</head>", style + "</head>"))
        assertTrue(r.none { it.source == Diagnostic.Source.CSS })
    }
}
