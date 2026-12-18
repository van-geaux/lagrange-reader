package com.vangeaux.lagrange

import java.nio.charset.StandardCharsets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
class PublisherScriptSanitizerTest {
    @Test
    fun `publisher scripts and hold handlers are removed while noteref is preserved`() {
        val source = """
            <html xmlns:epub="http://www.idpf.org/2007/ops">
              <head><script src="script.js"></script></head>
              <body>
                <note>
                  <a epub:type="noteref" href="#note1"
                     ontouchstart="show()" ONTOUCHEND="hide()">
                    <img zy-footnote="note text"/>
                  </a>
                  <aside epub:type="footnote" id="note1">note text</aside>
                </note>
              </body>
            </html>
        """.trimIndent()

        val result = sanitizePublisherScripts(source)

        assertTrue(result.changed)
        assertFalse(result.content.contains("<script", ignoreCase = true))
        assertFalse(result.content.contains("ontouchstart", ignoreCase = true))
        assertFalse(result.content.contains("ontouchend", ignoreCase = true))
        assertTrue(result.content.contains("""epub:type="noteref""""))
        assertTrue(result.content.contains("""href="#note1""""))
        assertTrue(result.content.contains("""zy-footnote="note text""""))
        assertTrue(
            result.content.contains("lagrange-publisher-footnote-visibility")
        )
        assertTrue(result.content.contains("display:none !important"))
        assertFalse(result.content.contains("""[epub\:type~="footnote"]"""))
        assertFalse(result.content.contains("""[role~="doc-footnote"]"""))
    }

    @Test
    fun `inline javascript urls and refresh metas are neutralized independent of attribute order`() {
        val source = """
            <html><head>
              <meta http-equiv="refresh" content="0;url=javascript:alert(1)">
              <meta content="0;url=vbscript:bad()" http-equiv="refresh">
              <meta content="30" http-equiv="refresh">
            </head><body>
              <a href="javascript:alert(2)">link</a>
              <form action='vbscript:bad()'></form>
            </body></html>
        """.trimIndent()

        val result = sanitizePublisherScripts(source)

        assertTrue(result.changed)
        assertFalse(result.content.contains("javascript:", ignoreCase = true))
        assertFalse(result.content.contains("vbscript:", ignoreCase = true))
        assertTrue(result.content.contains("content=\"30\" http-equiv=\"refresh\""))
    }

    @Test
    fun `standard semantic footnote targets remain in the chapter`() {
        val source = """
            <html xmlns:epub="http://www.idpf.org/2007/ops">
              <head><script src="reader.js"></script></head>
              <body>
                <aside epub:type="footnote" id="aside-note">Aside note</aside>
                <div role="doc-endnote" id="div-note">Div note</div>
              </body>
            </html>
        """.trimIndent()

        val result = sanitizePublisherScripts(source)

        assertTrue(result.changed)
        assertFalse(result.content.contains("<script", ignoreCase = true))
        assertTrue(result.content.contains("""<aside epub:type="footnote""""))
        assertTrue(result.content.contains("""<div role="doc-endnote""""))
        assertFalse(
            result.content.contains("lagrange-publisher-footnote-visibility")
        )
    }

    @Test
    fun `ordinary xhtml is returned unchanged`() {
        val source = """
            <html xmlns:epub="http://www.idpf.org/2007/ops"><body>
              <p>Plain chapter text</p>
              <a epub:type="noteref" href="#note1">1</a>
              <aside epub:type="footnote" id="note1">Note</aside>
            </body></html>
        """.trimIndent()

        val result = sanitizePublisherScripts(source)

        assertFalse(result.changed)
        assertEquals(source, result.content)
    }

    @Test
    fun `document sanitation repairs markup without treating it as a blocked script`() {
        val source =
            """<html><body><img alt class="cover" /><script>window.reader = true;</script></body></html>"""

        val allowed = sanitizeEpubDocument(source, allowPublisherScripts = true)

        assertTrue(allowed.changed)
        assertFalse(allowed.scriptsChanged)
        assertTrue(allowed.content.contains("""<img alt="" class="cover" />"""))
        assertTrue(allowed.content.contains("<script>window.reader = true;</script>"))
    }

    @Test
    fun `malformed markup and blocked scripts are handled in one document pass`() {
        val source =
            """<html><body><img alt class="cover" /><script src="reader.js"></script></body></html>"""

        val blocked = sanitizeEpubDocument(source, allowPublisherScripts = false)

        assertTrue(blocked.changed)
        assertTrue(blocked.scriptsChanged)
        assertTrue(blocked.content.contains("""<img alt="" class="cover" />"""))
        assertFalse(blocked.content.contains("<script", ignoreCase = true))
    }

    @Test
    fun `resource path matching only accepts content documents`() {
        assertTrue(isPublisherScriptDocumentPath("chapter.xhtml"))
        assertTrue(isPublisherScriptDocumentPath("chapter.html?x=1"))
        assertTrue(isPublisherScriptDocumentPath("diagram.svg#part"))
        assertFalse(isPublisherScriptDocumentPath("content.opf"))
        assertFalse(isPublisherScriptDocumentPath("script.js"))
    }

    @Test
    fun `invalid or oversized documents are not decoded`() {
        val invalidUtf8 = byteArrayOf(0xC3.toByte(), 0x28)

        assertNull(decodePublisherDocument(invalidUtf8, maximumBytes = 16))
        assertNull(
            decodePublisherDocument(
                "chapter".toByteArray(StandardCharsets.UTF_8),
                maximumBytes = 3
            )
        )
    }
}
