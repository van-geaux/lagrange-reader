package com.vangeaux.lagrange.provider.webdav

import org.junit.Assert.assertEquals
import org.junit.Test
import org.xml.sax.SAXException
import org.xmlpull.v1.XmlPullParserException
import java.io.IOException

class WebDavConnectionFailureTest {
    @Test
    fun mapsAuthenticationRejectionsSeparately() {
        assertEquals(WebDavConnectionFailure.AccessDenied(401), classifyWebDavConnectionFailure(WebDavHttpException(401)))
        assertEquals(WebDavConnectionFailure.AccessDenied(403), classifyWebDavConnectionFailure(WebDavHttpException(403)))
    }

    @Test
    fun mapsMissingOrUnsupportedWebDavRoutesToNotWebDav() {
        listOf(404, 405, 501).forEach { status ->
            assertEquals(WebDavConnectionFailure.NotWebDav, classifyWebDavConnectionFailure(WebDavHttpException(status)))
        }
    }

    @Test
    fun reportsRedirectsWithoutFollowingThem() {
        listOf(301, 302, 307, 308).forEach { status ->
            assertEquals(WebDavConnectionFailure.Redirect(status), classifyWebDavConnectionFailure(WebDavHttpException(status)))
        }
    }

    @Test
    fun preservesOtherHttpStatusCodes() {
        assertEquals(WebDavConnectionFailure.HttpStatus(503), classifyWebDavConnectionFailure(WebDavHttpException(503)))
    }

    @Test
    fun distinguishesInvalidDavBodiesFromParserSecurityFailures() {
        assertEquals(WebDavConnectionFailure.InvalidResponse, classifyWebDavConnectionFailure(SAXException("invalid xml")))
        assertEquals(WebDavConnectionFailure.InvalidResponse, classifyWebDavConnectionFailure(IllegalArgumentException("invalid multistatus")))
        assertEquals(WebDavConnectionFailure.InvalidResponse, classifyWebDavConnectionFailure(XmlPullParserException("invalid xml")))
        assertEquals(WebDavConnectionFailure.UnsafeParser, classifyWebDavConnectionFailure(WebDavUnsafeParserException(IllegalStateException("secure feature unavailable"))))
    }

    @Test
    fun reportsTransportFailuresWithoutEchoingExceptionText() {
        assertEquals(WebDavConnectionFailure.Unreachable, classifyWebDavConnectionFailure(IOException("sensitive network details")))
    }
}
