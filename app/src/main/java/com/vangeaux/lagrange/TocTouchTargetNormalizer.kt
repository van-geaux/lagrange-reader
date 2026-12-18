package com.vangeaux.lagrange

/**
 * Tightens oversized touch targets on text-only table-of-contents links without modifying the
 * source EPUB. The heuristic only activates on a document whose visible text is mostly made of
 * at least three internal document links, so ordinary chapters and illustrated links stay intact.
 */
internal fun normalizeTocTouchTargets(source: String): XhtmlNormalizationResult {
    if (source.contains(TOC_TOUCH_STYLE_ID)) {
        return XhtmlNormalizationResult(source, changed = false)
    }
    if (
        !source.contains(".xhtml", ignoreCase = true) &&
        !source.contains(".html", ignoreCase = true) &&
        !source.contains(".htm", ignoreCase = true)
    ) {
        return XhtmlNormalizationResult(source, changed = false)
    }

    val masked = source
        .replace(XHTML_COMMENT_OR_CDATA) { match -> " ".repeat(match.value.length) }
        .replace(XHTML_SCRIPT_OR_STYLE_BLOCK) { match -> " ".repeat(match.value.length) }
    val anchors = XHTML_ANCHOR.findAll(masked).mapNotNull { match ->
        parseAnchor(
            anchor = source.substring(match.range),
            sourceOffset = match.range.first
        )
    }.toList()
    val documentLinks = anchors.filter { it.isInternalDocumentLink }
    if (documentLinks.size < MIN_TOC_DOCUMENT_LINKS) {
        return XhtmlNormalizationResult(source, changed = false)
    }
    val textLinks = documentLinks.filter { it.hasVisibleText && !it.hasRichContent }
    if (textLinks.size * 2 < documentLinks.size) {
        return XhtmlNormalizationResult(source, changed = false)
    }

    val totalTextLength = visibleTextLength(source)
    val linkedTextLength = textLinks.sumOf { it.textLength }
    if (totalTextLength == 0 || linkedTextLength * 2 < totalTextLength) {
        return XhtmlNormalizationResult(source, changed = false)
    }

    val edits = textLinks.mapNotNull { anchor ->
        if (anchor.openingTag.contains(TOC_TOUCH_ATTRIBUTE, ignoreCase = true)) {
            null
        } else {
            val insertion = if (anchor.openingTag.endsWith("/>")) {
                anchor.openingTag.length - 2
            } else {
                anchor.openingTag.length - 1
            }
            val markedTag = anchor.openingTag.substring(0, insertion) +
                """ $TOC_TOUCH_ATTRIBUTE="compact"""" +
                anchor.openingTag.substring(insertion)
            anchor.openingTagRange to markedTag
        }
    }
    if (edits.isEmpty()) {
        return XhtmlNormalizationResult(source, changed = false)
    }

    val marked = StringBuilder(source.length + edits.size * 32)
    var cursor = 0
    edits.forEach { (range, replacement) ->
        marked.append(source, cursor, range.first)
        marked.append(replacement)
        cursor = range.last + 1
    }
    marked.append(source, cursor, source.length)
    return XhtmlNormalizationResult(
        content = injectTocTouchStyle(marked.toString()),
        changed = true
    )
}

private data class XhtmlAnchor(
    val openingTag: String,
    val openingTagRange: IntRange,
    val isInternalDocumentLink: Boolean,
    val hasRichContent: Boolean,
    val textLength: Int
) {
    val hasVisibleText: Boolean get() = textLength > 0
}

private fun parseAnchor(anchor: String, sourceOffset: Int): XhtmlAnchor? {
    val openingEnd = findXhtmlTagEnd(anchor, 0)
    if (openingEnd < 0) return null
    val openingTag = anchor.substring(0, openingEnd + 1)
    val closingStart = anchor.lastIndexOf("</", ignoreCase = true)
    if (closingStart <= openingEnd) return null
    val inner = anchor.substring(openingEnd + 1, closingStart)
    val href = XHTML_HREF_ATTRIBUTE.find(openingTag)?.let { hrefMatch ->
        hrefMatch.groups[1]?.value
            ?: hrefMatch.groups[2]?.value
            ?: hrefMatch.groups[3]?.value
    }.orEmpty()
    return XhtmlAnchor(
        openingTag = openingTag,
        openingTagRange = sourceOffset..(sourceOffset + openingEnd),
        isInternalDocumentLink = isInternalDocumentHref(href),
        hasRichContent = XHTML_RICH_CONTENT_TAG.containsMatchIn(inner),
        textLength = visibleText(inner).length
    )
}

