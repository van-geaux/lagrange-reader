package com.vangeaux.lagrange

import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import android.content.Context
import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EpubQuoteSharingInstrumentedTest {
    @Test
    fun quoteCacheImageCanBeReadThroughTheExistingUpdatesProvider() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val quoteDirectory = File(context.cacheDir, "epub-quotes").apply { mkdirs() }
        val image = File(quoteDirectory, "provider-regression.png")
        val bytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        image.writeBytes(bytes)

        try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", image)

            assertEquals("image/png", context.contentResolver.getType(uri))
            val received = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            assertArrayEquals(bytes, received)
        } finally {
            image.delete()
            quoteDirectory.delete()
        }
    }
}
