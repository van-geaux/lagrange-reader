package com.vangeaux.lagrange.provider.webdav

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.kxml2.io.KXmlParser
import org.xmlpull.v1.XmlPullParser

class WebDavXmlTest {
    @Test
    fun `parses namespaced multistatus files and folders with relative hrefs`() {
        val xml = """<?xml version="1.0"?>
            <d:multistatus xmlns:d="DAV:">
              <d:response>
                <d:href>/dav/Books/</d:href>
                <d:propstat><d:prop><d:resourcetype><d:collection/></d:resourcetype></d:prop></d:propstat>
              </d:response>
              <d:response>
                <d:href>Books/A%20%2B%20B.epub</d:href>
                <d:propstat><d:prop>
                  <d:resourcetype/>
                  <d:getcontentlength>42</d:getcontentlength>
                  <d:getetag>"v1"</d:getetag>
                  <d:getcontenttype>application/epub+zip</d:getcontenttype>
                </d:prop></d:propstat>
              </d:response>
            </d:multistatus>""".trimIndent()

        val entries = WebDavXml.parseMultistatus(xml, "https://dav.example/dav/")

        assertEquals(2, entries.size)
        assertTrue(entries[0].isFolder)
        assertEquals("https://dav.example/dav/Books/", entries[0].url)
        assertEquals("A + B.epub", entries[1].name)
        assertFalse(entries[1].isFolder)
        assertEquals(42L, entries[1].size)
        assertEquals("\"v1\"", entries[1].etag)
        assertEquals("application/epub+zip", entries[1].contentType)
    }

    @Test
    fun `preserves ampersands encoded as XML entities in href queries`() {
        val xml = """<d:multistatus xmlns:d="DAV:"><d:response><d:href>/dav/Book.epub?title=R&amp;D</d:href></d:response></d:multistatus>"""

        val entries = WebDavXml.parseMultistatus(xml, "https://dav.example/dav/")

        assertEquals("https://dav.example/dav/Book.epub?title=R&D", entries.single().url)
    }

    @Test
    fun `uses a configured XmlPullParser and verifies document type processing is disabled`() {
        val delegate = KXmlParser()
        var parserCreated = false
        var namespacesEnabled: Boolean? = null
        var docTypeProcessingEnabled: Boolean? = null
        val parser = object : XmlPullParser by delegate {
            override fun setFeature(name: String?, state: Boolean) {
                delegate.setFeature(name, state)
                if (name == XmlPullParser.FEATURE_PROCESS_NAMESPACES) namespacesEnabled = state
            }

            override fun getFeature(name: String?): Boolean {
                val enabled = delegate.getFeature(name)
                if (name == XmlPullParser.FEATURE_PROCESS_DOCDECL) docTypeProcessingEnabled = enabled
                return enabled
            }
        }

        val entries = WebDavXml.parseMultistatus(
            "<d:multistatus xmlns:d=\"DAV:\"/>",
            "https://dav.example/dav/",
            parserFactory = {
                parserCreated = true
                parser
            }
        )

        assertTrue(parserCreated)
        assertEquals(true, namespacesEnabled)
        assertEquals(false, docTypeProcessingEnabled)
        assertTrue(entries.isEmpty())
    }

    @Test
    fun `rejects multistatus hrefs that leave the configured origin`() {
        val xml = """<d:multistatus xmlns:d="DAV:"><d:response><d:href>https://evil.example/file.epub</d:href><d:propstat><d:prop><d:resourcetype/></d:prop></d:propstat></d:response></d:multistatus>"""
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            WebDavXml.parseMultistatus(xml, "https://dav.example/dav/")
        }
    }

    @Test
    fun `rejects document type declarations before resolving external entities`() {
        val xml = """<?xml version="1.0"?>
            <!DOCTYPE d:multistatus [ <!ENTITY secret SYSTEM "file:///etc/passwd"> ]>
            <d:multistatus xmlns:d="DAV:"><d:response><d:href>&secret;</d:href></d:response></d:multistatus>
        """.trimIndent()

        org.junit.Assert.assertThrows(org.xml.sax.SAXException::class.java) {
            WebDavXml.parseMultistatus(xml, "https://dav.example/dav/")
        }
    }

    @Test
    fun `fails closed when document type processing is enabled`() {
        val delegate = KXmlParser()
        val parser = object : XmlPullParser by delegate {
            override fun getFeature(name: String?): Boolean =
                if (name == XmlPullParser.FEATURE_PROCESS_DOCDECL) true else delegate.getFeature(name)
        }

        org.junit.Assert.assertThrows(WebDavUnsafeParserException::class.java) {
            WebDavXml.parseMultistatus(
                "<d:multistatus xmlns:d=\"DAV:\"/>",
                "https://dav.example/dav/",
                parserFactory = { parser }
            )
        }
    }
}
