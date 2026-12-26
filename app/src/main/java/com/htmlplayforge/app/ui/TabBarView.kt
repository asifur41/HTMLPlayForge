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
 * Shows every open file as a small pill, plus a trailing + to start a new one.
 * Shown only when Prefs.multiTabs is on; vanishes completely (height 0) when off,
 * even if just one file is open, so toggling it is always visible right away.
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

    fun render(tabs: List<EditorTab>, activeIndex: Int, onTap: (Int) -> Unit, onClose: (Int) -> Unit, onAdd: () -> Unit) {
        row.removeAllViews()
        val show = Prefs.multiTabs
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
            chip.background = Ui.roundBackground(if (selected) t.accent else Ui.withAlpha(t.text, 0x11), 14, context)
            if (tab.dirty) chip.addView(Ui.dot(context, if (selected) 0xFFFFFFFF.toInt() else t.accent))
            val label = TextView(context)
            label.text = tab.displayName
            label.maxLines = 1
            label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            label.setTextColor(if (selected) 0xFFFFFFFF.toInt() else Ui.withAlpha(t.text, 0xAA))
            chip.addView(label)
            val closeTint = if (selected) 0xFFFFFFFF.toInt() else Ui.withAlpha(t.text, 0xAA)
            val close = Ui.iconButton(context, R.drawable.ic_close, closeTint, "Close ${tab.displayName}") { onClose(i) }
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
        val add = TextView(context)
        add.text = "+"
        add.gravity = Gravity.CENTER
        add.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        add.setTextColor(t.text)
        add.contentDescription = "New file"
        add.background = Ui.roundBackground(Ui.withAlpha(t.text, 0x1F), 15, context)
        add.setOnClickListener { onAdd() }
        val addLp = LinearLayout.LayoutParams(Ui.dp(context, 30), Ui.dp(context, 30))
        addLp.marginStart = Ui.dp(context, 2)
        addLp.gravity = Gravity.CENTER_VERTICAL
        row.addView(add, addLp)
    }

    fun applyTheme(t: AppTheme) {
        theme = t
        setBackgroundColor(t.bg)
    }
}
