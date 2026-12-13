package com.vangeaux.lagrange

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TabletLayoutModeTest {
    @Test
    fun `automatic mode classifies tablet and phone aspect ratios`() {
        assertTrue(
            resolveTabletLayoutEnabled(
                preference = TabletLayoutMode.AUTO,
                widthDp = 1280,
                heightDp = 800
            )
        )
        assertTrue(
            resolveTabletLayoutEnabled(
                preference = TabletLayoutMode.AUTO,
                widthDp = 800,
                heightDp = 1280
            )
        )
        assertFalse(
            resolveTabletLayoutEnabled(
                preference = TabletLayoutMode.AUTO,
                widthDp = 1080,
                heightDp = 2400
            )
        )
        assertFalse(
            resolveTabletLayoutEnabled(
                preference = TabletLayoutMode.AUTO,
                widthDp = 2400,
                heightDp = 1080
            )
        )
    }

    @Test
    fun `automatic aspect ratio boundary is seventeen to ten`() {
        assertEquals(1.7f, TABLET_AUTO_MAX_ASPECT_RATIO)
        assertTrue(
            resolveTabletLayoutEnabled(
                preference = TabletLayoutMode.AUTO,
                widthDp = 1700,
                heightDp = 1000
            )
        )
        assertFalse(
            resolveTabletLayoutEnabled(
                preference = TabletLayoutMode.AUTO,
                widthDp = 1800,
                heightDp = 1000
            )
        )
    }

    @Test
    fun `landscape only follows current window orientation`() {
        assertTrue(
            resolveTabletLayoutEnabled(
                preference = TabletLayoutMode.LANDSCAPE_ONLY,
                widthDp = 2400,
                heightDp = 1080
            )
        )
        assertFalse(
            resolveTabletLayoutEnabled(
                preference = TabletLayoutMode.LANDSCAPE_ONLY,
                widthDp = 1080,
                heightDp = 2400
            )
        )
    }

    @Test
    fun `always and never ignore window dimensions`() {
        assertTrue(
            resolveTabletLayoutEnabled(TabletLayoutMode.ALWAYS, widthDp = 411, heightDp = 891)
        )
        assertTrue(
            resolveTabletLayoutEnabled(TabletLayoutMode.ALWAYS, widthDp = 1280, heightDp = 800)
        )
        assertFalse(
            resolveTabletLayoutEnabled(TabletLayoutMode.NEVER, widthDp = 411, heightDp = 891)
        )
        assertFalse(
            resolveTabletLayoutEnabled(TabletLayoutMode.NEVER, widthDp = 1280, heightDp = 800)
        )
    }

    @Test
    fun `invalid window dimensions do not enable automatic tablet mode`() {
        assertFalse(
            resolveTabletLayoutEnabled(TabletLayoutMode.AUTO, widthDp = 0, heightDp = 800)
        )
        assertFalse(
            resolveTabletLayoutEnabled(TabletLayoutMode.AUTO, widthDp = 1280, heightDp = 0)
        )
    }

    @Test
    fun `tablet mode storage parsing is stable`() {
        assertEquals(
            "landscape_only",
            tabletLayoutModeStorageValue(TabletLayoutMode.LANDSCAPE_ONLY)
        )
        assertEquals(
            TabletLayoutMode.ALWAYS,
            tabletLayoutModeFromStorage("always")
        )
        assertEquals(
            TabletLayoutMode.LANDSCAPE_ONLY,
            tabletLayoutModeFromStorage("landscape_only")
        )
        assertEquals(
            TabletLayoutMode.NEVER,
            tabletLayoutModeFromStorage("never")
        )
        assertEquals(
            TabletLayoutMode.AUTO,
            tabletLayoutModeFromStorage("unknown")
        )
    }
}
