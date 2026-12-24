package com.htmlplayforge.app.settings

import android.app.Activity
import android.graphics.drawable.ColorDrawable
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.WindowCompat
import com.htmlplayforge.app.editor.Kind
import com.htmlplayforge.app.utils.Prefs

/** All colours of one theme. Plain numbers, so it can be tested. */
data class AppTheme(
    val id: String,
    val name: String,
    val dark: Boolean,
    val bg: Int,
    val text: Int,
    val editorBg: Int,
    val accent: Int,
    val keyword: Int,
    val string: Int,
    val comment: Int,
    val number: Int,
    val attr: Int,
    val special: Int,
    val gutter: Int
)

object ThemeManager {
    private const val A = 0xFF000000.toInt()

    // ------------------------------------------------- the 5 default themes
    val DAY = AppTheme("day", "Day", false, A or 0xFFFFFF, A or 0x000000, A or 0xFAFAFA, A or 0x6200DD,
        A or 0x0000FF, A or 0x006000, A or 0x008000, A or 0x098658, A or 0x267F99, A or 0xAF00DB, A or 0x999999)
    val NIGHT = AppTheme("night", "Night", true, A or 0x1E1E1E, A or 0xE0E0E0, A or 0x2D2D2D, A or 0xBB86FC,
        A or 0x569CD6, A or 0xCE9178, A or 0x6A9955, A or 0xB5CEA8, A or 0x4EC9B0, A or 0xC586C0, A or 0x858585)
    val BLUISH = AppTheme("bluish", "Bluish", true, A or 0x0A1628, A or 0xE6F2FF, A or 0x0F2340, A or 0x2196F3,
        A or 0x7EC8FF, A or 0x98FF98, A or 0x4A84AA, A or 0xFFD479, A or 0x5FD3D3, A or 0xC79CFF, A or 0x4A84AA)
    val GREENISH = AppTheme("greenish", "Greenish", true, A or 0x0D1A0D, A or 0xE6FFE6, A or 0x112211, A or 0x4CAF50,
        A or 0x9CFF9C, A or 0xFFBFFF, A or 0x6AA857, A or 0xFFE08A, A or 0x7FE0C0, A or 0xE0A8FF, A or 0x6AA857)
    val REDDISH = AppTheme("reddish", "Reddish", true, A or 0x1A0A0A, A or 0xFFE6E6, A or 0x221111, A or 0xF44336,
        A or 0xFF9C9C, A or 0xFFFF98, A or 0x8A5757, A or 0xA8E6A1, A or 0xFFB38A, A or 0xFFA8D8, A or 0x8A5757)

    /** Shown in Settings only while the Monokai toggle is OFF. */
    val all = listOf(DAY, NIGHT, BLUISH, GREENISH, REDDISH)

    // --------------------------------------------- the 4 Monokai variants
    // Field mapping from the colour names you gave me to AppTheme's fields:
    //   chromeBg -> bg (app chrome: top bar, toolbar, status/nav bar)
    //   bg       -> editorBg (the code area itself)
    //   fg -> text, function -> accent, type -> attr
    //   parameter -> special (falls back to "constant" where a variant has no parameter)
    //   number -> number (falls back to "constant" where a variant has no number)
    //   gutter   -> reuses "comment" (no separate gutter colour was given)
    // caret / selection / lineHighlight / brightWhite have no home yet: nothing in the editor
    // currently reads a per-theme caret or selection colour, so those are not used yet.
    val MONOKAI_CLASSIC = AppTheme("monokai_classic", "Classic", true,
        A or 0x1E1F1C, A or 0xF8F8F2, A or 0x272822, A or 0xA6E22E,
        A or 0xF92672, A or 0xE6DB74, A or 0x75715E, A or 0xAE81FF, A or 0x66D9EF, A or 0xFD971F, A or 0x75715E)
    val MONOKAI_ONE = AppTheme("monokai_one", "Monokai One", true,
        A or 0x21252B, A or 0xABB2BF, A or 0x282C34, A or 0x98C379,
        A or 0xE06C75, A or 0xE5C07B, A or 0x676F7D, A or 0xC678DD, A or 0x61AFEF, A or 0x56B6C2, A or 0x676F7D)
    val MONOKAI_SODA = AppTheme("monokai_soda", "Soda", false,
        A or 0xE5E5E5, A or 0x2C2C2C, A or 0xF5F5F5, A or 0x3D7A14,
        A or 0xC41A68, A or 0x9C7A16, A or 0x7A7A7A, A or 0x6B4C9A, A or 0x1F6F8B, A or 0xC45B12, A or 0x7A7A7A)
    val MONOKAI_DARK_SODA = AppTheme("monokai_dark_soda", "Dark Soda", true,
        A or 0x1A1A1A, A or 0xC4C5B5, A or 0x1A1A1A, A or 0x98E024,
        A or 0xF4005F, A or 0xE0D561, A or 0x625E4C, A or 0x58D1EB, A or 0x9D65FF, A or 0xFA8419, A or 0x625E4C)

    /** Classic, Monokai One, Soda, Dark Soda - in this order, matching the picker dialog. */
    val monokaiVariants = listOf(MONOKAI_CLASSIC, MONOKAI_ONE, MONOKAI_SODA, MONOKAI_DARK_SODA)

    private val fontLocked = monokaiVariants.map { it.id }.toSet()

    /** These themes lock the font: Settings hides the font pickers while one of them is active. */
    fun locksFont(t: AppTheme): Boolean = t.id in fontLocked

    /** The 4 Monokai variants are only reachable while the Monokai toggle is on. */
    fun currentMonokaiVariant(): AppTheme =
        monokaiVariants.firstOrNull { it.id == Prefs.monokaiVariant } ?: MONOKAI_CLASSIC

    fun current(): AppTheme =
        if (Prefs.monokaiOn) currentMonokaiVariant()
        else all.firstOrNull { it.id == Prefs.theme } ?: NIGHT

    fun colorFor(kind: Kind, t: AppTheme): Int = when (kind) {
        Kind.KEYWORD -> t.keyword
        Kind.STRING -> t.string
        Kind.COMMENT -> t.comment
        Kind.NUMBER -> t.number
        Kind.ATTR -> t.attr
        Kind.SPECIAL -> t.special
    }

    /** Day (and the light Soda variant) use the light system mode; every other theme uses dark. */
    fun applyNightMode() {
        AppCompatDelegate.setDefaultNightMode(
            if (current().dark) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
        )
    }

    /** Colours the status bar, navigation bar and window background. */
    fun styleWindow(activity: Activity) {
        val t = current()
        val w = activity.window
        w.setBackgroundDrawable(ColorDrawable(t.bg))
        @Suppress("DEPRECATION")
        w.statusBarColor = t.bg
        @Suppress("DEPRECATION")
        w.navigationBarColor = t.bg
        val c = WindowCompat.getInsetsController(w, w.decorView)
        c.isAppearanceLightStatusBars = !t.dark
        c.isAppearanceLightNavigationBars = !t.dark
    }
}
