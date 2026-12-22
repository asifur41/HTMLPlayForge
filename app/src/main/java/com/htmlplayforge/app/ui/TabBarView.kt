package com.htmlplayforge.app.ui

import android.content.Context
import android.util.TypedValue
import android.view.Gravity
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.htmlplayforge.app.R
import com.htmlplayforge.app.EditorTab
import com.htmlplayforge.app.settings.AppTheme
import com.htmlplayforge.app.utils.Ui

/**
 * Shows every open file as a small tab. Tap to switch, tap the x to close.
 * Hidden by itself (height 0) when only one tab is open, so a single-file session
 * looks exactly like before.
 */
class TabBarView(context: Context) : HorizontalScrollView(context) {
    private val row = LinearLayout(context)
    private var theme: AppTheme? = null

    init {
        isHorizontalScrollBarEnabled = false
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        addView(row)
    }

    fun render(tabs: List<EditorTab>, activeIndex: Int, onTap: (Int) -> Unit, onClose: (Int) -> Unit) {
        row.removeAllViews()
        visibility = if (tabs.size <= 1) GONE else VISIBLE
        if (tabs.size <= 1) return
        val t = theme ?: return
        for ((i, tab) in tabs.withIndex()) {
            val chip = LinearLayout(context)
            chip.orientation = LinearLayout.HORIZONTAL
            chip.gravity = Gravity.CENTER_VERTICAL
            val selected = i == activeIndex
            val ph = Ui.dp(context, 12)
            chip.setPadding(ph, Ui.dp(context, 8), Ui.dp(context, 6), Ui.dp(context, 8))
            chip.background = Ui.roundBackground(if (selected) Ui.withAlpha(t.accent, 0x33) else Ui.withAlpha(t.text, 0x11), 10, context)
            if (tab.dirty) chip.addView(Ui.dot(context, t.accent))
            val label = TextView(context)
            label.text = tab.displayName
            label.maxLines = 1
            label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            label.setTextColor(if (selected) t.text else Ui.withAlpha(t.text, 0xAA))
            chip.addView(label)
            val close = Ui.iconButton(context, R.drawable.ic_close, Ui.withAlpha(t.text, 0xAA), "Close ${tab.displayName}") { onClose(i) }
            close.layoutParams = LinearLayout.LayoutParams(Ui.dp(context, 28), Ui.dp(context, 28))
            close.setPadding(Ui.dp(context, 4), Ui.dp(context, 4), Ui.dp(context, 4), Ui.dp(context, 4))
            chip.addView(close)
            chip.setOnClickListener { onTap(i) }
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.marginStart = Ui.dp(context, 4)
            lp.marginEnd = Ui.dp(context, 2)
            lp.topMargin = Ui.dp(context, 4)
            lp.bottomMargin = Ui.dp(context, 4)
            row.addView(chip, lp)
        }
    }

    fun applyTheme(t: AppTheme) {
        theme = t
        setBackgroundColor(t.bg)
    }
}
