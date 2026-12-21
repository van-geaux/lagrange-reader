package com.vangeaux.lagrange.provider.webdav

import java.io.IOException
import org.xml.sax.SAXException
import org.xmlpull.v1.XmlPullParserException

internal class WebDavHttpException(val statusCode: Int) :
    IOException("WebDAV server returned HTTP $statusCode.")

internal sealed interface WebDavConnectionFailure {
    data class AccessDenied(val statusCode: Int) : WebDavConnectionFailure
    data class Redirect(val statusCode: Int) : WebDavConnectionFailure
    data object NotWebDav : WebDavConnectionFailure
    data class HttpStatus(val statusCode: Int) : WebDavConnectionFailure
    data object InvalidResponse : WebDavConnectionFailure
    data object UnsafeParser : WebDavConnectionFailure
    data object Unreachable : WebDavConnectionFailure
}

internal fun classifyWebDavConnectionFailure(error: Throwable): WebDavConnectionFailure {
    val causes = generateSequence(error as Throwable?) { it.cause }.take(8).toList()
    val httpFailure = causes.filterIsInstance<WebDavHttpException>().firstOrNull()
    if (httpFailure != null) {
        val status = httpFailure.statusCode
        return when {
            status == 401 || status == 403 -> WebDavConnectionFailure.AccessDenied(status)
            status == 404 || status == 405 || status == 501 -> WebDavConnectionFailure.NotWebDav
            status in 300..399 -> WebDavConnectionFailure.Redirect(status)
            else -> WebDavConnectionFailure.HttpStatus(status)
        }
    }
    return when {
        causes.any { it is WebDavUnsafeParserException } -> WebDavConnectionFailure.UnsafeParser
        causes.any {
            it is SAXException || it is XmlPullParserException || it is IllegalArgumentException
        } -> WebDavConnectionFailure.InvalidResponse
        else -> WebDavConnectionFailure.Unreachable
    }
}
