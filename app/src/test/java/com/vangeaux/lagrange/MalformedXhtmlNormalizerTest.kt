package com.vangeaux.lagrange

import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.xml.sax.InputSource

class MalformedXhtmlNormalizerTest {
    @Test
    fun `missing alt values are normalized in either attribute position`() {
        val source = """
            <html xmlns="http://www.w3.org/1999/xhtml"><body>
              <h1><img class="fit" src="cover.jpg" alt /></h1>
              <p><img src="chapter.jpg" alt class="illustration" /></p>
            </body></html>
        """.trimIndent()

        val result = normalizeMalformedXhtmlAttributes(source)

        assertTrue(result.changed)
        assertTrue(result.content.contains("""src="cover.jpg" alt="" />"""))
        assertTrue(result.content.contains("""src="chapter.jpg" alt="" class="illustration" />"""))
        parseXml(result.content)
    }

    @Test
    fun `other HTML boolean attributes and unquoted values become valid XML`() {
        val source = """<input disabled checked type=checkbox src=chapter.jpg />"""

        val result = normalizeMalformedXhtmlAttributes(source)

        assertEquals(
            """<input disabled="" checked="" type="checkbox" src="chapter.jpg" />""",
            result.content
        )
    }

    @Test
    fun `quoted values comments and CDATA are not rewritten`() {
        val source = """
            <!-- <img alt /> -->
            <p title="contains alt and disabled value">text</p>
            <![CDATA[<img alt />]]>
        """.trimIndent()

        val result = normalizeMalformedXhtmlAttributes(source)

        assertFalse(result.changed)
        assertEquals(source, result.content)
    }

    @Test
    fun `raw script and style bodies are not parsed as markup`() {
        val source = """
            <html><head><style>img[alt] { color: red; }</style></head><body>
              <script>const template = '<img alt />';</script>
              <p>text</p>
            </body></html>
        """.trimIndent()

        val result = normalizeMalformedXhtmlAttributes(source)

        assertFalse(result.changed)
        assertEquals(source, result.content)
    }

    @Test
    fun `missing event attribute value is completed before script sanitation`() {
        val source = """<p onclick class="text">content</p>"""

        val normalized = normalizeMalformedXhtmlAttributes(source)
        val sanitized = sanitizePublisherScripts(normalized.content)

        assertEquals("""<p class="text">content</p>""", sanitized.content)
    }

    private fun parseXml(source: String) {
        DocumentBuilderFactory.newInstance()
            .apply { isNamespaceAware = true }
            .newDocumentBuilder()
            .parse(InputSource(StringReader(source)))
    }
}