private fun isInternalDocumentHref(href: String): Boolean {
    val value = href.trim()
    if (value.isBlank() || value.startsWith("//")) return false
    if (XHTML_ABSOLUTE_SCHEME.containsMatchIn(value)) return false
    val path = value.substringBefore('#').substringBefore('?').lowercase()
    return path.endsWith(".xhtml") || path.endsWith(".html") || path.endsWith(".htm")
}

private fun visibleTextLength(source: String): Int {
    val bodyStart = source.indexOf("<body", ignoreCase = true)
    val bodyOpenEnd = if (bodyStart >= 0) findXhtmlTagEnd(source, bodyStart) else -1
    val bodyClose = source.lastIndexOf("</body", ignoreCase = true)
    val body = if (bodyOpenEnd >= 0 && bodyClose > bodyOpenEnd) {
        source.substring(bodyOpenEnd + 1, bodyClose)
    } else {
        source
    }
    return visibleText(body).length
}

private fun visibleText(source: String): String = source
    .replace(XHTML_COMMENT_OR_CDATA, " ")
    .replace(XHTML_SCRIPT_OR_STYLE_BLOCK, " ")
    .replace(XHTML_TAG, " ")
    .replace(XHTML_ENTITY, " ")
    .replace(XHTML_WHITESPACE, " ")
    .trim()

private fun injectTocTouchStyle(source: String): String {
    val headEnd = source.indexOf("</head>", ignoreCase = true)
    return if (headEnd >= 0) {
        source.substring(0, headEnd) + TOC_TOUCH_STYLE + source.substring(headEnd)
    } else {
        TOC_TOUCH_STYLE + source
    }
}

private fun findXhtmlTagEnd(source: String, tagStart: Int): Int {
    var quote: Char? = null
    var index = tagStart + 1
    while (index < source.length) {
        val c = source[index]
        if (quote != null) {
            if (c == quote) quote = null
        } else {
            when (c) {
                '"', '\'' -> quote = c
                '>' -> return index
            }
        }
        index++
    }
    return -1
}

private const val MIN_TOC_DOCUMENT_LINKS = 3
private const val TOC_TOUCH_ATTRIBUTE = "data-lagrange-toc-hit"
private const val TOC_TOUCH_STYLE_ID = "lagrange-toc-touch-targets"

private const val TOC_TOUCH_STYLE = """
<style id="$TOC_TOUCH_STYLE_ID">
@media (pointer: coarse) {
  a[$TOC_TOUCH_ATTRIBUTE="compact"] {
    display: inline-block !important;
    width: auto !important;
    min-width: 0 !important;
    max-width: 100% !important;
    box-sizing: border-box !important;
    vertical-align: top !important;
    -webkit-tap-highlight-color: transparent;
  }
  a[$TOC_TOUCH_ATTRIBUTE="compact"] p {
    margin-top: 0 !important;
    margin-bottom: 0 !important;
  }
  a[$TOC_TOUCH_ATTRIBUTE="compact"]:hover,
  a[$TOC_TOUCH_ATTRIBUTE="compact"]:focus {
    background-color: transparent !important;
    text-decoration: underline;
  }
}
</style>
"""

private val XHTML_ANCHOR = Regex(
    """<a\b[^>]*>.*?</a\s*>""",
    setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
)
private val XHTML_HREF_ATTRIBUTE = Regex(
    """\bhref\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s/>]+))""",
    RegexOption.IGNORE_CASE
)
private val XHTML_RICH_CONTENT_TAG = Regex(
    """<(?:img|svg|picture|video|audio|iframe|object|embed|canvas|input|button|select|textarea)\b""",
    RegexOption.IGNORE_CASE
)
private val XHTML_ABSOLUTE_SCHEME = Regex("""^[a-z][a-z0-9+.-]*:""", RegexOption.IGNORE_CASE)
private val XHTML_COMMENT_OR_CDATA = Regex(
    """<!--.*?-->|<!\[CDATA\[.*?]]>""",
    setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
)
private val XHTML_SCRIPT_OR_STYLE_BLOCK = Regex(
    """<(script|style)\b[^>]*>.*?</\1\s*>""",
    setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
)
private val XHTML_TAG = Regex("""</?[a-z][^>]*>""", RegexOption.IGNORE_CASE)
private val XHTML_ENTITY = Regex("""&(?:#\d+|#x[0-9a-f]+|[a-z][a-z0-9]+);""", RegexOption.IGNORE_CASE)
private val XHTML_WHITESPACE = Regex("""\s+""")
