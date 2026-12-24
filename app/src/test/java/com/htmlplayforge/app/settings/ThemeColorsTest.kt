package com.htmlplayforge.app.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeColorsTest {
    @Test fun dayThemeMatchesTheTable() {
        val t = ThemeManager.DAY
        assertFalse(t.dark)
        assertEquals(0xFFFFFFFF.toInt(), t.bg)
        assertEquals(0xFFFAFAFA.toInt(), t.editorBg)
        assertEquals(0xFF6200DD.toInt(), t.accent)
        assertEquals(0xFF0000FF.toInt(), t.keyword)
        assertEquals(0xFF999999.toInt(), t.gutter)
    }

    @Test fun nightThemeMatchesTheTable() {
        val t = ThemeManager.NIGHT
        assertTrue(t.dark)
        assertEquals(0xFF1E1E1E.toInt(), t.bg)
        assertEquals(0xFFBB86FC.toInt(), t.accent)
        assertEquals(0xFF569CD6.toInt(), t.keyword)
        assertEquals(0xFFCE9178.toInt(), t.string)
        assertEquals(0xFFC586C0.toInt(), t.special)
    }

    @Test fun otherThemesMatchTheTable() {
        assertEquals(0xFF0A1628.toInt(), ThemeManager.BLUISH.bg)
        assertEquals(0xFF7EC8FF.toInt(), ThemeManager.BLUISH.keyword)
        assertEquals(0xFF0D1A0D.toInt(), ThemeManager.GREENISH.bg)
        assertEquals(0xFFFFE08A.toInt(), ThemeManager.GREENISH.number)
        assertEquals(0xFF1A0A0A.toInt(), ThemeManager.REDDISH.bg)
        assertEquals(0xFFF44336.toInt(), ThemeManager.REDDISH.accent)
        assertEquals(5, ThemeManager.all.size)
    }

    @Test fun monokaiVariantsMatchTheTable() {
        // Classic
        assertEquals(0xFF272822.toInt(), ThemeManager.MONOKAI_CLASSIC.editorBg)
        assertEquals(0xFFF8F8F2.toInt(), ThemeManager.MONOKAI_CLASSIC.text)
        assertEquals(0xFFF92672.toInt(), ThemeManager.MONOKAI_CLASSIC.keyword)
        assertEquals(0xFFE6DB74.toInt(), ThemeManager.MONOKAI_CLASSIC.string)
        assertEquals(0xFFAE81FF.toInt(), ThemeManager.MONOKAI_CLASSIC.number)
        assertEquals(0xFF66D9EF.toInt(), ThemeManager.MONOKAI_CLASSIC.attr)

        // Monokai One
        assertEquals(0xFF282C34.toInt(), ThemeManager.MONOKAI_ONE.editorBg)
        assertEquals(0xFFABB2BF.toInt(), ThemeManager.MONOKAI_ONE.text)
        assertEquals(0xFFE06C75.toInt(), ThemeManager.MONOKAI_ONE.keyword)
        assertEquals(0xFF98C379.toInt(), ThemeManager.MONOKAI_ONE.accent)
        assertEquals(0xFF61AFEF.toInt(), ThemeManager.MONOKAI_ONE.attr)

        // Soda (the one light-UI variant)
        assertFalse(ThemeManager.MONOKAI_SODA.dark)
        assertEquals(0xFFF5F5F5.toInt(), ThemeManager.MONOKAI_SODA.editorBg)
        assertEquals(0xFF2C2C2C.toInt(), ThemeManager.MONOKAI_SODA.text)
        assertEquals(0xFFC41A68.toInt(), ThemeManager.MONOKAI_SODA.keyword)

        // Dark Soda
        assertEquals(0xFF1A1A1A.toInt(), ThemeManager.MONOKAI_DARK_SODA.editorBg)
        assertEquals(0xFFF4005F.toInt(), ThemeManager.MONOKAI_DARK_SODA.keyword)
        assertEquals(0xFFE0D561.toInt(), ThemeManager.MONOKAI_DARK_SODA.string)

        assertEquals(4, ThemeManager.monokaiVariants.size)
    }

    @Test fun fontLockedThemesLockTheFont() {
        assertTrue(ThemeManager.locksFont(ThemeManager.MONOKAI_CLASSIC))
        assertTrue(ThemeManager.locksFont(ThemeManager.MONOKAI_ONE))
        assertTrue(ThemeManager.locksFont(ThemeManager.MONOKAI_SODA))
        assertTrue(ThemeManager.locksFont(ThemeManager.MONOKAI_DARK_SODA))
        assertFalse(ThemeManager.locksFont(ThemeManager.NIGHT))
    }
}
