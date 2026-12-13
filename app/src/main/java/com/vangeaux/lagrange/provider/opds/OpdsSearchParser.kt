package com.vangeaux.lagrange.provider.opds

import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import java.io.StringReader
import java.net.URI
import java.net.URLEncoder
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

internal data class OpdsSearchTemplate internal constructor(
    private val absoluteTemplate: String,
    private val trustedOrigin: String
) {
    fun expand(searchTerms: String): String? {
        if (searchTerms.isBlank() || !absoluteTemplate.contains(SEARCH_TERMS_PLACEHOLDER)) return null
        val encodedTerms = URLEncoder.encode(searchTerms, Charsets.UTF_8.name()).replace("+", "%20")
        val expanded = absoluteTemplate.replace(SEARCH_TERMS_PLACEHOLDER, encodedTerms)
        if ('{' in expanded || '}' in expanded) return null
        return OpdsAtomParser.resolveTrustedUrl(trustedOrigin, expanded, trustedOrigin)
    }

    private companion object {
        const val SEARCH_TERMS_PLACEHOLDER = "{searchTerms}"
    }
}

internal object OpdsSearchParser {
    private const val OPENSEARCH_NS = "http://a9.com/-/spec/opensearch/1.1/"
    private const val ANDROID_DOCUMENT_BUILDER_FACTORY = "org.apache.harmony.xml.parsers.DocumentBuilderFactoryImpl"
    private const val SEARCH_TERMS_PLACEHOLDER = "{searchTerms}"
    private const val SEARCH_TERMS_SENTINEL = "OPDS_SEARCH_TERMS_PLACEHOLDER_SENTINEL"

    fun parse(xml: String, descriptorUrl: String, trustedOrigin: String): OpdsSearchTemplate? = runCatching {
        val safeDescriptorUrl = OpdsAtomParser.resolveTrustedUrl(descriptorUrl, descriptorUrl, trustedOrigin)
            ?: return null
        val documentElement = parseDocument(xml) ?: return null
        if (documentElement.localName != "OpenSearchDescription" || documentElement.namespaceURI != OPENSEARCH_NS) {
            return null
        }
        val urls = documentElement.getElementsByTagNameNS(OPENSEARCH_NS, "Url")
        (0 until urls.length).firstNotNullOfOrNull { index ->
            val url = urls.item(index) as? Element ?: return@firstNotNullOfOrNull null
            val template = url.getAttribute("template").trim().takeIf(String::isNotEmpty)
                ?: return@firstNotNullOfOrNull null
            if (!isOpdsAtomResultType(url.getAttribute("type"))) return@firstNotNullOfOrNull null
            if (!template.contains(SEARCH_TERMS_PLACEHOLDER) || template.contains(SEARCH_TERMS_SENTINEL)) {
                return@firstNotNullOfOrNull null
            }
            val withoutSearchTerms = template.replace(SEARCH_TERMS_PLACEHOLDER, SEARCH_TERMS_SENTINEL)
            if ('{' in withoutSearchTerms || '}' in withoutSearchTerms) return@firstNotNullOfOrNull null
            val baseUrl = effectiveXmlBase(url, safeDescriptorUrl) ?: return@firstNotNullOfOrNull null
            val resolved = OpdsAtomParser.resolveTrustedUrl(baseUrl, withoutSearchTerms, trustedOrigin)
                ?: return@firstNotNullOfOrNull null
            val absoluteTemplate = resolved.replace(SEARCH_TERMS_SENTINEL, SEARCH_TERMS_PLACEHOLDER)
            OpdsSearchTemplate(absoluteTemplate, trustedOrigin)
        }
    }.getOrNull()

    private fun isOpdsAtomResultType(value: String): Boolean {
        val parts = value.split(';').map(String::trim)
        if (parts.firstOrNull().equals("application/atom+xml", ignoreCase = true).not()) return false
        return parts.drop(1).any { parameter ->
            parameter.removeSurrounding("\"").equals("profile=opds-catalog", ignoreCase = true)
        }
    }

    private fun parseDocument(xml: String): Element? = runCatching {
        val factory = DocumentBuilderFactory.newInstance()
        val supportsJaxpSecurityOptions = factory.javaClass.name != ANDROID_DOCUMENT_BUILDER_FACTORY
        factory.apply {
            isNamespaceAware = true
            isExpandEntityReferences = false
            if (supportsJaxpSecurityOptions) {
                isXIncludeAware = false
                setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
                setFeature("http://xml.org/sax/features/external-general-entities", false)
                setFeature("http://xml.org/sax/features/external-parameter-entities", false)
                setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false)
                setAttribute("http://javax.xml.XMLConstants/property/accessExternalDTD", "")
                setAttribute("http://javax.xml.XMLConstants/property/accessExternalSchema", "")
            }
        }
        factory.newDocumentBuilder().parse(InputSource(StringReader(xml))).documentElement
    }.getOrNull()

    private fun effectiveXmlBase(element: Element, requestUrl: String): String? = runCatching {
        var base = URI(requestUrl)
        val ancestors = generateSequence(element as Node?) { it.parentNode }
            .filterIsInstance<Element>()
            .toList()
            .asReversed()
        ancestors.forEach { node ->
            node.getAttributeNS(XMLConstants.XML_NS_URI, "base")
                .takeIf(String::isNotBlank)
                ?.let { base = base.resolve(URI(it.trim())).normalize() }
        }
        base.toASCIIString()
    }.getOrNull()
}
