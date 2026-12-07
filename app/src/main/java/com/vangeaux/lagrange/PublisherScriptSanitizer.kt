package com.vangeaux.lagrange

import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.util.Locale
import org.readium.r2.shared.util.Try
import org.readium.r2.shared.util.Url
import org.readium.r2.shared.util.data.Container
import org.readium.r2.shared.util.resource.Resource
import org.readium.r2.shared.util.resource.TransformingContainer
import org.readium.r2.shared.util.resource.TransformingResource

internal data class PublisherScriptSanitizationResult(
    val content: String,
    val changed: Boolean
)

private val PUBLISHER_SCRIPT_CANDIDATE = Regex(
    """<script\b|\son[a-z0-9_:-]+\s*=|(?:javascript|vbscript)\s*:""",
    RegexOption.IGNORE_CASE
)
private val SCRIPT_BLOCK = Regex(
    """<script\b[^>]*>.*?</script\s*>|<script\b[^>]*/\s*>""",
    setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
)
private val INLINE_EVENT_ATTRIBUTE = Regex(
    """\s+on[a-z0-9_:-]+\s*=\s*(?:"[^"]*"|'[^']*'|[^\s>]+)""",
    RegexOption.IGNORE_CASE
)
private val SCRIPT_URL_ATTRIBUTE = Regex(
    """(\s(?:href|src|xlink:href|action|formaction|poster)\s*=\s*["']?)\s*(?:javascript|vbscript)\s*:[^"'\s>]*""",
    RegexOption.IGNORE_CASE
)
private val SCRIPT_REFRESH_META = Regex(
    """<meta\b[^>]*http-equiv\s*=\s*["']?refresh["']?[^>]*content\s*=\s*["'][^"']*(?:javascript|vbscript)\s*:[^"']*["'][^>]*/?>""",
    setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
)
private const val PUBLISHER_FOOTNOTE_VISIBILITY_STYLE_ID =
    "lagrange-publisher-footnote-visibility"
private const val PUBLISHER_FOOTNOTE_VISIBILITY_STYLE = """
<style id="$PUBLISHER_FOOTNOTE_VISIBILITY_STYLE_ID">
note aside,[epub\:type~="footnote"],[epub\:type~="endnote"],
[role~="doc-footnote"],[role~="doc-endnote"]{display:none !important;}
</style>
"""

internal const val MAX_PUBLISHER_SCRIPT_DOCUMENT_BYTES = 16 * 1024 * 1024

internal fun sanitizePublisherScripts(source: String): PublisherScriptSanitizationResult {
    if (!PUBLISHER_SCRIPT_CANDIDATE.containsMatchIn(source)) {
        return PublisherScriptSanitizationResult(source, changed = false)
    }
    var sanitized = source
        .replace(SCRIPT_BLOCK, "")
        .replace(SCRIPT_REFRESH_META, "")
        .replace(INLINE_EVENT_ATTRIBUTE, "")
        .replace(SCRIPT_URL_ATTRIBUTE, "$1#")
    if (sanitized.contains("<note", ignoreCase = true) ||
        sanitized.contains("<aside", ignoreCase = true)
    ) {
        sanitized = injectPublisherFootnoteVisibilityStyle(sanitized)
    }
    return PublisherScriptSanitizationResult(
        content = sanitized,
        changed = sanitized != source
    )
}

private fun injectPublisherFootnoteVisibilityStyle(source: String): String {
    if (source.contains(PUBLISHER_FOOTNOTE_VISIBILITY_STYLE_ID)) return source
    val headEnd = source.indexOf("</head>", ignoreCase = true)
    return if (headEnd >= 0) {
        source.substring(0, headEnd) +
            PUBLISHER_FOOTNOTE_VISIBILITY_STYLE +
            source.substring(headEnd)
    } else {
        PUBLISHER_FOOTNOTE_VISIBILITY_STYLE + source
    }
}

internal fun isPublisherScriptDocument(url: Url): Boolean {
    return isPublisherScriptDocumentPath(url.toString())
}

internal fun isPublisherScriptDocumentPath(path: String): Boolean {
    val normalized = path
        .substringBefore('#')
        .substringBefore('?')
        .lowercase(Locale.ROOT)
    return normalized.endsWith(".xhtml") ||
        normalized.endsWith(".html") ||
        normalized.endsWith(".htm") ||
        normalized.endsWith(".svg")
}

internal fun publisherScriptSafeContainer(
    container: Container<Resource>,
    onScriptsBlocked: () -> Unit
): Container<Resource> = TransformingContainer(container) { url, resource ->
    if (!isPublisherScriptDocument(url)) {
        resource
    } else {
        TransformingResource(resource) { bytes ->
            val source = decodePublisherDocument(bytes, MAX_PUBLISHER_SCRIPT_DOCUMENT_BYTES)
                ?: return@TransformingResource Try.success(bytes)
            val sanitized = sanitizePublisherScripts(source)
            if (!sanitized.changed) {
                Try.success(bytes)
            } else {
                onScriptsBlocked()
                Try.success(sanitized.content.toByteArray(StandardCharsets.UTF_8))
            }
        }
    }
}

internal fun decodePublisherDocument(bytes: ByteArray, maximumBytes: Int): String? {
    if (bytes.size > maximumBytes) return null
    return runCatching {
        StandardCharsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes))
            .toString()
    }.getOrNull()
}
