package com.vangeaux.lagrange

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class ReadiumPdfColorInversionTest {
    @Test
    fun `PDF color inversion uses a full RGB inversion matrix`() {
        assertArrayEquals(
            floatArrayOf(
                -1f, 0f, 0f, 0f, 255f,
                0f, -1f, 0f, 0f, 255f,
                0f, 0f, -1f, 0f, 255f,
                0f, 0f, 0f, 1f, 0f
            ),
            pdfColorMatrix(inverted = true),
            0f
        )
    }

    @Test
    fun `PDF color inversion disabled uses the identity matrix`() {
        assertArrayEquals(
            floatArrayOf(
                1f, 0f, 0f, 0f, 0f,
                0f, 1f, 0f, 0f, 0f,
                0f, 0f, 1f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            ),
            pdfColorMatrix(inverted = false),
            0f
        )
    }

    @Test
    fun `the read aloud mark is painted inverted so inverted colors still show it yellow`() {
        val yellow = 0xFFFFEB3B.toInt()

        assertEquals(0x55FFEB3B, pdfReadAloudHighlightColor(yellow, inverted = false))
        assertEquals(0x550014C4, pdfReadAloudHighlightColor(yellow, inverted = true))
    }
}