package com.vangeaux.lagrange

internal data class XhtmlNormalizationResult(
    val content: String,
    val changed: Boolean
)

/**
 * Repairs common HTML-to-XHTML conversion defects in memory without touching the source EPUB.
 *
 * EPUB content documents are parsed as XML, which requires every attribute to have a quoted
 * value. Many converters emit HTML-style boolean attributes (`<img alt>`), unquoted values, or
 * both. Only markup tags are rewritten; text, comments, CDATA, processing instructions, and
 * raw script/style bodies are preserved.
 */
internal fun normalizeMalformedXhtmlAttributes(source: String): XhtmlNormalizationResult {
    if (source.indexOf('<') < 0) return XhtmlNormalizationResult(source, changed = false)

    val output = StringBuilder(source.length + 32)
    var index = 0
    var changed = false
    var rawTextElement: String? = null

    while (index < source.length) {
        if (rawTextElement != null) {
            val closeStart = source.indexOf("</$rawTextElement", index, ignoreCase = true)
            if (closeStart < 0) {
                output.append(source, index, source.length)
                break
            }
            output.append(source, index, closeStart)
            val closeEnd = findTagEnd(source, closeStart)
            if (closeEnd < 0) {
                output.append(source, closeStart, source.length)
                break
            }
            output.append(source, closeStart, closeEnd + 1)
            rawTextElement = null
            index = closeEnd + 1
            continue
        }

        val tagStart = source.indexOf('<', index)
        if (tagStart < 0) {
            output.append(source, index, source.length)
            break
        }
        output.append(source, index, tagStart)

        when {
            source.startsWith("<!--", tagStart) -> {
                val end = source.indexOf("-->", tagStart + 4)
                if (end < 0) {
                    output.append(source, tagStart, source.length)
                    break
                }
                output.append(source, tagStart, end + 3)
                index = end + 3
            }
            source.startsWith("<![CDATA[", tagStart) -> {
                val end = source.indexOf("]]>", tagStart + 9)
                if (end < 0) {
                    output.append(source, tagStart, source.length)
                    break
                }
                output.append(source, tagStart, end + 3)
                index = end + 3
            }
            source.startsWith("<?", tagStart) -> {
                val end = source.indexOf("?>", tagStart + 2)
                if (end < 0) {
                    output.append(source, tagStart, source.length)
                    break
                }
                output.append(source, tagStart, end + 2)
                index = end + 2
            }
            source.startsWith("<!", tagStart) -> {
                val end = findTagEnd(source, tagStart)
                if (end < 0) {
                    output.append(source, tagStart, source.length)
                    break
                }
                output.append(source, tagStart, end + 1)
                index = end + 1
            }
            else -> {
                val tagEnd = findTagEnd(source, tagStart)
                if (tagEnd < 0) {
                    output.append(source, tagStart, source.length)
                    break
                }
                val rawTag = source.substring(tagStart, tagEnd + 1)
                val tagName = xhtmlTagName(rawTag)
                if (tagName == null || rawTag.startsWith("</")) {
                    output.append(rawTag)
                } else {
                    val normalized = normalizeStartTag(rawTag)
                    changed = changed || normalized.changed
                    output.append(normalized.content)
                    if (tagName in XHTML_RAW_TEXT_ELEMENTS && !normalized.content.trimEnd().endsWith("/>")) {
                        rawTextElement = tagName
                    }
                }
                index = tagEnd + 1
            }
        }
    }

    return XhtmlNormalizationResult(
        content = if (changed) output.toString() else source,
        changed = changed
    )
}

private val XHTML_RAW_TEXT_ELEMENTS = setOf("script", "style")

private fun normalizeStartTag(tag: String): XhtmlNormalizationResult {
    val name = xhtmlTagName(tag) ?: return XhtmlNormalizationResult(tag, changed = false)
    val output = StringBuilder(tag.length + 16)
    output.append('<')
    output.append(tag, 1, 1 + name.length)
    var index = 1 + name.length
    var changed = false

    while (index < tag.length) {
        val whitespaceStart = index
        while (index < tag.length && tag[index].isXmlWhitespace()) index++
        output.append(tag, whitespaceStart, index)
        if (index >= tag.length) break
        if (tag[index] == '>') {
            output.append('>')
            break
        }
        if (tag[index] == '/' && tag.getOrNull(index + 1) == '>') {
            output.append("/>")
            break
        }

        val attributeStart = index
        while (
            index < tag.length &&
            !tag[index].isXmlWhitespace() &&
            tag[index] != '=' &&
            tag[index] != '>' &&
            tag[index] != '/'
        ) index++
        if (index == attributeStart) {
            output.append(tag[index])
            index++
            continue
        }
        val attributeName = tag.substring(attributeStart, index)
        output.append(attributeName)

        val afterName = index
        var equalsIndex = afterName
        while (equalsIndex < tag.length && tag[equalsIndex].isXmlWhitespace()) equalsIndex++
        if (equalsIndex >= tag.length || tag[equalsIndex] != '=') {
            output.append("=\"\"")
            changed = true
            continue
        }

        output.append(tag, afterName, equalsIndex)
        output.append('=')
        index = equalsIndex + 1
        val valueWhitespaceStart = index
        while (index < tag.length && tag[index].isXmlWhitespace()) index++
        output.append(tag, valueWhitespaceStart, index)
        if (index >= tag.length) break

        val quote = tag[index]
        if (quote == '"' || quote == '\'') {
            val valueStart = index
            index++
            while (index < tag.length && tag[index] != quote) index++
            if (index < tag.length) index++
            output.append(tag, valueStart, index)
            continue
        }

        val valueStart = index
        while (
            index < tag.length &&
            !tag[index].isXmlWhitespace() &&
            tag[index] != '>' &&
            !(tag[index] == '/' && tag.getOrNull(index + 1) == '>')
        ) index++
        val value = tag.substring(valueStart, index)
        output.append('"')
        output.append(value)
        output.append('"')
        changed = true
    }

    return XhtmlNormalizationResult(
        content = if (changed) output.toString() else tag,
        changed = changed
    )
}

private fun xhtmlTagName(tag: String): String? {
    if (tag.length < 2 || tag[0] != '<') return null
    val startsClosing = tag.getOrNull(1) == '/'
    val nameStart = if (startsClosing) 2 else 1
    if (nameStart >= tag.length || !tag[nameStart].isXmlNameStart()) return null
    var index = nameStart + 1
    while (index < tag.length && tag[index].isXmlNameChar()) index++
    return tag.substring(nameStart, index).lowercase()
}

private fun findTagEnd(source: String, tagStart: Int): Int {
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

private fun Char.isXmlWhitespace(): Boolean =
    this == ' ' || this == '\t' || this == '\r' || this == '\n'

private fun Char.isXmlNameStart(): Boolean =
    this in 'a'..'z' || this in 'A'..'Z' || this == '_' || this == ':'

private fun Char.isXmlNameChar(): Boolean =
    isXmlNameStart() || this in '0'..'9' || this == '-' || this == '.'
