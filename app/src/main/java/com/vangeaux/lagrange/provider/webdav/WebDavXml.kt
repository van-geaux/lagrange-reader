package com.vangeaux.lagrange.provider.webdav

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import org.xml.sax.SAXException
import java.io.IOException
import java.io.StringReader
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

internal data class WebDavEntry(
    val url: String,
    val urlPath: String,
    val name: String,
    val isFolder: Boolean,
    val size: Long? = null,
    val modifiedMillis: Long? = null,
    val etag: String? = null,
    val contentType: String? = null
)

internal class WebDavUnsafeParserException(cause: Throwable) :
    IOException("A secure WebDAV XML parser could not be configured.", cause)

internal object WebDavXml {
    fun parseMultistatus(
        xml: String,
        requestUrl: String,
        parserFactory: () -> XmlPullParser = ::newPlatformParser
    ): List<WebDavEntry> {
        require(xml.length <= MAX_RESPONSE_CHARS) { "The WebDAV directory response is too large." }
        val request = URI(requestUrl)
        require(request.scheme.equals("https", true) || request.scheme.equals("http", true)) {
            "Invalid WebDAV request URL."
        }

        val root = parseDocument(xml, parserFactory)
        require(root.localName == "multistatus" && root.namespaceUri == DAV_NAMESPACE) {
            "The WebDAV server returned an invalid multistatus response."
        }
        return directChildren(root, "response").mapNotNull { parseResponse(it, request) }
    }

    private fun parseDocument(xml: String, parserFactory: () -> XmlPullParser): DavElement {
        val parser = createSecureParser(parserFactory)
        try {
            parser.setInput(StringReader(xml))
        } catch (exception: Exception) {
            throw SAXException("The WebDAV server returned invalid XML.", exception)
        }

        val stack = ArrayDeque<DavElement>()
        var root: DavElement? = null
        while (true) {
            val event = try {
                parser.nextToken()
            } catch (exception: Exception) {
                throw SAXException("The WebDAV server returned invalid XML.", exception)
            }
            if (event == XmlPullParser.END_DOCUMENT) break
            if (event == XmlPullParser.DOCDECL) {
                throw SAXException("Document type declarations are not allowed in WebDAV responses.")
            }

            when (event) {
                XmlPullParser.START_TAG -> {
                    val element = DavElement(parser.name.orEmpty(), parser.namespace.orEmpty())
                    val parent = stack.lastOrNull()
                    if (parent == null) {
                        if (root != null) throw SAXException("The WebDAV response has multiple roots.")
                        root = element
                    } else {
                        parent.children += element
                    }
                    stack.addLast(element)
                }
                XmlPullParser.END_TAG -> {
                    if (stack.isEmpty()) throw SAXException("The WebDAV response has unbalanced tags.")
                    stack.removeLast()
                }
                XmlPullParser.TEXT,
                XmlPullParser.CDSECT,
                XmlPullParser.ENTITY_REF,
                XmlPullParser.IGNORABLE_WHITESPACE -> {
                    stack.lastOrNull()?.text?.append(tokenText(parser, event))
                }
            }
        }
        if (stack.isNotEmpty()) throw SAXException("The WebDAV response has unclosed tags.")
        return root ?: throw IllegalArgumentException("The WebDAV server returned an empty XML response.")
    }

    private fun createSecureParser(parserFactory: () -> XmlPullParser): XmlPullParser = try {
        parserFactory().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
            // Android's KXml parser defaults this flag to false but may not support setting it.
            // Confirm it remains off; parseDocument also rejects every DOCDECL token.
            check(!getFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL)) {
                "The XML parser must not process document type declarations."
            }
        }
    } catch (exception: Exception) {
        throw WebDavUnsafeParserException(exception)
    }

    private fun newPlatformParser(): XmlPullParser =
        XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }.newPullParser()

    private fun tokenText(parser: XmlPullParser, event: Int): String {
        parser.text?.let { return it }
        if (event != XmlPullParser.ENTITY_REF) return ""
        return when (parser.name) {
            "amp" -> "&"
            "apos" -> "'"
            "gt" -> ">"
            "lt" -> "<"
            "quot" -> "\""
            else -> throw SAXException("The WebDAV response contains an unresolved entity.")
        }
    }

    private fun parseResponse(response: DavElement, request: URI): WebDavEntry? {
        val href = directChildren(response, "href").firstOrNull()
            ?.text?.toString()?.trim()?.takeIf(String::isNotBlank) ?: return null
        val target = runCatching { request.resolve(URI(href)) }.getOrElse {
            throw IllegalArgumentException("The WebDAV server returned an invalid resource URL.", it)
        }
        require(sameOrigin(request, target)) {
            "The WebDAV server returned a resource outside its configured origin."
        }
        val prop = directChildren(response, "propstat")
            .firstNotNullOfOrNull { propstat -> directChildren(propstat, "prop").firstOrNull() }
        val resourceType = prop?.let { directChildren(it, "resourcetype").firstOrNull() }
        val rawPath = target.rawPath.orEmpty()
        return WebDavEntry(
            url = target.toASCIIString(),
            urlPath = rawPath,
            name = WebDavPaths.decode(rawPath.trimEnd('/').substringAfterLast('/')),
            isFolder = resourceType?.let { directChildren(it, "collection").isNotEmpty() } == true,
            size = prop?.let { directChildren(it, "getcontentlength").firstOrNull()?.text?.toString()?.trim()?.toLongOrNull() },
            modifiedMillis = prop?.let {
                directChildren(it, "getlastmodified").firstOrNull()?.text?.toString()?.trim()?.let(::parseDate)
            },
            etag = prop?.let { directChildren(it, "getetag").firstOrNull()?.text?.toString()?.trim()?.takeIf(String::isNotEmpty) },
            contentType = prop?.let {
                directChildren(it, "getcontenttype").firstOrNull()?.text?.toString()?.trim()?.takeIf(String::isNotEmpty)
            }
        )
    }

    private fun directChildren(parent: DavElement, localName: String): List<DavElement> =
        parent.children.filter { it.localName == localName && it.namespaceUri == DAV_NAMESPACE }

    private fun sameOrigin(first: URI, second: URI): Boolean =
        first.scheme.equals(second.scheme, ignoreCase = true) &&
            first.host.equals(second.host, ignoreCase = true) &&
            effectivePort(first) == effectivePort(second) &&
            second.userInfo == null && second.fragment == null

    private fun effectivePort(uri: URI): Int = when {
        uri.port >= 0 -> uri.port
        uri.scheme.equals("https", true) -> 443
        else -> 80
    }

    private fun parseDate(value: String): Long? = runCatching {
        SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("GMT")
            isLenient = false
        }.parse(value)?.time
    }.getOrNull()

    private class DavElement(val localName: String, val namespaceUri: String) {
        val children = mutableListOf<DavElement>()
        val text = StringBuilder()
    }

    private const val DAV_NAMESPACE = "DAV:"
    private const val MAX_RESPONSE_CHARS = 4 * 1024 * 1024
}
