package com.vangeaux.lagrange.provider.opds

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OpdsSearchParserTest {
    @Test
    fun `expands encoded keyword terms in an advertised OPDS Atom template`() {
        val template = OpdsSearchParser.parse(
            xml = """
                <OpenSearchDescription xmlns="http://a9.com/-/spec/opensearch/1.1/">
                  <Url type="application/atom+xml;profile=opds-catalog" template="search?q={searchTerms}" />
                </OpenSearchDescription>
            """.trimIndent(),
            descriptorUrl = "https://books.example/proxy/opds/opensearch.xml",
            trustedOrigin = "https://books.example/proxy/opds"
        )

        assertEquals(
            "https://books.example/proxy/opds/search?q=Moby%20Dick%20%26%20A%2FB%3F%20%23",
            template?.expand("Moby Dick & A/B? #")
        )
    }

    @Test
    fun `rejects a search template that escapes the configured origin`() {
        val template = OpdsSearchParser.parse(
            xml = """
                <OpenSearchDescription xmlns="http://a9.com/-/spec/opensearch/1.1/">
                  <Url type="application/atom+xml;profile=opds-catalog" template="https://attacker.example/search?q={searchTerms}" />
                </OpenSearchDescription>
            """.trimIndent(),
            descriptorUrl = "https://books.example/opds/opensearch.xml",
            trustedOrigin = "https://books.example/opds"
        )

        assertNull(template)
    }

    @Test
    fun `ignores templates without a supported OPDS Atom result type and search terms`() {
        val wrongType = OpdsSearchParser.parse(
            xml = """
                <OpenSearchDescription xmlns="http://a9.com/-/spec/opensearch/1.1/">
                  <Url type="text/html" template="search?q={searchTerms}" />
                </OpenSearchDescription>
            """.trimIndent(),
            descriptorUrl = "https://books.example/opds/opensearch.xml",
            trustedOrigin = "https://books.example/opds"
        )
        val noSearchTerms = OpdsSearchParser.parse(
            xml = """
                <OpenSearchDescription xmlns="http://a9.com/-/spec/opensearch/1.1/">
                  <Url type="application/atom+xml;profile=opds-catalog" template="search" />
                </OpenSearchDescription>
            """.trimIndent(),
            descriptorUrl = "https://books.example/opds/opensearch.xml",
            trustedOrigin = "https://books.example/opds"
        )

        assertNull(wrongType)
        assertNull(noSearchTerms)
    }

    @Test
    fun `rejects unsupported search template variables`() {
        val template = OpdsSearchParser.parse(
            xml = """
                <OpenSearchDescription xmlns="http://a9.com/-/spec/opensearch/1.1/">
                  <Url type="application/atom+xml;profile=opds-catalog" template="search?q={searchTerms}&amp;author={author}" />
                </OpenSearchDescription>
            """.trimIndent(),
            descriptorUrl = "https://books.example/opds/opensearch.xml",
            trustedOrigin = "https://books.example/opds"
        )

        assertNull(template)
    }
}
