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
import com.htmlplayforge.app.utils.Prefs
import com.htmlplayforge.app.utils.Ui

/**
 * Shows every open file as a small tab. Tap to switch, tap the x to close.
 * Only shown at all when Prefs.multiTabs is on; also hidden by itself (height 0) when
 * only one tab is open, so a single-file session always looks exactly like before.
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
        val show = Prefs.multiTabs && tabs.size > 1
        visibility = if (show) VISIBLE else GONE
        if (!show) return
        val t = theme ?: return
        for ((i, tab) in tabs.withIndex()) {
            val chip = LinearLayout(context)
            chip.orientation = LinearLayout.HORIZONTAL
            chip.gravity = Gravity.CENTER_VERTICAL
            val selected = i == activeIndex
            val ph = Ui.dp(context, 10)
            chip.setPadding(ph, Ui.dp(context, 4), Ui.dp(context, 4), Ui.dp(context, 4))
            chip.background = Ui.roundBackground(if (selected) Ui.withAlpha(t.accent, 0x33) else Ui.withAlpha(t.text, 0x11), 8, context)
            if (tab.dirty) chip.addView(Ui.dot(context, t.accent))
            val label = TextView(context)
            label.text = tab.displayName
            label.maxLines = 1
            label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            label.setTextColor(if (selected) t.text else Ui.withAlpha(t.text, 0xAA))
            chip.addView(label)
            val close = Ui.iconButton(context, R.drawable.ic_close, Ui.withAlpha(t.text, 0xAA), "Close ${tab.displayName}") { onClose(i) }
            close.layoutParams = LinearLayout.LayoutParams(Ui.dp(context, 22), Ui.dp(context, 22))
            close.setPadding(Ui.dp(context, 3), Ui.dp(context, 3), Ui.dp(context, 3), Ui.dp(context, 3))
            chip.addView(close)
            chip.setOnClickListener { onTap(i) }
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.marginStart = Ui.dp(context, 3)
            lp.marginEnd = Ui.dp(context, 2)
            lp.topMargin = Ui.dp(context, 2)
            lp.bottomMargin = Ui.dp(context, 2)
            row.addView(chip, lp)
        }
    }

    fun applyTheme(t: AppTheme) {
        theme = t
        setBackgroundColor(t.bg)
    }
}
