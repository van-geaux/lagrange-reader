package com.vangeaux.lagrange

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

class ManifestConfigChangesTest {
    @Test
    fun `activities that can be in front at sleep handle keyboard availability changes`() {
        // A device that stops its input method at screen-off flips keyboard availability twice.
        // Without these flags Android rebuilds the open screen, including a reader, each time.
        val declared = declaredConfigChanges()
        listOf(
            ".MainActivity",
            ".ReadiumEpubReaderActivity",
            ".SoftwareRenderedEpubReaderActivity",
            ".ReadiumComicReaderActivity",
            ".ReadiumPdfReaderActivity"
        ).forEach { activity ->
            val changes = declared[activity].orEmpty()
            assertTrue("$activity must handle keyboard, has $changes", "keyboard" in changes)
            assertTrue("$activity must handle keyboardHidden, has $changes", "keyboardHidden" in changes)
        }
    }

    private fun declaredConfigChanges(): Map<String, Set<String>> {
        val manifest = listOf("src/main/AndroidManifest.xml", "app/src/main/AndroidManifest.xml")
            .map(::File)
            .first(File::isFile)
        val document = DocumentBuilderFactory.newInstance()
            .apply { isNamespaceAware = true }
            .newDocumentBuilder()
            .parse(manifest)
        val activities = document.getElementsByTagName("activity")
        return (0 until activities.length).associate { index ->
            val activity = activities.item(index) as Element
            activity.getAttributeNS(ANDROID_NAMESPACE, "name") to
                activity.getAttributeNS(ANDROID_NAMESPACE, "configChanges")
                    .split('|')
                    .filter(String::isNotBlank)
                    .toSet()
        }
    }

    private companion object {
        const val ANDROID_NAMESPACE = "http://schemas.android.com/apk/res/android"
    }
}
