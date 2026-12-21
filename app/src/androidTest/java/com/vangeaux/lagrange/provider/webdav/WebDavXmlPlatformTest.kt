package com.vangeaux.lagrange.provider.webdav

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.xml.sax.SAXException

@RunWith(AndroidJUnit4::class)
class WebDavXmlPlatformTest {
    @Test
    fun platformFactoryParsesDavAndRejectsDocumentTypes() {
        val valid = """<d:multistatus xmlns:d="DAV:"/>"""
        assertEquals(0, WebDavXml.parseMultistatus(valid, "https://dav.example/dav/").size)

        val externalEntity = """<?xml version="1.0"?>
            <!DOCTYPE d:multistatus [ <!ENTITY secret SYSTEM "file:///etc/passwd"> ]>
            <d:multistatus xmlns:d="DAV:"><d:response><d:href>&secret;</d:href></d:response></d:multistatus>
        """.trimIndent()
        assertThrows(SAXException::class.java) {
            WebDavXml.parseMultistatus(externalEntity, "https://dav.example/dav/")
        }
    }
}
