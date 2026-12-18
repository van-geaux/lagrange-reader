package com.vangeaux.lagrange

import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TocTouchTargetWebViewInstrumentedTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun coarsePointerWebViewCompactsBlockTocLinksToTextWidth() {
        val normalized = normalizeTocTouchTargets(TOC_FIXTURE)
        assertTrue(normalized.changed)

        val loaded = CountDownLatch(1)
        lateinit var webView: WebView
        composeRule.setContent {
            AndroidView(
                modifier = Modifier.size(360.dp, 640.dp),
                factory = { context ->
                    WebView(context).apply {
                        settings.javaScriptEnabled = true
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView, url: String?) {
                                super.onPageFinished(view, url)
                                loaded.countDown()
                            }
                        }
                        loadDataWithBaseURL(
                            "https://reader.test/",
                            normalized.content,
                            "application/xhtml+xml",
                            Charsets.UTF_8.name(),
                            null
                        )
                    }.also { webView = it }
                }
            )
        }

        assertTrue("TOC fixture did not finish loading", loaded.await(10, TimeUnit.SECONDS))
        repeat(20) {
            if (evaluateJavascript(webView, "window.innerWidth > 0") == "true") {
                verifyCompactTouchTarget(webView)
                return
            }
            Thread.sleep(100)
        }
        throw AssertionError("TOC fixture did not acquire a layout viewport")
    }

    private fun verifyCompactTouchTarget(webView: WebView) {
        assertEquals(
            "true",
            evaluateJavascript(webView, "window.matchMedia('(pointer: coarse)').matches")
        )
        assertEquals(
            "inline-block",
            JSONArray(
                evaluateJavascript(
                    webView,
                    "[getComputedStyle(document.querySelector('.toc a')).display]"
                )
            ).getString(0)
        )
        val anchorWidth = evaluateJavascript(
            webView,
            "document.querySelector('.toc a').getBoundingClientRect().width"
        ).toDouble()
        val containerWidth = evaluateJavascript(
            webView,
            "document.querySelector('.toc').getBoundingClientRect().width"
        ).toDouble()
        assertTrue("TOC container unexpectedly narrow: $containerWidth", containerWidth >= 300.0)
        assertTrue(
            "TOC link still spans the row: anchor=$anchorWidth container=$containerWidth",
            anchorWidth < containerWidth * 0.75
        )
    }

    private fun evaluateJavascript(webView: WebView, script: String): String {
        val completed = CountDownLatch(1)
        var result = "null"
        composeRule.runOnIdle {
            webView.evaluateJavascript(script) { value ->
                result = value ?: "null"
                completed.countDown()
            }
        }
        assertTrue("JavaScript evaluation timed out", completed.await(5, TimeUnit.SECONDS))
        return result
    }

    private companion object {
        val TOC_FIXTURE = """
            <html xmlns="http://www.w3.org/1999/xhtml">
              <head>
                <meta name="viewport" content="width=device-width, initial-scale=1"/>
                <style>
                  html, body { margin: 0; padding: 0; }
                  .toc { margin: 1em 0 0.5em 0; text-align: center; }
                  .toc a { display: block; width: 100%; min-width: 100%; padding: 0.25em 0.5em; }
                  .toc a:hover { background-color: rgba(124, 124, 124, 0.15); }
                  .toc a p { text-indent: 0; margin: 0; line-height: 1em; }
                  .toc .ctit { padding: 0.2em 0 0 1em; }
                </style>
              </head>
              <body>
                <div class="toc"><a href="chapter1.xhtml"><p>第一章</p><p class="ctit">标题</p></a></div>
                <div class="toc"><a href="chapter2.xhtml"><p>第二章</p><p class="ctit">下一章</p></a></div>
                <div class="toc"><a href="chapter3.xhtml"><p>第三章</p></a></div>
              </body>
            </html>
        """.trimIndent()
    }
}
