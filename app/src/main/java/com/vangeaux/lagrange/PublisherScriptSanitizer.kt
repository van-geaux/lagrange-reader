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

internal data class EpubDocumentSanitizationResult(
    val content: String,
    val changed: Boolean,
    val scriptsChanged: Boolean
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
private val META_TAG = Regex(
    """<meta\b[^>]*>""",
    RegexOption.IGNORE_CASE
)
private val META_ATTRIBUTE = Regex(
    """([a-z_:][a-z0-9_:.-]*)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+))""",
    RegexOption.IGNORE_CASE
)
private val SCRIPT_SCHEME = Regex(
    """(?:javascript|vbscript)\s*:""",
    RegexOption.IGNORE_CASE
)
private const val PUBLISHER_FOOTNOTE_VISIBILITY_STYLE_ID =
    "lagrange-publisher-footnote-visibility"
private const val PUBLISHER_FOOTNOTE_VISIBILITY_STYLE = """
<style id="$PUBLISHER_FOOTNOTE_VISIBILITY_STYLE_ID">
note aside{display:none !important;}
</style>
"""

internal const val MAX_PUBLISHER_SCRIPT_DOCUMENT_BYTES = 16 * 1024 * 1024

internal fun sanitizePublisherScripts(source: String): PublisherScriptSanitizationResult {
    if (!PUBLISHER_SCRIPT_CANDIDATE.containsMatchIn(source)) {
        return PublisherScriptSanitizationResult(source, changed = false)
    }
    var sanitized = source
        .replace(SCRIPT_BLOCK, "")
        .replace(INLINE_EVENT_ATTRIBUTE, "")
        .replace(SCRIPT_URL_ATTRIBUTE, "$1#")
    sanitized = stripScriptRefreshMeta(sanitized)
    if (sanitized.contains("<note", ignoreCase = true)) {
        sanitized = injectPublisherFootnoteVisibilityStyle(sanitized)
    }
    return PublisherScriptSanitizationResult(
        content = sanitized,
        changed = sanitized != source
    )
}

internal fun sanitizeEpubDocument(
    source: String,
    allowPublisherScripts: Boolean
): EpubDocumentSanitizationResult {
    val normalized = normalizeMalformedXhtmlAttributes(source)
    val toc = normalizeTocTouchTargets(normalized.content)
    val scripts = if (allowPublisherScripts) {
        PublisherScriptSanitizationResult(toc.content, changed = false)
    } else {
        sanitizePublisherScripts(toc.content)
    }
    return EpubDocumentSanitizationResult(
        content = scripts.content,
        changed = normalized.changed || toc.changed || scripts.changed,
        scriptsChanged = scripts.changed
    )
}

private fun stripScriptRefreshMeta(source: String): String =
    META_TAG.replace(source) { match ->
        val tag = match.value
        val isRefresh = metaAttributeValue(tag, "http-equiv")
            ?.trim()
            ?.equals("refresh", ignoreCase = true) == true
        val content = metaAttributeValue(tag, "content")
        if (isRefresh && content != null && SCRIPT_SCHEME.containsMatchIn(content)) {
            ""
        } else {
            tag
        }
    }

private fun metaAttributeValue(tag: String, attribute: String): String? {
    for (match in META_ATTRIBUTE.findAll(tag)) {
        if (!match.groupValues[1].equals(attribute, ignoreCase = true)) continue
        return match.groups[2]?.value
            ?: match.groups[3]?.value
            ?: match.groups[4]?.value
    }
    return null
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

internal fun epubDocumentSafeContainer(
    container: Container<Resource>,
    allowPublisherScripts: Boolean,
    onScriptsBlocked: () -> Unit
): Container<Resource> = TransformingContainer(container) { url, resource ->
    if (!isPublisherScriptDocument(url)) {
        resource
    } else {
        TransformingResource(resource) { bytes ->
            val source = decodePublisherDocument(bytes, MAX_PUBLISHER_SCRIPT_DOCUMENT_BYTES)
                ?: return@TransformingResource Try.success(bytes)
            val sanitized = sanitizeEpubDocument(source, allowPublisherScripts)
            if (!sanitized.changed) {
                Try.success(bytes)
            } else {
                if (sanitized.scriptsChanged) onScriptsBlocked()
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
