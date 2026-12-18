package com.vangeaux.lagrange

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TocTouchTargetNormalizerTest {
    @Test
    fun `text-only table of contents links are compacted and receive touch styles`() {
        val source = """
            <html xmlns="http://www.w3.org/1999/xhtml"><head><title>Contents</title></head>
            <body>
              <h1>Contents</h1>
              <div class="toc"><a href="chapter1.xhtml"><p>Chapter One</p><p class="ctit">First</p></a></div>
              <div class="toc"><a href="chapter2.xhtml"><p>Chapter Two</p><p class="ctit">Second</p></a></div>
              <div class="toc"><a href="chapter3.xhtml"><p>Chapter Three</p><p class="ctit">Third</p></a></div>
            </body></html>
        """.trimIndent()

        val result = normalizeTocTouchTargets(source)

        assertTrue(result.changed)
        assertEquals(
            3,
            Regex("""<a\b[^>]*data-lagrange-toc-hit="compact"""").findAll(result.content).count()
        )
        assertTrue(result.content.contains("""<style id="lagrange-toc-touch-targets">"""))
        assertTrue(result.content.contains("display: inline-block !important"))
        assertTrue(result.content.contains("background-color: transparent !important"))
        assertTrue(result.content.indexOf("<style") < result.content.indexOf("</head>"))
    }

    @Test
    fun `ordinary chapter with a few forward links is unchanged`() {
        val source = """
            <html xmlns="http://www.w3.org/1999/xhtml"><head><title>Chapter</title></head>
            <body>
              <p>${"Long chapter prose. ".repeat(80)}</p>
              <a href="chapter2.xhtml">Next one</a>
              <a href="chapter3.xhtml">Next two</a>
              <a href="chapter4.xhtml">Next three</a>
            </body></html>
        """.trimIndent()

        val result = normalizeTocTouchTargets(source)

        assertFalse(result.changed)
        assertEquals(source, result.content)
    }

    @Test
    fun `illustrated links and external links are not marked`() {
        val source = """
            <html xmlns="http://www.w3.org/1999/xhtml"><head><title>Contents</title></head>
            <body>
              <a href="chapter1.xhtml"><p>One</p></a>
              <a href="chapter2.xhtml"><p>Two</p></a>
              <a href="chapter3.xhtml"><p>Three</p></a>
              <a href="chapter4.xhtml"><img src="cover.jpg" alt="" /></a>
              <a href="https://example.test/chapter5.xhtml">External</a>
            </body></html>
        """.trimIndent()

        val result = normalizeTocTouchTargets(source)

        assertTrue(result.changed)
        assertEquals(
            3,
            Regex("""<a\b[^>]*data-lagrange-toc-hit="compact"""").findAll(result.content).count()
        )
        assertTrue(!result.content.contains("""chapter4.xhtml" data-lagrange-toc-hit"""))
        assertTrue(!result.content.contains("""chapter5.xhtml" data-lagrange-toc-hit"""))
    }

    @Test
    fun `documents dominated by prose are ignored`() {
        val source = """
            <html xmlns="http://www.w3.org/1999/xhtml"><head><title>Notes</title></head>
            <body>
              <p>${"Body prose that is not navigation. ".repeat(40)}</p>
              <a href="chapter1.xhtml">One</a>
              <a href="chapter2.xhtml">Two</a>
              <a href="chapter3.xhtml">Three</a>
            </body></html>
        """.trimIndent()

        val result = normalizeTocTouchTargets(source)

        assertFalse(result.changed)
        assertEquals(source, result.content)
    }

    @Test
    fun `normalization is idempotent`() {
        val source = """
            <html xmlns="http://www.w3.org/1999/xhtml"><head></head><body>
              <a href="chapter1.xhtml">One</a>
              <a href="chapter2.xhtml">Two</a>
              <a href="chapter3.xhtml">Three</a>
            </body></html>
        """.trimIndent()

        val once = normalizeTocTouchTargets(source)
        val twice = normalizeTocTouchTargets(once.content)

        assertTrue(once.changed)
        assertFalse(twice.changed)
        assertEquals(once.content, twice.content)
    }
}
