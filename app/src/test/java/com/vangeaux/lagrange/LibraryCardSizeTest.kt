package com.vangeaux.lagrange

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryCardSizeTest {
    @Test
    fun `card size policy preserves the current small dimensions and scales medium and large`() {
        assertEquals(88.dp, libraryCardGridMinSize(LibraryCardSize.SMALL))
        assertEquals(110.dp, libraryCardGridMinSize(LibraryCardSize.MEDIUM))
        assertEquals(132.dp, libraryCardGridMinSize(LibraryCardSize.LARGE))

        assertEquals(88.dp, libraryBookCardWidth(LibraryCardSize.SMALL))
        assertEquals(110.dp, libraryBookCardWidth(LibraryCardSize.MEDIUM))
        assertEquals(132.dp, libraryBookCardWidth(LibraryCardSize.LARGE))
        assertEquals(84.dp, libraryShelfCardWidth(LibraryCardSize.SMALL))
        assertEquals(105.dp, libraryShelfCardWidth(LibraryCardSize.MEDIUM))
        assertEquals(126.dp, libraryShelfCardWidth(LibraryCardSize.LARGE))

        assertEquals(3, libraryGridColumnCount(360.dp, 88.dp, 12.dp))
        assertEquals(2, libraryGridColumnCount(360.dp, 132.dp, 12.dp))
    }

    @Test
    fun `auto card size uses large for tablet and wide windows`() {
        assertEquals(
            LibraryCardSize.SMALL,
            resolveLibraryCardSize(LibraryCardSize.AUTO, windowWidthDp = 599)
        )
        assertEquals(
            LibraryCardSize.LARGE,
            resolveLibraryCardSize(LibraryCardSize.AUTO, windowWidthDp = 600)
        )
        assertEquals(
            LibraryCardSize.MEDIUM,
            resolveLibraryCardSize(LibraryCardSize.MEDIUM, windowWidthDp = 900)
        )
        assertEquals(
            LibraryCardSize.SMALL,
            resolveLibraryCardSize(LibraryCardSize.SMALL, windowWidthDp = 900)
        )
    }
}
