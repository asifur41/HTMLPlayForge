package com.htmlplayforge.app.ui

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.htmlplayforge.app.preview.Diagnostic
import com.htmlplayforge.app.settings.AppTheme
import com.htmlplayforge.app.settings.ThemeManager
import com.htmlplayforge.app.utils.Ui

/**
 * Shows errors found on Run: an underlined, tappable "file:line: error: message" header per
 * issue, a lightbulb tip under each, and a footer reminder. Completely gone (no height, no
 * background) when there are no issues. Tap the summary row to collapse or expand the list.
 */
class DiagnosticsPanel(context: Context) : LinearLayout(context) {
    private val summary = TextView(context)
    private val list = LinearLayout(context)
    private val scroll = ScrollView(context)
    private val footer = TextView(context)
    private var theme: AppTheme = ThemeManager.current()
    private var expanded = true
    private var current: List<Diagnostic> = emptyList()

    /** Called when the person taps an error header. */
    var onEntryClick: (Diagnostic) -> Unit = {}

    init {
        orientation = VERTICAL
        visibility = GONE

        summary.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        summary.typeface = Typeface.DEFAULT_BOLD
        val sp = Ui.dp(context, 10)
        summary.setPadding(sp, sp / 2, sp, sp / 2)
        summary.setOnClickListener { expanded = !expanded; render() }
        addView(summary, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        list.orientation = VERTICAL
        scroll.addView(list, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))

        footer.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        footer.setPadding(sp, sp / 2, sp, sp / 2)
        footer.text = "Issues found - tap an error to jump to its line"
        addView(footer, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        applyTheme(theme)
    }

    fun show(diagnostics: List<Diagnostic>) {
        current = diagnostics
        if (diagnostics.isEmpty()) expanded = true // next time there IS an error, start open
        render()
    }

    private fun render() {
        if (current.isEmpty()) { visibility = GONE; return }
        visibility = VISIBLE
        summary.text = if (current.size == 1) "1 issue \u2014 tap to " + (if (expanded) "hide" else "show")
        else "${current.size} issues \u2014 tap to " + (if (expanded) "hide" else "show")
        scroll.visibility = if (expanded) VISIBLE else GONE
        footer.visibility = if (expanded) VISIBLE else GONE
        list.removeAllViews()
        if (!expanded) return
        for (d in current) {
            val header = TextView(context)
            header.text = "${d.file}:${d.line}: error: ${d.message}"
            header.setTextColor(0xFFEF5350.toInt())
            header.paintFlags = header.paintFlags or Paint.UNDERLINE_TEXT_FLAG
            header.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            header.typeface = Typeface.MONOSPACE
            val p = Ui.dp(context, 10)
            header.setPadding(p, p / 2, p, 2)
            header.setOnClickListener { onEntryClick(d) }
            val out = android.util.TypedValue()
            context.theme.resolveAttribute(android.R.attr.selectableItemBackground, out, true)
            header.setBackgroundResource(out.resourceId)
            list.addView(header)

            if (d.tip.isNotEmpty()) {
                val tip = TextView(context)
                tip.text = "\uD83D\uDCA1 ${d.tip}"
                tip.setTextColor(ambientTipColor())
                tip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                tip.setPadding(p, 0, p, p / 2)
                list.addView(tip)
            }
        }
    }

    private fun ambientTipColor(): Int = if (theme.dark) 0xFFFFC107.toInt() else 0xFF8D6E00.toInt()

    fun applyTheme(t: AppTheme) {
        theme = t
        setBackgroundColor(t.editorBg)
        summary.setTextColor(t.text)
        footer.setTextColor(Ui.withAlpha(t.text, 0x99))
        render()
    }
}
