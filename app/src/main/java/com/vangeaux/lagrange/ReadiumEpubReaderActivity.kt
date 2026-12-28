package com.vangeaux.lagrange

import com.vangeaux.lagrange.provider.*

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import android.provider.OpenableColumns
import android.content.ClipData
import android.content.ClipboardManager
import android.text.Html
import android.text.SpannableStringBuilder
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.InputFilter
import android.util.Log
import android.view.ActionMode
import android.view.Gravity
import android.view.KeyEvent
import android.view.Menu
import android.view.MenuItem
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewConfiguration
import android.view.Window
import android.view.WindowManager
import android.webkit.WebView
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ArrayAdapter
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.LinearLayout
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import java.io.File
import java.io.ByteArrayOutputStream
import java.net.URI
import java.net.URLDecoder
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.LinkedHashMap
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipFile
import java.util.zip.ZipEntry
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.readium.navigator.media.tts.AndroidTtsNavigatorFactory
import org.readium.navigator.web.reflowable.ReflowableWebRenditionFactory
import org.readium.navigator.web.reflowable.ReflowableWebGoLocation
import org.readium.navigator.web.reflowable.ReflowableWebRenditionController
import org.readium.navigator.web.reflowable.preferences.ReflowableWebPreferences
import org.readium.navigator.media.tts.android.AndroidTtsEngine
import com.vangeaux.lagrange.epubtts.EpubTtsModuleImpl
import org.json.JSONArray
import org.json.JSONObject
import org.readium.r2.navigator.DecorableNavigator
import org.readium.r2.navigator.HyperlinkNavigator
import org.readium.r2.navigator.Decoration
import org.readium.r2.navigator.Selection
import org.readium.r2.navigator.VisualNavigator
import org.readium.r2.navigator.epub.EpubNavigatorFactory
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.input.InputListener
import org.readium.r2.navigator.input.TapEvent
import org.readium.r2.navigator.preferences.Color as ReadiumColor
import org.readium.r2.navigator.epub.css.ColCount as ReadiumCssColCount
import org.readium.r2.navigator.epub.css.Length as ReadiumCssLength
import org.readium.r2.navigator.epub.css.RsProperties
import org.readium.r2.navigator.preferences.ColumnCount
import org.readium.r2.navigator.preferences.Spread
import org.readium.r2.navigator.preferences.TextAlign as ReadiumTextAlign
import org.readium.r2.navigator.preferences.FontFamily as ReadiumFontFamily
import org.readium.r2.navigator.preferences.Theme as ReadiumTheme
import org.readium.r2.navigator.preferences.ReadingProgression as ReadiumReadingProgression
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Href
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.Layout
import org.readium.r2.shared.util.AbsoluteUrl
import org.readium.r2.shared.publication.services.content.ContentService
import org.readium.r2.shared.publication.services.positions
import org.readium.r2.shared.util.Language as ReadiumLanguage
import org.readium.r2.shared.util.asset.AssetRetriever
import org.readium.r2.shared.util.http.DefaultHttpClient
import org.readium.r2.shared.util.mediatype.MediaType
import org.readium.r2.streamer.PublicationOpener
import org.readium.r2.streamer.parser.DefaultPublicationParser

internal sealed interface ReadiumEpubOpenResult {
    data class Opened(val publication: Publication) : ReadiumEpubOpenResult
    data class Error(val message: String) : ReadiumEpubOpenResult
}

@Composable
internal fun PublisherScriptBlockedNotice(
    backgroundColor: ComposeColor,
    contentColor: ComposeColor,
    onDismiss: () -> Unit,
    onDontShowAgain: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .widthIn(max = 230.dp)
            .testTag("publisher-scripts-blocked-notice")
            .semantics { liveRegion = LiveRegionMode.Polite },
        shape = RoundedCornerShape(14.dp),
        color = backgroundColor,
        contentColor = contentColor,
        tonalElevation = 0.dp,
        shadowElevation = 8.dp,
        border = BorderStroke(1.dp, contentColor.copy(alpha = 0.48f))
    ) {
        Column(modifier = Modifier.padding(start = 14.dp, top = 12.dp, end = 10.dp, bottom = 6.dp)) {
            Text(
                text = stringResource(R.string.epub_publisher_scripts_blocked_title),
                style = MaterialTheme.typography.titleSmall,
                color = contentColor
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.epub_publisher_scripts_blocked_message),
                style = MaterialTheme.typography.bodySmall,
                color = contentColor
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = onDismiss,
                    colors = ButtonDefaults.textButtonColors(contentColor = contentColor)
                ) {
                    Text(stringResource(R.string.epub_publisher_scripts_blocked_dismiss))
                }
                TextButton(
                    onClick = onDontShowAgain,
                    colors = ButtonDefaults.textButtonColors(contentColor = contentColor)
                ) {
                    Text(stringResource(R.string.epub_publisher_scripts_blocked_dont_show_again))
                }
            }
        }
    }
}

internal data class EpubOverallPosition(val number: Int, val count: Int)

internal data class EpubRenderedPageLedger(
    val layoutKey: String,
    val pageCounts: List<Int>
)

internal data class PendingEpubPagination(
    val pageIndex: Int,
    val pageCount: Int,
    val locator: Locator
)

internal fun shouldUseSoftwareEpubRendering(manufacturer: String, model: String): Boolean =
    manufacturer.equals("Bigme", ignoreCase = true) &&
        model.equals("HiBreak", ignoreCase = true)

internal fun isHealthyEpubRendererProbeResult(value: String?): Boolean {
    val decoded = decodeJavascriptString(value) ?: return false
    val payload = runCatching { JSONObject(decoded) }.getOrNull() ?: return false
    return payload.optString("marker") == EPUB_RENDERER_PROBE_MARKER &&
        payload.optString("readyState") in setOf("interactive", "complete") &&
        payload.optBoolean("hasBody") &&
        payload.optBoolean("hasReadium") &&
        payload.optInt("viewportWidth") > 0 &&
        payload.optInt("viewportHeight") > 0 &&
        payload.optInt("contentWidth") > 0 &&
        payload.optInt("contentHeight") > 0
}

internal data class EpubCanonicalPosition(
    val href: String,
    val totalProgression: Double?,
    val resourceProgression: Double?,
    val contentPosition: Int? = null
)

internal class EpubCanonicalPositionIndex internal constructor(
    val positions: List<EpubCanonicalPosition>,
    internal val totalProgressions: DoubleArray,
    internal val resourceProgressions: DoubleArray,
    internal val rangesByHref: Map<String, IntRange>,
    internal val sourceIndices: IntArray
)

internal class EpubContentPositionIndex internal constructor(
    val positions: List<Locator>,
    internal val canonical: EpubCanonicalPositionIndex
) {
    internal val totalProgressions: DoubleArray get() = canonical.totalProgressions
    internal val resourceProgressions: DoubleArray get() = canonical.resourceProgressions
    internal val rangesByHref: Map<String, IntRange> get() = canonical.rangesByHref
}

internal class EpubPositionSingleFlight<T>(
    private val scope: CoroutineScope,
    private val maximumEntries: Int = 4
) {
    private val jobs = LinkedHashMap<String, Deferred<T?>>(maximumEntries, 0.75f, true)

    fun getOrStart(key: String, loader: suspend () -> T?): Deferred<T?> = synchronized(jobs) {
        jobs[key]?.let { return@synchronized it }
        while (jobs.size >= maximumEntries) {
            val removable = jobs.entries.firstOrNull { (_, job) -> job.isCompleted }
                ?: return@synchronized CompletableDeferred<T?>(null)
            jobs.remove(removable.key)
        }
        scope.async { loader() }.also { created -> jobs[key] = created }
    }
}

private const val EPUB_END_EPSILON = 0.000001
private const val EPUB_AUTHORITATIVE_MOVEMENT_TIMEOUT_MILLIS = 10_000L
internal const val MAX_EPUB_CONTENT_POSITIONS = 100_000
internal const val MAX_EPUB_POSITION_SOURCE_BYTES = 64L * 1024L * 1024L
internal const val MAX_EPUB_POSITION_READING_ORDER = 2_000
internal const val MAX_EPUB_POSITION_ARCHIVE_ENTRIES = 10_000
internal const val MAX_EPUB_POSITION_MARKUP_ENTRY_BYTES = 8L * 1024L * 1024L
internal const val MAX_EPUB_POSITION_MARKUP_TOTAL_BYTES = 64L * 1024L * 1024L
internal const val MAX_EPUB_RENDERED_PAGE_RESOURCES = 4_096
internal const val MAX_EPUB_RENDERED_PAGES_PER_RESOURCE = 1_000_000
private const val STATE_READER_POSITION_WRITE_MILLIS = "epub_reader_position_write_millis"
private const val STATE_READER_POSITION_CHAPTER = "epub_reader_position_chapter"
private const val STATE_READER_POSITION_PAGE = "epub_reader_position_page"
private const val STATE_READER_POSITION_PAGE_COUNT = "epub_reader_position_page_count"
private const val STATE_READER_POSITION_PERCENT = "epub_reader_position_percent"
private const val STATE_READER_POSITION_OVERALL_NUMBER = "epub_reader_position_overall_number"
private const val STATE_READER_POSITION_OVERALL_COUNT = "epub_reader_position_overall_count"
private const val STATE_READER_RENDERED_PAGE_LAYOUT_KEY = "epub_reader_rendered_page_layout_key"
private const val STATE_READER_RENDERED_PAGE_COUNTS = "epub_reader_rendered_page_counts"
private const val STATE_READER_POSITION_RESET_EPOCH = "epub_reader_position_reset_epoch"
private const val STATE_OPEN_AT_PUBLICATION_END_CONSUMED = "epub_open_at_publication_end_consumed"
private const val EPUB_RENDERER_PROBE_MARKER = "lagrange-epub-renderer-v1"
private const val EPUB_RENDERER_PROBE_TIMEOUT_MILLIS = 20_000L
private const val EPUB_RENDERER_PROBE_ATTEMPT_TIMEOUT_MILLIS = 2_500L
private const val EPUB_RENDERER_PROBE_RETRY_MILLIS = 250L
private const val EPUB_RENDERER_PROBE_SCRIPT = """
    (() => {
        const root = document.documentElement;
        const body = document.body;
        return JSON.stringify({
            marker: 'lagrange-epub-renderer-v1',
            readyState: document.readyState,
            hasBody: !!body,
            hasReadium: typeof readium === 'object' && readium !== null,
            viewportWidth: window.innerWidth || 0,
            viewportHeight: window.innerHeight || 0,
            contentWidth: Math.max(root ? root.scrollWidth : 0, body ? body.scrollWidth : 0),
            contentHeight: Math.max(root ? root.scrollHeight : 0, body ? body.scrollHeight : 0)
        });
    })();
"""
private val epubPositionWriteScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
private val epubPositionGenerationDispatcher = Executors.newSingleThreadExecutor { runnable ->
    Thread(runnable, "epub-position-generator").apply { isDaemon = true }
}.asCoroutineDispatcher()
private val epubPositionGenerationScope = CoroutineScope(SupervisorJob() + epubPositionGenerationDispatcher)
private val epubPositionSingleFlight = EpubPositionSingleFlight<EpubContentPositionIndex>(
    epubPositionGenerationScope
)

internal fun shouldGenerateEpubContentPositions(fileSize: Long, readingOrderCount: Int): Boolean =
    fileSize in 1..MAX_EPUB_POSITION_SOURCE_BYTES &&
        readingOrderCount in 1..MAX_EPUB_POSITION_READING_ORDER

internal fun normalizedLocalEpubResourcePath(href: String): String? {
    if (href.isBlank() || '\\' in href || '\u0000' in href) return null
    val rawPath = href.substringBefore('#')
    if (
        rawPath.startsWith("//") ||
        '?' in rawPath ||
        Regex("^[A-Za-z][A-Za-z0-9+.-]*:").containsMatchIn(rawPath)
    ) return null
    val decoded = runCatching {
        URLDecoder.decode(
            rawPath
                .replace("+", "%2B")
                .replace(Regex("%(?![0-9A-Fa-f]{2})"), "%25"),
            StandardCharsets.UTF_8.name()
        )
    }.getOrNull() ?: return null
    return normalizedDecodedEpubPath(decoded)
}

internal fun normalizedLocalEpubArchivePath(path: String): String? {
    if (path.isBlank()) return null
    return normalizedDecodedEpubPath(path)
}

private fun normalizedDecodedEpubPath(decoded: String): String? {
    if ('\\' in decoded || '\u0000' in decoded) return null
    val segments = ArrayDeque<String>()
    decoded.removePrefix("/").split('/').forEach { segment ->
        when (segment) {
            "", "." -> Unit
            ".." -> if (segments.isEmpty()) return null else segments.removeLast()
            else -> segments.addLast(segment)
        }
    }
    return segments.joinToString("/").takeIf(String::isNotBlank)
}

internal fun epubReadingOrderFingerprint(readingOrderHrefs: List<String>): String {
    val digest = MessageDigest.getInstance("SHA-256")
    readingOrderHrefs.forEach { href ->
        val bytes = href.toByteArray(StandardCharsets.UTF_8)
        digest.update(ByteBuffer.allocate(Int.SIZE_BYTES).putInt(bytes.size).array())
        digest.update(bytes)
    }
    return digest.digest().joinToString("") { byte -> "%02x".format(byte) }
}

internal fun epubRenderedPageLayoutKey(
    readingOrderHrefs: List<String>,
    viewportWidthPx: Int,
    viewportHeightPx: Int,
    contentPaddingLeftPx: Int,
    contentPaddingTopPx: Int,
    contentPaddingRightPx: Int,
    contentPaddingBottomPx: Int,
    densityDpi: Int,
    systemFontScale: Float,
    webViewVersion: String,
    twoPageSpreadActive: Boolean,
    spreadPageMarginCssPx: Double,
    contentLanguage: EpubContentLanguage,
    preferences: LibraryReaderPreferences
): String? {
    if (
        readingOrderHrefs.size !in 1..MAX_EPUB_RENDERED_PAGE_RESOURCES ||
        viewportWidthPx <= 0 ||
        viewportHeightPx <= 0 ||
        densityDpi <= 0 ||
        !systemFontScale.isFinite() ||
        systemFontScale <= 0f ||
        !spreadPageMarginCssPx.isFinite() ||
        spreadPageMarginCssPx < 0.0
    ) return null
    val normalizedHrefs = readingOrderHrefs.map { href ->
        normalizedLocalEpubResourcePath(href) ?: return null
    }
    if (normalizedHrefs.distinct().size != normalizedHrefs.size) return null
    val normalized = preferences.normalized()
    if (normalized.epubLayoutMode != ReaderLayoutMode.PAGINATED) return null
    val customFont = normalized.customFont
    val material = unambiguousPersistenceKey(
        "rendered-pages-v2",
        "readium-3.0.2",
        epubReadingOrderFingerprint(normalizedHrefs),
        viewportWidthPx.toString(),
        viewportHeightPx.toString(),
        contentPaddingLeftPx.coerceAtLeast(0).toString(),
        contentPaddingTopPx.coerceAtLeast(0).toString(),
        contentPaddingRightPx.coerceAtLeast(0).toString(),
        contentPaddingBottomPx.coerceAtLeast(0).toString(),
        densityDpi.toString(),
        systemFontScale.toRawBits().toString(),
        webViewVersion,
        normalized.fontFamily.name,
        customFont?.fileName.orEmpty(),
        customFont?.familyName.orEmpty(),
        normalized.fontScale.toRawBits().toString(),
        normalized.lineSpacing.toRawBits().toString(),
        normalized.wordSpacing.toRawBits().toString(),
        normalized.padding.top.toRawBits().toString(),
        normalized.padding.bottom.toRawBits().toString(),
        normalized.padding.left.toRawBits().toString(),
        normalized.padding.right.toRawBits().toString(),
        normalized.textAlignment.name,
        normalized.hyphenation.name,
        normalized.readingDirection.name,
        normalized.twoPageSpread.name,
        twoPageSpreadActive.toString(),
        spreadPageMarginCssPx.toRawBits().toString(),
        contentLanguage.source.name,
        contentLanguage.tag.orEmpty()
    )
    val digest = MessageDigest.getInstance("SHA-256")
        .digest(material.toByteArray(StandardCharsets.UTF_8))
    return "rendered-pages-v2:" + digest.joinToString("") { byte -> "%02x".format(byte) }
}

internal fun updateEpubRenderedPageLedger(
    current: EpubRenderedPageLedger?,
    layoutKey: String,
    readingOrderCount: Int,
    chapterIndex: Int,
    pageIndex: Int,
    pageCount: Int
): EpubRenderedPageLedger? {
    if (
        layoutKey.isBlank() ||
        readingOrderCount !in 1..MAX_EPUB_RENDERED_PAGE_RESOURCES ||
        chapterIndex !in 0 until readingOrderCount ||
        pageCount !in 1..MAX_EPUB_RENDERED_PAGES_PER_RESOURCE ||
        pageIndex !in 0 until pageCount
    ) return current?.takeIf {
        it.layoutKey == layoutKey &&
            it.pageCounts.size == readingOrderCount &&
            it.pageCounts.all { count -> count in 0..MAX_EPUB_RENDERED_PAGES_PER_RESOURCE }
    }

    val counts = current
        ?.takeIf {
            it.layoutKey == layoutKey &&
                it.pageCounts.size == readingOrderCount &&
                it.pageCounts.all { count -> count in 0..MAX_EPUB_RENDERED_PAGES_PER_RESOURCE }
        }
        ?.pageCounts
        ?.toMutableList()
        ?: MutableList(readingOrderCount) { 0 }
    val previousCount = counts[chapterIndex]
    if (previousCount != 0 && previousCount != pageCount) {
        counts.fill(0)
    }
    counts[chapterIndex] = pageCount
    return EpubRenderedPageLedger(layoutKey = layoutKey, pageCounts = counts.toList())
}

internal fun renderedEpubOverallPosition(
    ledger: EpubRenderedPageLedger?,
    layoutKey: String,
    readingOrderCount: Int,
    chapterIndex: Int,
    pageIndex: Int,
    pageCount: Int
): EpubOverallPosition? {
    val counts = ledger
        ?.takeIf { it.layoutKey == layoutKey }
        ?.pageCounts
        ?.takeIf { it.size == readingOrderCount && it.all { count -> count > 0 } }
        ?: return null
    if (
        readingOrderCount !in 1..MAX_EPUB_RENDERED_PAGE_RESOURCES ||
        chapterIndex !in counts.indices ||
        pageCount != counts[chapterIndex] ||
        pageIndex !in 0 until pageCount
    ) return null
    val total = counts.fold(0L) { sum, count -> sum + count }
    val number = counts.take(chapterIndex).fold(0L) { sum, count -> sum + count } + pageIndex + 1L
    if (total !in 1..Int.MAX_VALUE.toLong() || number !in 1..total) return null
    return EpubOverallPosition(number = number.toInt(), count = total.toInt())
}

internal fun shouldGenerateEpubContentPositions(file: File, readingOrderHrefs: List<String>): Boolean {
    if (!shouldGenerateEpubContentPositions(file.length(), readingOrderHrefs.size)) return false
    val boundedResources = readingOrderHrefs.map { href ->
        normalizedLocalEpubResourcePath(href) ?: return false
    }
    if (boundedResources.distinct().size != boundedResources.size) return false
    return runCatching {
        ZipFile(file).use { zip ->
            var entryCount = 0
            val archiveEntries = mutableMapOf<String, ZipEntry>()
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                entryCount += 1
                if (entryCount > MAX_EPUB_POSITION_ARCHIVE_ENTRIES) return@use false
                if (entry.isDirectory) continue
                val normalized = normalizedLocalEpubArchivePath(entry.name) ?: return@use false
                if (archiveEntries.put(normalized, entry) != null) return@use false
            }
            val boundedMarkup = boundedResources.toMutableSet()
            archiveEntries.keys.filterTo(boundedMarkup, ::isEpubPositionMarkup)
            val containerPath = "META-INF/container.xml"
            val containerEntry = archiveEntries[containerPath] ?: return@use false
            boundedMarkup += containerPath
            val containerXml = readBoundedZipMarkup(zip, containerEntry) ?: return@use false
            val packagePath = ROOTFILE_PATH_REGEX.find(containerXml)
                ?.groupValues
                ?.getOrNull(2)
                ?.let(::normalizedLocalEpubResourcePath)
                ?: return@use false
            val packageEntry = archiveEntries[packagePath] ?: return@use false
            boundedMarkup += packagePath
            val packageXml = readBoundedZipMarkup(zip, packageEntry) ?: return@use false
            val packageDirectory = packagePath.substringBeforeLast('/', missingDelimiterValue = "")
            ITEM_TAG_REGEX.findAll(packageXml).forEach { itemMatch ->
                val attributes = XML_ATTRIBUTE_REGEX.findAll(itemMatch.value).associate { match ->
                    match.groupValues[1].lowercase() to (match.groupValues[2].ifEmpty { match.groupValues[3] })
                }
                val mediaType = attributes["media-type"]?.lowercase().orEmpty()
                val isMarkup = mediaType in EPUB_POSITION_MARKUP_MEDIA_TYPES ||
                    attributes["properties"]?.split(Regex("\\s+"))?.contains("nav") == true
                if (isMarkup) {
                    val href = attributes["href"] ?: return@use false
                    val resolved = normalizedLocalEpubResourcePath(
                        if (packageDirectory.isBlank()) href else "$packageDirectory/$href"
                    ) ?: return@use false
                    if (resolved !in archiveEntries) return@use false
                    boundedMarkup += resolved
                }
            }
            var markupBytes = 0L
            boundedMarkup.forEach { resource ->
                val size = archiveEntries[resource]?.size ?: return@use false
                if (size < 0L || size > MAX_EPUB_POSITION_MARKUP_ENTRY_BYTES) return@use false
                if (markupBytes > MAX_EPUB_POSITION_MARKUP_TOTAL_BYTES - size) return@use false
                markupBytes += size
            }
            markupBytes in 1..MAX_EPUB_POSITION_MARKUP_TOTAL_BYTES
        }
    }.getOrDefault(false)
}

private val ROOTFILE_PATH_REGEX = Regex(
    "<rootfile\\b[^>]*\\bfull-path\\s*=\\s*([\"'])(.*?)\\1",
    setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
)
private val ITEM_TAG_REGEX = Regex("<item\\b[^>]*>", RegexOption.IGNORE_CASE)
private val XML_ATTRIBUTE_REGEX = Regex(
    "([A-Za-z_:][-A-Za-z0-9_:.]*)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')"
)
private val EPUB_POSITION_MARKUP_MEDIA_TYPES = setOf(
    "application/xhtml+xml",
    "application/x-dtbncx+xml",
    "application/xml",
    "text/xml",
    "text/html"
)

private fun isEpubPositionMarkup(name: String): Boolean = when (
    name.substringAfterLast('.', missingDelimiterValue = "").lowercase()
) {
    "xhtml", "html", "htm", "xml", "opf", "ncx" -> true
    else -> false
}

private fun readBoundedZipMarkup(zip: ZipFile, entry: ZipEntry): String? {
    if (entry.size !in 0..MAX_EPUB_POSITION_MARKUP_ENTRY_BYTES) return null
    val maximum = MAX_EPUB_POSITION_MARKUP_ENTRY_BYTES.toInt()
    return zip.getInputStream(entry).buffered().use { input ->
        val output = ByteArrayOutputStream(minOf(maximum, entry.size.toInt().coerceAtLeast(1024)))
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            if (total > maximum) return@use null
            output.write(buffer, 0, count)
        }
        output.toString(StandardCharsets.UTF_8.name())
    }
}

/**
 * Keeps Readium's publication order. A backwards or unbounded table is less trustworthy than no
 * table, so callers omit Overall rather than sorting or partially accepting it.
 */
internal fun validatedEpubCanonicalPositionIndex(
    positions: List<EpubCanonicalPosition>,
    readingOrderHrefs: List<String>
): EpubCanonicalPositionIndex? {
    if (positions.isEmpty() || positions.size > MAX_EPUB_CONTENT_POSITIONS) return null
    val readingOrder = readingOrderHrefs.map { href ->
        normalizedLocalEpubResourcePath(href) ?: return null
    }
    if (readingOrder.isEmpty() || readingOrder.distinct().size != readingOrder.size) return null
    val readingOrderOrdinal = readingOrder.withIndex().associate { (index, href) -> href to index }
    var previous = -1.0
    var previousReadingOrderOrdinal = -1
    val previousResourceByHref = mutableMapOf<String, Double>()
    val accepted = ArrayList<EpubCanonicalPosition>(positions.size)
    val acceptedSourceIndices = ArrayList<Int>(positions.size)
    var previousKey: Triple<String, Double, Double>? = null
    positions.forEachIndexed { sourceIndex, position ->
        val total = position.totalProgression?.takeIf { it.isFinite() && it in 0.0..1.0 }
            ?: return null
        if (total < previous) return null
        val resource = position.resourceProgression
            ?.takeIf { it.isFinite() && it in 0.0..1.0 }
            ?: return null
        val href = normalizedLocalEpubResourcePath(position.href) ?: return null
        val ordinal = readingOrderOrdinal[href] ?: return null
        if (ordinal < previousReadingOrderOrdinal) return null
        if (resource < (previousResourceByHref[href] ?: -1.0)) return null
        val key = Triple(href, total, resource)
        if (key != previousKey) {
            accepted += EpubCanonicalPosition(href, total, resource)
            acceptedSourceIndices += sourceIndex
        }
        previousKey = key
        previous = total
        previousReadingOrderOrdinal = ordinal
        previousResourceByHref[href] = resource
    }
    if (accepted.isEmpty()) return null
    val ranges = mutableMapOf<String, IntRange>()
    accepted.forEachIndexed { index, position ->
        val href = position.href
        val current = ranges[href]
        ranges[href] = if (current == null) index..index else current.first..index
    }
    return EpubCanonicalPositionIndex(
        positions = accepted.toList(),
        totalProgressions = DoubleArray(accepted.size) { index ->
            requireNotNull(accepted[index].totalProgression)
        },
        resourceProgressions = DoubleArray(accepted.size) { index ->
            requireNotNull(accepted[index].resourceProgression)
        },
        rangesByHref = ranges.toMap(),
        sourceIndices = acceptedSourceIndices.toIntArray()
    )
}

internal fun validatedEpubContentPositionIndex(
    positions: List<Locator>,
    readingOrderHrefs: List<String>
): EpubContentPositionIndex? {
    val canonical = validatedEpubCanonicalPositionIndex(
        positions = positions.map { it.toEpubCanonicalPosition() },
        readingOrderHrefs = readingOrderHrefs
    ) ?: return null
    return EpubContentPositionIndex(
        positions = canonical.sourceIndices.map(positions::get),
        canonical = canonical
    )
}

internal fun Locator.toEpubCanonicalPosition(): EpubCanonicalPosition = EpubCanonicalPosition(
    href = href.toString(),
    totalProgression = locations.totalProgression,
    resourceProgression = locations.progression,
    contentPosition = locations.position
)

internal fun readiumOverallPosition(
    position: EpubCanonicalPosition,
    index: EpubCanonicalPositionIndex
): EpubOverallPosition? {
    val targetHref = normalizedLocalEpubResourcePath(position.href) ?: return null
    val targetResource = position.resourceProgression
        ?.takeIf { it.isFinite() && it in 0.0..1.0 }
    val resourceIndex = targetResource?.let { resource ->
        index.rangesByHref[targetHref]?.let { range ->
            selectReadiumPositionIndex(resource, index.resourceProgressions, range)
        }
    }
    val positionIndex = resourceIndex ?: return null
    return EpubOverallPosition(positionIndex + 1, index.positions.size)
}

internal fun readiumOverallPosition(
    locator: Locator,
    index: EpubContentPositionIndex
): EpubOverallPosition? = readiumOverallPosition(locator.toEpubCanonicalPosition(), index.canonical)

private suspend fun generateEpubContentPositionIndex(
    context: Context,
    sourceFile: File,
    expectedReadingOrderHrefs: List<String>
): EpubContentPositionIndex? {
    if (expectedReadingOrderHrefs.any { normalizedLocalEpubResourcePath(it) == null }) return null
    return when (val result = openReadiumEpub(context.applicationContext, sourceFile)) {
        is ReadiumEpubOpenResult.Error -> null
        is ReadiumEpubOpenResult.Opened -> try {
            val actualReadingOrder = result.publication.readingOrder.map { it.url().toString() }
            if (
                actualReadingOrder != expectedReadingOrderHrefs ||
                actualReadingOrder.any { normalizedLocalEpubResourcePath(it) == null }
            ) null else {
                validatedEpubContentPositionIndex(
                    positions = result.publication.positions(),
                    readingOrderHrefs = actualReadingOrder
                )
            }
        } finally {
            result.publication.close()
        }
    }
}

internal suspend fun loadBoundedEpubContentPositionIndex(
    context: Context,
    sourceFile: File,
    readingOrderHrefs: List<String>,
    sourceFingerprint: String? = null,
    timeoutMillis: Long = 10_000L
): EpubContentPositionIndex? {
    val eligible = withContext(Dispatchers.IO) {
        shouldGenerateEpubContentPositions(sourceFile, readingOrderHrefs)
    }
    if (!eligible) return null
    val fingerprint = sourceFingerprint ?: withContext(Dispatchers.IO) {
        runCatching { epubPublicationFingerprint(sourceFile) }.getOrNull()
    } ?: return null
    val canonicalPath = withContext(Dispatchers.IO) {
        runCatching { sourceFile.canonicalPath }.getOrNull()
    } ?: return null
    val cacheKey = unambiguousPersistenceKey(
        canonicalPath,
        fingerprint,
        epubReadingOrderFingerprint(readingOrderHrefs)
    )
    val generated = epubPositionSingleFlight.getOrStart(cacheKey) {
        try {
            generateEpubContentPositionIndex(
                context = context.applicationContext,
                sourceFile = sourceFile,
                expectedReadingOrderHrefs = readingOrderHrefs
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            Log.w("ReadiumEpubReader", "Unable to generate bounded EPUB content positions", error)
            null
        }
    }
    // The generator owns a separate Publication in a process-level single-flight job. A timeout
    // stops this caller waiting, while a rotation or TTS session can attach to the same job.
    return withTimeoutOrNull(timeoutMillis) { generated.await() }
}

internal suspend fun loadBoundedEpubContentPositionIndex(
    publication: Publication,
    sourceFile: File,
    timeoutMillis: Long = 10_000L
): EpubContentPositionIndex? {
    val readingOrderHrefs = publication.readingOrder.map { it.url().toString() }
    val eligible = withContext(Dispatchers.IO) {
        shouldGenerateEpubContentPositions(sourceFile, readingOrderHrefs)
    }
    if (!eligible) return null
    val positions = loadEpubPositionsSafely(timeoutMillis) {
        withContext(Dispatchers.IO) { publication.positions() }
    } ?: return null
    return validatedEpubContentPositionIndex(positions, readingOrderHrefs)
}

internal suspend fun <T> loadEpubPositionsSafely(
    timeoutMillis: Long,
    load: suspend () -> T
): T? = try {
    withTimeoutOrNull(timeoutMillis) { load() }
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (error: Throwable) {
    runCatching {
        Log.w("ReadiumEpubReader", "Unable to load bounded EPUB content positions", error)
    }
    null
}

internal suspend fun openReadiumEpub(
    context: Context,
    source: EpubReaderSource,
    httpClient: org.readium.r2.shared.util.http.HttpClient? = null,
    ttsImageSettings: EpubTtsImageSettings? = null,
    allowPublisherScripts: Boolean = false,
    onPublisherScriptsBlocked: (() -> Unit)? = null
): ReadiumEpubOpenResult = withContext(Dispatchers.IO) {
    when (source) {
        is EpubReaderSource.Local -> openReadiumEpub(
            context = context,
            file = source.file,
            ttsImageSettings = ttsImageSettings,
            allowPublisherScripts = allowPublisherScripts,
            onPublisherScriptsBlocked = onPublisherScriptsBlocked
        )
        is EpubReaderSource.Remote -> {
            val url = AbsoluteUrl(source.url)
                ?: return@withContext ReadiumEpubOpenResult.Error(
                    context.getString(R.string.epub_open_error_read_failed)
                )
            val appContext = context.applicationContext
            val client = httpClient ?: com.vangeaux.lagrange.provider
                .resolveActiveProviderAuthenticatedMediaModule(appContext)
                .let { media ->
                    AuthenticatedReadiumHttpClient(
                        delegate = RedirectDisabledReadiumHttpClient(),
                        headersProvider = { requestUrl -> media.requestHeaders(requestUrl.toString()) },
                        recoverAuthentication = media::recoverAuthentication
                    )
                }
            val assetRetriever = AssetRetriever(appContext.contentResolver, client)
            val asset = assetRetriever.retrieve(url, MediaType.EPUB).getOrNull()
                ?: return@withContext ReadiumEpubOpenResult.Error(
                    context.getString(R.string.epub_open_error_read_failed)
                )
            openReadiumEpubAsset(
                context = context,
                asset = asset,
                assetRetriever = assetRetriever,
                httpClient = client,
                ttsImageSettings = ttsImageSettings,
                allowPublisherScripts = allowPublisherScripts,
                onPublisherScriptsBlocked = onPublisherScriptsBlocked
            )
        }
    }
}

internal suspend fun openReadiumEpub(
    context: Context,
    file: File,
    ttsImageSettings: EpubTtsImageSettings? = null,
    allowPublisherScripts: Boolean = false,
    onPublisherScriptsBlocked: (() -> Unit)? = null
): ReadiumEpubOpenResult = withContext(Dispatchers.IO) {
    if (!file.isFile || file.length() <= 0L) {
        return@withContext ReadiumEpubOpenResult.Error(
            context.getString(R.string.epub_open_error_file_unavailable)
        )
    }

    val appContext = context.applicationContext
    val httpClient = DefaultHttpClient()
    val assetRetriever = AssetRetriever(appContext.contentResolver, httpClient)
    val asset = assetRetriever.retrieve(file, MediaType.EPUB).getOrNull()
        ?: return@withContext ReadiumEpubOpenResult.Error(
            context.getString(R.string.epub_open_error_read_failed)
        )
    openReadiumEpubAsset(
        context = context,
        asset = asset,
        assetRetriever = assetRetriever,
        httpClient = httpClient,
        ttsImageSettings = ttsImageSettings,
        allowPublisherScripts = allowPublisherScripts,
        onPublisherScriptsBlocked = onPublisherScriptsBlocked
    )
}

private suspend fun openReadiumEpubAsset(
    context: Context,
    asset: org.readium.r2.shared.util.asset.Asset,
    assetRetriever: AssetRetriever,
    httpClient: org.readium.r2.shared.util.http.HttpClient,
    ttsImageSettings: EpubTtsImageSettings?,
    allowPublisherScripts: Boolean,
    onPublisherScriptsBlocked: (() -> Unit)?
): ReadiumEpubOpenResult = withContext(Dispatchers.IO) {
    val appContext = context.applicationContext
    val publicationParser = DefaultPublicationParser(
        context = appContext,
        httpClient = httpClient,
        assetRetriever = assetRetriever,
        pdfFactory = null
    )
    val publicationResult = PublicationOpener(publicationParser).open(
        asset = asset,
        allowUserInteraction = false,
        onCreatePublication = {
            val noticeSent = AtomicBoolean(false)
            container = epubDocumentSafeContainer(container, allowPublisherScripts) {
                if (!allowPublisherScripts) {
                    if (noticeSent.compareAndSet(false, true)) {
                        onPublisherScriptsBlocked?.invoke()
                    }
                }
            }
            ttsImageSettings?.let { imageSettings ->
                val currentFactory = servicesBuilder[ContentService::class]
                if (currentFactory !is EpubTtsImageContentServiceFactory) {
                    servicesBuilder[ContentService::class] = EpubTtsImageContentServiceFactory(
                        delegate = currentFactory,
                        settings = imageSettings
                    )
                }
            }
        }
    )
    val publication = publicationResult.getOrNull()
        ?: return@withContext ReadiumEpubOpenResult.Error(
            context.getString(R.string.epub_open_error_open_failed)
        )
    if (!publication.conformsTo(Publication.Profile.EPUB)) {
        publication.close()
        return@withContext ReadiumEpubOpenResult.Error(
            context.getString(R.string.epub_open_error_not_epub)
        )
    }
    ReadiumEpubOpenResult.Opened(publication)
}

internal fun readiumEpubReadingProgression(
    readingDirection: LibraryReadingDirection
): ReadiumReadingProgression {
    // LibraryReadingDirection controls physical tap navigation only. Keep EPUB
    // content/layout direction unchanged so Readium does not alter typography.
    return when (readingDirection) {
        LibraryReadingDirection.LEFT_TO_RIGHT,
        LibraryReadingDirection.RIGHT_TO_LEFT -> ReadiumReadingProgression.LTR
    }
}

@OptIn(ExperimentalReadiumApi::class)
internal fun readiumFontFamily(fontFamily: EpubReaderFontFamily): ReadiumFontFamily? = when (fontFamily) {
    EpubReaderFontFamily.PUBLISHER_DEFAULT -> null
    EpubReaderFontFamily.SYSTEM_SERIF -> ReadiumFontFamily.SERIF
    EpubReaderFontFamily.SYSTEM_SANS_SERIF -> ReadiumFontFamily.SANS_SERIF
    EpubReaderFontFamily.SYSTEM_MONOSPACE -> ReadiumFontFamily.MONOSPACE
    EpubReaderFontFamily.ACCESSIBLE_DFA -> ReadiumFontFamily.ACCESSIBLE_DFA
    EpubReaderFontFamily.OPEN_DYSLEXIC -> ReadiumFontFamily.OPEN_DYSLEXIC
    EpubReaderFontFamily.CUSTOM -> null
}

/**
 * Base unit of the Readium page gutter in a spread. Readium pads every column with
 * `pageGutter * pageMargins`, so with a 1px base `pageMargins` is the page margin in CSS px and can
 * follow the reader margin setting live, without recreating the navigator.
 */
internal const val EPUB_SPREAD_PAGE_GUTTER_UNIT_CSS_PX = 1.0

/** Smallest margin on each side of a spread page so the two pages' text never touches. */
internal const val EPUB_SPREAD_MIN_PAGE_MARGIN_CSS_PX = 12.0

/**
 * Margin on each side of each spread page, in CSS px (= dp). It is the same size the left/right
 * margin setting gives a single page on this window, so changing margins changes all four page
 * edges equally and both pages stay symmetric around the fold. It is capped at an eighth of the
 * window, so each page keeps at least half its width for text, as a single page does at 100%.
 */
internal fun epubSpreadPageMarginCssPx(windowWidthDp: Int, leftPercent: Float, rightPercent: Float): Double {
    val mean = (leftPercent.coerceIn(0f, 100f) + rightPercent.coerceIn(0f, 100f)) / 2f
    val width = windowWidthDp.coerceAtLeast(0)
    return maxOf(minOf(width * mean / 400.0, width / 8.0), EPUB_SPREAD_MIN_PAGE_MARGIN_CSS_PX)
}

internal fun epubSpreadActive(twoPageSpread: Boolean, layoutMode: ReaderLayoutMode): Boolean =
    twoPageSpread && layoutMode == ReaderLayoutMode.PAGINATED

/**
 * ReadiumCSS only honours a two-column request above a 60em viewport. Inline Readium CSS
 * properties take precedence over that media query, so spreads also work on unfolded phones whose
 * inner display is narrower than 960 CSS px. Column gap stays zero to keep Readium's
 * viewport-width pagination exact; the gap between pages comes from the per-column page gutter.
 */
@OptIn(ExperimentalReadiumApi::class)
internal fun epubSpreadRsProperties(twoPageSpread: Boolean): RsProperties = if (twoPageSpread) {
    RsProperties(
        colCount = ReadiumCssColCount.TWO,
        pageGutter = ReadiumCssLength.Px(EPUB_SPREAD_PAGE_GUTTER_UNIT_CSS_PX),
        overrides = mapOf("--RS__colWidth" to "auto")
    )
} else {
    RsProperties()
}

/**
 * Left/right reader container padding percentages. A reflowable spread moves the horizontal margins
 * into each Readium column (see [epubSpreadPageMarginCssPx]) so both pages get the same margin on
 * both sides. Fixed-layout spreads are laid out by Readium itself and keep the container margins.
 */
internal fun epubHorizontalPaddingPercents(
    left: Float,
    right: Float,
    twoPageSpread: Boolean,
    fixedLayout: Boolean = false
): Pair<Float, Float> {
    if (twoPageSpread && !fixedLayout) return 0f to 0f
    return left.coerceIn(0f, 100f) to right.coerceIn(0f, 100f)
}

internal fun readiumEpubLineHeight(lineSpacing: Float): Double = lineSpacing
    .coerceIn(DEFAULT_EPUB_LINE_SPACING, MAX_EPUB_LINE_SPACING)
    .toDouble()

internal fun readiumEpubTextAlign(alignment: EpubTextAlignment): ReadiumTextAlign = when (alignment) {
    // START follows the text direction, so right-to-left books stay aligned to their own edge.
    EpubTextAlignment.START -> ReadiumTextAlign.START
    EpubTextAlignment.JUSTIFY -> ReadiumTextAlign.JUSTIFY
}

/** Base languages without system hyphenation patterns, or whose script changes Readium's layout (RTL, CJK). */
private val EPUB_NON_HYPHENATING_LANGUAGES = setOf(
    "ar", "he", "iw", "fa", "ur", "yi", "ji", "ps", "sd", "ckb", "dv", "ug", "zh", "ja", "ko"
)

/**
 * The browser hyphenates only text whose language is known. Books that declare no language get the
 * device language so hyphenation still works. It is applied only for languages that hyphenate,
 * because Readium also derives vertical text and right-to-left layout from the content language.
 */
internal fun epubFallbackContentLanguage(publicationLanguages: List<String>, deviceLocale: Locale): String? {
    if (publicationLanguages.any { it.isNotBlank() }) return null
    val base = deviceLocale.language.lowercase(Locale.ROOT)
    if (base.isBlank() || base == "und" || base in EPUB_NON_HYPHENATING_LANGUAGES) return null
    return deviceLocale.toLanguageTag()
}

internal fun readiumEpubWordSpacing(wordSpacing: Float): Double = wordSpacing
    .coerceIn(DEFAULT_EPUB_WORD_SPACING, MAX_EPUB_WORD_SPACING)
    .toDouble()

internal fun readiumEpubParagraphSpacing(paragraphSpacing: Float): Double = paragraphSpacing
    .coerceIn(DEFAULT_EPUB_PARAGRAPH_SPACING, MAX_EPUB_PARAGRAPH_SPACING)
    .toDouble()

@OptIn(ExperimentalReadiumApi::class)
internal fun readiumPreferences(
    theme: EpubReaderTheme,
    fontScale: Float,
    lineSpacing: Float = DEFAULT_EPUB_LINE_SPACING,
    readingDirection: LibraryReadingDirection = LibraryReadingDirection.LEFT_TO_RIGHT,
    layoutMode: ReaderLayoutMode = ReaderLayoutMode.PAGINATED,
    fontFamily: EpubReaderFontFamily = EpubReaderFontFamily.PUBLISHER_DEFAULT,
    wordSpacing: Float = DEFAULT_EPUB_WORD_SPACING,
    twoPageSpread: Boolean = false,
    spreadPageMarginCssPx: Double = EPUB_SPREAD_MIN_PAGE_MARGIN_CSS_PX,
    textAlignment: EpubTextAlignment = EpubTextAlignment.START,
    hyphenation: EpubHyphenation = EpubHyphenation.AUTO,
    fallbackLanguage: String? = null,
    customBackgroundColor: Int? = null,
    customTextColor: Int? = null,
    backgroundTheme: EpubReaderTheme = theme,
    useCustomBackground: Boolean = customBackgroundColor != null,
    useCustomTextColor: Boolean = customTextColor != null,
    systemDarkMode: Boolean? = null,
    paragraphSpacing: Float = DEFAULT_EPUB_PARAGRAPH_SPACING
): EpubPreferences {
    val activeCustomBackground = customBackgroundColor.takeIf { useCustomBackground }
    val effectiveTheme = activeCustomBackground?.let(::customReaderBackgroundReadiumTheme) ?: backgroundTheme
    val effectiveBackground = activeCustomBackground ?: backgroundTheme.backgroundColor
    val defaultTextColor = defaultReaderTextColor(
        customBackgroundActive = activeCustomBackground != null,
        presetTextColor = cssHexColorInt(backgroundTheme.foregroundCss),
        systemDarkMode = systemDarkMode
    )
    val effectiveTextColor = readerTextColor(
        customTextColor = customTextColor,
        useCustomTextColor = useCustomTextColor,
        defaultTextColor = defaultTextColor
    )
    return EpubPreferences(
        backgroundColor = ReadiumColor(effectiveBackground),
        textColor = ReadiumColor(effectiveTextColor),
        theme = when (effectiveTheme) {
            EpubReaderTheme.Light, EpubReaderTheme.Fern, EpubReaderTheme.Arctic -> ReadiumTheme.LIGHT
            EpubReaderTheme.Sepia, EpubReaderTheme.DarkerSepia -> ReadiumTheme.SEPIA
            EpubReaderTheme.Dark,
            EpubReaderTheme.Midnight,
            EpubReaderTheme.AmberNight,
            EpubReaderTheme.DarkMoss,
            EpubReaderTheme.OledBlack -> ReadiumTheme.DARK
        },
        fontSize = fontScale.coerceIn(MIN_EPUB_FONT_SCALE, MAX_EPUB_FONT_SCALE).toDouble(),
        lineHeight = readiumEpubLineHeight(lineSpacing),
        wordSpacing = readiumEpubWordSpacing(wordSpacing),
        paragraphSpacing = readiumEpubParagraphSpacing(paragraphSpacing),
        textAlign = readiumEpubTextAlign(textAlignment),
        hyphens = epubHyphenationActive(textAlignment, hyphenation),
        language = fallbackLanguage?.let(::ReadiumLanguage),
        fontFamily = readiumFontFamily(fontFamily),
        readingProgression = readiumEpubReadingProgression(readingDirection),
        // Spreads give each column its own margin (in units of the 1px spread page gutter).
        pageMargins = if (epubSpreadActive(twoPageSpread, layoutMode)) {
            spreadPageMarginCssPx.coerceAtLeast(EPUB_SPREAD_MIN_PAGE_MARGIN_CSS_PX) / EPUB_SPREAD_PAGE_GUTTER_UNIT_CSS_PX
        } else 0.0,
        columnCount = if (epubSpreadActive(twoPageSpread, layoutMode)) ColumnCount.TWO else ColumnCount.ONE,
        // Fixed-layout only. Readium 3.x treats Spread.AUTO as single page, so it must be explicit.
        spread = if (epubSpreadActive(twoPageSpread, layoutMode)) Spread.ALWAYS else Spread.NEVER,
        scroll = layoutMode == ReaderLayoutMode.CONTINUOUS,
        // Readium only applies lineHeight and the other user CSS overrides when
        // publisher styles are disabled.
        publisherStyles = false
    )
}

internal fun cssHexColorInt(value: String): Int {
    val hex = value.removePrefix("#")
    require(hex.length == 6) { "Expected a six-digit CSS color" }
    return (0xFF000000L or hex.toLong(16)).toInt()
}

internal fun readiumOverallPercent(
    @Suppress("UNUSED_PARAMETER")
    totalProgression: Double?,
    resourceProgression: Double?,
    chapterIndex: Int,
    chapterCount: Int,
    overallPosition: EpubOverallPosition? = null,
    renderedPagePosition: EpubOverallPosition? = null,
    navigatorAtEnd: Boolean = false
): Float {
    val safeChapterCount = chapterCount.coerceAtLeast(1)
    val safeChapterIndex = chapterIndex.coerceIn(0, safeChapterCount - 1)
    val safeResourceProgression = resourceProgression
        ?.takeIf { it.isFinite() && it in 0.0..1.0 }
    val semanticEnd = navigatorAtEnd ||
        (safeChapterIndex == safeChapterCount - 1 &&
            (safeResourceProgression ?: 0.0) >= 1.0 - EPUB_END_EPSILON)
    if (semanticEnd) return 100f
    renderedPagePosition?.takeIf { it.count > 0 && it.number in 1..it.count }?.let { overall ->
        if (overall.count == 1) return 0f
        return ((overall.number - 1).toDouble() / (overall.count - 1).toDouble() * 100.0)
            .toFloat()
            .coerceIn(0f, Math.nextDown(100f))
    }
    overallPosition?.takeIf { it.count > 0 && it.number in 1..it.count }?.let { overall ->
        // A generated N/N position starts the final content chunk. It is not proof that the
        // publication was finished, so this fallback deliberately remains below 100 percent.
        return ((overall.number - 1).toDouble() / overall.count.toDouble() * 100.0).toFloat()
    }
    return (((safeChapterIndex + (safeResourceProgression ?: 0.0)) / safeChapterCount) * 100.0)
        .toFloat()
        .coerceIn(0f, Math.nextDown(100f))
}

/** Renderers lay a book out differently, so smaller percent differences are drift, not newer reading. */
internal const val SERVER_PROGRESS_MIN_DIFFERENCE_PERCENT = 2f

/**
 * A server value this close to what this device last reported is this device's own write. The
 * server may round or truncate what it stores, so this is wider than a float comparison.
 */
internal const val OWN_REPORT_TOLERANCE_PERCENT = 1f

/**
 * Whether progress recorded on the server should replace the exact locator saved here.
 *
 * Only progress ahead of the locator is followed, as when a book is reopened elsewhere in the app:
 * a position that merely moved back, or a reset written by another client, never pulls this device
 * backwards. Server progress that matches what this device last reported is its own write and
 * leaves the locator alone. A lead within [SERVER_PROGRESS_MIN_DIFFERENCE_PERCENT] is renderer
 * drift, not reading.
 */
internal fun shouldPreferServerProgress(
    serverPercent: Float?,
    lastReportedPercent: Float?,
    locatorPercent: Float?,
    preferServerProgress: Boolean = true
): Boolean {
    if (!preferServerProgress || serverPercent == null || locatorPercent == null) return false
    if (lastReportedPercent != null &&
        abs(serverPercent - lastReportedPercent) <= OWN_REPORT_TOLERANCE_PERCENT
    ) {
        return false
    }
    return serverPercent - locatorPercent > SERVER_PROGRESS_MIN_DIFFERENCE_PERCENT
}

/**
 * Tracks when the narration position stored on this device, replaced by newer server progress, can
 * be dropped. That waits until the reader has moved to the server position and the narration service
 * is connected, so narration of this book that is already running keeps its position. The service
 * binds asynchronously, so either can happen first. A pending cleanup is carried across activity
 * recreation through [isPending], since the recreated reader no longer sees the server progress.
 */
internal class StaleNarrationPositionCleanup {
    private var resumedFromServer = false
    private var readerOnServerPosition = false

    val isPending: Boolean get() = resumedFromServer

    fun serverProgressWon() {
        resumedFromServer = true
        readerOnServerPosition = false
    }

    fun readerMoved() {
        if (resumedFromServer) readerOnServerPosition = true
    }

    /** Whether to drop the stored narration position now; decided once per server resume. */
    fun shouldDrop(serviceConnected: Boolean, narrationActive: () -> Boolean): Boolean {
        if (!resumedFromServer || !readerOnServerPosition || !serviceConnected) return false
        resumedFromServer = false
        readerOnServerPosition = false
        return !narrationActive()
    }
}

/**
 * Overall progression (0..1) for a position inside one resource, read from the book's own positions
 * in that resource rather than assuming equal chapter lengths. Locators written by narration or
 * annotations lack a total progression and need this. Each candidate is (resource progression,
 * total progression).
 */
internal fun progressionFromPositions(
    resourceProgression: Double?,
    resourcePositions: List<Pair<Double?, Double?>>
): Double? {
    val index = selectReadiumPositionIndex(
        targetProgression = resourceProgression ?: 0.0,
        totalProgressions = resourcePositions.map { it.first }
    ) ?: return null
    return resourcePositions[index].second
}

internal fun isRenderedEpubPublicationEnd(
    layoutMode: ReaderLayoutMode,
    pageIndex: Int,
    pageCount: Int,
    chapterIndex: Int,
    chapterCount: Int
): Boolean = layoutMode == ReaderLayoutMode.PAGINATED &&
    pageCount > 0 &&
    pageIndex == pageCount - 1 &&
    chapterCount > 0 &&
    chapterIndex == chapterCount - 1

internal fun shouldCancelFinishedEpubSwipe(
    layoutMode: ReaderLayoutMode,
    horizontalOffset: Float,
    pagingTouchSlop: Int,
    pageIndex: Int,
    pageCount: Int,
    chapterIndex: Int,
    chapterCount: Int
): Boolean {
    if (layoutMode != ReaderLayoutMode.PAGINATED) return false
    if (abs(horizontalOffset) <= pagingTouchSlop.coerceAtLeast(0)) return true
    val atPublicationStart = chapterIndex == 0 && pageIndex == 0
    val atPublicationEnd = pageCount > 0 && pageIndex == pageCount - 1 &&
        chapterCount > 0 && chapterIndex == chapterCount - 1
    // EPUB layout progression remains LTR in this app. A positive drag asks for the previous
    // rendered page and a negative drag asks for the next one.
    return (horizontalOffset > 0f && atPublicationStart) ||
        (horizontalOffset < 0f && atPublicationEnd)
}

internal fun sameEpubRenderedLocation(
    left: EpubCanonicalPosition?,
    right: EpubCanonicalPosition
): Boolean {
    left ?: return false
    val leftHref = normalizedLocalEpubResourcePath(left.href) ?: return false
    val rightHref = normalizedLocalEpubResourcePath(right.href) ?: return false
    if (leftHref != rightHref) return false
    val leftProgression = left.resourceProgression ?: return false
    val rightProgression = right.resourceProgression ?: return false
    return leftProgression.isFinite() && rightProgression.isFinite() &&
        kotlin.math.abs(leftProgression - rightProgression) <= EPUB_END_EPSILON
}

internal fun sameEpubSemanticAnchor(
    left: EpubCanonicalPosition?,
    right: EpubCanonicalPosition
): Boolean {
    left ?: return false
    val leftHref = normalizedLocalEpubResourcePath(left.href) ?: return false
    val rightHref = normalizedLocalEpubResourcePath(right.href) ?: return false
    if (leftHref != rightHref) return false
    val leftContentPosition = left.contentPosition
    val rightContentPosition = right.contentPosition
    val leftTotalProgression = left.totalProgression
    val rightTotalProgression = right.totalProgression
    return if (
        leftContentPosition != null &&
        rightContentPosition != null &&
        leftTotalProgression?.isFinite() == true &&
        rightTotalProgression?.isFinite() == true
    ) {
        leftContentPosition == rightContentPosition &&
            kotlin.math.abs(leftTotalProgression - rightTotalProgression) <= EPUB_END_EPSILON
    } else {
        sameEpubRenderedLocation(left, right)
    }
}

internal fun shouldRestoreLegacyEpubLocator(
    hasCanonicalIdentity: Boolean,
    staleSavedStateRejected: Boolean
): Boolean = !hasCanonicalIdentity && !staleSavedStateRejected

internal fun shouldRunEpubRendererProbe(
    lifecycleStarted: Boolean,
    deviceInteractive: Boolean
): Boolean = lifecycleStarted && deviceInteractive

internal fun shouldApplyEpubPagination(
    validPagination: Boolean,
    visualLocatorAccepted: Boolean
): Boolean = validPagination && visualLocatorAccepted

internal fun shouldConfirmEpubProgressDisplay(
    layoutMode: ReaderLayoutMode,
    paginationApplied: Boolean,
    visualLocatorApplied: Boolean
): Boolean = paginationApplied || (layoutMode != ReaderLayoutMode.PAGINATED && visualLocatorApplied)

internal fun shouldApplyEpubLocatorSeparately(
    layoutMode: ReaderLayoutMode,
    hasLocator: Boolean,
    paginationApplied: Boolean,
    paginationMatchesLocator: Boolean
): Boolean = hasLocator &&
    layoutMode != ReaderLayoutMode.PAGINATED &&
    (!paginationApplied || !paginationMatchesLocator)

/**
 * Keeps paginated renderer recovery separate from reading activity. Readium can reflow and
 * re-emit a different page count or resource progression after STOP/START without the reader
 * moving. Canonical progress remains protected until an app- or navigator-owned movement is
 * requested and a matching visual update arrives.
 */
internal class EpubPassiveRecoveryGuard {
    private sealed interface ExpectedMovement {
        data class PageOrChapter(val inputFinished: Boolean = false) : ExpectedMovement
        data class SemanticTarget(val target: EpubCanonicalPosition) : ExpectedMovement
    }

    private var preservedPosition: EpubReaderPosition? = null
    private var preservedCanonicalPosition: EpubCanonicalPosition? = null
    private var expectedMovement: ExpectedMovement? = null
    private var expectedMovementUntilMillis = Long.MIN_VALUE

    val positionToPreserve: EpubReaderPosition?
        get() = preservedPosition

    val isProtectingCanonicalProgress: Boolean
        get() = preservedPosition != null

    fun isMovementExpected(nowMillis: Long = 0L): Boolean {
        if (nowMillis > expectedMovementUntilMillis) cancelExpectedMovement()
        return expectedMovement != null
    }

    fun begin(position: EpubReaderPosition?) {
        val canonical = position?.toEpubCanonicalPosition()
        preservedPosition = position?.takeIf {
            it.updatedAtMillis > 0L && canonical != null
        }
        preservedCanonicalPosition = canonical.takeIf { preservedPosition != null }
        expectedMovement = null
        expectedMovementUntilMillis = Long.MIN_VALUE
    }

    fun expectPageOrChapterMovement(untilMillis: Long = Long.MAX_VALUE) {
        if (preservedPosition != null) {
            expectedMovement = ExpectedMovement.PageOrChapter()
            expectedMovementUntilMillis = untilMillis
        }
    }

    fun finishPageOrChapterMovement() {
        val movement = expectedMovement as? ExpectedMovement.PageOrChapter ?: return
        expectedMovement = movement.copy(inputFinished = true)
    }

    fun expectSemanticMovement(
        target: EpubCanonicalPosition,
        untilMillis: Long = Long.MAX_VALUE
    ) {
        if (preservedPosition != null) {
            expectedMovement = ExpectedMovement.SemanticTarget(target)
            expectedMovementUntilMillis = untilMillis
        }
    }

    fun cancelExpectedMovement() {
        expectedMovement = null
        expectedMovementUntilMillis = Long.MIN_VALUE
    }

    fun shouldCommitVisualUpdate(
        chapterIndex: Int,
        pageIndex: Int,
        candidate: EpubCanonicalPosition,
        nowMillis: Long = 0L
    ): Boolean {
        val preserved = preservedPosition ?: return true
        if (nowMillis > expectedMovementUntilMillis) {
            cancelExpectedMovement()
            return false
        }
        return when (val expected = expectedMovement) {
            null -> false
            is ExpectedMovement.PageOrChapter -> {
                val moved = chapterIndex != preserved.chapterIndex || pageIndex != preserved.pageIndex
                if (!moved && expected.inputFinished) cancelExpectedMovement()
                moved
            }
            is ExpectedMovement.SemanticTarget -> {
                val target = expected.target
                val targetHref = normalizedLocalEpubResourcePath(target.href)
                val candidateHref = normalizedLocalEpubResourcePath(candidate.href)
                val pageMoved = chapterIndex != preserved.chapterIndex || pageIndex != preserved.pageIndex
                val targetReached = targetHref != null && targetHref == candidateHref && when {
                    pageMoved && target.resourceProgression == null -> true
                    pageMoved -> sameEpubSemanticAnchor(target, candidate)
                    else -> sameEpubRenderedLocation(target, candidate)
                }
                targetReached && !sameEpubRenderedLocation(preservedCanonicalPosition, candidate)
            }
        }
    }

    fun committed(positionToProtect: EpubReaderPosition? = null) = begin(positionToProtect)
}

internal fun EpubReaderPosition.toEpubCanonicalPosition(): EpubCanonicalPosition? {
    val json = locatorJson?.let(::boundedReaderLocatorJson) ?: return null
    return runCatching {
        val root = JSONObject(json)
        val locations = root.optJSONObject("locations") ?: JSONObject()
        EpubCanonicalPosition(
            href = root.optString("href"),
            totalProgression = locations.optDouble("totalProgression", Double.NaN)
                .takeIf(Double::isFinite),
            resourceProgression = locations.optDouble("progression", Double.NaN)
                .takeIf(Double::isFinite),
            contentPosition = locations.optInt("position", Int.MIN_VALUE)
                .takeUnless { it == Int.MIN_VALUE }
        ).takeIf { normalizedLocalEpubResourcePath(it.href) != null }
    }.getOrNull()
}

internal fun epubPositionMatchesOpeningLocator(
    position: EpubReaderPosition?,
    openingLocator: Locator
): Boolean = epubPositionMatchesOpeningPosition(position, openingLocator.toEpubCanonicalPosition())

internal fun epubPositionMatchesOpeningPosition(
    position: EpubReaderPosition?,
    openingPosition: EpubCanonicalPosition
): Boolean {
    val stored = position?.toEpubCanonicalPosition() ?: return false
    return sameEpubRenderedLocation(stored, openingPosition)
}

internal fun epubPositionToPreserveBeforeRendererConfirmation(
    passiveRecoveryPosition: EpubReaderPosition? = null,
    validatedDisplayPosition: EpubReaderPosition?,
    pendingClaimedPosition: EpubReaderPosition?
): EpubReaderPosition? = passiveRecoveryPosition ?: validatedDisplayPosition ?: pendingClaimedPosition

internal fun epubProgressPercentForSavedState(
    preservedPosition: EpubReaderPosition?,
    currentPercent: Float
): Float = if (preservedPosition != null) {
    preservedPosition.progressPercent ?: Float.NaN
} else {
    currentPercent
}

/**
 * Restores only the footer's last confirmed display state while a recreated renderer starts.
 * The returned value is never used as a new locator, writer snapshot, or reading-session event.
 */
internal fun restoredEpubDisplayProgress(
    position: EpubReaderPosition?,
    openingLocator: Locator,
    openingChapterIndex: Int,
    chapterCount: Int,
    layoutMode: ReaderLayoutMode,
    renderedLayoutKey: String?
): EpubReaderProgressStatus? = restoredEpubDisplayProgress(
    position = position,
    savedPosition = position?.locatorJson
        ?.let(::boundedReaderLocatorJson)
        ?.let { json -> runCatching { Locator.fromJSON(JSONObject(json)) }.getOrNull() }
        ?.toEpubCanonicalPosition(),
    openingPosition = openingLocator.toEpubCanonicalPosition(),
    openingChapterIndex = openingChapterIndex,
    chapterCount = chapterCount,
    layoutMode = layoutMode,
    renderedLayoutKey = renderedLayoutKey
)

internal fun restoredEpubDisplayProgress(
    position: EpubReaderPosition?,
    savedPosition: EpubCanonicalPosition?,
    openingPosition: EpubCanonicalPosition,
    openingChapterIndex: Int,
    chapterCount: Int,
    layoutMode: ReaderLayoutMode,
    renderedLayoutKey: String?
): EpubReaderProgressStatus? {
    position ?: return null
    if (position.updatedAtMillis <= 0L || chapterCount <= 0) return null
    if (position.chapterIndex !in 0 until chapterCount) return null
    if (position.chapterIndex != openingChapterIndex) return null
    if (position.pageCount <= 0 || position.pageIndex !in 0 until position.pageCount) return null
    val percent = position.progressPercent
        ?.takeIf { it.isFinite() && it in 0f..100f }
        ?: return null
    if (position.locatorJson == null || !sameEpubRenderedLocation(savedPosition, openingPosition)) return null
    if (
        layoutMode == ReaderLayoutMode.PAGINATED &&
        (renderedLayoutKey == null || position.renderedPageLayoutKey != renderedLayoutKey)
    ) return null
    val renderedOverall = renderedLayoutKey?.let { layoutKey ->
        position.renderedPageLayoutKey
            ?.takeIf { it == layoutKey }
            ?.let { storedLayoutKey -> EpubRenderedPageLedger(storedLayoutKey, position.renderedPageCounts) }
            ?.let { ledger ->
                renderedEpubOverallPosition(
                    ledger = ledger,
                    layoutKey = layoutKey,
                    readingOrderCount = chapterCount,
                    chapterIndex = position.chapterIndex,
                    pageIndex = position.pageIndex,
                    pageCount = position.pageCount
                )
            }
    }
    return epubReaderProgressStatus(
        chapterIndex = position.chapterIndex,
        chapterCount = chapterCount,
        pageIndex = position.pageIndex,
        pageCount = position.pageCount,
        completionPercent = percent,
        overallPositionNumber = renderedOverall?.number,
        overallPositionCount = renderedOverall?.count,
        layoutMode = layoutMode
    )
}

internal fun passiveEpubDisplayProgress(
    position: EpubReaderPosition?,
    chapterIndex: Int,
    chapterCount: Int,
    pageIndex: Int,
    pageCount: Int,
    renderedOverallPosition: EpubOverallPosition?,
    layoutMode: ReaderLayoutMode,
    chapterTitle: String? = null
): EpubReaderProgressStatus? {
    val percent = position?.progressPercent
        ?.takeIf { it.isFinite() && it in 0f..100f }
        ?: return null
    if (chapterCount <= 0 || chapterIndex !in 0 until chapterCount) return null
    if (pageCount <= 0 || pageIndex !in 0 until pageCount) return null
    return epubReaderProgressStatus(
        chapterIndex = chapterIndex,
        chapterCount = chapterCount,
        pageIndex = pageIndex,
        pageCount = pageCount,
        completionPercent = percent,
        overallPositionNumber = renderedOverallPosition?.number,
        overallPositionCount = renderedOverallPosition?.count,
        layoutMode = layoutMode,
        chapterTitle = chapterTitle
    )
}

internal fun selectReadiumPositionIndex(
    targetProgression: Double?,
    totalProgressions: List<Double?>
): Int? {
    val target = targetProgression?.takeIf { it.isFinite() }?.coerceIn(0.0, 1.0) ?: return null
    if (totalProgressions.isEmpty()) return null
    val values = totalProgressions.map { progression ->
        progression?.takeIf { it.isFinite() && it in 0.0..1.0 } ?: return null
    }
    if (values.zipWithNext().any { (left, right) -> right < left }) return null
    return selectReadiumPositionIndex(target, values.toDoubleArray(), values.indices)
}

internal fun selectReadiumPositionIndex(
    targetProgression: Double?,
    progressions: DoubleArray,
    range: IntRange = progressions.indices
): Int? {
    val target = targetProgression?.takeIf { it.isFinite() && it in 0.0..1.0 } ?: return null
    if (progressions.isEmpty() || range.isEmpty() || range.first < 0 || range.last >= progressions.size) {
        return null
    }
    var low = range.first
    var high = range.last + 1
    while (low < high) {
        val middle = (low + high) ushr 1
        if (progressions[middle] <= target) low = middle + 1 else high = middle
    }
    return (low - 1).coerceAtLeast(range.first)
}

internal fun selectCanonicalEpubPositionIndex(
    progressPercent: Float?,
    index: EpubContentPositionIndex?
): Int? = selectCanonicalEpubPositionIndex(progressPercent, index?.canonical)

internal fun selectCanonicalEpubPositionIndex(
    progressPercent: Float?,
    index: EpubCanonicalPositionIndex?
): Int? {
    val positionCount = index?.positions?.size?.takeIf { it > 0 } ?: return null
    val percent = progressPercent
        ?.takeIf(Float::isFinite)
        ?.coerceIn(0f, 100f)
        ?: return null
    if (percent >= 100f) return positionCount - 1
    val scaled = percent.toDouble() / 100.0 * positionCount.toDouble()
    // Canonical percentages are serialized as Float. Snap values within one Float ULP of an
    // ordinal boundary before flooring so every saved (N - 1) / count value round-trips.
    val nearest = kotlin.math.round(scaled)
    val roundTripTolerance = Math.ulp(percent).toDouble() * positionCount.toDouble() / 100.0 + 1e-12
    val ordinal = if (kotlin.math.abs(scaled - nearest) <= roundTripTolerance) {
        nearest.toInt()
    } else {
        kotlin.math.floor(scaled).toInt()
    }
    return ordinal.coerceIn(0, positionCount - 1)
}

internal class LatestEpubPositionWriter<T>(
    private val scope: CoroutineScope,
    private val onIdleLockedForTest: () -> Unit = {},
    private val write: suspend (sequence: Long, snapshot: T) -> Boolean
) {
    private data class Pending<T>(val sequence: Long, val snapshot: T)

    private val lock = Any()
    private var highestSubmittedSequence = Long.MIN_VALUE
    private var pending: Pending<T>? = null
    private var worker: Deferred<Boolean>? = null
    private var lastResult = true

    fun submit(sequence: Long, snapshot: T) {
        synchronized(lock) {
            if (sequence <= highestSubmittedSequence) return
            highestSubmittedSequence = sequence
            pending = Pending(sequence, snapshot)
            if (worker == null) {
                worker = scope.async(start = CoroutineStart.LAZY) { drain() }.also { it.start() }
            }
        }
    }

    suspend fun flush(): Boolean {
        var successful = true
        while (true) {
            val active = synchronized(lock) { worker } ?: return successful && lastResult
            successful = active.await() && successful
        }
    }

    private suspend fun drain(): Boolean {
        var successful = true
        while (true) {
            val next = synchronized(lock) {
                pending?.also { pending = null } ?: run {
                    onIdleLockedForTest()
                    lastResult = successful
                    worker = null
                    null
                }
            }
            if (next == null) return successful
            successful = runCatching { write(next.sequence, next.snapshot) }
                .getOrDefault(false) && successful
        }
    }
}

internal suspend fun awaitEpubPositionCloseFlush(
    flush: suspend () -> Boolean
): Boolean = withContext(NonCancellable) { flush() }

internal data class ReadiumEpubProgressResult(
    val chapterIndex: Int,
    val pageIndex: Int,
    val pageCount: Int,
    val percent: Float?,
    val locatorJson: String?
)

internal fun epubProgressResultDuringRecovery(
    preservedPosition: EpubReaderPosition?,
    currentChapterIndex: Int,
    currentPageIndex: Int,
    currentPageCount: Int,
    currentPercent: Float,
    currentLocatorJson: String?
): ReadiumEpubProgressResult = if (preservedPosition != null) {
    ReadiumEpubProgressResult(
        chapterIndex = preservedPosition.chapterIndex,
        pageIndex = preservedPosition.pageIndex,
        pageCount = preservedPosition.pageCount,
        percent = preservedPosition.progressPercent,
        locatorJson = boundedReaderLocatorJson(preservedPosition.locatorJson)
    )
} else {
    ReadiumEpubProgressResult(
        chapterIndex = currentChapterIndex,
        pageIndex = currentPageIndex,
        pageCount = currentPageCount,
        percent = currentPercent,
        locatorJson = boundedReaderLocatorJson(currentLocatorJson)
    )
}

internal const val DEFAULT_HIGHLIGHT_COLOR = "yellow"
internal const val DEFAULT_HIGHLIGHT_STYLE = "highlight"
internal const val HIGHLIGHT_DECORATION_GROUP = "bookorbit-highlights"

internal fun EpubReaderProgressStatus.withLiveChapterMetadata(
    chapterNumber: Int,
    chapterCount: Int,
    chapterTitle: String?
): EpubReaderProgressStatus = copy(
    chapterNumber = chapterNumber,
    chapterCount = chapterCount,
    chapterTitle = chapterTitle
)

internal data class EpubNavigationChapter(
    val title: String,
    val link: Link,
    val spineIndex: Int
)

internal data class EpubNavigationChapterList(
    val chapters: List<EpubNavigationChapter>,
    val chapterPickerEnabled: Boolean
)

internal data class EpubNavigationTocEntry(
    val title: String?,
    val href: String
)

internal data class EpubNavigationChapterSpec(
    val tocIndex: Int,
    val title: String,
    val spineIndex: Int
)

internal fun shouldEnableEpubChapterPicker(validTocChapterCount: Int): Boolean = validTocChapterCount > 1

private fun chapterResourceHref(href: String): String = href.substringBefore('#')

internal fun navigationChapterIndexForSpine(
    spineIndex: Int,
    chapterSpineIndices: List<Int>
): Int {
    if (chapterSpineIndices.isEmpty()) return 0
    return chapterSpineIndices.indices
        .filter { chapterSpineIndices[it] <= spineIndex }
        .maxByOrNull { chapterSpineIndices[it] }
        ?: 0
}

/**
 * Maps navigation entries to reading-order resources. Anchors are ignored for matching but the
 * original TOC index is kept so the caller can navigate with the anchor-bearing link.
 */
internal fun epubNavigationChapterSpecs(
    tocEntries: List<EpubNavigationTocEntry>,
    readingOrderHrefs: List<String>,
    fallbackTitle: (Int) -> String
): List<EpubNavigationChapterSpec> {
    val normalizedReadingOrder = readingOrderHrefs.map(::chapterResourceHref)
    return tocEntries.mapIndexedNotNull { tocIndex, entry ->
        val spineIndex = normalizedReadingOrder.indexOf(chapterResourceHref(entry.href))
        if (spineIndex < 0) return@mapIndexedNotNull null
        val title = entry.title?.trim()?.takeIf { it.isNotBlank() }
            ?: fallbackTitle(spineIndex)
        EpubNavigationChapterSpec(tocIndex = tocIndex, title = title, spineIndex = spineIndex)
    }
}

/** Flattens the EPUB navigation tree and maps each entry to its reading-order resource. */
internal fun epubNavigationChapters(
    tableOfContents: List<Link>,
    readingOrder: List<Link>,
    fallbackTitle: (Int) -> String
): EpubNavigationChapterList {
    fun flatten(links: List<Link>): List<Link> {
        val result = mutableListOf<Link>()
        fun visit(items: List<Link>) {
            items.forEach { item ->
                result += item
                visit(item.children)
            }
        }
        visit(links)
        return result
    }
    val flatToc = flatten(tableOfContents)
    val specs = epubNavigationChapterSpecs(
        tocEntries = flatToc.map { EpubNavigationTocEntry(it.title, it.url().toString()) },
        readingOrderHrefs = readingOrder.map { it.url().toString() },
        fallbackTitle = fallbackTitle
    )
    val chapters = if (specs.isNotEmpty()) {
        specs.map { spec ->
            EpubNavigationChapter(
                title = spec.title,
                link = flatToc[spec.tocIndex],
                spineIndex = spec.spineIndex
            )
        }
    } else {
        readingOrder.mapIndexed { index, link ->
            val title = link.title?.trim()?.takeIf { it.isNotBlank() }
                ?: fallbackTitle(index)
            EpubNavigationChapter(title = title, link = link, spineIndex = index)
        }
    }
    return EpubNavigationChapterList(
        chapters = chapters,
        chapterPickerEnabled = shouldEnableEpubChapterPicker(specs.size)
    )
}

internal fun readiumEpubImageColorOverrideScript(): String = """
    (function() {
      const styleId = 'bookorbit-readium-epub-image-color-preservation';
      if (document.getElementById(styleId)) return 'already-installed';
      const style = document.createElement('style');
      style.id = styleId;
      style.textContent = `
        img, svg {
          filter: none !important;
          -webkit-filter: none !important;
          mix-blend-mode: normal !important;
        }
      `;
      document.head.appendChild(style);
      return 'installed';
    })();
""".trimIndent()

/**
 * Constrains large inline illustrations to one rendered page/column.
 *
 * Reflowable EPUB images are capped by Readium CSS, but on narrow windows an inline image can
 * still be laid out at its intrinsic pixel width and spill into the next column/page. The user
 * supplied an EPUB where a 1026px-wide image was split across two phone pages; this normalizes
 * only large media (icons/small inline images are left alone) after load/resize.
 */
internal fun readiumEpubImageLayoutScript(): String = """
    (function() {
      const flag = '__bookorbitImageLayoutInstalled';
      if (window[flag]) return 'already-installed';
      if (window.readium && window.readium.isFixedLayout) return 'fixed-layout';
      window[flag] = true;
      const footnoteStyleId = 'bookorbit-readium-epub-footnote-markers';
      if (!document.getElementById(footnoteStyleId)) {
        const footnoteStyle = document.createElement('style');
        footnoteStyle.id = footnoteStyleId;
        footnoteStyle.textContent = `
          sup img,
          img.zhangyue-footnote,
          img.duokan-footnote,
          a.duokan-footnote img,
          a.zhangyue-footnote img,
          img[zy-footnote] {
            display: inline !important;
            width: auto !important;
            height: 1.2em !important;
            max-width: 2em !important;
            max-height: 1.2em !important;
            vertical-align: baseline !important;
            margin: 0 !important;
            object-fit: contain !important;
          }
        `;
        document.head.appendChild(footnoteStyle);
      }
      const normalize = () => {
        const viewportWidth = document.documentElement.clientWidth || window.innerWidth;
        const columns = parseInt(window.getComputedStyle(document.documentElement).columnCount, 10) || 1;
        // Leave a small edge gap: a 1px overflow shows up as a stray vertical line at the page edge.
        const pageWidth = Math.floor(viewportWidth / columns) - 8;
        const pageHeight = Math.max(1, window.innerHeight * 0.95);
        if (!Number.isFinite(pageWidth) || pageWidth < 32 || !Number.isFinite(pageHeight)) return;
        document.querySelectorAll('img, svg').forEach((media) => {
          if (media.closest('sup, .zhangyue-footnote, .duokan-footnote, img[zy-footnote]')) return;
          if ((media.naturalWidth || 0) < 512 && (media.naturalHeight || 0) < 512) return;
          media.style.setProperty('display', 'block', 'important');
          media.style.setProperty('width', 'auto', 'important');
          media.style.setProperty('height', 'auto', 'important');
          media.style.setProperty('max-width', pageWidth + 'px', 'important');
          media.style.setProperty('max-height', pageHeight + 'px', 'important');
          media.style.setProperty('object-fit', 'contain', 'important');
          media.style.setProperty('margin-left', 'auto', 'important');
          media.style.setProperty('margin-right', 'auto', 'important');
        });
      };
      window.addEventListener('load', normalize);
      window.addEventListener('resize', normalize);
      document.addEventListener('load', normalize, true);
      requestAnimationFrame(normalize);
      window.setTimeout(normalize, 100);
      normalize();
      return 'installed';
    })();
""".trimIndent()

/** Readium passes the sanitized note HTML for EPUB noteref links as a FootnoteContext. */
@OptIn(ExperimentalReadiumApi::class)
internal fun isEpubFootnoteContext(context: HyperlinkNavigator.LinkContext?): Boolean =
    context is HyperlinkNavigator.FootnoteContext

@OptIn(ExperimentalReadiumApi::class)
internal fun epubFootnoteNoteContent(context: HyperlinkNavigator.LinkContext?): String? =
    (context as? HyperlinkNavigator.FootnoteContext)?.noteContent

private const val EPUB_IMAGE_GESTURE_ASSET = "epub-image-gesture.js"
private const val EPUB_IMAGE_GESTURE_PROBE_SCRIPT =
    "(function(){const k='__bookorbitImageGesture';const v=window[k]||null;window[k]=null;return v;})()"
private const val EPUB_IMAGE_LINK_PROBE_SCRIPT =
    "(function(){const k='__bookorbitImageLink';const v=window[k]||null;window[k]=null;return v;})()"
private const val EPUB_IMAGE_LINK_RESUME_SCRIPT =
    "window.__bookorbitResumeImageLinkClick && window.__bookorbitResumeImageLinkClick()"
private const val EPUB_IMAGE_LINK_CANCEL_SCRIPT =
    "window.__bookorbitCancelImageLinkClick && window.__bookorbitCancelImageLinkClick()"
internal const val EPUB_CONTINUOUS_CHAPTER_BOUNDARY_MARKER =
    "bookorbit-continuous-chapter-boundary"
private const val EPUB_CONTINUOUS_CHAPTER_BOUNDARY_PROBE_SCRIPT =
    "(function(){const k='__bookorbitContinuousChapterBoundary';const v=window[k]||null;window[k]=null;return v;})()"

internal const val CONTINUOUS_CHAPTER_PULL_THRESHOLD_PX = 160f
internal const val CONTINUOUS_CHAPTER_TRANSITION_MIN_DWELL_MILLIS = 75L


internal fun continuousScrollBlocksHorizontalSwipe(layoutMode: ReaderLayoutMode): Boolean =
    layoutMode == ReaderLayoutMode.CONTINUOUS

private class ContinuousScrollReaderContainer(context: Context) : FrameLayout(context) {
    var blockHorizontalSwipe = false
    private var horizontalGestureIntercepted = false
    private var downX = 0f
    private var downY = 0f
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                horizontalGestureIntercepted = false
                downX = event.x
                downY = event.y
            }
            MotionEvent.ACTION_MOVE -> {
                if (!horizontalGestureIntercepted && blockHorizontalSwipe) {
                    val deltaX = event.x - downX
                    val deltaY = event.y - downY
                    if (kotlin.math.abs(deltaX) > touchSlop && kotlin.math.abs(deltaX) > kotlin.math.abs(deltaY)) {
                        horizontalGestureIntercepted = true
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val intercepted = horizontalGestureIntercepted
                horizontalGestureIntercepted = false
                return intercepted
            }
        }
        return horizontalGestureIntercepted
    }
}

internal fun shouldCommitContinuousChapterTransition(progress: Float): Boolean = progress >= 1f
internal fun shouldCommitContinuousChapterTransition(
    progress: Float,
    armedDurationMillis: Long
): Boolean = progress >= 1f && armedDurationMillis >= CONTINUOUS_CHAPTER_TRANSITION_MIN_DWELL_MILLIS

internal fun epubContinuousChapterBoundaryGestureScript(): String = """
    (function() {
      const marker = '$EPUB_CONTINUOUS_CHAPTER_BOUNDARY_MARKER';
      const stateKey = '__bookorbitContinuousChapterBoundaryState';
      const eventKey = '__bookorbitContinuousChapterBoundary';
      const threshold = $CONTINUOUS_CHAPTER_PULL_THRESHOLD_PX;
      const state = window[stateKey] || { installed: false };
      state.enabled = true;
      if (state.installed) return marker;
      state.installed = true;
      state.active = false;
      state.startX = 0;
      state.startY = 0;
      state.pull = 0;
      state.direction = null;
      state.armedAt = null;

      window[stateKey] = state;
      const atBottom = () => {
        const root = document.scrollingElement || document.documentElement;
        return root.scrollTop + window.innerHeight >= root.scrollHeight - 2;
      };
      const atTop = () => {
        const root = document.scrollingElement || document.documentElement;
        return root.scrollTop <= 2;
      };
      const publish = (phase) => {
        const armedDurationMillis = state.armedAt === null
          ? 0
          : Math.max(0, performance.now() - state.armedAt);
        window[eventKey] = JSON.stringify({
          marker,
          phase,
          direction: state.direction,
          progress: Math.min(1, Math.max(0, state.pull / threshold)),
          pull: state.pull,
          armedDurationMillis
        });
      };
      document.addEventListener('touchstart', (event) => {
        if (!state.enabled) return;
        const touch = event.changedTouches && event.changedTouches[0];
        if (!touch) return;
        state.active = false;
        state.direction = null;
        state.startX = touch.clientX;
        state.startY = touch.clientY;
        state.pull = 0;
        state.armedAt = null;

      }, { passive: true });
      document.addEventListener('touchmove', (event) => {
        if (!state.enabled) return;
        const touch = event.changedTouches && event.changedTouches[0];
        if (!touch) return;
        const deltaX = touch.clientX - state.startX;
        const deltaY = touch.clientY - state.startY;
        if (Math.abs(deltaX) > 8 && Math.abs(deltaX) > Math.abs(deltaY)) {
          event.preventDefault();
          return;
        }
        const pull = state.startY - touch.clientY;
        const downwardPull = touch.clientY - state.startY;
        if (!state.active && pull > 8 && atBottom()) {
          state.active = true;
          state.direction = 'next';
        } else if (!state.active && downwardPull > 8 && atTop()) {
          state.active = true;
          state.direction = 'previous';
        }
        if (!state.active) return;
        const directedPull = state.direction === 'previous' ? downwardPull : pull;
        state.pull = Math.max(state.pull, directedPull);
        if (state.pull >= threshold && state.armedAt === null) state.armedAt = performance.now();
        publish('progress');
        event.preventDefault();
      }, { passive: false });
      document.addEventListener('touchend', () => {
        if (!state.enabled) return;
        if (!state.active) return;
        publish('release');
        state.active = false;
        state.direction = null;
        state.pull = 0;
        state.armedAt = null;

      }, { passive: true });
      document.addEventListener('touchcancel', () => {
        if (!state.enabled) return;
        if (!state.active) return;
        publish('cancel');
        state.active = false;
        state.direction = null;
        state.pull = 0;
        state.armedAt = null;

      }, { passive: true });
      return marker;
    })();
""".trimIndent()

internal fun epubCurrentDocumentInstallScript(
    gestureScript: String,
    oledText: Boolean = false,
    continuousScroll: Boolean? = null
): String = buildString {
    append(readiumEpubImageColorOverrideScript())
    append("\n")
    append(readiumEpubImageLayoutScript())
    append("\n")
    append(readiumEpubUnderlineColorOverrideScript())
    append("\n")
    append(if (oledText) readiumEpubOledTextStyleScript() else readiumEpubOledTextStyleRemovalScript())
    append("\n")
    append(gestureScript)
    if (continuousScroll == true) {
        append("\n")
        append(epubContinuousChapterBoundaryGestureScript())
    } else if (continuousScroll == false) {
        append("\nwindow.__bookorbitContinuousChapterBoundaryState && " +
            "(window.__bookorbitContinuousChapterBoundaryState.enabled = false);")
    }
}

internal suspend fun runEpubCurrentDocumentBridgeLoop(
    installScript: () -> String,
    evaluateJavascript: suspend (String) -> String?,
    onGesture: (String) -> Unit,
    onImageLinkClick: (String) -> Unit,
    onBoundaryGesture: ((String) -> Unit)? = null,
    pollIntervalMillis: Long = 16L,
    installIntervalMillis: Long = 250L
) {
    var lastInstallAt = Long.MIN_VALUE
    while (currentCoroutineContext().isActive) {
        val now = SystemClock.elapsedRealtime()
        if (lastInstallAt == Long.MIN_VALUE || now - lastInstallAt >= installIntervalMillis) {
            runCatching { evaluateJavascript(installScript()) }
            lastInstallAt = now
        }
        val event = runCatching {
            evaluateJavascript(EPUB_IMAGE_GESTURE_PROBE_SCRIPT)
                ?.let(::decodeJavascriptString)
        }.getOrNull()
        if (event != null) onGesture(event)
        val imageLinkEvent = runCatching {
            evaluateJavascript(EPUB_IMAGE_LINK_PROBE_SCRIPT)
                ?.let(::decodeJavascriptString)
        }.getOrNull()
        if (imageLinkEvent != null) onImageLinkClick(imageLinkEvent)
        val boundaryEvent = onBoundaryGesture?.let {
            runCatching {
                evaluateJavascript(EPUB_CONTINUOUS_CHAPTER_BOUNDARY_PROBE_SCRIPT)
                    ?.let(::decodeJavascriptString)
            }.getOrNull()
        }
        if (boundaryEvent != null) onBoundaryGesture(boundaryEvent)
        delay(pollIntervalMillis)
    }
}

@Composable
internal fun ContinuousChapterTransitionProgress(
    progress: Float,
    modifier: Modifier = Modifier
) {
    val progressDescription = stringResource(R.string.epub_continuous_chapter_loading)
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            modifier = Modifier
                .testTag("epub-continuous-chapter-progress")
                .semantics { contentDescription = progressDescription },
            color = androidx.compose.ui.graphics.Color.White
        )
    }
}

internal fun shouldOpenEpubImageViewer(gesture: String): Boolean = gesture == "long_press"

internal data class EpubPaletteColorChoice(
    val id: String,
    @StringRes val labelRes: Int,
    val color: Int
)

internal fun epubPaletteColors(): List<EpubPaletteColorChoice> = listOf(
    EpubPaletteColorChoice("black", R.string.epub_highlight_black, 0xFF000000.toInt()),
    EpubPaletteColorChoice("white", R.string.epub_highlight_white, 0xFFFFFFFF.toInt()),
    EpubPaletteColorChoice("red", R.string.epub_highlight_red, 0xFFF44336.toInt()),
    EpubPaletteColorChoice("orange", R.string.epub_highlight_orange, 0xFFFF9800.toInt()),
    EpubPaletteColorChoice("yellow", R.string.epub_highlight_yellow, 0xFFFFEB3B.toInt()),
    EpubPaletteColorChoice("lime", R.string.epub_highlight_lime, 0xFF76FF03.toInt()),
    EpubPaletteColorChoice("green", R.string.epub_highlight_green, 0xFF00C853.toInt()),
    EpubPaletteColorChoice("cyan", R.string.epub_highlight_cyan, 0xFF00BCD4.toInt()),
    EpubPaletteColorChoice("blue", R.string.epub_highlight_blue, 0xFF2196F3.toInt()),
    EpubPaletteColorChoice("purple", R.string.epub_highlight_purple, 0xFF9C27B0.toInt()),
    EpubPaletteColorChoice("pink", R.string.epub_highlight_pink, 0xFFE91E63.toInt())
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EpubColorSwatchPalette(
    colors: List<EpubPaletteColorChoice>,
    selectedId: String,
    onSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        colors.forEach { choice ->
            val isSelected = choice.id == selectedId
            val description = stringResource(choice.labelRes)
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(ComposeColor(choice.color))
                    .border(
                        width = if (isSelected) 3.dp else 1.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                        shape = CircleShape
                    )
                    .clickable(onClickLabel = description) { onSelected(choice.id) }
                    .semantics {
                        contentDescription = description
                        role = Role.RadioButton
                        selected = isSelected
                    }
                    .testTag("epub-color-swatch-${choice.id}")
            )
        }
    }
}

internal data class HighlightChoice(
    @StringRes val labelRes: Int,
    val color: String,
    val style: String,
    val previewColor: Int
)

internal fun epubHighlightChoices(): List<HighlightChoice> = listOf("highlight", "underline").flatMap { style ->
    epubPaletteColors().map { choice ->
        HighlightChoice(
            labelRes = choice.labelRes,
            color = choice.id,
            style = style,
            previewColor = choice.color
        )
    }
}

internal enum class EpubSelectionActionPresentation {
    ALWAYS,
    IF_ROOM,
    OVERFLOW
}

internal data class EpubSelectionAction(
    val label: String,
    val presentation: EpubSelectionActionPresentation = EpubSelectionActionPresentation.IF_ROOM
)

internal data class CapturedEpubSelection(
    val selection: Selection,
    val cfi: String?,
    val mediaOverlayTextFragment: String? = null,
    val ttsLocator: Locator? = null
)

internal fun locatorForTtsSelection(locator: Locator, cssSelector: String?): Locator {
    val selector = cssSelector?.takeIf { it.isNotBlank() } ?: return locator
    return locator.copyWithLocations(
        otherLocations = locator.locations.otherLocations + ("cssSelector" to selector)
    )
}

internal fun epubSelectionActions(
    highlightAvailable: Boolean = true,
    mediaOverlayAvailable: Boolean = false,
    textToSpeechAvailable: Boolean = false
): List<EpubSelectionAction> = buildList {
    add(EpubSelectionAction("Copy", EpubSelectionActionPresentation.ALWAYS))
    add(EpubSelectionAction("Web search", EpubSelectionActionPresentation.ALWAYS))
    add(EpubSelectionAction("Translate", EpubSelectionActionPresentation.ALWAYS))
    add(EpubSelectionAction("Create quote", EpubSelectionActionPresentation.ALWAYS))
    if (mediaOverlayAvailable) {
        add(EpubSelectionAction("Play narration", EpubSelectionActionPresentation.ALWAYS))
    }
    if (textToSpeechAvailable) {
        add(EpubSelectionAction("Listen from here", EpubSelectionActionPresentation.ALWAYS))
    }
    if (highlightAvailable) {
        add(EpubSelectionAction("Highlight", EpubSelectionActionPresentation.ALWAYS))
    }
}

internal data class EpubSelectionBounds(val left: Int, val top: Int, val right: Int, val bottom: Int)

internal data class EpubSelectionPopupPlacement(val left: Int, val top: Int)

internal fun epubSelectionPopupPlacement(
    selection: EpubSelectionBounds,
    popupWidth: Int,
    popupHeight: Int,
    windowWidth: Int,
    windowHeight: Int,
    safeTop: Int,
    safeBottom: Int,
    gap: Int,
    safeLeft: Int = 0,
    safeRight: Int = windowWidth
): EpubSelectionPopupPlacement {
    val width = windowWidth.coerceAtLeast(0)
    val height = windowHeight.coerceAtLeast(0)
    val popupWidth = popupWidth.coerceAtLeast(0)
    val popupHeight = popupHeight.coerceAtLeast(0)
    val leftInset = safeLeft.coerceIn(0, width)
    val rightInset = safeRight.coerceIn(leftInset, width)
    val lastLeft = (rightInset - popupWidth).coerceAtLeast(leftInset)
    val left = (((selection.left.toLong() + selection.right) / 2L) - popupWidth / 2L)
        .coerceIn(leftInset.toLong(), lastLeft.toLong())
        .toInt()
    val topInset = safeTop.coerceIn(0, height)
    val bottomInset = safeBottom.coerceIn(topInset, height)
    val lastTop = (bottomInset - popupHeight).coerceAtLeast(topInset)
    val above = selection.top - popupHeight - gap
    val below = selection.bottom + gap
    val top = when {
        above >= topInset -> above
        below <= lastTop -> below
        else -> lastTop
    }
    return EpubSelectionPopupPlacement(left, top)
}

internal fun boundEpubQuoteText(text: String, maxCodePoints: Int): String {
    if (text.isEmpty()) return ""
    if (maxCodePoints <= 0) return "…"
    if (text.codePointCount(0, text.length) <= maxCodePoints) return text
    val boundary = text.offsetByCodePoints(0, maxCodePoints)
    return text.substring(0, boundary).trimEnd() + "…"
}

internal data class EpubQuoteCoverDrawRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

internal fun epubQuoteCoverDrawRect(
    sourceWidth: Int,
    sourceHeight: Int,
    targetSize: Int,
    verticalPosition: Float
): EpubQuoteCoverDrawRect {
    val size = targetSize.coerceAtLeast(1).toFloat()
    val width = sourceWidth.coerceAtLeast(1).toFloat()
    val height = sourceHeight.coerceAtLeast(1).toFloat()
    val scale = maxOf(size / width, size / height)
    val scaledWidth = width * scale
    val scaledHeight = height * scale
    val left = (size - scaledWidth) / 2f
    val position = if (verticalPosition.isFinite()) verticalPosition.coerceIn(0f, 1f) else 0.5f
    val top = -(scaledHeight - size).coerceAtLeast(0f) * position
    return EpubQuoteCoverDrawRect(left, top, left + scaledWidth, top + scaledHeight)
}

internal fun epubQuoteSquareDimension(lineCount: Int): Int =
    (lineCount.coerceAtLeast(0) * 62 + 400).coerceIn(1080, 4096)

internal fun decodeMutableEpubQuoteCover(bytes: ByteArray): Bitmap? {
    val options = BitmapFactory.Options().apply {
        inPreferredConfig = Bitmap.Config.ARGB_8888
        inMutable = true
    }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
}

internal fun installEpubDialogViewTreeOwners(
    view: View,
    owner: androidx.activity.ComponentActivity
) {
    view.setViewTreeLifecycleOwner(owner)
    view.setViewTreeSavedStateRegistryOwner(owner)
    view.setViewTreeViewModelStoreOwner(owner)
}

internal fun epubQuoteImageDimension(
    lineCount: Int,
    coverWidth: Int?,
    coverHeight: Int?
): Int {
    val coverShortSide = if (coverWidth != null && coverHeight != null && coverWidth > 0 && coverHeight > 0) {
        minOf(coverWidth, coverHeight)
    } else {
        0
    }
    return maxOf(epubQuoteSquareDimension(lineCount), coverShortSide)
}

internal enum class EpubQuoteBackgroundMode {
    SOLID_COLOR,
    BLURRED_COVER
}

internal data class EpubQuoteBackgroundColorChoice(
    val id: String,
    @StringRes val labelRes: Int,
    val color: Int
)

internal const val DEFAULT_EPUB_QUOTE_BACKGROUND_COLOR = 0xFFF9F6EE.toInt()

internal fun epubQuoteBackgroundModes(coverAvailable: Boolean): List<EpubQuoteBackgroundMode> =
    if (coverAvailable) {
        listOf(EpubQuoteBackgroundMode.SOLID_COLOR, EpubQuoteBackgroundMode.BLURRED_COVER)
    } else {
        listOf(EpubQuoteBackgroundMode.SOLID_COLOR)
    }

internal fun epubQuoteBackgroundColors(): List<EpubQuoteBackgroundColorChoice> = buildList {
    add(EpubQuoteBackgroundColorChoice("cream", R.string.epub_quote_background_cream, DEFAULT_EPUB_QUOTE_BACKGROUND_COLOR))
    addAll(epubPaletteColors().map { choice ->
        EpubQuoteBackgroundColorChoice(choice.id, choice.labelRes, choice.color)
    })
}

internal fun epubQuoteTextColor(backgroundColor: Int): Int {
    val red = (backgroundColor ushr 16) and 0xFF
    val green = (backgroundColor ushr 8) and 0xFF
    val blue = backgroundColor and 0xFF
    val luminance = (red * 299 + green * 587 + blue * 114) / 1000
    return if (luminance < 128) 0xFFFFFFFF.toInt() else 0xFF282724.toInt()
}

internal fun effectiveEpubQuoteBackgroundMode(
    requested: EpubQuoteBackgroundMode,
    coverAvailable: Boolean
): EpubQuoteBackgroundMode =
    if (requested == EpubQuoteBackgroundMode.BLURRED_COVER && !coverAvailable) {
        EpubQuoteBackgroundMode.SOLID_COLOR
    } else {
        requested
    }

internal fun blurredEpubQuotePixels(
    source: IntArray,
    sourceWidth: Int,
    sourceHeight: Int,
    blurRadius: Int
): IntArray {
    require(sourceWidth > 0 && sourceHeight > 0 && source.size == sourceWidth * sourceHeight)
    if (blurRadius <= 0) return source
    val radius = blurRadius.coerceAtMost(maxOf(sourceWidth, sourceHeight))
    val line = IntArray(maxOf(sourceWidth, sourceHeight))
    for (y in 0 until sourceHeight) {
        val rowOffset = y * sourceWidth
        System.arraycopy(source, rowOffset, line, 0, sourceWidth)
        blurEpubQuoteLine(line, sourceWidth, radius, source, rowOffset, stride = 1)
    }
    for (x in 0 until sourceWidth) {
        for (y in 0 until sourceHeight) line[y] = source[y * sourceWidth + x]
        blurEpubQuoteLine(line, sourceHeight, radius, source, x, stride = sourceWidth)
    }
    return source
}

private fun blurEpubQuoteLine(
    line: IntArray,
    length: Int,
    radius: Int,
    output: IntArray,
    outputOffset: Int,
    stride: Int
) {
    val windowSize = radius * 2 + 1
    var alpha = 0
    var red = 0
    var green = 0
    var blue = 0
    for (index in -radius..radius) {
        val pixel = line[index.coerceIn(0, length - 1)]
        alpha += pixel ushr 24 and 0xFF
        red += pixel ushr 16 and 0xFF
        green += pixel ushr 8 and 0xFF
        blue += pixel and 0xFF
    }
    for (index in 0 until length) {
        output[outputOffset + index * stride] =
            ((alpha / windowSize) shl 24) or
                ((red / windowSize) shl 16) or
                ((green / windowSize) shl 8) or
                (blue / windowSize)
        val removed = line[(index - radius).coerceIn(0, length - 1)]
        val added = line[(index + radius + 1).coerceIn(0, length - 1)]
        alpha += (added ushr 24 and 0xFF) - (removed ushr 24 and 0xFF)
        red += (added ushr 16 and 0xFF) - (removed ushr 16 and 0xFF)
        green += (added ushr 8 and 0xFF) - (removed ushr 8 and 0xFF)
        blue += (added and 0xFF) - (removed and 0xFF)
    }
}

internal fun epubQuoteCoverBlurRadiusForSlider(level: Int): Int = level.coerceIn(0, 12)

internal fun wrapEpubQuoteText(
    text: String,
    maxWidth: Float,
    measure: (String) -> Float
): List<String> {
    if (text.isBlank()) return emptyList()
    if (!maxWidth.isFinite() || maxWidth <= 0f) return listOf(text.trim())
    val result = mutableListOf<String>()
    var current = ""

    fun flush() {
        if (current.isNotEmpty()) result += current
        current = ""
    }

    fun addOversizedWord(word: String) {
        var chunk = ""
        var index = 0
        while (index < word.length) {
            val codePoint = word.codePointAt(index)
            val piece = String(Character.toChars(codePoint))
            val candidate = chunk + piece
            if (chunk.isNotEmpty() && measure(candidate) > maxWidth) {
                if (current.isNotEmpty()) flush()
                result += chunk
                chunk = piece
            } else {
                chunk = candidate
            }
            index += Character.charCount(codePoint)
        }
        current = chunk
    }

    text.trim().split(Regex("\\s+")).filter(String::isNotEmpty).forEach { word ->
        val candidate = if (current.isEmpty()) word else "$current $word"
        when {
            measure(word) > maxWidth -> {
                flush()
                addOversizedWord(word)
            }
            current.isEmpty() || measure(candidate) <= maxWidth -> current = candidate
            else -> {
                flush()
                current = word
            }
        }
    }
    flush()
    return result
}

internal suspend fun <T> captureSelectionBeforeAction(
    capture: suspend () -> T?,
    action: (T) -> Unit
): Boolean {
    val selection = capture() ?: return false
    action(selection)
    return true
}

internal fun decodeJavascriptString(value: String?): String? {
    val encoded = value?.takeIf { it != "null" } ?: return null
    return runCatching { org.json.JSONArray("[$encoded]").getString(0) }
        .getOrNull()
        ?.takeIf { it.isNotBlank() }
}

internal fun resolveEpubImageHref(
    currentLocatorHref: String,
    imageHrefs: List<String>
): String? {
    fun publicationPath(value: String): String? {
        val uri = runCatching { java.net.URI(value).normalize() }.getOrNull() ?: return null
        val path = when {
            uri.isAbsolute -> {
                if (
                    !uri.scheme.equals("https", ignoreCase = true) ||
                    !uri.host.equals("readium", ignoreCase = true) ||
                    uri.port != -1 ||
                    uri.userInfo != null
                ) {
                    return null
                }
                uri.rawPath?.removePrefix("/publication/")
                    ?.takeIf { it != uri.rawPath }
            }
            uri.rawAuthority == null -> uri.rawPath
            else -> null
        } ?: return null
        return path.takeIf {
            it.isNotBlank() &&
                !it.startsWith('/') &&
                it != ".." &&
                !it.startsWith("../")
        }
    }

    val currentPath = publicationPath(currentLocatorHref) ?: return null
    val baseUri = runCatching { java.net.URI(currentPath) }.getOrNull() ?: return null
    return imageHrefs.firstNotNullOfOrNull { imageHref ->
        val candidate = imageHref.takeIf { it.isNotBlank() } ?: return@firstNotNullOfOrNull null
        val candidateUri = runCatching { java.net.URI(candidate) }.getOrNull()
            ?: return@firstNotNullOfOrNull null
        if (candidateUri.isAbsolute || candidateUri.rawAuthority != null) {
            publicationPath(candidate)
        } else {
            val resolved = runCatching { baseUri.resolve(candidateUri).normalize() }.getOrNull()
                ?: return@firstNotNullOfOrNull null
            publicationPath(resolved.rawPath.orEmpty())
        }
    }
}

internal fun selectedSpineIndex(
    selectedHref: String,
    readingOrderHrefs: List<String>
): Int? {
    fun normalized(value: String): String = value.substringBefore('#').substringBefore('?')
    val selected = normalized(selectedHref)
    return readingOrderHrefs.indexOfFirst { normalized(it) == selected }
        .takeIf { it >= 0 }
}

internal fun combineEpubCfi(spineIndex: Int, innerRangeCfi: String?): String? {
    if (spineIndex < 0) return null
    val inner = innerRangeCfi
        ?.trim()
        ?.takeIf { it.startsWith("epubcfi(") && it.endsWith(")") }
        ?.removePrefix("epubcfi(")
        ?.removeSuffix(")")
        ?: return null
    if (inner.count { it == ',' } != 2 || !inner.startsWith('/')) return null
    return "epubcfi(/6/${(spineIndex + 1) * 2}!$inner)"
}

internal fun combineEpubPointCfi(spineIndex: Int, innerPointCfi: String?): String? {
    if (spineIndex < 0) return null
    val inner = innerPointCfi
        ?.trim()
        ?.takeIf { it.startsWith("epubcfi(") && it.endsWith(")") }
        ?.removePrefix("epubcfi(")
        ?.removeSuffix(")")
        ?: return null
    if (inner.count { it == ',' } != 0 || !inner.startsWith('/')) return null
    return "epubcfi(/6/${(spineIndex + 1) * 2}!$inner)"
}

internal fun epubCfiSpineIndex(cfi: String?): Int? {
    val value = cfi?.takeIf { it.startsWith("epubcfi(") && it.endsWith(")") }
        ?: return null
    val match = Regex("^epubcfi\\(/6/(\\d+)")
        .find(value)
    val spineStep = match
        ?.groupValues
        ?.getOrNull(1)
        ?.toIntOrNull()
        ?: return null
    var cursor = match.range.last + 1
    if (value.getOrNull(cursor) == '[') {
        cursor++
        var assertionClosed = false
        while (cursor < value.length) {
            when (value[cursor++]) {
                '^' -> {
                    if (cursor >= value.length) return null
                    cursor++
                }
                ']' -> {
                    assertionClosed = true
                    break
                }
            }
        }
        if (!assertionClosed) return null
    }
    if (value.getOrNull(cursor) != '!') return null
    if (spineStep < 2 || spineStep % 2 != 0) return null
    return spineStep / 2 - 1
}

private val NAMED_HIGHLIGHT_COLORS = mapOf(
    "black" to 0xFF000000.toInt(),
    "white" to 0xFFFFFFFF.toInt(),
    "red" to 0xFFF44336.toInt(),
    "orange" to 0xFFFF9800.toInt(),
    "yellow" to 0xFFFFEB3B.toInt(),
    "lime" to 0xFF76FF03.toInt(),
    "green" to 0xFF00C853.toInt(),
    "cyan" to 0xFF00BCD4.toInt(),
    "blue" to 0xFF2196F3.toInt(),
    "purple" to 0xFF9C27B0.toInt(),
    "pink" to 0xFFE91E63.toInt()
)

internal fun highlightTintForColor(color: String?): Int {
    val value = color?.trim()?.lowercase().orEmpty()
    NAMED_HIGHLIGHT_COLORS[value]?.let { return it }
    if (value.startsWith("#")) {
        runCatching { Color.parseColor(value) }.getOrNull()?.let { parsed ->
            return (parsed and 0x00FFFFFF) or 0xFF000000.toInt()
        }
    }
    return NAMED_HIGHLIGHT_COLORS.getValue(DEFAULT_HIGHLIGHT_COLOR)
}

internal fun epubAnnotationDecorationStyle(style: String?, color: String?): Decoration.Style =
    if (style?.trim()?.lowercase() == "underline") {
        Decoration.Style.Underline(tint = highlightTintForColor(color), isActive = false)
    } else {
        Decoration.Style.Highlight(tint = highlightTintForColor(color), isActive = false)
    }

internal fun annotationLocatorJson(
    cfi: String,
    chapterHref: String,
    text: String? = null
): JSONObject = JSONObject().apply {
    put("href", chapterHref)
    put("type", MediaType.XHTML.toString())
    put("locations", JSONObject().put("fragments", org.json.JSONArray().put(cfi)))
    text?.takeIf { it.isNotBlank() }?.let { selectedText ->
        put("text", JSONObject().put("highlight", selectedText))
    }
}

internal fun epubBookmarkNavigationLocatorJson(href: String, context: JSONObject): JSONObject? {
    val before = context.optString("before").takeIf { it.isNotBlank() }
    val highlight = context.optString("highlight").takeIf { it.isNotBlank() }
    val after = context.optString("after").takeIf { it.isNotBlank() }
    val cssSelector = context.optString("cssSelector").takeIf { it.isNotBlank() }
    val progression = context.optDouble("progression", Double.NaN)
        .takeIf { it.isFinite() && it in 0.0..1.0 }
    if (progression == null) return null

    val locations = JSONObject().apply {
        cssSelector?.let { put("cssSelector", it) }
        put("progression", progression)
    }
    return JSONObject().apply {
        put("href", href)
        put("type", MediaType.XHTML.toString())
        put("locations", locations)
        if (highlight != null) {
            put("text", JSONObject().apply {
                before?.let { put("before", it) }
                put("highlight", highlight)
                after?.let { put("after", it) }
            })
        }
    }
}

internal fun epubBookmarkLocationLocatorJson(href: String, cssSelector: String?): JSONObject? {
    val selector = cssSelector?.takeIf { it.isNotBlank() } ?: return null
    return JSONObject().apply {
        put("href", href)
        put("type", MediaType.XHTML.toString())
        put("locations", JSONObject().put("cssSelector", selector))
    }
}

internal fun shouldShowEpubBookmarks(
    isPreview: Boolean,
    moduleAvailable: Boolean,
    bookId: String?,
    readerFileId: String?
): Boolean = !isPreview && moduleAvailable &&
    !bookId.isNullOrBlank() && !readerFileId.isNullOrBlank()

internal fun epubProgressLocatorJsonForExit(
    preservedLocatorJson: String?,
    activeLocatorJson: String?,
    restoredLocatorJson: String?,
    generatedCfi: String?
): String? {
    val candidate = sequenceOf(preservedLocatorJson, activeLocatorJson, restoredLocatorJson)
        .mapNotNull(::boundedReaderLocatorJson)
        .firstOrNull()
        ?: return null
    return epubProgressLocatorJsonWithCfi(candidate, generatedCfi)
}

internal fun epubProgressLocatorJsonWithCfi(locatorJson: String?, generatedCfi: String?): String? {
    val bounded = boundedReaderLocatorJson(locatorJson) ?: return null
    if (epubBookmarkCfiFromLocatorJson(bounded) != null) return bounded
    val cfi = generatedCfi?.takeIf { it.startsWith("epubcfi(") && it.endsWith(")") }
        ?: return bounded
    val json = runCatching { JSONObject(bounded) }.getOrNull() ?: return bounded
    if (json.optString("href").isBlank()) return bounded
    val locations = json.optJSONObject("locations") ?: JSONObject()
    locations.put("fragments", JSONArray().put(cfi))
    json.put("locations", locations)
    return boundedReaderLocatorJson(json.toString()) ?: bounded
}

internal fun epubBookmarkCfiFromLocatorJson(locatorJson: String): String? = runCatching {
    val fragments = JSONObject(locatorJson)
        .optJSONObject("locations")
        ?.optJSONArray("fragments")
        ?: return@runCatching null
    fragments.optString(0)
        .takeIf { it.startsWith("epubcfi(") && it.endsWith(")") }
}.getOrNull()

internal fun resolveAnnotationChapterHref(
    cfi: String,
    explicitChapterIndex: Int?,
    readingOrderHrefs: List<String>
): String? {
    val index = explicitChapterIndex?.takeIf { it in readingOrderHrefs.indices }
        ?: epubCfiSpineIndex(cfi)?.takeIf { it in readingOrderHrefs.indices }
        ?: return null
    return readingOrderHrefs.getOrNull(index)
}

internal fun resolveInitialAnnotationLocatorJson(
    cfi: String,
    explicitChapterIndex: Int?,
    text: String?,
    readingOrderHrefs: List<String>
): JSONObject? {
    val href = resolveAnnotationChapterHref(cfi, explicitChapterIndex, readingOrderHrefs) ?: return null
    return annotationLocatorJson(cfi, href, text)
}

internal fun previewAnnotationTarget(
    annotationId: String?,
    bookId: String?,
    cfi: String?,
    text: String?,
    chapterIndex: Int?,
    color: String?,
    style: String?
): BookAnnotation? {
    val id = annotationId?.takeIf { it.isNotBlank() } ?: return null
    val cfiValue = cfi?.takeIf { it.isNotBlank() } ?: return null
    return BookAnnotation(
        id = id,
        bookId = bookId.orEmpty(),
        cfi = cfiValue,
        text = text,
        chapterIndex = chapterIndex,
        color = color,
        style = style
    )
}

internal fun epubAnnotationBookId(intent: Intent): String? =
    intent.getStringExtra(ReadiumEpubReaderActivity.EXTRA_BOOK_ID)?.takeIf { it.isNotBlank() }

internal fun epubAnnotationFeaturesEnabled(intent: Intent): Boolean =
    !intent.getBooleanExtra(ReadiumEpubReaderActivity.EXTRA_IS_PREVIEW, false) &&
        epubAnnotationBookId(intent) != null

internal fun shouldLoadNextAnnotationPage(
    loadedCount: Int,
    total: Int?,
    receivedCount: Int,
    pageSize: Int
): Boolean = when {
    receivedCount == 0 -> false
    total != null -> loadedCount < total
    else -> receivedCount >= pageSize
}

@OptIn(ExperimentalReadiumApi::class)
open class ReadiumEpubReaderActivity : FragmentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_CANCEL && pageSwipeActive) {
            pageSwipeActive = false
            cancelExpectedReaderMovement()
        }
        return super.dispatchTouchEvent(event)
    }

    private var publication: Publication? = null
    private var navigator: EpubNavigatorFragment? = null
    private var selectionActionModeOwner: ActionMode? = null
    private var selectionContextPopupView: ComposeView? = null
    private var selectionContextPopupJob: Job? = null
    private var continuousWebController: ReflowableWebRenditionController? = null
    private var rendererHealthJob: Job? = null
    private var rendererHealthConfirmed = false
    private var rendererProbeAttemptCount = 0
    private var rendererProbeMissingWebViewCount = 0
    private var rendererProbeActiveMillis = 0L
    private var confirmedProgressDisplay by mutableStateOf(false)
    private var restoredDisplayProgress by mutableStateOf<EpubReaderProgressStatus?>(null)
    private var restoredDisplayPosition: EpubReaderPosition? = null
    private var footerRefreshTick by mutableStateOf(0)
    private var pendingRestoredDisplayPosition: EpubReaderPosition? = null
    private var pendingRendererPagination: PendingEpubPagination? = null
    private var pendingRendererLocator: Locator? = null
    private var lastRecordedVisualLocator: Locator? = null
    private var visualLocatorReportCount = 0
    private var duplicateVisualLocatorReportCount = 0
    // Newer position written while the reader was stopped (by background read-aloud), until the
    // visual navigator reaches it; with its deadline.
    private var foregroundSyncTarget: Locator? = null
    private var foregroundSyncDeadline = 0L
    private var stoppedSinceLastStart = false
    private var foregroundSyncTimeoutJob: Job? = null
    private var fallbackContentLanguage: String? = null
    private var publicationLanguages: List<String> = emptyList()
    private var bookLanguageOverride by mutableStateOf<String?>(null)
    private val bookLanguageStore by lazy { EpubBookLanguageStore(this) }
    private var progressView: ProgressBar? = null
    private val readerContainerId: Int = R.id.readium_reader_container
    private lateinit var rootView: FrameLayout
    private lateinit var readerViewport: FrameLayout
    private lateinit var readerContainer: FrameLayout
    private lateinit var publisherScriptNoticeView: ComposeView
    private lateinit var chromeView: ComposeView
    private lateinit var optionsView: ComposeView
    private lateinit var footerView: ComposeView
    private lateinit var headerView: ComposeView
    private lateinit var continuousChapterProgressView: ComposeView

    private lateinit var tapZoneTutorialView: ComposeView
    private lateinit var mediaOverlayView: ComposeView
    private lateinit var ttsView: ComposeView
    private lateinit var readerDialogHostView: ComposeView
    private var updateReaderViewportOverlaySpace: (() -> Unit)? = null

    private lateinit var readerKey: String
    private var publicationFingerprint: String? = null
    private var publisherScriptNoticeVisible by mutableStateOf(false)
    private lateinit var ttsOwnerToken: String
    private lateinit var libraryId: String
    private val readerPreferenceOwner by lazy { resolveReaderPreferenceOwner(this) }
    private lateinit var displayTitle: String
    private lateinit var displayAuthor: String
    private lateinit var readingSessionReporter: ReadingSessionReporter
    private var isPreview by mutableStateOf(false)
    private var bookmarkGeometryTraceActive = false
    private var bookId: String? = null
    private val annotationRepository by lazy { resolveProviderAnnotationModule(
        resolveProviderRepository(
            applicationContext,
            ServerProfileStore(applicationContext).active()?.serverUrl.orEmpty()
        )
    ) }
    private val epubBookmarkModule by lazy { resolveProviderEpubBookmarkModule(
        resolveProviderRepository(
            applicationContext,
            ServerProfileStore(applicationContext).active()?.serverUrl.orEmpty()
        )
    ) }
    private var epubBookmarks by mutableStateOf(emptyList<EpubBookmark>())
    private data class PendingEpubBookmarkCreation(
        val bookId: String,
        val readerFileId: String,
        val position: EpubBookmarkPosition
    )
    private data class PendingTtsPrivacyRequest(
        val choice: EpubListenChoice,
        val restoredLocator: Locator?,
        val selectionText: String?,
        val playWhenReady: Boolean
    )
    private var pendingEpubBookmarkCreation: PendingEpubBookmarkCreation? = null
    private var pendingTtsPrivacyRequest: PendingTtsPrivacyRequest? = null
    private var epubReaderDialog by mutableStateOf<EpubReaderDialogContent?>(null)
    private val highlightAnnotations = mutableMapOf<String, BookAnnotation>()
    private val highlightLocators = mutableMapOf<String, Locator>()
    private var selectedTheme by mutableStateOf(EpubReaderTheme.Sepia)
    private var selectedBackgroundTheme by mutableStateOf(EpubReaderTheme.Sepia)
    private var selectedUseCustomBackground by mutableStateOf(false)
    private var selectedCustomBackgroundColor by mutableStateOf<Int?>(null)
    private var selectedFontFamily by mutableStateOf(EpubReaderFontFamily.PUBLISHER_DEFAULT)
    private var padding by mutableStateOf(EpubPaddingPercentages())
    private var fontScale by mutableStateOf(1f)
    private var readingDirection by mutableStateOf(LibraryReadingDirection.LEFT_TO_RIGHT)
    private var epubLayoutMode by mutableStateOf(ReaderLayoutMode.PAGINATED)
    private var readerPreferences by mutableStateOf(LibraryReaderPreferences())
    private var readerOptionsInitialSection by mutableStateOf<String?>(null)
    private val windowTracker by lazy { ReaderWindowTracker(this) }
    // Fixed for the navigator's lifetime: Readium CSS properties are set at fragment creation.
    private var twoPageSpreadActive = false
    private var pendingEpubRelayoutAfterOptions = false
    private var fixedLayoutPublication = false
    private var continuousWebRouteActive by mutableStateOf(false)
    private var showTapZoneTutorialAfterChanges by mutableStateOf(true)
    private var highContrastTapZoneTutorial = false
    private var chapterTitles by mutableStateOf(emptyList<String>())
    private var chapterPickerEnabled by mutableStateOf(false)
    private var chapterLinks = emptyList<Link>()
    private var chapterSpineIndices = emptyList<Int>()
    private var currentNavigationChapter by mutableStateOf(0)
    private var currentChapter by mutableStateOf(0)
    private var currentPage by mutableStateOf(0)
    private var currentPageCount by mutableStateOf(1)
    private var currentResourceProgression by mutableStateOf(0f)
    private var currentPercent by mutableStateOf(0f)
    private var currentDisplayPercent by mutableStateOf(0f)
    private var bookPositionIndex: EpubContentPositionIndex? = null
    private var currentContentPosition: EpubOverallPosition? = null
    private var renderedPageLedger: EpubRenderedPageLedger? = null
    private var renderedPageChapterIndex: Int? = null
    private var renderedPageLocator: EpubCanonicalPosition? = null
    private var currentRenderedOverallPosition by mutableStateOf<EpubOverallPosition?>(null)
    private var latestReaderLocator: Locator? = null
    private var epubSeriesVolumeHandoffRequested = false
    private var openAtPublicationEndConsumed = false
    private var renderedEndPosition: EpubCanonicalPosition? = null
    private var pendingContinuousPreviousChapterEndHref: String? = null
    private var persistedPositionIdentity: EpubReaderPosition? = null
    private var lastCanonicalPosition: EpubReaderPosition? = null
    private val passiveRecoveryGuard = EpubPassiveRecoveryGuard()
    private var pageSwipeActive = false
    private var readerMarginTouchActive = false
    private var readerMarginTouchDownX = 0f
    private var readerMarginTouchDownY = 0f
    private var readerMarginPageSwipeStarted = false
    private var lastPositionWriteMillis = 0L
    private val positionWriterSessionId = UUID.randomUUID().toString()
    private var positionWriterLease: EpubReaderWriterLease? = null
    private var positionWriterSequence = 0L
    private var latestPositionWriter: LatestEpubPositionWriter<EpubReaderPosition>? = null
    private var finishReaderJob: Job? = null
    private var previewAnnotationLocator: Locator? = null
    private var pendingAnnotationReanchor: Locator? = null
    private var tapZoneTutorialHasShown = false
    private var tapZoneTutorialHideJob: Job? = null
    private var restoredLocator: Locator? = null
    private var allowLegacyLocatorFallback = false
    private var readingSessionEnded = false
    private var readerExitPlaybackClosed = false
    private var epubImageGestureJob: Job? = null
    private var continuousChapterTransitionProgress by mutableStateOf(0f)
    private var continuousChapterTransitionActive by mutableStateOf(false)

    private var epubImageViewer by mutableStateOf<Pair<Int, Bitmap>?>(null)
    private lateinit var mediaOverlayPlayback: EpubMediaOverlayPlaybackViewModel
    private var mediaOverlayPlaylist by mutableStateOf(emptyList<EpubMediaOverlayClip>())
    private var mediaOverlayPlayerListener: Player.Listener? = null
    private var mediaOverlayStartupNavigationPending = false
    private var ttsServiceBinder: EpubTtsPlaybackService.PlaybackBinder? = null
    private var ttsServiceConnection: EpubTtsServiceConnection? = null
    private var ttsServiceStateJob: Job? = null
    private var ttsStartJob: Job? = null
    private var ttsStartRequestId: Long? = null
    private var pendingTtsSpec: EpubTtsSessionSpec? = null
    private var lastHandledTtsLocator: Locator? = null
    private var lastTtsFailureSerial = 0L
    private var lastTtsCompletionSerial = 0L
    private var lastTtsVoiceCompatibilityWarningSerial = 0L
    private var ttsAvailable by mutableStateOf(false)
    private var ttsIsPlaying by mutableStateOf(false)
    private var ttsCanGoPrevious by mutableStateOf(false)
    private var ttsCanGoNext by mutableStateOf(false)
    private var ttsSettings by mutableStateOf(EpubTtsSettings())
    private var ttsVoiceLanguageTag by mutableStateOf<String?>(null)
    private var ttsVoices by mutableStateOf<List<EpubTtsVoice>>(emptyList())
    private var lastTtsLocator: Locator? = null
    private val staleNarrationPositionCleanup = StaleNarrationPositionCleanup()
    private var restoredTtsLocator: Locator? = null

    private val themeStore by lazy { EpubReaderThemeStore(this) }
    private val paddingStore by lazy { EpubReaderPaddingStore(this) }
    private val appPreferencesStore by lazy { AppPreferencesStore(this) }
    private val powerManager by lazy { getSystemService(PowerManager::class.java) }
    private val legacyLocatorStore by lazy { ReadiumEpubLocatorStore(this) }
    private val epubPositionStore by lazy { EpubReaderPositionStore(this) }
    private val ttsPositionStore by lazy { ReadiumEpubTtsPositionStore(this) }
    private val customFontStore by lazy { CustomFontStore(this) }
    private val customFontPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@registerForActivityResult
        lifecycleScope.launch {
            when (val result = customFontStore.import(uri, displayNameForUri(uri))) {
                is CustomFontImportResult.Imported -> {
                    customFontStore.remove(readerPreferences.customFont)
                    val next = readerPreferences.copy(
                        customFont = result.record,
                        fontFamily = EpubReaderFontFamily.CUSTOM
                    )
                    readerPreferenceOwner?.let { owner ->
                        appPreferencesStore.save(
                            appPreferencesStore.read().withReaderPreferences(
                                owner,
                                libraryId,
                                next
                            )
                        )
                    }
                    recreate()
                }
                is CustomFontImportResult.Rejected -> showError(getString(result.reasonRes))
            }
        }
    }

    @Suppress("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val action = volumeButtonNavigationAction(
            event.keyCode,
            reverse = readerPreferences.reverseVolumeButtonNavigation
        )
        val audioPlaybackController =
            (application as BookOrbitApplication).audioPlaybackController
        val readAlongSessionActive = mediaOverlayPlayback.player != null
        if (hasActiveTtsSession() || action == null || !volumeButtonNavigationEnabled(
                readerEnabled = readerPreferences.volumeButtonPageNavigation,
                audiobookSessionActive = audioPlaybackController.hasActiveAudiobookSession(),
                readAlongSessionActive = readAlongSessionActive
            )
        ) {
            return super.dispatchKeyEvent(event)
        }
        if (!canNavigateWithVolumeButtons()) return super.dispatchKeyEvent(event)
        if (event.action != KeyEvent.ACTION_DOWN) return true
        if (event.repeatCount > 0) return true
        expectPageOrChapterReaderMovement()
        endForegroundSync()
        val moved = when (action) {
            VolumeButtonNavigationAction.PREVIOUS -> {
                val webController = continuousWebController
                if (webController != null) {
                    if (!webController.canMoveBackward) false else {
                        lifecycleScope.launch { webController.moveBackward() }
                        true
                    }
                } else navigator?.goBackward(readerPreferences.pageTurnAnimationEnabled) == true
            }
            VolumeButtonNavigationAction.NEXT -> {
                val webController = continuousWebController
                if (webController != null) {
                    if (!webController.canMoveForward) false else {
                        lifecycleScope.launch { webController.moveForward() }
                        true
                    }
                } else navigator?.goForward(readerPreferences.pageTurnAnimationEnabled) == true
            }
        }
        if (!moved) cancelExpectedReaderMovement()
        return true
    }

    private fun canNavigateWithVolumeButtons(): Boolean =
        !isFinishing && !isDestroyed &&
            publication != null &&
            ::readerContainer.isInitialized &&
            readerContainer.isShown &&
            !areReaderControlsVisible() &&
            !isTapZoneTutorialVisible()

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(epubReaderActivityThemeRes(initialReaderTheme()))
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        if (savedInstanceState != null) {
            supportFragmentManager.fragmentFactory = EpubNavigatorFragment.createDummyFactory()
        }
        super.onCreate(savedInstanceState)
        mediaOverlayPlayback = ViewModelProvider(this)[EpubMediaOverlayPlaybackViewModel::class.java]
        mediaOverlayPlaylist = mediaOverlayPlayback.playableClips.map { it.clip }
        restoredLocator = savedInstanceState?.readReaderLocator()
        openAtPublicationEndConsumed = savedInstanceState?.getBoolean(
            STATE_OPEN_AT_PUBLICATION_END_CONSUMED,
            false
        ) ?: false
        lastPositionWriteMillis = savedInstanceState
            ?.getLong(STATE_READER_POSITION_WRITE_MILLIS, 0L)
            ?: 0L
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        AppPreferencesStore(this).read().let { preferences ->
            requestedOrientation = requestedOrientationForLock(
                enabled = preferences.lockOrientation,
                lockedOrientation = preferences.lockedOrientation
            )
        }

        displayTitle = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        displayAuthor = intent.getStringExtra(EXTRA_AUTHOR).orEmpty()
        readerKey = intent.getStringExtra(EXTRA_READER_KEY).orEmpty()
        publicationFingerprint = intent.getStringExtra(EXTRA_PUBLICATION_FINGERPRINT)
            ?.takeIf(String::isNotBlank)
        ttsOwnerToken = intent.getStringExtra(EXTRA_TTS_OWNER_TOKEN)
            ?: UUID.randomUUID().toString().also {
                intent.putExtra(EXTRA_TTS_OWNER_TOKEN, it)
            }
        libraryId = intent.getStringExtra(EXTRA_LIBRARY_ID).orEmpty()
        // The restored reader opens where the server progress put it; the narration position it
        // replaced must still be dropped once the reader is shown again and the service connects.
        if (savedInstanceState?.getBoolean(STATE_STALE_NARRATION_CLEANUP_PENDING) == true) {
            staleNarrationPositionCleanup.serverProgressWon()
        }
        isPreview = intent.getBooleanExtra(EXTRA_IS_PREVIEW, false)
        restoredTtsLocator = epubRestoredLocator(
            savedState = savedInstanceState?.readEpubTtsLocator(),
            stored = ttsPositionStore.read(readerKey)
        )
        lastTtsLocator = restoredTtsLocator ?: ttsPositionStore.read(readerKey)
        bookLanguageOverride = bookLanguageStore.read(readerKey)
        bookId = epubAnnotationBookId(intent)
        readingSessionReporter = ViewModelProvider(this)[ReadingSessionReporterViewModel::class.java].reporter(
            context = this,
            fileId = intent.getStringExtra(EXTRA_FILE_ID),
            enabled = !isPreview,
            bookId = intent.getStringExtra(EXTRA_BOOK_ID),
            title = intent.getStringExtra(EXTRA_TITLE),
            serverUrl = ServerProfileStore(this).active()?.serverUrl,
            recordLocalHistory = true
        )
        val appPreferences = appPreferencesStore.read()
        showTapZoneTutorialAfterChanges = appPreferences.showEpubTapZoneTutorialAfterChanges
        highContrastTapZoneTutorial = isColorEinkTheme(appPreferences.themeMode)
        val tabletLayoutEnabled = resolveTabletLayoutEnabled(
            preference = appPreferences.tabletLayoutMode,
            widthDp = resources.configuration.screenWidthDp,
            heightDp = resources.configuration.screenHeightDp
        )
        val readerOwner = readerPreferenceOwner
        readerPreferences = if (
            readerOwner != null && appPreferences.hasReaderPreferences(readerOwner, libraryId)
        ) {
            appPreferences.readerPreferencesFor(
                readerOwner,
                libraryId,
                tabletLayoutEnabled = tabletLayoutEnabled
            )
        } else {
            defaultReaderStatusPreferences(tabletLayoutEnabled).copy(
                theme = themeStore.read(),
                backgroundTheme = themeStore.read(),
                padding = paddingStore.read(readerKey)
            )
        }
        selectedTheme = readerPreferences.theme
        selectedBackgroundTheme = readerPreferences.backgroundTheme
        selectedUseCustomBackground = readerPreferences.useCustomBackground
        selectedCustomBackgroundColor = readerPreferences.customBackgroundColor
        selectedFontFamily = readerPreferences.fontFamily
        padding = readerPreferences.padding
        fontScale = readerPreferences.fontScale
        readingDirection = readerPreferences.readingDirection
        epubLayoutMode = readerPreferences.epubLayoutMode
        ttsSettings = appPreferencesStore.readEpubTtsSettings()
        readerOwner?.let { owner ->
            appPreferencesStore.save(
                appPreferences.withReaderPreferences(owner, libraryId, readerPreferences)
            )
        }
        twoPageSpreadActive = computeTwoPageSpread()
        windowTracker.start()
        windowTracker.observeSpreadChanges({ computeTwoPageSpread() }) { recreateIfSpreadChanged() }
        configureSystemBars()
        createReaderViews()
        bindTtsService()
        restoreReaderUi(savedInstanceState)
        discardRestoredNavigatorIfNeeded(savedInstanceState)
        installBackHandler()

        val readerSource = resolveEpubReaderSource(
            localFile = readLocalPublicationFile(intent),
            remotePublicationUrl = readRemotePublicationUrl(intent)
        )
        if (readerSource == null) {
            showError(getString(R.string.epub_reader_file_unavailable))
            return
        }
        val sourceFile = (readerSource as? EpubReaderSource.Local)?.file
        lifecycleScope.launch {
            val persistenceScope = intent.epubReaderPersistenceScope()
            val launchFingerprint = publicationFingerprint
            val verifiedFingerprint = when (readerSource) {
                is EpubReaderSource.Local -> withContext(Dispatchers.IO) {
                    verifiedEpubPublicationFingerprint(readerSource.file)
                }
                is EpubReaderSource.Remote -> remoteEpubPublicationFingerprint(readerSource.url)
            }
            publicationFingerprint = verifiedFingerprint
            if (
                verifiedFingerprint == null ||
                (launchFingerprint != null && verifiedFingerprint != launchFingerprint)
            ) {
                val currentBookId = bookId
                if (verifiedFingerprint != null && persistenceScope != null && currentBookId != null) {
                    readerKey = epubReaderPersistenceKey(
                        profileId = persistenceScope.profileId,
                        providerId = persistenceScope.providerId,
                        accountScope = persistenceScope.accountScope,
                        serverUrl = persistenceScope.serverUrl,
                        bookId = currentBookId,
                        fileId = intent.getStringExtra(EXTRA_FILE_ID),
                        publicationFingerprint = verifiedFingerprint
                    )
                }
                // The file changed between launch preparation and Activity open. None of the
                // old revision's auxiliary or numeric resume state may be applied to new bytes.
                restoredLocator = null
                restoredTtsLocator = null
                lastTtsLocator = null
                intent.removeExtra(EXTRA_INITIAL_LOCATOR_JSON)
                intent.removeExtra(EXTRA_INITIAL_PERCENT)
                intent.putExtra(EXTRA_INITIAL_CHAPTER, 0)
                intent.putExtra(EXTRA_INITIAL_PAGE, 0)
                intent.putExtra(EXTRA_INITIAL_PAGE_COUNT, 1)
            }
            persistedPositionIdentity = withContext(Dispatchers.IO) {
                bookId?.let { currentBookId ->
                    persistenceScope?.let { scope ->
                        runCatching {
                            epubReaderPositionIdentity(
                                scope = scope,
                                bookId = currentBookId,
                                fileId = intent.getStringExtra(EXTRA_FILE_ID),
                                publicationFingerprint = verifiedFingerprint
                                    ?: return@runCatching null
                            )
                        }.getOrNull()
                    }
                }
            }
            val handoffPosition = persistedPositionIdentity?.let { identity ->
                val locatorJson = restoredLocator?.toJSON()?.toString()?.let(::boundedReaderLocatorJson)
                if (savedInstanceState == null || locatorJson == null) null else identity.copy(
                    chapterIndex = savedInstanceState.getInt(STATE_READER_POSITION_CHAPTER, 0)
                        .coerceAtLeast(0),
                    pageIndex = savedInstanceState.getInt(STATE_READER_POSITION_PAGE, 0)
                        .coerceAtLeast(0),
                    pageCount = savedInstanceState.getInt(STATE_READER_POSITION_PAGE_COUNT, 1)
                        .coerceAtLeast(1),
                    updatedAtMillis = lastPositionWriteMillis.coerceAtLeast(1L),
                    locatorJson = locatorJson,
                    progressPercent = savedInstanceState
                        .getFloat(STATE_READER_POSITION_PERCENT, Float.NaN)
                        .takeUnless(Float::isNaN)
                        ?.takeIf(Float::isFinite)
                        ?.coerceIn(0f, 100f),
                    overallPositionNumber = savedInstanceState
                        .getInt(STATE_READER_POSITION_OVERALL_NUMBER, 0)
                        .takeIf { it > 0 },
                    overallPositionCount = savedInstanceState
                        .getInt(STATE_READER_POSITION_OVERALL_COUNT, 0)
                        .takeIf { it > 0 },
                    renderedPageLayoutKey = savedInstanceState
                        .getString(STATE_READER_RENDERED_PAGE_LAYOUT_KEY)
                        ?.takeIf { it.isNotBlank() && it.length <= 8 * 1024 },
                    renderedPageCounts = savedInstanceState
                        .getIntArray(STATE_READER_RENDERED_PAGE_COUNTS)
                        ?.takeIf { counts ->
                            counts.size <= MAX_EPUB_RENDERED_PAGE_RESOURCES &&
                                counts.all { it in 0..MAX_EPUB_RENDERED_PAGES_PER_RESOURCE }
                        }
                        ?.toList()
                        .orEmpty()
                )
            }
            var staleSavedStateRejected = false
            val claimedWriterLease = if (isPreview) null else withContext(Dispatchers.IO) {
                persistedPositionIdentity
                    ?.let {
                        try {
                            epubPositionStore.claimWriter(
                                identity = it,
                                sessionId = positionWriterSessionId,
                                handoff = handoffPosition,
                                expectedResetEpoch = savedInstanceState
                                    ?.takeIf { state ->
                                        state.containsKey(STATE_READER_POSITION_RESET_EPOCH)
                                    }
                                    ?.getLong(STATE_READER_POSITION_RESET_EPOCH)
                            )
                        } catch (_: StaleEpubReaderResetException) {
                            staleSavedStateRejected = true
                            epubPositionStore.claimWriter(
                                identity = it,
                                sessionId = positionWriterSessionId
                            )
                        }
                    }
            }
            positionWriterLease = claimedWriterLease
            positionWriterSequence = claimedWriterLease?.sequence ?: 0L
            latestPositionWriter = claimedWriterLease?.let { lease ->
                LatestEpubPositionWriter(epubPositionWriteScope) { sequence, snapshot ->
                    epubPositionStore.saveOwned(lease, sequence, snapshot).also { saved ->
                        if (saved) legacyLocatorStore.remove(readerKey)
                    }
                }
            }
            val persistedPosition = claimedWriterLease?.position
            lastCanonicalPosition = persistedPosition?.takeIf { it.updatedAtMillis > 0L }
            pendingRestoredDisplayPosition = persistedPosition
            renderedPageLedger = persistedPosition
                ?.renderedPageLayoutKey
                ?.takeIf(String::isNotBlank)
                ?.let { layoutKey ->
                    persistedPosition.renderedPageCounts
                        .takeIf { counts ->
                            counts.size <= MAX_EPUB_RENDERED_PAGE_RESOURCES &&
                                counts.all { it in 0..MAX_EPUB_RENDERED_PAGES_PER_RESOURCE }
                        }
                        ?.let { counts -> EpubRenderedPageLedger(layoutKey, counts) }
                }
            lastPositionWriteMillis = maxOf(
                lastPositionWriteMillis,
                persistedPosition?.updatedAtMillis ?: 0L
            )
            // Pre-v3 auxiliary locator keys had no account identity. Never adopt them into an
            // authenticated canonical scope. They remain quarantined for unscoped legacy opens.
            allowLegacyLocatorFallback = shouldRestoreLegacyEpubLocator(
                hasCanonicalIdentity = persistedPositionIdentity != null,
                staleSavedStateRejected = staleSavedStateRejected
            ) && verifiedFingerprint != null
            val resetWithoutNewProgress = claimedWriterLease?.let { lease ->
                lease.resetEpoch > 0L && lease.position.updatedAtMillis <= 0L
            } == true
            if (staleSavedStateRejected || resetWithoutNewProgress) {
                restoredLocator = null
                restoredTtsLocator = null
                lastTtsLocator = null
                legacyLocatorStore.remove(readerKey)
                ttsPositionStore.remove(readerKey)
            }
            val persistedLocator = if (isPreview) null else {
                persistedPosition
                    ?.locatorJson
                    ?.let { json -> runCatching { Locator.fromJSON(JSONObject(json)) }.getOrNull() }
                    ?: if (allowLegacyLocatorFallback) legacyLocatorStore.read(readerKey) else null
            }
            val readerFile = sourceFile?.let { file ->
                val preparation = withContext(Dispatchers.IO) {
                    val custom = readerPreferences.customFont
                    if (readerPreferences.fontFamily == EpubReaderFontFamily.CUSTOM && custom != null) {
                        val fontFile = customFontStore.fontFile(custom)
                        if (fontFile.isFile) {
                            prepareEpubWithCustomFontSafely(
                                this@ReadiumEpubReaderActivity,
                                file,
                                custom,
                                fontFile
                            )
                        } else {
                            CustomFontEpubPreparationResult.Prepared(file)
                        }
                    } else CustomFontEpubPreparationResult.Prepared(file)
                }
                when (preparation) {
                    is CustomFontEpubPreparationResult.Prepared -> preparation.file
                    is CustomFontEpubPreparationResult.Rejected -> {
                        showError(getString(preparation.messageRes))
                        return@launch
                    }
                }
            }
            val sourceToOpen = readerFile?.let(EpubReaderSource::Local) ?: readerSource
            when (
                val result = openReadiumEpub(
                    context = this@ReadiumEpubReaderActivity,
                    source = sourceToOpen,
                    allowPublisherScripts = appPreferences.allowPublisherScripts,
                    onPublisherScriptsBlocked = {
                        runOnUiThread(::showPublisherScriptBlockedNotice)
                    }
                )
            ) {
                is ReadiumEpubOpenResult.Error -> showError(result.message)
                is ReadiumEpubOpenResult.Opened -> {
                    val fingerprintAfterOpen = when (readerSource) {
                        is EpubReaderSource.Local -> withContext(Dispatchers.IO) {
                            verifiedEpubPublicationFingerprint(readerSource.file)
                        }
                        is EpubReaderSource.Remote -> remoteEpubPublicationFingerprint(readerSource.url)
                    }
                    if (fingerprintAfterOpen == null || fingerprintAfterOpen != verifiedFingerprint) {
                        result.publication.close()
                        showError(getString(R.string.epub_open_error_file_changed))
                        return@launch
                    }
                    prepareAndAttachPublicationWhenResumed(
                        publication = result.publication,
                        prepare = {
                            val playlist = readerFile?.let { localFile ->
                                withContext(Dispatchers.IO) {
                                    EpubMediaOverlayParser.parse(localFile).items
                                }
                            }.orEmpty()
                            val positions = readerFile?.let { localFile ->
                                loadBoundedEpubContentPositionIndex(
                                    publication = result.publication,
                                    sourceFile = localFile
                                )
                            }
                            playlist to positions
                        }
                    ) { (playlist, positions) ->
                        mediaOverlayPlaylist = playlist
                        bookPositionIndex = positions
                        val explicitAnnotation = intent.getStringExtra(EXTRA_INITIAL_CFI)
                            ?.isNotBlank() == true
                        showPublication(
                            result.publication,
                            if (explicitAnnotation) null else persistedLocator ?: restoredLocator
                        )
                    }
                }
            }
        }
    }

    private fun showPublisherScriptBlockedNotice() {
        if (isFinishing || isDestroyed || isPreview) return
        if (!appPreferencesStore.read().showPublisherScriptBlockedNotice) return
        if (!::publisherScriptNoticeView.isInitialized) return
        publisherScriptNoticeVisible = true
        publisherScriptNoticeView.visibility = View.VISIBLE
        publisherScriptNoticeView.bringToFront()
    }

    private fun dismissPublisherScriptBlockedNotice(dontShowAgain: Boolean) {
        if (dontShowAgain) {
            val preferences = appPreferencesStore.read()
            appPreferencesStore.save(
                preferences.copy(showPublisherScriptBlockedNotice = false)
            )
        }
        publisherScriptNoticeVisible = false
        if (::publisherScriptNoticeView.isInitialized) {
            publisherScriptNoticeView.visibility = View.GONE
        }
    }

    private fun createReaderViews() {
        rootView = FrameLayout(this).apply {
            setBackgroundColor(readerContentBackgroundColor(readerPreferences))
        }
        readerViewport = FrameLayout(this).apply {
            setBackgroundColor(readerContentBackgroundColor(readerPreferences))
        }
        ViewCompat.setOnApplyWindowInsetsListener(readerViewport) { view, insets ->
            val navigationBarBottom = insets.getInsetsIgnoringVisibility(
                WindowInsetsCompat.Type.navigationBars()
            ).bottom
            val bottomInset = readerViewportBottomInset(
                navigationBarBottom,
                hideNavigationBar = appPreferencesStore.read().hideNavigationBarWhileReading
            )
            if (view.paddingBottom != bottomInset) {
                view.setPadding(view.paddingLeft, view.paddingTop, view.paddingRight, bottomInset)
                updateReaderViewportOverlaySpace?.invoke()
            }
            insets
        }

        rootView.addView(
            readerViewport,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        readerContainer = ContinuousScrollReaderContainer(this).apply {
            id = readerContainerId
            blockHorizontalSwipe = continuousScrollBlocksHorizontalSwipe(epubLayoutMode)
            setBackgroundColor(readerContentBackgroundColor(readerPreferences))
            setOnTouchListener { _, event -> handleReaderMarginTouch(event) }
        }
        readerViewport.addView(
            readerContainer,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        publisherScriptNoticeView = ComposeView(this).apply {
            visibility = View.GONE
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            setContent {
                EpubReaderMaterialTheme(selectedTheme) {
                    if (publisherScriptNoticeVisible) {
                        val background = readerContentBackgroundColor(readerPreferences)
                        PublisherScriptBlockedNotice(
                            backgroundColor = ComposeColor(background),
                            contentColor = ComposeColor(readerOverlayTextColor(background)),
                            onDismiss = { dismissPublisherScriptBlockedNotice(false) },
                            onDontShowAgain = { dismissPublisherScriptBlockedNotice(true) }
                        )
                    }
                }
            }
            ViewCompat.setOnApplyWindowInsetsListener(this) { view, insets ->
                val statusBarTop = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top
                (view.layoutParams as? FrameLayout.LayoutParams)?.let { params ->
                    val topMargin = statusBarTop + dpToPx(4)
                    if (params.topMargin != topMargin) {
                        params.topMargin = topMargin
                        view.layoutParams = params
                    }
                }
                insets
            }
        }
        readerViewport.addView(
            publisherScriptNoticeView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.START
            )
        )
        progressView = ProgressBar(this).also { progress ->
            readerViewport.addView(
                progress,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER
                )
            )
        }
        continuousChapterProgressView = ComposeView(this).apply {
            visibility = View.GONE
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            setContent {
                EpubReaderMaterialTheme(selectedTheme) {
                    if (continuousChapterTransitionActive) {
                        ContinuousChapterTransitionProgress(
                            progress = continuousChapterTransitionProgress,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
        readerViewport.addView(
            continuousChapterProgressView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dpToPx(96),
                Gravity.BOTTOM
            )
        )
        footerView = ComposeView(this).apply {
            visibility = View.GONE
            setContent {
                EpubReaderMaterialTheme(selectedTheme) {
                    key(footerRefreshTick) {
                        if (isPreview) {
                            ViewOnlyModeBanner(
                                onConfirmReadMode = ::enableReadMode,
                                progressPercent = currentPercent,
                                pageIndex = currentPage,
                                pageCount = currentPageCount,
                                compactFooter = true,
                                showBorder = readerPreferences.showHeaderFooterBorders,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            val progressReady = confirmedProgressDisplay || restoredDisplayProgress != null
                            EpubReaderProgressFooter(
                                status = currentProgressStatus(),
                                theme = selectedBackgroundTheme,
                                modifier = Modifier.fillMaxSize(),
                                customBackgroundColor = if (selectedUseCustomBackground) {
                                    selectedCustomBackgroundColor
                                } else {
                                    null
                                },
                                showBorder = readerPreferences.showHeaderFooterBorders,
                                showTimeAndBattery = readerPreferences.showTimeAndBattery,
                                showChapterTitle = readerPreferences.showChapterTitle,
                                showPageProgress = readerPreferences.showPageProgress,
                                progressReady = progressReady
                            )
                        }
                    }
                }
            }
        }
        readerViewport.addView(
            footerView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dpToPx(currentProgressFooterHeightDp()),
                Gravity.BOTTOM
            )
        )
        headerView = ComposeView(this).apply {
            visibility = if (readerPreferences.showHeader) View.VISIBLE else View.GONE
            setContent {
                EpubReaderMaterialTheme(selectedTheme) {
                    val textColor = when {
                        readerPreferences.useCustomTextColor ->
                            readerPreferences.customTextColor?.let {
                                androidx.compose.ui.graphics.Color(it)
                            }
                        readerPreferences.useCustomBackground ->
                            readerPreferences.customBackgroundColor?.let {
                                androidx.compose.ui.graphics.Color(customReaderBackgroundTextColor(it))
                            }
                        else -> androidx.compose.ui.graphics.Color(
                            android.graphics.Color.parseColor(selectedBackgroundTheme.foregroundCss)
                        )
                    } ?: androidx.compose.ui.graphics.Color.White
                    ReaderBookHeader(
                        title = displayTitle,
                        author = displayAuthor,
                        textColor = textColor,
                        showBorder = readerPreferences.showHeaderFooterBorders,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            ViewCompat.setOnApplyWindowInsetsListener(this) { view, insets ->
                updateReaderHeaderTopMargin(view, insets)
                applyReaderPadding()
                insets
            }
        }
        readerViewport.addView(
            headerView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dpToPx(EPUB_READER_PROGRESS_FOOTER_HEIGHT_DP),
                Gravity.TOP
            )
        )
        chromeView = ComposeView(this).apply {
            visibility = View.GONE
            setContent {
                EpubReaderMaterialTheme(selectedTheme) {
                    val context = LocalContext.current
                    val pagePositionCount = currentPageCount.coerceAtLeast(1)
                    ModernReaderChromeBackdrop(modifier = Modifier.fillMaxSize()) {
                        ReaderLightweightChrome(
                            title = if (isPreview) {
                                stringResource(R.string.epub_preview_title, displayTitle)
                            } else {
                            displayTitle
                        },
                        theme = selectedTheme,
                        positionKind = stringResource(R.string.epub_page_kind),
                        positionTitles = List(pagePositionCount) { index ->
                            context.getString(R.string.epub_page_position, index + 1)
                        },
                        currentPosition = currentPage,
                        currentProgression = currentResourceProgression.takeIf {
                            epubLayoutMode == ReaderLayoutMode.CONTINUOUS
                        },
                        onBackToReading = ::hideChrome,
                        onCloseBook = ::finishReader,
                        onOpenSettings = ::showOptions,
                        onOpenTypography = { showOptions("typography") },
                        onOpenAppearance = { showOptions("appearance") },
                        onToggleDarkLight = {
                            applyReaderPreferences(readerPreferences.toggledReaderLightDarkMode())
                        },
                        onPositionSelected = ::goToPage,
                        onProgressionSelected = ::goToProgression,
                        listPositionKind = stringResource(R.string.epub_chapter_kind),
                        listPositionTitles = chapterTitles,
                        currentListPosition = currentNavigationChapter,
                        onListPositionSelected = ::goToNavigationChapter,
                        listPositionEnabled = chapterPickerEnabled,
                        secondaryPositionKind = stringResource(R.string.epub_chapter_kind),
                        secondaryCurrentPosition = currentNavigationChapter,
                        secondaryPositionCount = chapterTitles.size,
                        onSecondaryPositionSelected = ::goToNavigationChapter,
                        onListenToNarration = if (
                            !continuousWebRouteActive && !isPreview &&
                                (mediaOverlayPlaylist.isNotEmpty() || ttsAvailable)
                        ) {
                            {
                                hideChrome()
                                showListenChoices()
                            }
                        } else null,
                        onOpenBookmarks = if (shouldShowEpubBookmarks(
                            isPreview = isPreview,
                            moduleAvailable = epubBookmarkModule.isAvailable,
                            bookId = bookId,
                            readerFileId = intent.getStringExtra(EXTRA_FILE_ID)
                        )) {
                            { showEpubBookmarks() }
                        } else null,
                        modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
        readerViewport.addView(
            chromeView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        optionsView = ComposeView(this).apply {
            visibility = View.GONE
            setContent {
                EpubReaderMaterialTheme(selectedTheme) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        EpubReaderDismissScrim(
                            contentDescription = stringResource(
                                R.string.epub_dismiss_reader_options_cd
                            ),
                            onDismiss = { hideOptions() }
                        )
                        EpubReaderOptionsBottomSheet(
                            title = if (isPreview) {
                                stringResource(R.string.epub_preview_title, displayTitle)
                            } else {
                                displayTitle
                            },
                            status = stringResource(
                                R.string.epub_options_status,
                                currentNavigationChapter + 1,
                                chapterTitles.size.coerceAtLeast(1),
                                currentPage + 1,
                                currentPageCount.coerceAtLeast(1)
                            ),
                            preferences = readerPreferences,
                            onPreferencesChange = ::applyReaderPreferences,
                            showTapZoneTutorialAfterChanges = showTapZoneTutorialAfterChanges,
                            onShowTapZoneTutorialAfterChangesChange = ::updateShowTapZoneTutorialAfterChanges,
                            onCustomFontRequest = ::chooseCustomFont,
                            onCustomFontRemove = ::removeCustomFont,
                            onApplyToAllLibraries = ::applyCurrentPreferencesToAllLibraries,
                            initialSection = readerOptionsInitialSection,
                            bookLanguage = remember(bookLanguageOverride, publication) { bookLanguageChoice() },
                            onBookLanguageChange = ::setBookLanguage,
                            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                        )
                    }
                }
            }
        }
        readerViewport.addView(
            optionsView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        tapZoneTutorialView = ComposeView(this).apply {
            visibility = View.GONE
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            setContent {
                EpubReaderMaterialTheme(selectedTheme) {
                    ReaderTapZoneTutorial(
                        onDismiss = ::hideTapZoneTutorial,
                        readingDirection = readingDirection,
                        tapZoneLayout = readerPreferences.tapZoneLayout,
                        tapZoneInvertMode = readerPreferences.tapZoneInvertMode,
                        highContrast = highContrastTapZoneTutorial,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
        readerViewport.addView(
            tapZoneTutorialView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        val epubImageViewerView = ComposeView(this).apply {
            setContent {
                EpubReaderMaterialTheme(selectedTheme) {
                    epubImageViewer?.let { (_, bitmap) ->
                        ComicPageImageViewer(
                            title = displayTitle,
                            pageIndex = currentPage,
                            bitmap = bitmap,
                            onDismiss = { epubImageViewer = null }
                        )
                    }
                }
            }
        }
        readerViewport.addView(
            epubImageViewerView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        optionsView.bringToFront()
        val audioPlayerOverlay = addReadiumAudioPlayerOverlay(
            rootView,
            readerViewport,
            bindViewportSpace = false
        )
        mediaOverlayView = ComposeView(this).apply {
            visibility = if (mediaOverlayPlayback.player == null) View.GONE else View.VISIBLE
            setContent {
                EpubReaderMaterialTheme(selectedTheme) {
                    val clip = mediaOverlayPlayback.activeClip
                    if (clip != null) {
                        EpubMediaOverlayControls(
                            speed = mediaOverlayPlayback.speed,
                            isPlaying = mediaOverlayPlayback.isPlaying,
                            canGoPrevious = (mediaOverlayPlayback.player?.currentMediaItemIndex ?: 0) > 0,
                            canGoNext = mediaOverlayPlayback.player?.let {
                                it.currentMediaItemIndex < it.mediaItemCount - 1
                            } == true,
                            onPlayPause = ::toggleMediaOverlayPlayback,
                            onPrevious = { seekMediaOverlayClip(-1) },
                            onNext = { seekMediaOverlayClip(1) },
                            onSpeedChange = ::setMediaOverlaySpeed,
                            onClose = ::closeMediaOverlayPlayback
                        )
                    }
                }
            }
        }
        rootView.addView(
            mediaOverlayView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            )
        )
        ttsView = ComposeView(this).apply {
            visibility = View.GONE
            setContent {
                EpubReaderOverlayTheme(selectedTheme) {
                    EpubTtsControls(
                        settings = ttsSettings,
                        isPlaying = ttsIsPlaying,
                        canGoPrevious = ttsCanGoPrevious,
                        canGoNext = ttsCanGoNext,
                        voiceLanguageTag = ttsVoiceLanguageTag,
                        voices = ttsVoices,
                        onPlayPause = ::toggleTtsPlayback,
                        onPrevious = ::previousTtsUtterance,
                        onNext = ::nextTtsUtterance,
                        onSettingsChange = ::applyTtsSettings,
                        onClose = ::closeTtsPlayback
                    )
                }
            }
        }
        rootView.addView(
            ttsView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            )
        )
        readerDialogHostView = ComposeView(this).apply {
            visibility = View.GONE
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            isClickable = false
            isFocusable = false
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                EpubReaderDialogHost(
                    theme = selectedTheme,
                    dialog = epubReaderDialog,
                    onDismiss = ::dismissEpubReaderDialog,
                    onAddBookmark = ::promptCreateEpubBookmark,
                    onSelectBookmark = ::showEpubBookmarkActions,
                    onOpenBookmark = { bookmark ->
                        dismissEpubReaderDialog()
                        openEpubBookmark(bookmark)
                    },
                    onEditBookmark = ::promptEditEpubBookmark,
                    onDeleteBookmark = ::confirmDeleteEpubBookmark,
                    onCreateBookmark = ::createEpubBookmark,
                    onUpdateBookmark = ::updateEpubBookmark,
                    onConfirmDeleteBookmark = ::deleteEpubBookmark,
                    onTtsContinue = ::continuePendingTtsPlayback,
                    onSelectListenChoice = { choice ->
                        dismissEpubReaderDialog()
                        performListenChoice(choice)
                    }
                )
            }
        }
        rootView.addView(
            readerDialogHostView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        updateReaderViewportOverlaySpace = bindReaderViewportAboveOverlays(
            readerViewport,
            listOf(audioPlayerOverlay, mediaOverlayView, ttsView)
        )
        setContentView(rootView)
        syncProgressFooter()
        syncReaderHeader()
        readerViewport.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            updateProgressFooterHeight()
            applyReaderPadding()
        }
        ViewCompat.requestApplyInsets(readerViewport)
    }

    private fun restoreReaderUi(savedInstanceState: Bundle?) {
        savedInstanceState ?: return
        tapZoneTutorialHasShown = savedInstanceState.getBoolean(STATE_READER_TUTORIAL_SHOWN)
        chromeView.visibility = if (
            savedInstanceState.getBoolean(STATE_READER_CHROME_VISIBLE)
        ) View.VISIBLE else View.GONE
        optionsView.visibility = if (
            savedInstanceState.getBoolean(STATE_READER_OPTIONS_VISIBLE)
        ) View.VISIBLE else View.GONE
        syncProgressFooter()
    }

    private fun discardRestoredNavigatorIfNeeded(savedInstanceState: Bundle?) {
        if (readerRestoreAction(savedInstanceState != null) != ReaderRestoreAction.REOPEN) return
        supportFragmentManager.findFragmentByTag(NAVIGATOR_TAG)?.let { restored ->
            supportFragmentManager.beginTransaction().remove(restored).commitNow()
        }
    }

    private fun installBackHandler() {
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    when {
                        epubReaderDialog != null -> dismissEpubReaderDialog()
                        optionsView.visibility == View.VISIBLE -> hideOptions()
                        chromeView.visibility == View.VISIBLE -> hideChrome()
                        else -> finishReader()
                    }
                }
            }
        )
    }

    private fun renderedPageLayoutKey(openedPublication: Publication): String? {
        if (!::readerContainer.isInitialized) return null
        return epubRenderedPageLayoutKey(
            readingOrderHrefs = openedPublication.readingOrder.map { it.url().toString() },
            viewportWidthPx = readerContainer.width,
            viewportHeightPx = readerContainer.height,
            contentPaddingLeftPx = readerContainer.paddingLeft,
            contentPaddingTopPx = readerContainer.paddingTop,
            contentPaddingRightPx = readerContainer.paddingRight,
            contentPaddingBottomPx = readerContainer.paddingBottom,
            densityDpi = resources.displayMetrics.densityDpi,
            systemFontScale = resources.configuration.fontScale,
            webViewVersion = WebView.getCurrentWebViewPackage()?.versionName.orEmpty(),
            twoPageSpreadActive = twoPageSpreadActive,
            spreadPageMarginCssPx = spreadPageMarginCssPx(),
            contentLanguage = currentContentLanguage(),
            preferences = readerPreferences
        )
    }

    private fun showPublication(openedPublication: Publication, requestedLocator: Locator? = null) {
        continuousWebController = null
        if (isFinishing || isDestroyed) {
            openedPublication.close()
            return
        }
        if (openedPublication.readingOrder.isEmpty()) {
            openedPublication.close()
            showError(getString(R.string.epub_no_readable_content))
            return
        }
        publication = openedPublication
        rendererHealthJob?.cancel()
        rendererHealthJob = null
        rendererHealthConfirmed = false
        rendererProbeAttemptCount = 0
        rendererProbeMissingWebViewCount = 0
        rendererProbeActiveMillis = 0L
        pendingRendererPagination = null
        pendingRendererLocator = null
        publicationLanguages = openedPublication.metadata.languages
        fallbackContentLanguage = epubNavigatorLanguage(currentContentLanguage())
        ttsAvailable = !isPreview && AndroidTtsNavigatorFactory(application, openedPublication) != null
        val navigationChapters = epubNavigationChapters(
            tableOfContents = openedPublication.tableOfContents,
            readingOrder = openedPublication.readingOrder,
            fallbackTitle = { index -> getString(R.string.epub_chapter_fallback, index + 1) }
        )
        chapterTitles = navigationChapters.chapters.map { it.title }
        chapterPickerEnabled = navigationChapters.chapterPickerEnabled
        chapterLinks = navigationChapters.chapters.map { it.link }
        chapterSpineIndices = navigationChapters.chapters.map { it.spineIndex }
        currentNavigationChapter = navigationChapterIndexFor(currentChapter)
        val validRequestedLocator = requestedLocator
            ?.takeIf { saved ->
                openedPublication.readingOrder.any { link ->
                    link.url().isEquivalent(saved.href.removeFragment())
                }
            }
        val serverPercent = intent.getFloatExtra(EXTRA_SERVER_PROGRESS_PERCENT, Float.NaN)
            .takeUnless(Float::isNaN)
        // The server value describes the moment the book was opened; later activity recreation
        // must not compare it with positions the user has since moved to.
        intent.removeExtra(EXTRA_SERVER_PROGRESS_PERCENT)
        val serverProgressWins = validRequestedLocator != null && shouldPreferServerProgress(
            serverPercent = serverPercent,
            lastReportedPercent = intent.getFloatExtra(EXTRA_LAST_REPORTED_PERCENT, Float.NaN)
                .takeUnless(Float::isNaN),
            locatorPercent = locatorOverallPercent(openedPublication, validRequestedLocator),
            preferServerProgress = readerPreferences.preferServerProgressOnReopen
        )
        val openAtPublicationEnd = intent.getBooleanExtra(EXTRA_OPEN_AT_PUBLICATION_END, false) &&
            !openAtPublicationEndConsumed
        if (openAtPublicationEnd) {
            openAtPublicationEndConsumed = true
            intent.removeExtra(EXTRA_OPEN_AT_PUBLICATION_END)
        }
        val initialLocator = when {
            openAtPublicationEnd -> locatorFromPercent(
                openedPublication,
                initialPercent = 100f,
                requestedChapter = openedPublication.readingOrder.lastIndex,
                initialPage = 0,
                initialPageCount = 1
            )
            serverProgressWins -> {
                staleNarrationPositionCleanup.serverProgressWon()
                locatorFromPercent(
                    openedPublication,
                    initialPercent = serverPercent,
                    requestedChapter = 0,
                    initialPage = 0,
                    initialPageCount = 1
                )
            }
            else -> validRequestedLocator ?: initialLocator(openedPublication)
        }
        latestReaderLocator = initialLocator
        val displayPosition = pendingRestoredDisplayPosition
        passiveRecoveryGuard.begin(
            displayPosition?.takeIf {
                epubLayoutMode == ReaderLayoutMode.PAGINATED &&
                    !serverProgressWins &&
                    epubPositionMatchesOpeningLocator(it, initialLocator)
            }
        )
        val openingSpineIndex = openedPublication.readingOrder.indexOfFirst { link ->
            link.url().isEquivalent(initialLocator.href.removeFragment())
        }
        val openingNavigationChapter = navigationChapterIndexFor(openingSpineIndex.coerceAtLeast(0))
        restoredDisplayProgress = restoredEpubDisplayProgress(
            position = displayPosition,
            openingLocator = initialLocator,
            openingChapterIndex = openingSpineIndex,
            chapterCount = openedPublication.readingOrder.size,
            layoutMode = epubLayoutMode,
            renderedLayoutKey = renderedPageLayoutKey(openedPublication)
        )?.copy(
            chapterNumber = openingNavigationChapter + 1,
            chapterCount = chapterTitles.size.coerceAtLeast(1),
            chapterTitle = chapterTitles.getOrNull(openingNavigationChapter)
        )
        restoredDisplayPosition = displayPosition?.takeIf { restoredDisplayProgress != null }
        pendingRestoredDisplayPosition = null
        syncProgressFooter()
        // Start the session where the reader actually opens, so reaching it is not counted as reading.
        readingSessionReporter.start(locatorOverallPercent(openedPublication, initialLocator))
        val paginationListener = object : EpubNavigatorFragment.PaginationListener {
            override fun onPageChanged(pageIndex: Int, totalPages: Int, locator: Locator) {
                val pagination = PendingEpubPagination(pageIndex, totalPages, locator)
                if (!rendererHealthConfirmed) {
                    pendingRendererPagination = pagination
                    return
                }
                applyEpubPagination(openedPublication, pagination)
            }
        }
        val navigatorListener = object : EpubNavigatorFragment.Listener {
            override fun onJumpToLocator(locator: Locator) {
                if (!passiveRecoveryGuard.isMovementExpected(SystemClock.elapsedRealtime())) {
                    expectSemanticReaderMovement(locator)
                }
            }

            @OptIn(ExperimentalReadiumApi::class)
            override fun shouldFollowInternalLink(
                link: Link,
                context: HyperlinkNavigator.LinkContext?
            ): Boolean {
                if (!isEpubFootnoteContext(context)) return true
                lastFootnoteNoteContentForTest = epubFootnoteNoteContent(context)
                // A FootnoteContext always means an in-place note. Never fall through to
                // navigation, even if the note HTML is blank; otherwise an image-link wrapper
                // could bypass the #417 confirmation and navigate anyway.
                showEpubFootnoteDialog(epubFootnoteNoteContent(context).orEmpty())
                return false
            }

            override fun onExternalLinkActivated(url: AbsoluteUrl) = Unit
        }
        val navigatorFactory = EpubNavigatorFactory(openedPublication)
        // Readium draws fixed-layout spreads itself, so those keep the container margins.
        fixedLayoutPublication =
            navigatorFactory.createPreferencesEditor(EpubPreferences()).layout == Layout.FIXED
        continuousWebRouteActive = shouldUseContinuousReadiumEpubRoute(
            layoutMode = epubLayoutMode,
            publicationLayout = if (fixedLayoutPublication) Layout.FIXED else Layout.REFLOWABLE,
            continuousAutoNavigation = readerPreferences.continuousAutoNavigation
        )
        if (continuousWebRouteActive) {
            showContinuousPublication(openedPublication, initialLocator)
            return
        }
        applyReaderPadding()
        val fragmentFactory = navigatorFactory.createFragmentFactory(
            initialLocator = initialLocator,
            initialPreferences = readiumPreferences(
                selectedTheme,
                fontScale,
                readerPreferences.lineSpacing,
                readingDirection,
                epubLayoutMode,
                selectedFontFamily,
                readerPreferences.wordSpacing,
                twoPageSpreadActive,
                spreadPageMarginCssPx(),
                readerPreferences.textAlignment,
                readerPreferences.hyphenation,
                fallbackContentLanguage,
                readerPreferences.customBackgroundColor,
                readerPreferences.customTextColor,
                readerPreferences.backgroundTheme,
                readerPreferences.useCustomBackground,
                readerPreferences.useCustomTextColor,
                systemDarkMode(),
                readerPreferences.paragraphSpacing
            ),
            listener = navigatorListener,
            paginationListener = paginationListener,
            configuration = EpubNavigatorFragment.Configuration(
                readiumCssRsProperties = epubSpreadRsProperties(twoPageSpreadActive),
                shouldApplyInsetsPadding = false,
                selectionActionModeCallback = highlightActionModeCallback()
            )
        )
        supportFragmentManager.fragmentFactory = fragmentFactory
        val fragment = fragmentFactory.instantiate(
            classLoader,
            EpubNavigatorFragment::class.java.name
        ) as EpubNavigatorFragment
        supportFragmentManager.beginTransaction()
            .replace(readerContainerId, fragment, NAVIGATOR_TAG)
            .commitNow()
        fragment.addInputListener(
            LibraryDirectionalNavigationAdapter(
                navigator = fragment,
                readingDirection = { readingDirection },
                tapZoneLayout = { readerPreferences.tapZoneLayout },
                tapZoneInvertMode = { readerPreferences.tapZoneInvertMode },
                onMenu = ::toggleChrome,
                onPageTurn = {
                    expectPageOrChapterReaderMovement()
                    endForegroundSync()
                },
                onPageTurnCancelled = ::cancelExpectedReaderMovement,
                animatedTransition = { readerPreferences.pageTurnAnimationEnabled },
                onSwipeStarted = { pageSwipeActive = true },
                onSwipeFinished = { horizontalOffset ->
                    pageSwipeActive = false
                    finishPageOrChapterReaderSwipe(
                        horizontalOffset = horizontalOffset,
                        chapterCount = openedPublication.readingOrder.size
                    )
                }
            )
        )
        navigator = fragment
        restoreRetainedMediaOverlayPlayback()
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                fragment.currentLocator.collect { locator ->
                    if (rendererHealthConfirmed) {
                        recordVisualLocator(locator)
                        pendingContinuousPreviousChapterEndHref?.let { targetHref ->
                            if (targetHref == locator.href.removeFragment().toString()) {
                                pendingContinuousPreviousChapterEndHref = null
                                val endLocator = locator.copyWithLocations(progression = 1.0)
                                expectSemanticReaderMovement(endLocator)
                                if (!fragment.go(endLocator)) cancelExpectedReaderMovement()
                            }
                        }
                        pendingAnnotationReanchor?.let { target ->
                            pendingAnnotationReanchor = null
                            if (locator != target) {
                                expectSemanticReaderMovement(target)
                                if (!fragment.go(target)) cancelExpectedReaderMovement()
                            }
                        }
                    } else {
                        pendingRendererLocator = locator
                    }
                    if (highlightAnnotations.isNotEmpty()) {
                        refreshHighlightDecorations()
                    }
                }
            }
        }
        applyReaderPadding()
        startRendererHealthCheck(fragment, openedPublication)
    }

    @OptIn(ExperimentalReadiumApi::class)
    private fun continuousWebPreferences(): ReflowableWebPreferences = ReflowableWebPreferences(
        backgroundColor = ReadiumColor(
            if (readerPreferences.useCustomBackground) {
                readerPreferences.customBackgroundColor
                    ?: readerPreferences.backgroundTheme.backgroundColor
            } else readerPreferences.backgroundTheme.backgroundColor
        ),
        textColor = ReadiumColor(
            readerPreferences.customTextColor
                ?: cssHexColorInt(readerPreferences.backgroundTheme.foregroundCss)
        ),
        linkColor = ReadiumColor(cssHexColorInt(readerPreferences.backgroundTheme.linkCss)),
        fontSize = fontScale.coerceIn(MIN_EPUB_FONT_SCALE, MAX_EPUB_FONT_SCALE).toDouble(),
        lineHeight = readiumEpubLineHeight(readerPreferences.lineSpacing),
        wordSpacing = readiumEpubWordSpacing(readerPreferences.wordSpacing),
        paragraphSpacing = readiumEpubParagraphSpacing(readerPreferences.paragraphSpacing),
        textAlign = readiumEpubTextAlign(readerPreferences.textAlignment),
        hyphens = epubHyphenationActive(readerPreferences.textAlignment, readerPreferences.hyphenation),
        language = fallbackContentLanguage?.let(::ReadiumLanguage),
        fontFamily = readiumFontFamily(selectedFontFamily),
        readingProgression = readiumEpubReadingProgression(readingDirection),
        minMargins = continuousEpubMinMargins(),
        scroll = true,
        overridePublisherColors = true,
    )

    @OptIn(ExperimentalReadiumApi::class)
    private fun showContinuousPublication(
        openedPublication: Publication,
        initialLocator: Locator,
    ) {
        val factory = ReflowableWebRenditionFactory(application, openedPublication)
        if (factory == null) {
            openedPublication.close()
            showError(getString(R.string.epub_no_readable_content))
            return
        }
        fixedLayoutPublication = false
        rendererHealthConfirmed = true
        applyReaderPadding()
        lifecycleScope.launch {
            val state = factory.createRenditionState(
                initialPreferences = continuousWebPreferences(),
                initialLocation = ReflowableWebGoLocation(initialLocator),
            ).fold(
                onSuccess = { it },
                onFailure = {
                    openedPublication.close()
                    showError(getString(R.string.epub_no_readable_content))
                    null
                }
            ) ?: return@launch
            if (isFinishing || isDestroyed) {
                openedPublication.close()
                return@launch
            }
            readerContainer.removeAllViews()
            readerContainer.addView(
                ComposeView(this@ReadiumEpubReaderActivity).apply {
                    setContent {
                        EpubReaderMaterialTheme(selectedTheme) {
                            ContinuousReadiumEpubNavigator(
                                state = state,
                                tapZoneLayout = readerPreferences.tapZoneLayout,
                                readingDirection = readingDirection,
                                tapZoneInvertMode = readerPreferences.tapZoneInvertMode,
                                onTapAction = ::handleReaderTapZoneAction,
                                onLocatorChanged = { locator -> recordVisualLocator(locator) },
                                onControllerChanged = { controller ->
                                    continuousWebController = controller
                                },
                            )
                        }
                    }
                },
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
            progressView?.visibility = View.GONE
        }
    }

    private fun applyEpubPagination(
        openedPublication: Publication,
        pagination: PendingEpubPagination
    ): Boolean {
        val (pageIndex, totalPages, locator) = pagination
        val pageChapter = openedPublication.readingOrder.indexOfFirst { link ->
            link.url().isEquivalent(locator.href.removeFragment())
        }
        val validPage = pageChapter >= 0 && totalPages > 0 && pageIndex in 0 until totalPages
        val pageMoved = pageChapter != currentChapter || pageIndex != currentPage
        val canonicalCandidate = locator.toEpubCanonicalPosition()
        val commitProgress = validPage && passiveRecoveryGuard.shouldCommitVisualUpdate(
            chapterIndex = pageChapter,
            pageIndex = pageIndex,
            candidate = canonicalCandidate,
            nowMillis = SystemClock.elapsedRealtime()
        )
        val visualLocatorAccepted = validPage && acceptVisualLocator(locator, pageMoved)
        if (!shouldApplyEpubPagination(validPage, visualLocatorAccepted)) return false

        currentPage = pageIndex
        currentPageCount = totalPages
        val layoutKey = renderedPageLayoutKey(openedPublication)
        if (layoutKey != null) {
            renderedPageLedger = updateEpubRenderedPageLedger(
                current = renderedPageLedger,
                layoutKey = layoutKey,
                readingOrderCount = openedPublication.readingOrder.size,
                chapterIndex = pageChapter,
                pageIndex = pageIndex,
                pageCount = totalPages
            )
            renderedPageChapterIndex = pageChapter
            renderedPageLocator = canonicalCandidate
        } else {
            renderedPageChapterIndex = null
            renderedPageLocator = null
            currentRenderedOverallPosition = null
        }
        val navigatorAtEnd = isRenderedEpubPublicationEnd(
            layoutMode = epubLayoutMode,
            pageIndex = pageIndex,
            pageCount = totalPages,
            chapterIndex = pageChapter,
            chapterCount = openedPublication.readingOrder.size
        )
        renderedEndPosition = canonicalCandidate.takeIf { navigatorAtEnd }
        val visualLocatorApplied = applyAcceptedVisualLocator(
            locator = locator,
            navigatorAtEnd = navigatorAtEnd,
            commitProgress = commitProgress
        )
        if (visualLocatorApplied) {
            if (commitProgress) {
                confirmProgressDisplay()
            } else {
                showPassiveRecoveryDisplay()
            }
        }
        return visualLocatorApplied
    }

    private fun startRendererHealthCheck(
        fragment: EpubNavigatorFragment,
        openedPublication: Publication
    ) {
        rendererHealthJob?.cancel()
        if (this !is SoftwareRenderedEpubReaderActivity) {
            rendererHealthJob = null
            rendererHealthConfirmed = true
            completeRendererStartup(fragment, openedPublication)
            return
        }
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            rendererHealthJob = null
            return
        }
        rendererHealthJob = lifecycleScope.launch {
            var healthy = false
            while (
                !healthy &&
                navigator === fragment &&
                rendererProbeActiveMillis < EPUB_RENDERER_PROBE_TIMEOUT_MILLIS
            ) {
                if (
                    !shouldRunEpubRendererProbe(
                        lifecycleStarted = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED),
                        deviceInteractive = powerManager?.isInteractive == true
                    )
                ) {
                    delay(EPUB_RENDERER_PROBE_RETRY_MILLIS)
                    continue
                }
                val activeCycleStartedAt = SystemClock.elapsedRealtime()
                val webView = fragment.view?.largestVisibleWebView()
                rendererProbeAttemptCount += 1
                if (webView == null) rendererProbeMissingWebViewCount += 1
                try {
                    val result = webView?.let { candidate ->
                        withTimeoutOrNull(EPUB_RENDERER_PROBE_ATTEMPT_TIMEOUT_MILLIS) {
                            val response = CompletableDeferred<String?>()
                            candidate.evaluateJavascript(EPUB_RENDERER_PROBE_SCRIPT) { value ->
                                response.complete(value)
                            }
                            response.await()
                        }
                    }
                    healthy = isHealthyEpubRendererProbeResult(result)
                    if (!healthy) delay(EPUB_RENDERER_PROBE_RETRY_MILLIS)
                } finally {
                    rendererProbeActiveMillis += (
                        SystemClock.elapsedRealtime() - activeCycleStartedAt
                        ).coerceAtLeast(0L)
                }
            }
            if (navigator !== fragment || isFinishing || isDestroyed) return@launch
            if (!healthy) {
                if (
                    !shouldRunEpubRendererProbe(
                        lifecycleStarted = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED),
                        deviceInteractive = powerManager?.isInteractive == true
                    )
                ) return@launch
                pendingRendererPagination = null
                pendingRendererLocator = null
                showError(getString(R.string.epub_renderer_start_failed))
                return@launch
            }

            rendererHealthConfirmed = true
            completeRendererStartup(fragment, openedPublication)
        }
    }

    private fun completeRendererStartup(
        fragment: EpubNavigatorFragment,
        openedPublication: Publication
    ) {
        val pagination = pendingRendererPagination.also { pendingRendererPagination = null }
        val locator = pendingRendererLocator.also { pendingRendererLocator = null }
        val paginationApplied = pagination?.let { applyEpubPagination(openedPublication, it) } == true
        val locatorNeedsSeparateApply = shouldApplyEpubLocatorSeparately(
            layoutMode = epubLayoutMode,
            hasLocator = locator != null,
            paginationApplied = paginationApplied,
            paginationMatchesLocator = pagination?.locator == locator
        )
        if (locatorNeedsSeparateApply) {
            recordVisualLocator(requireNotNull(locator))
        }
        pendingAnnotationReanchor?.let { target ->
            pendingAnnotationReanchor = null
            if (fragment.currentLocator.value != target) {
                expectSemanticReaderMovement(target)
                if (!fragment.go(target)) cancelExpectedReaderMovement()
            }
        }

        if (epubAnnotationFeaturesEnabled(intent)) {
            fragment.addDecorationListener(HIGHLIGHT_DECORATION_GROUP, highlightDecorationListener)
            loadHighlights(openedPublication)
        } else if (isPreview) {
            applyPreviewAnnotationDecoration(fragment, openedPublication)
        }
        if (!isPreview && epubBookmarkModule.isAvailable) refreshEpubBookmarks(showList = false)
        startEpubImageGestureBridge(fragment)
        progressView?.visibility = View.GONE
        if (showTapZoneTutorialAfterChanges && !tapZoneTutorialHasShown) showTapZoneTutorial()
        restoreTtsPositionAfterRecreation(openedPublication)
    }

    private fun View.largestVisibleWebView(): WebView? {
        val candidates = mutableListOf<WebView>()
        fun collect(view: View) {
            if (view is WebView) candidates += view
            if (view is ViewGroup) {
                for (index in 0 until view.childCount) collect(view.getChildAt(index))
            }
        }
        collect(this)
        return candidates
            .filter { it.isShown && it.width > 0 && it.height > 0 }
            .maxByOrNull { candidate ->
                val visible = Rect()
                if (candidate.getGlobalVisibleRect(visible)) visible.width() * visible.height() else 0
            }
    }

    private fun showListenChoices() {
        val hasPublisherNarration = mediaOverlayPlaylist.isNotEmpty()
        val hasTextToSpeech = ttsAvailable
        val canKeepListening = validTtsLocator(lastTtsLocator) != null
        val choices = epubListenChoices(
            hasPublisherNarration = hasPublisherNarration,
            hasTextToSpeech = hasTextToSpeech,
            canKeepListening = canKeepListening
        )
        if (choices.isEmpty()) {
            Toast.makeText(this, getString(R.string.epub_listen_nothing_available), Toast.LENGTH_LONG)
                .show()
            return
        }
        if (choices.size == 1) {
            performListenChoice(choices.single())
            return
        }
        setReaderDialog(EpubReaderDialogContent.ListenChoices(choices))
    }

    private fun performListenChoice(choice: EpubListenChoice) {
        when (choice) {
            EpubListenChoice.PUBLISHER_NARRATION -> startMediaOverlayPlayback()
            EpubListenChoice.TTS_FROM_HERE,
            EpubListenChoice.TTS_KEEP_LISTENING -> requestTtsPlayback(choice)
        }
    }

    private fun requestTtsPlayback(
        choice: EpubListenChoice,
        restoredLocator: Locator? = null,
        selectionText: String? = null,
        playWhenReady: Boolean = true
    ) {
        if (isPreview) return
        val preferences = getSharedPreferences(TTS_PRIVACY_PREFERENCES, MODE_PRIVATE)
        if (preferences.getBoolean(TTS_PRIVACY_ACKNOWLEDGED, false)) {
            startTtsPlayback(
                choice,
                restoredLocator = restoredLocator,
                selectionText = selectionText,
                playWhenReady = playWhenReady
            )
            return
        }
        pendingTtsPrivacyRequest = PendingTtsPrivacyRequest(
            choice = choice,
            restoredLocator = restoredLocator,
            selectionText = selectionText,
            playWhenReady = playWhenReady
        )
        setReaderDialog(EpubReaderDialogContent.TtsPrivacy)
    }

    private fun continuePendingTtsPlayback() {
        val request = pendingTtsPrivacyRequest ?: return
        pendingTtsPrivacyRequest = null
        setReaderDialog(null)
        getSharedPreferences(TTS_PRIVACY_PREFERENCES, MODE_PRIVATE)
            .edit()
            .putBoolean(TTS_PRIVACY_ACKNOWLEDGED, true)
            .apply()
        startTtsPlayback(
            request.choice,
            restoredLocator = request.restoredLocator,
            selectionText = request.selectionText,
            playWhenReady = request.playWhenReady
        )
    }

    private fun startTtsPlayback(
        choice: EpubListenChoice,
        restoredLocator: Locator? = null,
        selectionText: String? = null,
        playWhenReady: Boolean = true
    ) {
        ttsServiceBinder?.state?.value?.takeIf {
            it.ownerToken == ttsOwnerToken && it.readerKey == readerKey && it.hasSession &&
                choice == EpubListenChoice.TTS_KEEP_LISTENING && restoredLocator == null &&
                ttsStartJob == null && pendingTtsSpec == null
        }?.let {
            closeMediaOverlayPlayback()
            ttsView.visibility = View.VISIBLE
            updateReaderViewportOverlaySpace?.invoke()
            ttsServiceBinder?.play(ttsOwnerToken)
            return
        }
        val visualNavigator = navigator
        if (!ttsAvailable || visualNavigator == null) {
            Toast.makeText(this, getString(R.string.tts_unavailable_for_epub), Toast.LENGTH_LONG).show()
            return
        }
        val requestedLocator = restoredLocator ?: when (choice) {
            EpubListenChoice.TTS_KEEP_LISTENING -> validTtsLocator(lastTtsLocator)
            EpubListenChoice.TTS_FROM_HERE -> null
            EpubListenChoice.PUBLISHER_NARRATION -> null
        }
        (application as BookOrbitApplication).audioPlaybackController.pause()
        closeMediaOverlayPlayback()
        cancelPendingTtsStart()
        EpubTtsModuleImpl.stop(applicationContext, ttsOwnerToken)
        val requestAccountEpoch = EpubTtsModuleImpl.currentAccountEpoch()
        val requestId = EpubTtsModuleImpl.beginRequest()
        ttsStartRequestId = requestId
        EpubTtsModuleImpl.start(
            applicationContext,
            ownerToken = ttsOwnerToken,
            requestId = requestId,
            accountEpoch = requestAccountEpoch,
            readerKey = readerKey,
            title = displayTitle
        )
        ttsServiceConnection?.bind()
        lateinit var startJob: Job
        startJob = lifecycleScope.launch(start = CoroutineStart.LAZY) {
            var handedOffToService = false
            try {
                val initialLocator = requestedLocator ?: if (
                    choice == EpubListenChoice.TTS_FROM_HERE
                ) {
                    (visualNavigator as? VisualNavigator)?.firstVisibleElementLocator()
                } else {
                    null
                }
                if (ttsStartRequestId != requestId ||
                    !EpubTtsModuleImpl.isCurrentRequest(requestId) ||
                    !EpubTtsModuleImpl.isCurrentAccount(requestAccountEpoch)
                ) return@launch
                val filePath = intent.getStringExtra(EXTRA_FILE_PATH).orEmpty()
                if (!File(filePath).isFile || isFinishing || isDestroyed) return@launch
                val spec = EpubTtsSessionSpec(
                    ownerToken = ttsOwnerToken,
                    requestId = requestId,
                    accountEpoch = requestAccountEpoch,
                    readerKey = readerKey,
                    libraryId = libraryId,
                    bookId = bookId,
                    fileId = intent.getStringExtra(EXTRA_FILE_ID),
                    filePath = filePath,
                    publicationFingerprint = publicationFingerprint,
                    title = displayTitle,
                    initialLocator = initialLocator,
                    selectionText = selectionText,
                    settings = ttsSettings,
                    languageTag = epubTtsLanguage(currentContentLanguage()),
                    playWhenReady = playWhenReady
                )
                if (ttsStartRequestId != requestId ||
                    !EpubTtsModuleImpl.isCurrentRequest(requestId) ||
                    !EpubTtsModuleImpl.isCurrentAccount(requestAccountEpoch)
                ) return@launch
                pendingTtsSpec = spec
                ttsView.visibility = View.VISIBLE
                updateReaderViewportOverlaySpace?.invoke()
                openPendingTtsSession()
                handedOffToService = true
            } catch (error: CancellationException) {
                throw error
            } catch (_: Throwable) {
                Toast.makeText(
                    this@ReadiumEpubReaderActivity,
                    getString(R.string.tts_no_readable_position),
                    Toast.LENGTH_LONG
                ).show()
            } finally {
                if (!handedOffToService) {
                    EpubTtsModuleImpl.cancelRequest(requestId)
                    EpubTtsModuleImpl.stop(applicationContext, ttsOwnerToken, requestId)
                    if (ttsStartRequestId == requestId) ttsStartRequestId = null
                }
            }
        }
        ttsStartJob = startJob
        startJob.invokeOnCompletion {
            if (ttsStartJob === startJob) ttsStartJob = null
        }
        startJob.start()
    }

    /**
     * Follows a read-aloud session that is still running for this reader after recreation. The
     * saved read-aloud position ([restoredTtsLocator]) is not followed: without a live session it
     * is only where listening last stopped, and jumping there would pull the reader back from where
     * it has read since. It stays available as the "Keep listening" start point.
     */
    private fun restoreTtsPositionAfterRecreation(openedPublication: Publication) {
        val locator = ttsServiceBinder?.state?.value
            ?.takeIf { it.ownerToken == ttsOwnerToken && it.readerKey == readerKey && it.hasSession }
            ?.locator
        restoredTtsLocator = null
        locator?.takeIf { candidate ->
            openedPublication.readingOrder.any { link ->
                link.url().isEquivalent(candidate.href.removeFragment())
            }
        }?.let(::handleTtsLocation)
    }

    private fun validTtsLocator(locator: Locator?): Locator? {
        val candidate = locator ?: return null
        val openedPublication = publication ?: return null
        return candidate.takeIf {
            openedPublication.readingOrder.any { link ->
                link.url().isEquivalent(candidate.href.removeFragment())
            }
        }
    }

    private fun bindTtsService() {
        if (ttsServiceConnection != null) return
        ttsServiceConnection = EpubTtsServiceConnection(
            context = applicationContext,
            onConnected = { service ->
                ttsServiceBinder = service
                observeTtsService(service)
                dropStaleNarrationPosition()
                openPendingTtsSession()
            },
            onDisconnected = {
                ttsServiceBinder = null
                ttsServiceStateJob?.cancel()
                ttsServiceStateJob = null
            }
        ).also(EpubTtsServiceConnection::bind)
    }

    private fun openPendingTtsSession() {
        val service = ttsServiceBinder ?: return
        val spec = pendingTtsSpec ?: return
        pendingTtsSpec = null
        if (!service.open(spec) && ttsStartRequestId == spec.requestId) {
            ttsStartRequestId = null
        }
    }

    private fun observeTtsService(service: EpubTtsPlaybackService.PlaybackBinder) {
        ttsServiceStateJob?.cancel()
        ttsServiceStateJob = lifecycleScope.launch {
            service.state.collect { state ->
                if (state.completedOwnerToken == ttsOwnerToken &&
                    state.completionSerial > lastTtsCompletionSerial
                ) {
                    lastTtsCompletionSerial = state.completionSerial
                    lastTtsLocator = null
                }
                if (state.ownerToken != ttsOwnerToken) {
                    hideInactiveTtsControls()
                    return@collect
                }
                maybeShowTtsVoiceCompatibilityWarning(state)
                if (state.failure != null && state.failureSerial > lastTtsFailureSerial) {
                    lastTtsFailureSerial = state.failureSerial
                    showTtsFailure(state.failure)
                    return@collect
                }
                if (state.readerKey != readerKey || !state.hasSession) {
                    hideInactiveTtsControls()
                    return@collect
                }
                val wasPlaying = ttsIsPlaying
                ttsSettings = state.settings.normalized()
                ttsVoiceLanguageTag = state.voiceLanguageTag
                ttsVoices = state.voices
                ttsIsPlaying = state.isPlaying
                ttsCanGoPrevious = state.canGoPrevious
                ttsCanGoNext = state.canGoNext
                ttsView.visibility = View.VISIBLE
                updateReaderViewportOverlaySpace?.invoke()
                if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                    when {
                        state.isPlaying && !wasPlaying -> readingSessionReporter.resume(progressPercentForReporting())
                        !state.isPlaying && wasPlaying -> readingSessionReporter.pause(progressPercentForReporting())
                    }
                }
                state.locator?.takeIf { it != lastHandledTtsLocator }?.let(::handleTtsLocation)
            }
        }
    }

    private fun hideInactiveTtsControls() {
        val wasPlaying = ttsIsPlaying
        ttsIsPlaying = false
        ttsCanGoPrevious = false
        ttsCanGoNext = false
        ttsVoiceLanguageTag = null
        ttsVoices = emptyList()
        if (wasPlaying && !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            readingSessionReporter.pause(progressPercentForReporting())
        }
        if (::ttsView.isInitialized) {
            ttsView.visibility = View.GONE
            updateReaderViewportOverlaySpace?.invoke()
        }
    }

    private fun handleTtsLocation(locator: Locator) {
        lastHandledTtsLocator = locator
        lastTtsLocator = locator
        val visual = navigator ?: return
        expectSemanticReaderMovement(locator)
        if (epubLayoutMode != ReaderLayoutMode.PAGINATED) updateLocation(locator)
        lifecycleScope.launch {
            runCatching {
                visual.applyDecorations(
                    listOf(
                        Decoration(
                            id = "epub-tts-current",
                            locator = locator,
                            style = Decoration.Style.Highlight(
                                tint = highlightTintForColor("yellow"),
                                isActive = true
                            )
                        )
                    ),
                    EPUB_TTS_DECORATION_GROUP
                )
                if (!visual.go(locator, animated = false)) cancelExpectedReaderMovement()
            }.onFailure { cancelExpectedReaderMovement() }
        }
    }

    /** Narration of this book is running in the service, possibly started by an earlier reader screen. */
    private fun bookNarrationActive(): Boolean = ttsServiceBinder?.state?.value?.let { state ->
        state.readerKey == readerKey && state.hasSession
    } == true

    /** Called from both updateLocation and the service connection, whichever completes the conditions last. */
    private fun dropStaleNarrationPosition() {
        if (staleNarrationPositionCleanup.shouldDrop(ttsServiceBinder != null, ::bookNarrationActive)) {
            lastTtsLocator = null
            ttsPositionStore.remove(readerKey)
        }
    }

    private fun hasActiveTtsSession(): Boolean = ttsServiceBinder?.state?.value?.let { state ->
        state.ownerToken == ttsOwnerToken && state.readerKey == readerKey && state.hasSession
    } == true

    private fun toggleTtsPlayback() {
        val active = ttsServiceBinder ?: return
        if (ttsIsPlaying) {
            active.pause(ttsOwnerToken)
        } else {
            active.play(ttsOwnerToken)
        }
    }

    private fun previousTtsUtterance() {
        ttsServiceBinder?.previous(ttsOwnerToken)
    }

    private fun nextTtsUtterance() {
        ttsServiceBinder?.next(ttsOwnerToken)
    }

    private fun applyTtsSettings(settings: EpubTtsSettings) {
        val normalized = settings.normalized()
        ttsSettings = normalized
        appPreferencesStore.saveEpubTtsSettings(normalized)
        ttsServiceBinder?.setSettings(normalized, ttsOwnerToken)
    }

    private fun maybeShowTtsVoiceCompatibilityWarning(state: EpubTtsServiceState) {
        if (!state.voiceCompatibilityConfirmationRequired ||
            state.isPreparing || state.failure != null ||
            state.voiceCompatibilityWarningSerial <= lastTtsVoiceCompatibilityWarningSerial ||
            !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) || isFinishing
        ) return
        lastTtsVoiceCompatibilityWarningSerial = state.voiceCompatibilityWarningSerial
        showTtsVoiceCompatibilityWarning()
    }

    private fun showTtsVoiceCompatibilityWarning() {
        AlertDialog.Builder(this)
            .setTitle(R.string.tts_voice_compatibility_title)
            .setMessage(R.string.tts_voice_compatibility_message)
            .setPositiveButton(R.string.common_continue) { _, _ ->
                ttsServiceBinder?.confirmVoiceCompatibility(ttsOwnerToken)
            }
            .setNegativeButton(R.string.common_cancel) { _, _ -> closeTtsPlayback() }
            .setOnCancelListener { closeTtsPlayback() }
            .show()
    }

    private fun showTtsFailure(error: EpubTtsFailureKind) {
        val voiceLanguageTag = ttsVoiceLanguageTag
        val failedVoiceId = voiceLanguageTag?.let(ttsSettings.voiceIds::get)
        val recoveryLocator = validTtsLocator(lastTtsLocator)
        val alternativeVoices = ttsVoices.filterNot { it.id == failedVoiceId }
        if (error == EpubTtsFailureKind.LANGUAGE_DATA) {
            closeTtsPlayback()
            AlertDialog.Builder(this)
                .setTitle(getString(R.string.tts_voice_data_missing_title))
                .setMessage(getString(R.string.tts_voice_data_missing_message))
                .setPositiveButton(getString(R.string.tts_install_voice)) { _, _ ->
                    AndroidTtsEngine.requestInstallVoice(applicationContext)
                }
                .setNegativeButton(getString(R.string.common_cancel), null)
                .show()
        } else if (voiceLanguageTag != null && failedVoiceId != null) {
            val nextSettings = ttsSettings.copy(
                voiceIds = ttsSettings.voiceIds - voiceLanguageTag
            )
            closeTtsPlayback()
            applyTtsSettings(nextSettings)
            requestTtsPlayback(
                EpubListenChoice.TTS_KEEP_LISTENING,
                restoredLocator = recoveryLocator,
                playWhenReady = false
            )
            AlertDialog.Builder(this)
                .setTitle(getString(R.string.tts_voice_failed_title))
                .setMessage(getString(R.string.tts_voice_failed_default_message))
                .setPositiveButton(getString(R.string.epub_ok), null)
                .show()
        } else if (voiceLanguageTag != null && alternativeVoices.isNotEmpty()) {
            val choices = listOf<EpubTtsVoice?>(null) + alternativeVoices
            val message = if (error == EpubTtsFailureKind.NETWORK) {
                getString(R.string.tts_voice_failed_network_alternative)
            } else {
                getString(R.string.tts_voice_failed_alternative)
            }
            AlertDialog.Builder(this)
                .setTitle(getString(R.string.tts_voice_failed_title))
                .setMessage(message)
                .setItems(
                    choices.map { voice ->
                        voice?.displayName(this) ?: getString(R.string.tts_default_android_voice)
                    }.toTypedArray()
                ) { _, index ->
                    val selectedVoice = choices[index]
                    val nextSettings = ttsSettings.copy(
                        voiceIds = if (selectedVoice == null) {
                            ttsSettings.voiceIds - voiceLanguageTag
                        } else {
                            ttsSettings.voiceIds + (voiceLanguageTag to selectedVoice.id)
                        }
                    )
                    applyTtsSettings(nextSettings)
                    requestTtsPlayback(
                        EpubListenChoice.TTS_KEEP_LISTENING,
                        restoredLocator = recoveryLocator
                    )
                }
                .setNegativeButton(getString(R.string.common_cancel), null)
                .show()
        } else {
            closeTtsPlayback()
            val message = if (error == EpubTtsFailureKind.NETWORK) {
                getString(R.string.tts_voice_failed_network)
            } else {
                getString(R.string.tts_voice_failed_generic)
            }
            Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        }
    }

    private fun closeTtsPlayback() {
        cancelPendingTtsStart()
        ttsServiceBinder?.stop(ttsOwnerToken)
        EpubTtsModuleImpl.stop(applicationContext, ttsOwnerToken)
        ttsIsPlaying = false
        ttsCanGoPrevious = false
        ttsCanGoNext = false
        ttsVoiceLanguageTag = null
        ttsVoices = emptyList()
        if (::ttsView.isInitialized) {
            ttsView.visibility = View.GONE
            updateReaderViewportOverlaySpace?.invoke()
        }
        val visual = navigator
        if (visual != null && !isDestroyed) {
            lifecycleScope.launch {
                runCatching { visual.applyDecorations(emptyList(), EPUB_TTS_DECORATION_GROUP) }
            }
        }
    }

    private fun cancelPendingTtsStart() {
        val requestId = ttsStartRequestId
        ttsStartJob?.cancel()
        ttsStartJob = null
        pendingTtsSpec = null
        ttsStartRequestId = null
        requestId?.let(EpubTtsModuleImpl::cancelRequest)
    }

    private fun startMediaOverlayPlayback(targetClipIndex: Int? = null) {
        closeTtsPlayback()
        mediaOverlayPlayback.player?.let { retainedPlayer ->
            val targetIndex = targetClipIndex?.let { requested ->
                mediaOverlayPlayback.playableClips.indexOfFirst { it.clip.index == requested }
            }
            if (targetIndex != null && targetIndex < 0) {
                Toast.makeText(
                    this,
                    getString(R.string.epub_narration_sentence_unavailable),
                    Toast.LENGTH_LONG
                ).show()
                return
            }
            retainedPlayer.pause()
            mediaOverlayStartupNavigationPending = true
            if (targetIndex != null) retainedPlayer.seekTo(targetIndex, 0L)
            val activeIndex = targetIndex ?: retainedPlayer.currentMediaItemIndex
            val clip = mediaOverlayPlayback.playableClips.getOrNull(activeIndex)?.clip
            if (clip == null) {
                mediaOverlayStartupNavigationPending = false
                Toast.makeText(
                    this,
                    getString(R.string.epub_narration_sentence_unavailable),
                    Toast.LENGTH_LONG
                ).show()
                return
            }
            mediaOverlayPlayback.updateClip(clip)
            EpubMediaOverlayPositionStore(this).write(readerKey, clip.textHref, clip.textFragment)
            mediaOverlayView.visibility = View.VISIBLE
            updateReaderViewportOverlaySpace?.invoke()
            lifecycleScope.launch {
                try {
                    if (navigateToAndHighlightMediaOverlayClip(clip)) {
                        if (mediaOverlayPlayback.player === retainedPlayer && !isFinishing && !isDestroyed) {
                            retainedPlayer.play()
                        }
                    } else {
                        Toast.makeText(
                            this@ReadiumEpubReaderActivity,
                            getString(R.string.epub_narration_location_failed),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                } finally {
                    mediaOverlayStartupNavigationPending = false
                }
            }
            return
        }
        val file = intent.getStringExtra(EXTRA_FILE_PATH)?.let(::File)
        val source = file?.takeIf(File::isFile)
        if (source == null || mediaOverlayPlaylist.isEmpty()) {
            Toast.makeText(this, getString(R.string.epub_narration_none_available), Toast.LENGTH_LONG)
                .show()
            return
        }
        lifecycleScope.launch {
            val playable = runCatching {
                EpubMediaOverlayResources.extract(
                    epubFile = source,
                    playlist = EpubMediaOverlayPlaylist(mediaOverlayPlaylist),
                    cacheDir = cacheDir,
                    readerKey = readerKey
                )
            }.getOrDefault(emptyList())
            if (playable.isEmpty() || isFinishing || isDestroyed) {
                Toast.makeText(
                    this@ReadiumEpubReaderActivity,
                    getString(R.string.epub_narration_prepare_failed),
                    Toast.LENGTH_LONG
                ).show()
                return@launch
            }
            val resumeIndex = epubMediaOverlayStartIndex(
                playable,
                EpubMediaOverlayPositionStore(this@ReadiumEpubReaderActivity).read(readerKey)
            )
            val requestedIndex = targetClipIndex?.let { target ->
                playable.indexOfFirst { it.clip.index == target }.takeIf { it >= 0 }
            }
            if (targetClipIndex != null && requestedIndex == null) {
                Toast.makeText(
                    this@ReadiumEpubReaderActivity,
                    getString(R.string.epub_narration_sentence_unavailable),
                    Toast.LENGTH_LONG
                ).show()
                return@launch
            }
            val startIndex = requestedIndex ?: resumeIndex
            val player = createEpubMediaOverlayPlayer(
                context = this@ReadiumEpubReaderActivity,
                pauseForAudioInterruptions = appPreferencesStore.read()
                    .pauseAudiobookForAudioInterruptions
            )
            val sessionBook = BookSummary(
                libraryId = libraryId,
                id = bookId.orEmpty(),
                fileId = intent.getStringExtra(EXTRA_FILE_ID),
                title = displayTitle,
                mediaKind = MediaKind.EPUB,
                localPath = source.absolutePath
            )
            val sessionBinder = (application as BookOrbitApplication)
                .audioPlaybackController
                .openEpubMediaOverlaySession(sessionBook, player)
            if (sessionBinder == null) {
                player.release()
                Toast.makeText(
                    this@ReadiumEpubReaderActivity,
                    getString(R.string.epub_narration_controls_unavailable),
                    Toast.LENGTH_LONG
                ).show()
                return@launch
            }
            val playbackController = (application as BookOrbitApplication).audioPlaybackController
            val savedSpeed = AppPreferencesStore(this@ReadiumEpubReaderActivity).readAudioPlaybackSpeed()
            playbackController.setPlaybackSpeed(player, savedSpeed)
            player.setMediaItems(
                playable.map {
                    epubMediaOverlayMediaItem(it, displayTitle, this@ReadiumEpubReaderActivity)
                },
                startIndex,
                0L
            )
            val activeClip = playable.getOrNull(startIndex)?.clip
            mediaOverlayStartupNavigationPending = true
            mediaOverlayPlayback.attach(player, sessionBinder, playable, activeClip)
            attachMediaOverlayPlayerListener(player)
            activeClip?.let { clip ->
                EpubMediaOverlayPositionStore(this@ReadiumEpubReaderActivity)
                    .write(readerKey, clip.textHref, clip.textFragment)
            }
            mediaOverlayView.visibility = View.VISIBLE
            updateReaderViewportOverlaySpace?.invoke()
            try {
                prepareEpubMediaOverlayThenNavigateAndPlay(
                    prepare = player::prepare,
                    navigate = {
                        try {
                            val clip = activeClip
                                ?: throw IllegalStateException("The active narration clip is unavailable.")
                            if (!navigateToAndHighlightMediaOverlayClip(clip)) {
                                throw IllegalStateException("The narration location could not be opened.")
                            }
                        } finally {
                            mediaOverlayStartupNavigationPending = false
                        }
                    },
                    play = {
                        if (mediaOverlayPlayback.player === player && !isFinishing && !isDestroyed) {
                            player.play()
                        }
                    }
                )
            } catch (_: Exception) {
                closeMediaOverlayPlayback()
                Toast.makeText(
                    this@ReadiumEpubReaderActivity,
                    getString(R.string.epub_narration_location_failed),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun attachMediaOverlayPlayerListener(player: ExoPlayer) {
        mediaOverlayPlayerListener?.let(player::removeListener)
        mediaOverlayPlayerListener = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val index = mediaItem?.mediaId?.toIntOrNull()
                val active = mediaOverlayPlayback.playableClips.firstOrNull {
                    it.clip.index == index
                }?.clip ?: return
                mediaOverlayPlayback.updateClip(active)
                EpubMediaOverlayPositionStore(this@ReadiumEpubReaderActivity)
                    .write(readerKey, active.textHref, active.textFragment)
                if (!mediaOverlayStartupNavigationPending) applyMediaOverlayHighlight(active)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                mediaOverlayPlayback.updatePlaying(isPlaying)
            }

            override fun onPlaybackParametersChanged(playbackParameters: androidx.media3.common.PlaybackParameters) {
                mediaOverlayPlayback.updateSpeed(playbackParameters.speed)
            }

            override fun onPlayerError(error: PlaybackException) {
                mediaOverlayPlayback.updatePlaying(false)
                Toast.makeText(
                    this@ReadiumEpubReaderActivity,
                    getString(R.string.epub_narration_play_failed),
                    Toast.LENGTH_LONG
                ).show()
            }
        }.also(player::addListener)
    }

    private fun restoreRetainedMediaOverlayPlayback() {
        val player = mediaOverlayPlayback.player ?: return
        if (mediaOverlayPlayback.playableClips.isEmpty()) return
        attachMediaOverlayPlayerListener(player)
        val active = mediaOverlayPlayback.playableClips.firstOrNull {
            it.clip.index == player.currentMediaItem?.mediaId?.toIntOrNull()
        }?.clip
        active?.let {
            mediaOverlayPlayback.updateClip(it)
            applyMediaOverlayHighlight(it)
        }
        mediaOverlayPlayback.updatePlaying(player.isPlaying)
        mediaOverlayPlayback.updateSpeed(player.playbackParameters.speed)
        mediaOverlayView.visibility = View.VISIBLE
        updateReaderViewportOverlaySpace?.invoke()
    }

    private fun setMediaOverlaySpeed(speed: Float) {
        val player = mediaOverlayPlayback.player ?: return
        (application as BookOrbitApplication).audioPlaybackController.setPlaybackSpeed(player, speed)
        mediaOverlayPlayback.updateSpeed(player.playbackParameters.speed)
    }

    private fun closeMediaOverlayPlayback() {
        mediaOverlayPlayerListener?.let { listener ->
            mediaOverlayPlayback.player?.removeListener(listener)
        }
        mediaOverlayPlayerListener = null
        mediaOverlayStartupNavigationPending = false
        mediaOverlayPlayback.closePlayback()
        mediaOverlayView.visibility = View.GONE
        updateReaderViewportOverlaySpace?.invoke()
        lifecycleScope.launch {
            runCatching {
                navigator?.applyDecorations(emptyList(), EPUB_MEDIA_OVERLAY_DECORATION_GROUP)
            }
        }
    }

    private fun applyMediaOverlayHighlight(clip: EpubMediaOverlayClip) {
        lifecycleScope.launch { navigateToAndHighlightMediaOverlayClip(clip) }
    }

    private suspend fun navigateToAndHighlightMediaOverlayClip(clip: EpubMediaOverlayClip): Boolean {
        val activeNavigator = navigator ?: return false
        val openedPublication = publication ?: return false
        val expectedHref = clip.textHref.removePrefix("/")
        val link = openedPublication.readingOrder.firstOrNull { candidate ->
            runCatching { URI(candidate.url().toString()).path.orEmpty() }
                .getOrDefault(candidate.url().toString())
                .removePrefix("/")
                .endsWith(expectedHref)
        } ?: openedPublication.readingOrder.getOrNull(clip.sectionIndex)
            ?: return false
        val locatorJson = JSONObject().apply {
            put("href", link.url().toString())
            put("type", MediaType.XHTML.toString())
            put("locations", JSONObject())
            clip.textFragment?.takeIf(String::isNotBlank)?.let { fragmentId ->
                put("locations", JSONObject().put("fragments", org.json.JSONArray().put(fragmentId)))
            }
        }
        val locator = runCatching { Locator.fromJSON(locatorJson) }.getOrNull() ?: return false
        return try {
            activeNavigator.applyDecorations(
                listOf(
                    Decoration(
                        id = "epub-media-overlay-current",
                        locator = locator,
                        style = Decoration.Style.Highlight(
                            tint = highlightTintForColor("yellow"),
                            isActive = true
                        )
                    )
                ),
                EPUB_MEDIA_OVERLAY_DECORATION_GROUP
            )
            expectSemanticReaderMovement(locator)
            activeNavigator.go(locator).also { moved ->
                if (!moved) cancelExpectedReaderMovement()
            }
        } catch (_: Exception) {
            cancelExpectedReaderMovement()
            false
        }
    }

    private fun toggleMediaOverlayPlayback() {
        val player = mediaOverlayPlayback.player ?: return
        if (player.isPlaying) player.pause() else startMediaOverlayPlayback()
    }

    private fun seekMediaOverlayClip(direction: Int) {
        val player = mediaOverlayPlayback.player ?: return
        val target = (player.currentMediaItemIndex + direction).coerceIn(0, player.mediaItemCount - 1)
        val targetClip = mediaOverlayPlayback.playableClips.getOrNull(target)?.clip ?: return
        startMediaOverlayPlayback(targetClip.index)
    }

    // This is installed once per navigator after renderer confirmation and replaces its prior job.
    @SuppressLint("RepeatOnLifecycleWrongUsage")
    private fun startEpubImageGestureBridge(fragment: EpubNavigatorFragment) {
        epubImageGestureJob?.cancel()
        val gestureScript = runCatching {
            assets.open(EPUB_IMAGE_GESTURE_ASSET).bufferedReader().use { it.readText() }
        }.getOrNull() ?: return
        val installScript = {
            epubCurrentDocumentInstallScript(
                gestureScript,
                oledText = epubOledPageStyleActive(readerPreferences),
                continuousScroll = epubLayoutMode == ReaderLayoutMode.CONTINUOUS
            )
        }
        epubImageGestureJob = lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                runEpubCurrentDocumentBridgeLoop(
                    // Re-evaluated on every pass, so reading-background and book-language changes
                    // apply to the current document without reopening it.
                    installScript = {
                        installScript() + "\n" + epubDocumentLanguageScript(bookLanguageOverride)
                    },
                    evaluateJavascript = fragment::evaluateJavascript,
                    onGesture = { event -> handleEpubImageGesture(fragment, event) },
                    onImageLinkClick = { event -> handleEpubImageLinkClick(fragment, event) },
                    onBoundaryGesture = { event -> handleContinuousChapterBoundaryGesture(event) }
                )
            }
        }
    }

    private fun handleContinuousChapterBoundaryGesture(event: String) {
        if (epubLayoutMode != ReaderLayoutMode.CONTINUOUS || isPreview) {
            return
        }
        val payload = runCatching { JSONObject(event) }.getOrNull() ?: return
        if (payload.optString("marker") != EPUB_CONTINUOUS_CHAPTER_BOUNDARY_MARKER) return
        val phase = payload.optString("phase")
        val direction = payload.optString("direction", "next")
        val progress = payload.optDouble("progress", 0.0).toFloat()
        val pullDistance = payload.optDouble("pull", 0.0).toFloat()
        val armedDurationMillis = payload.optLong("armedDurationMillis", 0L)

        when (phase) {
            "progress" -> {
                continuousChapterTransitionProgress = progress.coerceIn(0f, 1f)
                continuousChapterTransitionActive = true
                val pullOffset = pullDistance.coerceIn(
                    0f,
                    CONTINUOUS_CHAPTER_PULL_THRESHOLD_PX
                ) * 0.75f
                readerContainer.translationY = if (direction == "previous") pullOffset else -pullOffset
                (continuousChapterProgressView.layoutParams as? FrameLayout.LayoutParams)?.let { params ->
                    params.gravity = if (direction == "previous") Gravity.TOP else Gravity.BOTTOM
                    continuousChapterProgressView.layoutParams = params
                }
                continuousChapterProgressView.visibility = View.VISIBLE
                continuousChapterProgressView.bringToFront()
            }
            "release" -> {
                if (shouldCommitContinuousChapterTransition(progress, armedDurationMillis)) {
                    advanceContinuousChapter(direction)
                } else {
                    resetContinuousChapterTransition()
                }
            }
            "cancel" -> resetContinuousChapterTransition()
        }
    }

    private fun advanceContinuousChapter(direction: String) {
        val openedPublication = publication
        val activeNavigator = navigator
        val chapterOffset = if (direction == "previous") -1 else 1
        val targetLink = openedPublication?.readingOrder?.getOrNull(currentChapter + chapterOffset)
        if (openedPublication == null || activeNavigator == null || targetLink == null) {
            resetContinuousChapterTransition()
            return
        }
        pendingContinuousPreviousChapterEndHref = targetLink.url().toString().takeIf { direction == "previous" }
        resetContinuousChapterTransition()
        expectPageOrChapterReaderMovement()
        endForegroundSync()
        if (!activeNavigator.go(targetLink)) cancelExpectedReaderMovement()
    }

    private fun resetContinuousChapterTransition() {
        continuousChapterTransitionProgress = 0f
        continuousChapterTransitionActive = false
        if (::readerContainer.isInitialized) readerContainer.translationY = 0f
        if (::continuousChapterProgressView.isInitialized) {
            continuousChapterProgressView.visibility = View.GONE
        }
    }

    private fun handleEpubImageGesture(fragment: EpubNavigatorFragment, event: String) {
        val payload = runCatching { JSONObject(event) }.getOrNull() ?: return
        if (!shouldOpenEpubImageViewer(payload.optString("gesture"))) return
        val imageHref = resolveEpubImageHref(
            currentLocatorHref = fragment.currentLocator.value.href.toString(),
            imageHrefs = listOf(payload.optString("href"), payload.optString("src"))
        ) ?: return
        val openedPublication = publication ?: return
        lifecycleScope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                val href = Href(imageHref) ?: return@withContext null
                val link = Link(href = href)
                val resource = openedPublication.get(link) ?: return@withContext null
                try {
                    val bytes = readContinuousComicPageBytes(resource) ?: return@withContext null
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                } finally {
                    resource.close()
                }
            }
            if (bitmap != null) {
                epubImageViewer = currentPage to bitmap
            } else {
                Toast.makeText(
                    this@ReadiumEpubReaderActivity,
                    getString(R.string.epub_image_open_failed),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun handleEpubImageLinkClick(fragment: EpubNavigatorFragment, event: String) {
        val payload = runCatching { JSONObject(event) }.getOrNull() ?: return
        if (payload.optString("gesture") != "image_link") return
        // Footnote links should show their note directly; the confirmation prompt is only for
        // ordinary image links, where a tap may have been intended to zoom/pan the image.
        if (payload.optBoolean("footnote", false)) {
            lifecycleScope.launch { fragment.evaluateJavascript(EPUB_IMAGE_LINK_RESUME_SCRIPT) }
            return
        }
        var confirmed = false
        val dialog = AlertDialog.Builder(this)
            .setTitle(getString(R.string.epub_image_link_confirmation_title))
            .setMessage(getString(R.string.epub_image_link_confirmation_message))
            .setPositiveButton(getString(R.string.epub_image_link_open)) { _, _ ->
                confirmed = true
                lifecycleScope.launch { fragment.evaluateJavascript(EPUB_IMAGE_LINK_RESUME_SCRIPT) }
            }
            .setNegativeButton(getString(R.string.epub_image_link_stay)) { _, _ ->
                lifecycleScope.launch { fragment.evaluateJavascript(EPUB_IMAGE_LINK_CANCEL_SCRIPT) }
            }
            .create()
        dialog.setOnCancelListener {
            lifecycleScope.launch { fragment.evaluateJavascript(EPUB_IMAGE_LINK_CANCEL_SCRIPT) }
        }
        dialog.setOnDismissListener {
            if (!confirmed) {
                lifecycleScope.launch { fragment.evaluateJavascript(EPUB_IMAGE_LINK_CANCEL_SCRIPT) }
            }
        }
        dialog.show()
    }

    private fun loadHighlights(openedPublication: Publication) {
        val currentBookId = bookId ?: return
        lifecycleScope.launch {
            var pageNumber = 1
            var loadedCount = 0
            do {
                val page = runCatching {
                    annotationRepository.loadAnnotations(
                        AnnotationsFilter(bookId = currentBookId, status = "active"),
                        page = pageNumber,
                        pageSize = ANNOTATIONS_PAGE_SIZE
                    )
                }.getOrNull() ?: break
                page.items.forEach { annotation ->
                    val locator = annotation.toLocatorOrNull(openedPublication) ?: return@forEach
                    highlightAnnotations[annotation.id] = annotation
                    highlightLocators[annotation.id] = locator
                }
                loadedCount += page.items.size
                pageNumber++
            } while (
                shouldLoadNextAnnotationPage(
                    loadedCount = loadedCount,
                    total = page.total,
                    receivedCount = page.items.size,
                    pageSize = page.pageSize ?: ANNOTATIONS_PAGE_SIZE
                )
            )
            refreshHighlightDecorations()
        }
    }

    private fun applyPreviewAnnotationDecoration(fragment: EpubNavigatorFragment, openedPublication: Publication) {
        val target = previewAnnotationTarget(
            annotationId = intent.getStringExtra(EXTRA_INITIAL_ANNOTATION_ID),
            bookId = bookId,
            cfi = intent.getStringExtra(EXTRA_INITIAL_CFI),
            text = intent.getStringExtra(EXTRA_INITIAL_ANNOTATION_TEXT),
            chapterIndex = intent.getIntExtra(EXTRA_INITIAL_ANNOTATION_CHAPTER, -1).takeIf { it >= 0 },
            color = intent.getStringExtra(EXTRA_INITIAL_ANNOTATION_COLOR),
            style = intent.getStringExtra(EXTRA_INITIAL_ANNOTATION_STYLE)
        ) ?: return
        val locator = target.toLocatorOrNull(openedPublication) ?: return
        previewAnnotationLocator = locator
        fragment.addDecorationListener(HIGHLIGHT_DECORATION_GROUP, highlightDecorationListener)
        highlightAnnotations[target.id] = target
        highlightLocators[target.id] = locator
        lifecycleScope.launch { refreshHighlightDecorations() }
    }

    private fun BookAnnotation.toLocatorOrNull(openedPublication: Publication): Locator? {
        val cfiValue = cfi?.takeIf { it.isNotBlank() } ?: return null
        val link = (chapterIndex ?: epubCfiSpineIndex(cfiValue))
            ?.let { openedPublication.readingOrder.getOrNull(it) }
            ?: openedPublication.readingOrder.firstOrNull()
            ?: return null
        return runCatching {
            Locator.fromJSON(annotationLocatorJson(cfiValue, link.url().toString(), text))
        }.getOrNull()
    }

    private suspend fun refreshHighlightDecorations() {
        val fragment = navigator ?: return
        val decorations = highlightAnnotations.mapNotNull { (id, annotation) ->
            val locator = highlightLocators[id] ?: return@mapNotNull null
            Decoration(
                id = id,
                locator = locator,
                style = epubAnnotationDecorationStyle(annotation.style, annotation.color)
            )
        }
        runCatching { fragment.applyDecorations(decorations, HIGHLIGHT_DECORATION_GROUP) }
    }

    private fun selectionActionMenu(action: EpubSelectionAction): Pair<Int, Int> = when (action.label) {
        "Copy" -> ACTION_COPY to R.string.epub_selection_copy
        "Web search" -> ACTION_WEB_SEARCH to R.string.epub_selection_web_search
        "Translate" -> ACTION_TRANSLATE to R.string.epub_selection_translate
        "Create quote" -> ACTION_CREATE_QUOTE to R.string.epub_selection_quote
        "Play narration" -> ACTION_PLAY_NARRATION to R.string.epub_selection_play_narration
        "Listen from here" -> ACTION_TTS_FROM_SELECTION to R.string.epub_selection_listen_from_here
        else -> ACTION_HIGHLIGHT to R.string.epub_selection_highlight
    }

    private fun highlightActionModeCallback(): ActionMode.Callback = object : ActionMode.Callback {
        override fun onCreateActionMode(mode: ActionMode?, menu: Menu?): Boolean {
            val activeMode = mode ?: return false
            val actions = epubSelectionActions(
                highlightAvailable = epubAnnotationFeaturesEnabled(intent),
                mediaOverlayAvailable = !isPreview && mediaOverlayPlaylist.isNotEmpty(),
                textToSpeechAvailable = !isPreview && ttsAvailable
            )
            menu?.clear()
            activeMode.title = ""
            selectionActionModeOwner = activeMode
            showSelectionContextPopup(activeMode, actions)
            return true
        }

        override fun onPrepareActionMode(mode: ActionMode?, menu: Menu?): Boolean = false

        override fun onActionItemClicked(mode: ActionMode?, item: MenuItem?): Boolean = false

        override fun onDestroyActionMode(mode: ActionMode?) {
            dismissSelectionContextPopup(mode)
        }
    }

    @Suppress("RtlHardcoded") // Popup placement returns physical root-view coordinates.
    private fun showSelectionContextPopup(mode: ActionMode, actions: List<EpubSelectionAction>) {
        dismissSelectionContextPopup(selectionActionModeOwner)
        selectionActionModeOwner = mode
        selectionContextPopupJob = lifecycleScope.launch {
            val selectionRect = runCatching { navigator?.currentSelection()?.rect }.getOrNull()
            if (selectionActionModeOwner !== mode || isFinishing || isDestroyed) return@launch

            val root = rootView
            val coordinateView = focusedSelectionWebView() ?: navigator?.view ?: root
            val sourceLocation = IntArray(2)
            val rootLocation = IntArray(2)
            coordinateView.getLocationOnScreen(sourceLocation)
            root.getLocationOnScreen(rootLocation)
            val selectionBounds = selectionRect?.let { rect ->
                EpubSelectionBounds(
                    left = sourceLocation[0] - rootLocation[0] + rect.left.roundToInt(),
                    top = sourceLocation[1] - rootLocation[1] + rect.top.roundToInt(),
                    right = sourceLocation[0] - rootLocation[0] + rect.right.roundToInt(),
                    bottom = sourceLocation[1] - rootLocation[1] + rect.bottom.roundToInt()
                )
            } ?: run {
                val centerX = sourceLocation[0] - rootLocation[0] + coordinateView.width / 2
                val centerY = sourceLocation[1] - rootLocation[1] + coordinateView.height / 2
                EpubSelectionBounds(centerX, centerY, centerX, centerY)
            }
            val horizontalInset = dpToPx(8)
            val popupWidth = (root.width - horizontalInset * 2)
                .coerceAtLeast(1)
                .coerceAtMost(dpToPx(360))
            val popupView = ComposeView(this@ReadiumEpubReaderActivity).apply {
                visibility = View.INVISIBLE
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
                setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
                setContent {
                    EpubReaderMaterialTheme(selectedTheme) {
                        EpubSelectionContextWindow(actions) { action ->
                            removeSelectionContextPopupView(mode)
                            handleSelectionAction(mode, action)
                        }
                    }
                }
            }
            selectionContextPopupView = popupView
            root.addView(
                popupView,
                FrameLayout.LayoutParams(popupWidth, ViewGroup.LayoutParams.WRAP_CONTENT)
            )
            popupView.post {
                if (selectionActionModeOwner !== mode || selectionContextPopupView !== popupView) return@post
                val availableHeight = root.height.coerceAtLeast(1)
                val placement = epubSelectionPopupPlacement(
                    selection = selectionBounds,
                    popupWidth = popupView.width.takeIf { it > 0 } ?: popupWidth,
                    popupHeight = popupView.height,
                    windowWidth = root.width,
                    windowHeight = availableHeight,
                    safeTop = dpToPx(8),
                    safeBottom = (availableHeight - dpToPx(8)).coerceAtLeast(dpToPx(8)),
                    gap = dpToPx(8),
                    safeLeft = horizontalInset,
                    safeRight = (root.width - horizontalInset).coerceAtLeast(horizontalInset)
                )
                (popupView.layoutParams as? FrameLayout.LayoutParams)?.let { params ->
                    params.gravity = Gravity.TOP or Gravity.LEFT
                    params.leftMargin = placement.left
                    params.topMargin = placement.top
                    popupView.layoutParams = params
                }
                popupView.visibility = View.VISIBLE
                popupView.bringToFront()
                ViewCompat.setElevation(popupView, dpToPx(8).toFloat())
            }
        }
    }

    private fun focusedSelectionWebView(): WebView? {
        val navigatorView = navigator?.view ?: return null
        var view: View? = navigatorView.findFocus()
        while (view != null) {
            if (view is WebView) return view
            view = view.parent as? View
        }
        return firstWebViewDescendant(navigatorView)
    }

    private fun firstWebViewDescendant(view: View): WebView? {
        if (view is WebView) return view
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                firstWebViewDescendant(view.getChildAt(index))?.let { return it }
            }
        }
        return null
    }

    private fun removeSelectionContextPopupView(mode: ActionMode? = null) {
        if (mode != null && selectionActionModeOwner !== mode) return
        selectionContextPopupView?.let { popup ->
            (popup.parent as? ViewGroup)?.removeView(popup)
            popup.disposeComposition()
        }
        selectionContextPopupView = null
    }

    private fun dismissSelectionContextPopup(mode: ActionMode?) {
        if (mode != null && selectionActionModeOwner !== mode) return
        selectionContextPopupJob?.cancel()
        selectionContextPopupJob = null
        removeSelectionContextPopupView(mode)
        selectionActionModeOwner = null
    }


    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    private fun EpubSelectionContextWindow(
        actions: List<EpubSelectionAction>,
        onAction: (String) -> Unit
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().widthIn(max = 360.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 3.dp
        ) {
            FlowRow(
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.Center,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                actions.forEach { action ->
                    val (actionId, labelRes) = selectionActionMenu(action)
                    val icon = when (actionId) {
                        ACTION_COPY -> Icons.Filled.ContentCopy
                        ACTION_WEB_SEARCH -> Icons.Filled.Search
                        ACTION_TRANSLATE -> Icons.Filled.Translate
                        ACTION_CREATE_QUOTE -> Icons.Filled.FormatQuote
                        ACTION_PLAY_NARRATION -> Icons.Filled.PlayCircle
                        ACTION_TTS_FROM_SELECTION -> Icons.Filled.RecordVoiceOver
                        else -> Icons.Filled.BorderColor
                    }
                    IconButton(
                        onClick = { onAction(action.label) },
                        modifier = Modifier.semantics {
                            contentDescription = getString(labelRes)
                        }
                    ) {
                        Icon(icon, contentDescription = null)
                    }
                }
            }
        }
    }

    private fun handleSelectionAction(mode: ActionMode, actionLabel: String) {
        val action = selectionActionMenu(EpubSelectionAction(actionLabel)).first
        if (action !in SELECTION_ACTIONS) return
        captureCurrentSelection(
            mode = mode,
            requireCfi = action == ACTION_HIGHLIGHT,
            captureMediaOverlayFragment = action == ACTION_PLAY_NARRATION,
            captureTtsSelection = action == ACTION_TTS_FROM_SELECTION
        ) { selection ->
            when (action) {
                ACTION_COPY -> copySelection(selection)
                ACTION_WEB_SEARCH -> searchSelection(selection)
                ACTION_TRANSLATE -> translateSelection(selection)
                ACTION_CREATE_QUOTE -> shareSelectionQuote(selection)
                ACTION_PLAY_NARRATION -> playNarrationForSelection(selection)
                ACTION_TTS_FROM_SELECTION -> requestTtsPlayback(
                    EpubListenChoice.TTS_FROM_HERE,
                    restoredLocator = selection.ttsLocator ?: selection.selection.locator,
                    selectionText = selectedText(selection.selection)
                )
                ACTION_HIGHLIGHT -> showHighlightEditor(selection)
            }
        }
    }

    private fun captureCurrentSelection(
        mode: ActionMode?,
        requireCfi: Boolean,
        captureMediaOverlayFragment: Boolean = false,
        captureTtsSelection: Boolean = false,
        action: (CapturedEpubSelection) -> Unit
    ) {
        val fragment = navigator ?: return
        lifecycleScope.launch(start = CoroutineStart.UNDISPATCHED) {
            val captured = runCatching {
                captureSelectionBeforeAction(
                    capture = {
                        val selection = fragment.currentSelection()
                            ?: return@captureSelectionBeforeAction null
                        val cfi = if (requireCfi) generateSelectionCfi(fragment, selection) else null
                        if (requireCfi && cfi == null) return@captureSelectionBeforeAction null
                        val textFragment = if (captureMediaOverlayFragment) {
                            selectedMediaOverlayFragmentId(fragment)
                        } else null
                        val ttsLocator = if (captureTtsSelection) {
                            locatorForTtsSelection(
                                selection.locator,
                                selectedTtsCssSelector(fragment)
                            )
                        } else null
                        CapturedEpubSelection(selection, cfi, textFragment, ttsLocator)
                    },
                    action = action
                )
            }.getOrElse { error ->
                Log.e(TAG, "Could not capture the EPUB text selection.", error)
                false
            }
            if (!captured) {
                Toast.makeText(
                    this@ReadiumEpubReaderActivity,
                    getString(
                        if (requireCfi) {
                            R.string.epub_selection_highlight_failed
                        } else {
                            R.string.epub_selection_unavailable
                        }
                    ),
                    Toast.LENGTH_LONG
                ).show()
            }
            mode?.finish()
        }
    }

    private suspend fun generateSelectionCfi(
        fragment: EpubNavigatorFragment,
        selection: Selection
    ): String? {
        val openedPublication = publication ?: return null
        val spineIndex = selectedSpineIndex(
            selectedHref = selection.locator.href.toString(),
            readingOrderHrefs = openedPublication.readingOrder.map { it.url().toString() }
        ) ?: return null
        val script = assets.open(FOLIATE_SELECTION_CFI_ASSET).bufferedReader().use { it.readText() }
        val innerCfi = decodeJavascriptString(fragment.evaluateJavascript(script))
        return combineEpubCfi(spineIndex, innerCfi)
    }

    private suspend fun selectedMediaOverlayFragmentId(fragment: EpubNavigatorFragment): String? =
        decodeJavascriptString(
            fragment.evaluateJavascript(
                """(() => {
                    const selection = window.getSelection();
                    if (!selection || selection.rangeCount === 0) return null;
                    const idFor = node => {
                        const element = node?.nodeType === 1 ? node : node?.parentElement;
                        return element?.closest('[id]')?.id || null;
                    };
                    const startId = idFor(selection.anchorNode);
                    const endId = idFor(selection.focusNode);
                    return startId && startId === endId ? startId : idFor(selection.getRangeAt(0).commonAncestorContainer);
                })()"""
            )
        )

    private suspend fun selectedTtsCssSelector(fragment: EpubNavigatorFragment): String? =
        decodeJavascriptString(
            fragment.evaluateJavascript(
                """(() => {
                    const selection = window.getSelection();
                    if (!selection || selection.rangeCount === 0) return null;
                    let element = selection.anchorNode?.nodeType === Node.ELEMENT_NODE
                        ? selection.anchorNode
                        : selection.anchorNode?.parentElement;
                    if (!element) return null;
                    element = element.closest(
                        'p,li,blockquote,pre,h1,h2,h3,h4,h5,h6,section,article,div'
                    ) || element;
                    const parts = [];
                    while (element && element !== document.body) {
                        let index = 1;
                        let sibling = element.previousElementSibling;
                        while (sibling) {
                            if (sibling.tagName === element.tagName) index++;
                            sibling = sibling.previousElementSibling;
                        }
                        parts.unshift(
                            element.tagName.toLowerCase() + ':nth-of-type(' + index + ')'
                        );
                        element = element.parentElement;
                    }
                    return parts.length ? 'body > ' + parts.join(' > ') : null;
                })()"""
            )
        )

    private fun playNarrationForSelection(selection: CapturedEpubSelection) {
        val openedPublication = publication ?: return
        val sectionIndex = selectedSpineIndex(
            selectedHref = selection.selection.locator.href.toString(),
            readingOrderHrefs = openedPublication.readingOrder.map { it.url().toString() }
        ) ?: return showNarrationSelectionUnavailable()
        val clipIndex = epubMediaOverlayClipIndexForSelection(
            playlist = mediaOverlayPlaylist,
            sectionIndex = sectionIndex,
            textFragment = selection.mediaOverlayTextFragment
        ) ?: return showNarrationSelectionUnavailable()
        startMediaOverlayPlayback(clipIndex)
    }

    private fun showNarrationSelectionUnavailable() {
        Toast.makeText(
            this,
            getString(R.string.epub_narration_selection_no_match),
            Toast.LENGTH_LONG
        ).show()
    }

    private fun selectedText(selection: Selection): String? =
        selection.locator.text.highlight?.takeIf { it.isNotBlank() }

    private fun copySelection(captured: CapturedEpubSelection) {
        val selection = captured.selection
        val text = selectedText(selection) ?: return
        getSystemService(ClipboardManager::class.java)
            ?.setPrimaryClip(
                ClipData.newPlainText(getString(R.string.epub_clipboard_selected_text), text)
            )
        Toast.makeText(this, getString(R.string.epub_selection_copied), Toast.LENGTH_SHORT).show()
    }

    private fun searchSelection(captured: CapturedEpubSelection) {
        val selection = captured.selection
        val text = selectedText(selection) ?: return
        runCatching {
            startActivity(Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, text))
        }.onFailure {
            Toast.makeText(
                this,
                getString(R.string.epub_selection_web_search_unavailable),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun translateSelection(captured: CapturedEpubSelection) {
        val text = selectedText(captured.selection) ?: return
        runCatching {
            startActivity(Intent("android.intent.action.TRANSLATE").putExtra(Intent.EXTRA_TEXT, text))
        }.onFailure {
            Toast.makeText(this, getString(R.string.epub_selection_translate_unavailable), Toast.LENGTH_LONG).show()
        }
    }

    private fun shareSelectionQuote(captured: CapturedEpubSelection) {
        val text = selectedText(captured.selection) ?: return
        lifecycleScope.launch {
            val cover = loadSelectionQuoteCover()
            if (isFinishing || isDestroyed) {
                cover?.recycle()
                return@launch
            }
            showSelectionQuoteEditor(text, cover)
        }
    }

    @SuppressLint("LogNotTimber")
    private suspend fun loadSelectionQuoteCover(): Bitmap? {
        val currentBookId = bookId?.takeIf(String::isNotBlank) ?: return null
        val book = BookSummary(
            libraryId = libraryId,
            id = currentBookId,
            fileId = intent.getStringExtra(EXTRA_FILE_ID),
            title = displayTitle,
            author = displayAuthor,
            mediaKind = MediaKind.EPUB,
            coverUrl = intent.getStringExtra(EXTRA_COVER_URL),
            localPath = readLocalPublicationFile(intent)?.absolutePath
        )
        return try {
            val serverUrl = intent.getStringExtra(EXTRA_PERSISTENCE_SERVER)
                ?: ServerProfileStore(applicationContext).active()?.serverUrl.orEmpty()
            val bytes = withContext(Dispatchers.IO) {
                resolveProviderRepository(applicationContext, serverUrl).loadBookCover(book)
            } ?: return null
            withContext(Dispatchers.Default) {
                decodeMutableEpubQuoteCover(bytes)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            Log.w(TAG, "Could not load the EPUB quote background cover.", error)
            null
        }
    }

    private suspend fun showSelectionQuoteEditor(text: String, cover: Bitmap?) {
        val backgroundCover = cover
        if (isFinishing || isDestroyed) {
            backgroundCover?.takeIf { !it.isRecycled }?.recycle()
            return
        }
        val colorChoices = epubQuoteBackgroundColors()
        val dialogPalette = epubQuotePlatformDialogPalette(selectedTheme)
        var selectedMode = EpubQuoteBackgroundMode.SOLID_COLOR
        var selectedColor = colorChoices.first()
        val coverModeState = mutableStateOf(false)
        val coverPositionState = mutableFloatStateOf(0.5f)
        val coverBlurState = mutableIntStateOf(0)
        val previewRevisionState = mutableIntStateOf(0)
        var previewBitmap = renderSelectionQuote(
            text = text,
            title = displayTitle,
            author = displayAuthor,
            backgroundMode = selectedMode,
            backgroundColor = selectedColor.color,
            cover = backgroundCover
        )
        val previewBitmapState = mutableStateOf(previewBitmap)
        fun updatePreview() {
            previewBitmap = renderSelectionQuote(
                text = text,
                title = displayTitle,
                author = displayAuthor,
                backgroundMode = selectedMode,
                backgroundColor = selectedColor.color,
                cover = backgroundCover,
                coverVerticalPosition = coverPositionState.floatValue,
                coverBlurRadius = coverBlurState.intValue,
                existingBitmap = previewBitmap
            )
            previewBitmapState.value = previewBitmap
            previewRevisionState.intValue += 1
        }
        var previewUpdatePending = false
        var schedulePreviewUpdate: () -> Unit = {}
        var flushPreviewUpdate: () -> Unit = ::updatePreview
        val previewUpdate = Runnable {
            previewUpdatePending = false
            updatePreview()
        }
        val preview = ComposeView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dpToPx(8)
                bottomMargin = dpToPx(8)
            }
            setContent {
                EpubReaderOverlayTheme(selectedTheme) {
                    EpubQuoteCoverPreview(
                        bitmap = previewBitmapState.value,
                        readerTheme = selectedTheme,
                        previewRevision = previewRevisionState.intValue,
                        coverMode = coverModeState.value,
                        portraitCover = backgroundCover?.let { it.height > it.width } == true,
                        verticalPosition = coverPositionState.floatValue,
                        blurRadius = coverBlurState.intValue,
                        onVerticalPositionChange = { value ->
                            updateEpubQuoteCoverPosition(
                                value,
                                setPosition = { coverPositionState.floatValue = it },
                                schedulePreviewUpdate = schedulePreviewUpdate
                            )
                        },
                        onVerticalPositionChangeFinished = { flushPreviewUpdate() },
                        onBlurRadiusChange = { value ->
                            updateEpubQuoteCoverBlurRadius(
                                value,
                                setBlurRadius = { coverBlurState.intValue = it },
                                schedulePreviewUpdate = schedulePreviewUpdate
                            )
                        },
                        onBlurRadiusChangeFinished = { flushPreviewUpdate() },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        schedulePreviewUpdate = {
            if (!previewUpdatePending) {
                previewUpdatePending = true
                preview.postOnAnimation(previewUpdate)
            }
        }
        flushPreviewUpdate = {
            preview.removeCallbacks(previewUpdate)
            previewUpdatePending = false
            updatePreview()
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpToPx(20), dpToPx(4), dpToPx(20), dpToPx(8))
            setBackgroundColor(dialogPalette.surface)
        }
        val backgroundLabel = TextView(this).apply {
            setText(R.string.epub_selection_quote_background)
            setTextSize(14f)
            setTextColor(dialogPalette.onSurface)
        }
        val modeGroup = android.widget.RadioGroup(this).apply {
            orientation = android.widget.RadioGroup.VERTICAL
        }
        epubQuoteBackgroundModes(coverAvailable = backgroundCover != null).forEach { mode ->
            modeGroup.addView(android.widget.RadioButton(this).apply {
                setText(
                    getString(
                        if (mode == EpubQuoteBackgroundMode.BLURRED_COVER) {
                            R.string.epub_selection_quote_background_cover
                        } else {
                            R.string.epub_selection_quote_background_solid
                        }
                    )
                )
                id = View.generateViewId()
                tag = mode
                setTextColor(dialogPalette.onSurface)
                buttonTintList = android.content.res.ColorStateList.valueOf(dialogPalette.primary)
            })
        }
        val colorPalette = ComposeView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dpToPx(8) }
            setContent {
                EpubReaderOverlayTheme(selectedTheme) {
                    var selectedId by remember { mutableStateOf(selectedColor.id) }
                    EpubColorSwatchPalette(
                        colors = colorChoices.map { choice ->
                            EpubPaletteColorChoice(choice.id, choice.labelRes, choice.color)
                        },
                        selectedId = selectedId,
                        onSelected = { id ->
                            selectedId = id
                            selectedColor = colorChoices.firstOrNull { it.id == id } ?: colorChoices.first()
                            updatePreview()
                        }
                    )
                }
            }
        }
        modeGroup.check(modeGroup.getChildAt(0).id)
        modeGroup.setOnCheckedChangeListener { group, checkedId ->
            selectedMode = group.findViewById<android.widget.RadioButton>(checkedId)?.tag as? EpubQuoteBackgroundMode
                ?: EpubQuoteBackgroundMode.SOLID_COLOR
            val showColors = selectedMode == EpubQuoteBackgroundMode.SOLID_COLOR
            coverModeState.value = !showColors
            colorPalette.visibility = if (showColors) View.VISIBLE else View.GONE
            updatePreview()
        }
        content.addView(preview)
        content.addView(backgroundLabel)
        content.addView(modeGroup)
        content.addView(colorPalette)
        val scroll = ScrollView(this).apply {
            setBackgroundColor(dialogPalette.surface)
            addView(content)
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle(getString(R.string.epub_selection_quote_preview))
            .setView(scroll)
            .setPositiveButton(getString(R.string.epub_selection_quote_share)) { _, _ ->
                shareQuoteBitmap(previewBitmap)
            }
            .setNegativeButton(getString(R.string.common_cancel), null)
            .create()
        dialog.window?.decorView?.let { installEpubDialogViewTreeOwners(it, this) }
        dialog.setOnDismissListener {
            preview.removeCallbacks(previewUpdate)
            previewUpdatePending = false
            if (!previewBitmap.isRecycled) previewBitmap.recycle()
            backgroundCover?.takeIf { !it.isRecycled }?.recycle()
        }
        dialog.show()
        dialog.window?.setBackgroundDrawable(
            android.graphics.drawable.GradientDrawable().apply {
                setColor(dialogPalette.surface)
                cornerRadius = dpToPx(28).toFloat()
            }
        )
        val alertTitleId = resources.getIdentifier("alertTitle", "id", "android")
        if (alertTitleId != 0) {
            dialog.findViewById<TextView>(alertTitleId)?.setTextColor(dialogPalette.onSurface)
        }
        dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.setTextColor(dialogPalette.primary)
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE)?.setTextColor(dialogPalette.primary)
    }

    private fun renderSelectionQuote(
        text: String,
        title: String,
        author: String,
        backgroundMode: EpubQuoteBackgroundMode = EpubQuoteBackgroundMode.SOLID_COLOR,
        backgroundColor: Int = DEFAULT_EPUB_QUOTE_BACKGROUND_COLOR,
        cover: Bitmap? = null,
        coverVerticalPosition: Float = 0.5f,
        coverBlurRadius: Int = 0,
        existingBitmap: Bitmap? = null
    ): Bitmap {
        val content = boundEpubQuoteText(text.trim(), maxCodePoints = 6000)
        val quotePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            typeface = android.graphics.Typeface.create("serif", android.graphics.Typeface.NORMAL)
            textSize = 48f
        }
        val maxWidth = 900f
        val lines = wrapEpubQuoteText(content, maxWidth) { quotePaint.measureText(it) }
        val dimension = epubQuoteImageDimension(lines.size, cover?.width, cover?.height)
        val bitmap = existingBitmap?.takeIf {
            !it.isRecycled && it.isMutable && it.width == dimension && it.height == dimension
        } ?: createBitmap(dimension, dimension, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap).apply {
            drawColor(Color.TRANSPARENT, android.graphics.PorterDuff.Mode.CLEAR)
        }
        val effectiveMode = effectiveEpubQuoteBackgroundMode(backgroundMode, coverAvailable = cover != null)
        val useCover = effectiveMode == EpubQuoteBackgroundMode.BLURRED_COVER && cover != null
        if (useCover) {
            val destination = epubQuoteCoverDrawRect(
                sourceWidth = cover.width,
                sourceHeight = cover.height,
                targetSize = dimension,
                verticalPosition = coverVerticalPosition
            )
            canvas.drawBitmap(
                cover,
                null,
                android.graphics.RectF(destination.left, destination.top, destination.right, destination.bottom),
                android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
            )
            val blurRadius = epubQuoteCoverBlurRadiusForSlider(coverBlurRadius)
            if (blurRadius > 0) {
                val coverPixels = IntArray(dimension * dimension)
                bitmap.getPixels(coverPixels, 0, dimension, 0, 0, dimension, dimension)
                blurredEpubQuotePixels(coverPixels, dimension, dimension, blurRadius)
                bitmap.setPixels(coverPixels, 0, dimension, 0, 0, dimension, dimension)
            }
            canvas.drawColor(0x80F9F6EE.toInt())
            quotePaint.color = 0xFF282724.toInt()
        } else {
            canvas.drawColor(backgroundColor)
            quotePaint.color = epubQuoteTextColor(backgroundColor)
        }
        val availableQuoteHeight = (dimension - 420).toFloat()
        val scale = (availableQuoteHeight / (lines.size.coerceAtLeast(1) * 62f)).coerceAtMost(1f)
        quotePaint.textSize = (48f * scale).coerceAtLeast(12f)
        val finalLineHeight = quotePaint.textSize * 1.25f
        val totalHeight = lines.size * finalLineHeight
        var y = 160f + (availableQuoteHeight - totalHeight) / 2f + quotePaint.textSize
        lines.forEach { quoteLine ->
            canvas.drawText(quoteLine, (dimension - quotePaint.measureText(quoteLine)) / 2f, y, quotePaint)
            y += finalLineHeight
        }
        val titleText = title.ifBlank { getString(R.string.epub_selection_unknown_book) }
        val authorText = author.ifBlank { getString(R.string.epub_selection_unknown_author) }
        val footerPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = quotePaint.color
            typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.NORMAL)
            textAlign = android.graphics.Paint.Align.CENTER
            textSize = 30f
        }
        val textPaint = android.text.TextPaint(footerPaint)
        val footerMaxWidth = (dimension - 180).toFloat()
        val boundedTitle = android.text.TextUtils.ellipsize(
            titleText,
            textPaint,
            footerMaxWidth,
            android.text.TextUtils.TruncateAt.END
        ).toString()
        val boundedAuthor = android.text.TextUtils.ellipsize(
            authorText,
            textPaint,
            footerMaxWidth,
            android.text.TextUtils.TruncateAt.END
        ).toString()
        canvas.drawText(boundedTitle, dimension / 2f, dimension - 150f, footerPaint)
        canvas.drawText(boundedAuthor, dimension / 2f, dimension - 90f, footerPaint)
        return bitmap
    }

    @SuppressLint("LogNotTimber")
    private fun shareQuoteBitmap(bitmap: Bitmap) {
        runCatching {
            val folder = File(cacheDir, "epub-quotes").apply { mkdirs() }
            folder.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 86_400_000L }
                ?.forEach(File::delete)
            val image = File(folder, "quote-${UUID.randomUUID()}.png")
            image.outputStream().use { output -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, output) }
            val uri = androidx.core.content.FileProvider.getUriForFile(this, "$packageName.updates", image)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newUri(contentResolver, getString(R.string.epub_selection_quote_preview), uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(send, getString(R.string.epub_selection_quote_share)))
        }.onFailure { error ->
            Log.e(TAG, "Could not share the EPUB quote image.", error)
            Toast.makeText(this, getString(R.string.epub_selection_quote_unavailable), Toast.LENGTH_LONG).show()
        }
    }

    private fun showHighlightEditor(selection: CapturedEpubSelection) {
        if (isFinishing || isDestroyed) return
        val selectedColor = mutableStateOf(DEFAULT_HIGHLIGHT_COLOR)
        var selectedStyle = DEFAULT_HIGHLIGHT_STYLE
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpToPx(24), dpToPx(12), dpToPx(24), dpToPx(4))
        }
        val styleGroup = android.widget.RadioGroup(this).apply {
            orientation = android.widget.RadioGroup.HORIZONTAL
            listOf(
                getString(R.string.epub_highlight_style_highlight) to "highlight",
                getString(R.string.epub_highlight_style_underline) to "underline"
            ).forEach { (label, value) ->
                addView(android.widget.RadioButton(context).apply {
                    text = label
                    id = View.generateViewId()
                    tag = value
                })
            }
            check(getChildAt(0).id)
            setOnCheckedChangeListener { group, checkedId ->
                selectedStyle = group.findViewById<android.widget.RadioButton>(checkedId)?.tag as? String ?: "highlight"
            }
        }
        val colorPalette = ComposeView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dpToPx(12) }
            setContent {
                EpubReaderMaterialTheme(selectedTheme) {
                    var selectedId by remember { mutableStateOf(selectedColor.value) }
                    EpubColorSwatchPalette(
                        colors = epubPaletteColors(),
                        selectedId = selectedId,
                        onSelected = { id ->
                            selectedId = id
                            selectedColor.value = id
                        }
                    )
                }
            }
        }
        val note = EditText(this).apply {
            hint = getString(R.string.epub_bookmarks_note_hint)
            minLines = 2
            maxLines = 4
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE or android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        }
        content.addView(styleGroup)
        content.addView(colorPalette)
        content.addView(note)
        val dialog = AlertDialog.Builder(this)
            .setTitle(getString(R.string.epub_highlight_style_title))
            .setView(content)
            .setPositiveButton(getString(R.string.epub_note_save)) { _, _ ->
                createHighlightFromSelection(
                    selection = selection,
                    note = note.text.toString().trim().ifBlank { null },
                    color = selectedColor.value,
                    style = selectedStyle
                )
            }
            .setNegativeButton(getString(R.string.common_cancel), null)
            .create()
        dialog.window?.decorView?.let { installEpubDialogViewTreeOwners(it, this) }
        dialog.show()
    }

    private fun createHighlightFromSelection(
        selection: CapturedEpubSelection,
        note: String?,
        color: String = DEFAULT_HIGHLIGHT_COLOR,
        style: String = DEFAULT_HIGHLIGHT_STYLE
    ) {
        val currentBookId = bookId ?: return
        lifecycleScope.launch {
            val cfiValue = selection.cfi
            val text = selection.selection.locator.text.highlight?.takeIf { it.isNotBlank() }
            if (cfiValue.isNullOrBlank() || text == null) {
                Log.w(TAG, "The captured EPUB selection did not produce text and a range CFI.")
                Toast.makeText(
                    this@ReadiumEpubReaderActivity,
                    getString(R.string.epub_selection_highlight_failed),
                    Toast.LENGTH_LONG
                ).show()
                return@launch
            }
            val annotation = runCatching {
                annotationRepository.createAnnotation(
                    bookId = currentBookId,
                    cfi = cfiValue,
                    bookFileId = intent.getStringExtra(EXTRA_FILE_ID),
                    text = text,
                    color = color,
                    style = style,
                    note = note,
                    chapterTitle = chapterTitles.getOrNull(currentNavigationChapter)
                )
            }.onFailure { error ->
                Log.e(TAG, "Could not create the EPUB annotation.", error)
            }.getOrNull()
            if (annotation == null) {
                Toast.makeText(
                    this@ReadiumEpubReaderActivity,
                    getString(R.string.epub_highlight_save_failed),
                    Toast.LENGTH_LONG
                ).show()
                return@launch
            }
            highlightAnnotations[annotation.id] = annotation
            highlightLocators[annotation.id] = selection.selection.locator.copyWithLocations(
                fragments = listOf(cfiValue)
            )
            navigator?.clearSelection()
            refreshHighlightDecorations()
        }
    }

    private val highlightDecorationListener = object : DecorableNavigator.Listener {
        override fun onDecorationActivated(event: DecorableNavigator.OnActivatedEvent): Boolean {
            val annotation = highlightAnnotations[event.decoration.id] ?: return false
            showHighlightActionsDialog(annotation)
            return true
        }
    }

    private fun showEpubFootnoteDialog(noteContent: String) {
        if (isFinishing || isDestroyed) return
        val content = SpannableStringBuilder(
            Html.fromHtml(
                noteContent.ifBlank { getString(R.string.epub_note_unavailable) },
                Html.FROM_HTML_MODE_LEGACY
            )
        ).apply {
            // Publisher CSS is disabled for reading. Do not let inline foreground/background
            // colours make the footnote unreadable against the reader theme.
            getSpans(0, length, ForegroundColorSpan::class.java).forEach(::removeSpan)
            getSpans(0, length, BackgroundColorSpan::class.java).forEach(::removeSpan)
        }
        val background = readerContentBackgroundColor(readerPreferences)
        val textColor = readerOverlayTextColor(background)
        val note = TextView(this).apply {
            text = content
            setTextColor(textColor)
            setTextSize(16f)
            setLineSpacing(dpToPx(4).toFloat(), 1f)
            setPadding(dpToPx(20), dpToPx(12), dpToPx(20), dpToPx(12))
            setTextIsSelectable(true)
            setBackgroundColor(background)
        }
        val scroll = ScrollView(this).apply {
            addView(note)
            setBackgroundColor(background)
        }
        val titleView = TextView(this).apply {
            text = getString(R.string.epub_footnote_title)
            setTextColor(textColor)
            setTextSize(20f)
            setPadding(dpToPx(24), dpToPx(18), dpToPx(24), 0)
        }
        val dialog = AlertDialog.Builder(this)
            .setCustomTitle(titleView)
            .setView(scroll)
            .setPositiveButton(getString(R.string.common_close), null)
            .create()
        dialog.window?.setBackgroundDrawable(GradientDrawable().apply {
            setColor(background)
            cornerRadius = dpToPx(20).toFloat()
        })
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.setTextColor(textColor)
        }
        dialog.show()
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels * 0.86f).toInt(),
            android.view.ViewGroup.LayoutParams.WRAP_CONTENT
        )
    }

    private fun readerOverlayTextColor(background: Int): Int {
        val preferred = when {
            readerPreferences.useCustomTextColor -> readerPreferences.customTextColor
                ?: customReaderBackgroundTextColor(background)
            readerPreferences.useCustomBackground -> customReaderBackgroundTextColor(background)
            else -> android.graphics.Color.parseColor(selectedBackgroundTheme.foregroundCss)
        }
        return readableReaderOverlayTextColor(preferred, background)
    }

    private fun showHighlightActionsDialog(annotation: BookAnnotation) {
        if (isFinishing || isDestroyed) return
        AlertDialog.Builder(this)
            .setTitle(
                getString(
                    if (annotation.note.isNullOrBlank()) {
                        R.string.epub_highlight_actions_title
                    } else {
                        R.string.epub_highlight_note_actions_title
                    }
                )
            )
            .setItems(
                arrayOf(
                    getString(R.string.epub_highlight_edit_note),
                    getString(R.string.epub_highlight_delete),
                    getString(R.string.common_cancel)
                )
            ) { _, which ->
                when (which) {
                    0 -> promptForNote(existingNote = annotation.note) { note -> updateHighlightNote(annotation, note) }
                    1 -> deleteHighlight(annotation)
                }
            }
            .show()
    }

    private fun promptForNote(existingNote: String?, onSave: (String?) -> Unit) {
        if (isFinishing || isDestroyed) return
        val input = EditText(this).apply { setText(existingNote.orEmpty()) }
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.epub_note_title))
            .setView(input)
            .setPositiveButton(getString(R.string.epub_note_save)) { _, _ ->
                onSave(input.text?.toString()?.trim()?.takeIf { it.isNotBlank() })
            }
            .setNegativeButton(getString(R.string.common_cancel), null)
            .show()
    }

    private fun updateHighlightNote(annotation: BookAnnotation, note: String?) {
        val currentBookId = bookId ?: return
        lifecycleScope.launch {
            val succeeded = runCatching {
                annotationRepository.updateAnnotation(
                    bookId = currentBookId,
                    annotationId = annotation.id,
                    note = note,
                    color = annotation.color,
                    style = annotation.style
                )
            }.isSuccess
            if (succeeded) {
                highlightAnnotations[annotation.id] = annotation.copy(note = note)
            }
        }
    }

    private fun deleteHighlight(annotation: BookAnnotation) {
        val currentBookId = bookId ?: return
        lifecycleScope.launch {
            val succeeded = runCatching {
                annotationRepository.deleteAnnotation(currentBookId, annotation.id)
            }.isSuccess
            if (succeeded) {
                highlightAnnotations.remove(annotation.id)
                highlightLocators.remove(annotation.id)
                refreshHighlightDecorations()
            }
        }
    }

    private fun initialLocator(openedPublication: Publication): Locator {
        val requestedChapter = intent.getIntExtra(EXTRA_INITIAL_CHAPTER, 0)
            .coerceIn(0, openedPublication.readingOrder.lastIndex)
        val initialPage = intent.getIntExtra(EXTRA_INITIAL_PAGE, 0).coerceAtLeast(0)
        val initialPageCount = intent.getIntExtra(EXTRA_INITIAL_PAGE_COUNT, 1).coerceAtLeast(1)
        fun belongsToPublication(locator: Locator): Boolean =
            openedPublication.readingOrder.any { link ->
                link.url().isEquivalent(locator.href.removeFragment())
            }

        // An explicit annotation/deep link is a navigation request, not resume state, and wins.
        intent.getStringExtra(EXTRA_INITIAL_CFI)?.takeIf { it.isNotBlank() }?.let { cfi ->
            val explicitChapterIndex = intent.getIntExtra(EXTRA_INITIAL_ANNOTATION_CHAPTER, -1)
                .takeIf { it >= 0 }
            val json = resolveInitialAnnotationLocatorJson(
                cfi = cfi,
                explicitChapterIndex = explicitChapterIndex,
                text = intent.getStringExtra(EXTRA_INITIAL_ANNOTATION_TEXT),
                readingOrderHrefs = openedPublication.readingOrder.map { it.url().toString() }
            )
            if (json != null) {
                runCatching { Locator.fromJSON(json) }.getOrNull()
                    ?.takeIf(::belongsToPublication)
                    ?.let { return it }
            }
        }
        intent.getStringExtra(EXTRA_INITIAL_LOCATOR_JSON)?.takeIf { it.isNotBlank() }?.let { json ->
            boundedReaderLocatorJson(json)
                ?.let { bounded -> runCatching { Locator.fromJSON(JSONObject(bounded)) }.getOrNull() }
                ?.takeIf(::belongsToPublication)
                ?.let { return it }
        }
        if (!isPreview && allowLegacyLocatorFallback) {
            legacyLocatorStore.read(readerKey)?.let { stored ->
                if (belongsToPublication(stored)) {
                    return stored
                }
            }
        }
        return locatorFromPercent(
            openedPublication,
            initialPercent = intent.getFloatExtra(EXTRA_INITIAL_PERCENT, Float.NaN).takeUnless(Float::isNaN),
            requestedChapter = requestedChapter,
            initialPage = initialPage,
            initialPageCount = initialPageCount
        )
    }

    private fun locatorFromPercent(
        openedPublication: Publication,
        initialPercent: Float?,
        requestedChapter: Int,
        initialPage: Int,
        initialPageCount: Int
    ): Locator {
        val chapterCount = openedPublication.readingOrder.size.coerceAtLeast(1)
        val chapterIndex = when {
            isPreview -> 0
            requestedChapter > 0 -> requestedChapter.coerceIn(0, chapterCount - 1)
            else -> percentToChapterIndex(initialPercent, chapterCount)
        }
        val totalProgression = if (isPreview) 0.0 else initialPercent
            ?.div(100f)
            ?.coerceIn(0f, 1f)
            ?.toDouble()
        if (!isPreview) {
            val stableIndex = bookPositionIndex
            val positionIndex = selectCanonicalEpubPositionIndex(initialPercent, stableIndex)
            stableIndex?.positions?.getOrNull(positionIndex ?: -1)?.let { return it }
        }
        val resourceProgression = when {
            isPreview -> 0.0
            initialPageCount > 1 -> initialPage.toDouble() / initialPageCount.toDouble()
            totalProgression != null -> (totalProgression * chapterCount - chapterIndex).coerceIn(0.0, 1.0)
            else -> 0.0
        }
        return requireNotNull(openedPublication.locatorFromLink(openedPublication.readingOrder[chapterIndex]))
            .copyWithLocations(
                progression = resourceProgression.coerceIn(0.0, 1.0),
                totalProgression = totalProgression
            )
    }

    /** Total progression of a locator, read from the book's own positions when it carries none. */
    private fun locatorTotalProgression(locator: Locator): Double? = locator.locations.totalProgression

    /** Overall percent of a locator, using the book's own positions when it carries no total progression. */
    private fun locatorOverallPercent(openedPublication: Publication, locator: Locator): Float {
        val chapterIndex = openedPublication.readingOrder.indexOfFirst { link ->
            link.url().isEquivalent(locator.href.removeFragment())
        }.coerceAtLeast(0)
        return readiumOverallPercent(
            totalProgression = locatorTotalProgression(locator),
            resourceProgression = locator.locations.progression,
            chapterIndex = chapterIndex,
            chapterCount = openedPublication.readingOrder.size,
            overallPosition = bookPositionIndex?.let { readiumOverallPosition(locator, it) }
        )
    }

    /**
     * Records a position reported by the visual navigator. When background read-aloud moved the
     * book, suppress re-pagination reports from the old page until the navigator reaches the newer
     * position or the bounded foreground-sync window expires.
     */
    private fun acceptVisualLocator(locator: Locator, pageMoved: Boolean = false): Boolean {
        if (!rendererHealthConfirmed) {
            pendingRendererLocator = locator
            return false
        }
        val last = lastRecordedVisualLocator
        visualLocatorReportCount += 1
        foregroundSyncTarget?.let { target ->
            val expired = SystemClock.elapsedRealtime() > foregroundSyncDeadline
            if (!expired && isStaleForegroundReReport(last, target, locator)) return false
            endForegroundSync()
        }
        if (!pageMoved && !shouldRecordVisualLocator(last, locator)) {
            duplicateVisualLocatorReportCount += 1
            return false
        }
        return true
    }

    private fun applyAcceptedVisualLocator(
        locator: Locator,
        navigatorAtEnd: Boolean = false,
        commitProgress: Boolean = true
    ): Boolean {
        if (!updateLocation(locator, navigatorAtEnd, commitProgress)) return false
        lastRecordedVisualLocator = locator
        return true
    }

    private fun recordVisualLocator(locator: Locator, navigatorAtEnd: Boolean = false): Boolean {
        // Paginated progress is accepted only with the matching page geometry supplied by
        // PaginationListener. The locator flow often arrives first or repeats it afterwards.
        if (epubLayoutMode == ReaderLayoutMode.PAGINATED) return false
        if (!acceptVisualLocator(locator)) return false
        val visualLocatorApplied = applyAcceptedVisualLocator(
            locator = locator,
            navigatorAtEnd = navigatorAtEnd,
            commitProgress = true
        )
        if (
            shouldConfirmEpubProgressDisplay(
                layoutMode = epubLayoutMode,
                paginationApplied = false,
                visualLocatorApplied = visualLocatorApplied
            )
        ) confirmProgressDisplay()
        return visualLocatorApplied
    }

    private fun updateLocation(
        locator: Locator,
        navigatorAtEnd: Boolean = false,
        commitProgress: Boolean = true
    ): Boolean {
        val openedPublication = publication ?: return false
        val chapterIndex = openedPublication.readingOrder.indexOfFirst { link ->
            link.url().isEquivalent(locator.href.removeFragment())
        }.takeIf { it >= 0 } ?: return false
        val previousBoundaryPosition = latestReaderLocator?.let { previousLocator ->
            val previousIndex = openedPublication.readingOrder.indexOfFirst { link ->
                link.url().isEquivalent(previousLocator.href.removeFragment())
            }
            previousIndex.takeIf { it >= 0 }?.let { previousIndex ->
                EpubVolumeBoundaryPosition(previousIndex, previousLocator.locations.progression)
            }
        }
        latestReaderLocator = locator
        currentChapter = chapterIndex.coerceIn(0, openedPublication.readingOrder.lastIndex)
        currentNavigationChapter = navigationChapterIndexFor(currentChapter)
        currentContentPosition = bookPositionIndex?.let { readiumOverallPosition(locator, it) }
        if (epubLayoutMode == ReaderLayoutMode.CONTINUOUS) {
            currentContentPosition?.let { position ->
                currentPage = position.number - 1
                currentPageCount = position.count
            }
        }
        val layoutKey = renderedPageLayoutKey(openedPublication)
        val canonicalLocator = locator.toEpubCanonicalPosition()
        currentRenderedOverallPosition = if (
            layoutKey != null &&
            renderedPageChapterIndex == currentChapter &&
            sameEpubRenderedLocation(renderedPageLocator, canonicalLocator)
        ) {
            renderedEpubOverallPosition(
                ledger = renderedPageLedger,
                layoutKey = layoutKey,
                readingOrderCount = openedPublication.readingOrder.size,
                chapterIndex = currentChapter,
                pageIndex = currentPage,
                pageCount = currentPageCount
            )
        } else null
        currentPercent = readiumOverallPercent(
            totalProgression = null,
            resourceProgression = locator.locations.progression,
            chapterIndex = currentChapter,
            chapterCount = openedPublication.readingOrder.size,
            overallPosition = currentContentPosition,
            navigatorAtEnd = epubLayoutMode == ReaderLayoutMode.PAGINATED && (
                navigatorAtEnd ||
                    sameEpubRenderedLocation(renderedEndPosition, canonicalLocator)
                )
        )
        currentDisplayPercent = readiumOverallPercent(
            totalProgression = null,
            resourceProgression = locator.locations.progression,
            chapterIndex = currentChapter,
            chapterCount = openedPublication.readingOrder.size,
            overallPosition = currentContentPosition,
            renderedPagePosition = currentRenderedOverallPosition,
            navigatorAtEnd = epubLayoutMode == ReaderLayoutMode.PAGINATED && (
                navigatorAtEnd || sameEpubRenderedLocation(renderedEndPosition, canonicalLocator)
                )
        )
        currentResourceProgression = normalizedReaderProgression(locator.locations.progression?.toFloat())
        val boundaryDirection = if (
            continuousWebRouteActive &&
            !isPreview &&
            !epubSeriesVolumeHandoffRequested
        ) {
            epubVolumeBoundaryDirection(
                previous = previousBoundaryPosition,
                current = EpubVolumeBoundaryPosition(chapterIndex, locator.locations.progression),
                resourceCount = openedPublication.readingOrder.size,
                hasPreviousVolume = intent.getBooleanExtra(EXTRA_HAS_PREVIOUS_SERIES_VOLUME, false),
                hasNextVolume = intent.getBooleanExtra(EXTRA_HAS_NEXT_SERIES_VOLUME, false)
            )
        } else {
            null
        }
        if (commitProgress) {
            if (!isPreview) persistReaderPosition(locator)
            staleNarrationPositionCleanup.readerMoved()
            dropStaleNarrationPosition()
            readingSessionReporter.activity(currentPercent)
        }
        updateResult()
        if (boundaryDirection != null && !epubSeriesVolumeHandoffRequested) {
            epubSeriesVolumeHandoffRequested = true
            finishReader(boundaryDirection)
        }
        return true
    }

    private fun persistReaderPosition(locator: Locator) {
        val identity = persistedPositionIdentity
        if (identity == null) {
            // Direct and legacy launches have no account-scoped identity. Publication callbacks
            // start only after identity resolution, so canonical sessions cannot enter this path.
            if (!isPreview) {
                legacyLocatorStore.save(readerKey, locator)
            }
            return
        }
        positionWriterLease ?: return
        val nextWriteMillis = maxOf(System.currentTimeMillis(), lastPositionWriteMillis + 1)
        lastPositionWriteMillis = nextWriteMillis
        positionWriterSequence += 1L
        val sequence = positionWriterSequence
        val snapshot = identity.copy(
            chapterIndex = currentChapter,
            pageIndex = currentPage,
            pageCount = currentPageCount,
            updatedAtMillis = nextWriteMillis,
            locatorJson = boundedReaderLocatorJson(locator.toJSON().toString()),
            progressPercent = currentPercent,
            overallPositionNumber = currentContentPosition?.number,
            overallPositionCount = currentContentPosition?.count,
            renderedPageLayoutKey = renderedPageLedger?.layoutKey,
            renderedPageCounts = renderedPageLedger?.pageCounts.orEmpty()
        )
        lastCanonicalPosition = snapshot
        passiveRecoveryGuard.committed(
            snapshot.takeIf { epubLayoutMode == ReaderLayoutMode.PAGINATED }
        )
        latestPositionWriter?.submit(sequence, snapshot)
    }

    private suspend fun flushLatestReaderPosition() {
        val writer = latestPositionWriter ?: return
        if (awaitEpubPositionCloseFlush { writer.flush() }) return
        val lease = positionWriterLease ?: return
        val snapshot = lastCanonicalPosition ?: return
        positionWriterSequence += 1L
        val retrySequence = positionWriterSequence
        // A false retry means this reader was superseded or reset. In that case the newer
        // owner is authoritative and this activity must not recreate its old position.
        withContext(Dispatchers.IO) {
            epubPositionStore.saveOwned(lease, retrySequence, snapshot)
        }
    }

    private fun expectPageOrChapterReaderMovement() {
        passiveRecoveryGuard.expectPageOrChapterMovement(
            SystemClock.elapsedRealtime() + EPUB_AUTHORITATIVE_MOVEMENT_TIMEOUT_MILLIS
        )
    }

    private fun finishPageOrChapterReaderSwipe(horizontalOffset: Float, chapterCount: Int) {
        if (epubLayoutMode != ReaderLayoutMode.PAGINATED) return
        if (
            shouldCancelFinishedEpubSwipe(
                layoutMode = epubLayoutMode,
                horizontalOffset = horizontalOffset,
                pagingTouchSlop = ViewConfiguration.get(this).scaledPagingTouchSlop,
                pageIndex = currentPage,
                pageCount = currentPageCount,
                chapterIndex = currentChapter,
                chapterCount = chapterCount
            )
        ) {
            cancelExpectedReaderMovement()
        } else {
            passiveRecoveryGuard.finishPageOrChapterMovement()
        }
    }

    private fun expectSemanticReaderMovement(target: Locator) {
        passiveRecoveryGuard.expectSemanticMovement(
            target.toEpubCanonicalPosition(),
            SystemClock.elapsedRealtime() + EPUB_AUTHORITATIVE_MOVEMENT_TIMEOUT_MILLIS
        )
    }

    private fun cancelExpectedReaderMovement() {
        passiveRecoveryGuard.cancelExpectedMovement()
    }

    private fun beginPassiveRendererRecovery() {
        if (epubLayoutMode != ReaderLayoutMode.PAGINATED) {
            passiveRecoveryGuard.begin(null)
            return
        }
        val position = lastCanonicalPosition
        passiveRecoveryGuard.begin(position)
        position ?: return
        val previousDisplayProgress = currentProgressStatus().takeIf {
            confirmedProgressDisplay || restoredDisplayProgress != null
        }
        val openedPublication = publication
        val locator = position.locatorJson
            ?.let(::boundedReaderLocatorJson)
            ?.let { json -> runCatching { Locator.fromJSON(JSONObject(json)) }.getOrNull() }
        val canonicalDisplayProgress = if (openedPublication != null && locator != null) {
            restoredEpubDisplayProgress(
                position = position,
                openingLocator = locator,
                openingChapterIndex = position.chapterIndex,
                chapterCount = openedPublication.readingOrder.size,
                layoutMode = epubLayoutMode,
                renderedLayoutKey = renderedPageLayoutKey(openedPublication)
            )
        } else {
            null
        }
        // The canonical snapshot can be rejected after a layout change even though this still-live
        // activity had a confirmed footer immediately before stopping. Keep that last display-only
        // state until the resumed navigator confirms a current position; do not reuse it as a saved
        // locator or persistence snapshot.
        restoredDisplayProgress = canonicalDisplayProgress ?: previousDisplayProgress
        restoredDisplayPosition = position.takeIf { canonicalDisplayProgress != null }
        confirmedProgressDisplay = false
        syncProgressFooter()
    }

    private fun showPassiveRecoveryDisplay() {
        val protected = passiveRecoveryGuard.positionToPreserve ?: return
        restoredDisplayProgress = passiveEpubDisplayProgress(
            position = protected,
            chapterIndex = currentNavigationChapter,
            chapterCount = chapterTitles.size.coerceAtLeast(1),
            pageIndex = currentPage,
            pageCount = currentPageCount,
            renderedOverallPosition = currentRenderedOverallPosition,
            layoutMode = epubLayoutMode,
            chapterTitle = chapterTitles.getOrNull(currentNavigationChapter)
        )
        restoredDisplayPosition = protected
        confirmedProgressDisplay = false
        syncProgressFooter()
    }

    private fun progressPercentForReporting(): Float? {
        val protected = passiveRecoveryGuard.positionToPreserve
        return if (protected != null) protected.progressPercent else currentPercent
    }

    private fun currentProgressStatus(): EpubReaderProgressStatus {
        val live = epubReaderProgressStatus(
            chapterIndex = currentNavigationChapter,
            chapterCount = chapterTitles.size.coerceAtLeast(1),
            pageIndex = currentPage,
            pageCount = currentPageCount,
            completionPercent = currentDisplayPercent,
            overallPositionNumber = currentRenderedOverallPosition?.number,
            overallPositionCount = currentRenderedOverallPosition?.count,
            layoutMode = epubLayoutMode,
            chapterTitle = chapterTitles.getOrNull(currentNavigationChapter)
        )
        // A restored footer may describe a saved page, but chapter metadata must always come
        // from the live TOC. Otherwise returning from the background can resurrect old chapter
        // numbering until the next page turn clears the restored snapshot.
        return restoredDisplayProgress?.withLiveChapterMetadata(
            chapterNumber = live.chapterNumber,
            chapterCount = live.chapterCount,
            chapterTitle = live.chapterTitle
        ) ?: live
    }

    private fun refreshRestoredChapterMetadata() {
        val restored = restoredDisplayProgress ?: return
        val synced = restored.withLiveChapterMetadata(
            chapterNumber = currentNavigationChapter + 1,
            chapterCount = chapterTitles.size.coerceAtLeast(1),
            chapterTitle = chapterTitles.getOrNull(currentNavigationChapter)
        )
        if (synced != restored) {
            restoredDisplayProgress = synced
        }
    }

    private fun confirmProgressDisplay() {
        val changed = !confirmedProgressDisplay || restoredDisplayProgress != null
        confirmedProgressDisplay = true
        restoredDisplayProgress = null
        restoredDisplayPosition = null
        if (changed) syncProgressFooter()
    }

    private fun goToNavigationChapter(index: Int) {
        val link = chapterLinks.getOrNull(index) ?: return
        expectPageOrChapterReaderMovement()
        endForegroundSync()
        continuousWebController?.let { controller ->
            goToContinuousLocation(controller, ReflowableWebGoLocation(link.url()))
            return
        }
        if (navigator?.go(link) != true) cancelExpectedReaderMovement()
    }

    private fun goToPage(index: Int) {
        val safePageCount = currentPageCount.coerceAtLeast(1)
        val target = index.coerceIn(0, safePageCount - 1)
        continuousWebController?.let { controller ->
            val locator = bookPositionIndex?.positions?.getOrNull(target) ?: return
            expectPageOrChapterReaderMovement()
            endForegroundSync()
            goToContinuousLocation(controller, ReflowableWebGoLocation(locator))
            return
        }
        val activeNavigator = navigator ?: return
        expectPageOrChapterReaderMovement()
        endForegroundSync()
        val progression = if (safePageCount <= 1) 0.0 else {
            target.toDouble() / (safePageCount - 1).toDouble()
        }
        if (!activeNavigator.go(
            activeNavigator.currentLocator.value.copyWithLocations(progression = progression)
        )) cancelExpectedReaderMovement()
    }

    private fun goToProgression(progression: Float) {
        continuousWebController?.let { controller ->
            val target = ReflowableWebGoLocation(controller.location).copy(
                progression = org.readium.navigator.common.Progression(
                    normalizedReaderProgression(progression).toDouble()
                )
            )
            expectPageOrChapterReaderMovement()
            endForegroundSync()
            goToContinuousLocation(controller, target)
            return
        }
        val activeNavigator = navigator ?: return
        val target = activeNavigator.currentLocator.value.copyWithLocations(
            progression = normalizedReaderProgression(progression).toDouble()
        )
        expectPageOrChapterReaderMovement()
        endForegroundSync()
        if (!activeNavigator.go(target)) cancelExpectedReaderMovement()
    }

    private fun goToContinuousLocation(
        controller: ReflowableWebRenditionController,
        location: ReflowableWebGoLocation
    ) {
        lifecycleScope.launch {
            try {
                controller.goTo(location)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                cancelExpectedReaderMovement()
            }
        }
    }

    private fun chooseCustomFont() {
        customFontPicker.launch(arrayOf("font/ttf", "font/otf", "application/octet-stream"))
    }

    private fun displayNameForUri(uri: android.net.Uri): String? = contentResolver.query(
        uri,
        arrayOf(OpenableColumns.DISPLAY_NAME),
        null,
        null,
        null
    )?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
    } ?: uri.lastPathSegment?.substringAfterLast('/')

    private fun removeCustomFont() {
        val old = readerPreferences.customFont
        val next = readerPreferences.copy(
            customFont = null,
            fontFamily = EpubReaderFontFamily.PUBLISHER_DEFAULT
        )
        customFontStore.remove(old)
        applyReaderPreferences(next)
        recreate()
    }

    private fun applyReaderPreferences(next: LibraryReaderPreferences) {
        val normalized = next.normalized()
        val previousTheme = readerPreferences.theme
        val tapZoneChanged = readerTapZonePreferencesChanged(readerPreferences, normalized)
        if (epubLayoutChangeRequiresRelayout(readerPreferences, normalized)) {
            pendingEpubRelayoutAfterOptions = true
        }
        renderedPageChapterIndex = null
        renderedPageLocator = null
        currentRenderedOverallPosition = null
        readerPreferences = normalized
        selectedTheme = normalized.theme
        selectedBackgroundTheme = normalized.backgroundTheme
        selectedUseCustomBackground = normalized.useCustomBackground
        selectedCustomBackgroundColor = normalized.customBackgroundColor
        selectedFontFamily = normalized.fontFamily
        padding = normalized.padding
        fontScale = normalized.fontScale
        readingDirection = normalized.readingDirection
        epubLayoutMode = normalized.epubLayoutMode
        (readerContainer as? ContinuousScrollReaderContainer)?.blockHorizontalSwipe =
            continuousScrollBlocksHorizontalSwipe(epubLayoutMode)
        // Paginated preference submission can reflow Readium, but changing appearance is not reading.
        beginPassiveRendererRecovery()
        syncProgressFooter()
        themeStore.save(normalized.theme)
        rootView.setBackgroundColor(readerContentBackgroundColor(normalized))
        readerViewport.setBackgroundColor(readerContentBackgroundColor(normalized))
        readerContainer.setBackgroundColor(readerContentBackgroundColor(normalized))
        applyReaderPadding()
        navigator?.submitPreferences(
            readiumPreferences(
                normalized.theme,
                normalized.fontScale,
                normalized.lineSpacing,
                normalized.readingDirection,
                normalized.epubLayoutMode,
                normalized.fontFamily,
                normalized.wordSpacing,
                twoPageSpreadActive,
                spreadPageMarginCssPx(),
                normalized.textAlignment,
                normalized.hyphenation,
                fallbackContentLanguage,
                normalized.customBackgroundColor,
                normalized.customTextColor,
                normalized.backgroundTheme,
                normalized.useCustomBackground,
                normalized.useCustomTextColor,
                systemDarkMode(),
                normalized.paragraphSpacing
            )
        )
        if (epubLayoutMode == ReaderLayoutMode.CONTINUOUS) {
            continuousWebController?.preferences = continuousWebPreferences()
        }
        val current = appPreferencesStore.read()
        readerPreferenceOwner?.let { owner ->
            appPreferencesStore.save(
                current.withReaderPreferences(owner, libraryId, normalized)
            )
        }
        configureSystemBars()
        if (epubReaderThemeChangeRequiresRecreate(previousTheme, normalized.theme)) {
            recreate()
            return
        }
        if (recreateIfSpreadChanged()) return
        if (tapZoneChanged && showTapZoneTutorialAfterChanges) showTapZoneTutorial()
    }

    private fun applyCurrentPreferencesToAllLibraries() {
        val current = appPreferencesStore.read()
        readerPreferenceOwner?.let { owner ->
            appPreferencesStore.save(
                current.withReaderPreferencesForAllLibraries(owner, libraryId, readerPreferences)
            )
        }
        Toast.makeText(
            this,
            R.string.sheet_apply_to_all_libraries_applied,
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun spreadPageMarginCssPx(): Double =
        epubSpreadPageMarginCssPx(resources.configuration.screenWidthDp, padding.left, padding.right)

    private fun computeTwoPageSpread(): Boolean = shouldUseTwoPageSpread(
        mode = readerPreferences.twoPageSpread,
        window = windowTracker.state.value,
        layoutMode = epubLayoutMode
    )

    /**
     * Window size changes already recreate this activity. Posture or preference changes that flip
     * the spread decision recreate it too, reopening at the saved locator, because Readium CSS
     * column properties cannot be changed on a live navigator.
     */
    private fun recreateIfSpreadChanged(): Boolean {
        if (isFinishing || isDestroyed) return false
        if (computeTwoPageSpread() == twoPageSpreadActive) return false
        recreate()
        return true
    }

    /** Mirrors the reader-preference resolution in [onCreate] so the window theme matches it. */
    private fun initialReaderTheme(): EpubReaderTheme {
        val library = intent.getStringExtra(EXTRA_LIBRARY_ID).orEmpty()
        val preferences = appPreferencesStore.read()
        val owner = readerPreferenceOwner
        return if (owner != null && preferences.hasReaderPreferences(owner, library)) {
            preferences.readerPreferencesFor(owner, library).theme
        } else {
            themeStore.read()
        }
    }

    private fun currentContentLanguage(): EpubContentLanguage =
        resolveEpubContentLanguage(bookLanguageOverride, publicationLanguages, Locale.getDefault())

    private fun bookLanguageChoice(): EpubBookLanguageChoice? =
        publication?.let {
            epubBookLanguageChoice(
                bookLanguageOverride,
                publicationLanguages,
                Locale.getDefault(),
                context = this
            )
        }

    /** Sets or clears (null = Auto) this book's language for hyphenation and read-aloud. */
    private fun setBookLanguage(languageTag: String?) {
        val normalized = languageTag?.trim()?.takeIf { it.isNotEmpty() }
        if (normalized == bookLanguageOverride) return
        bookLanguageOverride = normalized
        if (!isPreview) bookLanguageStore.save(readerKey, normalized)
        val language = currentContentLanguage()
        fallbackContentLanguage = epubNavigatorLanguage(language)
        ttsServiceBinder?.setLanguage(ttsOwnerToken, epubTtsLanguage(language))
        applyReaderPreferences(readerPreferences)
    }

    internal var lastFootnoteNoteContentForTest: String? = null
        private set

    internal fun resetFootnoteNoteContentForTest() {
        lastFootnoteNoteContentForTest = null
    }

    internal fun setBookLanguageForTest(languageTag: String?) = setBookLanguage(languageTag)

    private fun updateShowTapZoneTutorialAfterChanges(enabled: Boolean) {
        showTapZoneTutorialAfterChanges = enabled
        appPreferencesStore.save(
            appPreferencesStore.read().copy(showEpubTapZoneTutorialAfterChanges = enabled)
        )
    }

    private fun logBookmarkGeometry(stage: String, locator: Locator? = null) {
        if (!BuildConfig.DEBUG || !::readerViewport.isInitialized || !::readerContainer.isInitialized) return
        Log.i(
            "EpubBookmarkGeometry",
            "$stage preview=$isPreview pageProgress=${readerPreferences.showPageProgress} " +
                "paddingPreference=$padding " +
                "footerVisible=${::footerView.isInitialized && footerView.visibility == View.VISIBLE} " +
                "spread=$twoPageSpreadActive fixedLayout=$fixedLayoutPublication " +
                "viewport=${readerViewport.width}x${readerViewport.height} " +
                "container=${readerContainer.width}x${readerContainer.height} " +
                "padding=[${readerContainer.paddingLeft},${readerContainer.paddingTop}," +
                "${readerContainer.paddingRight},${readerContainer.paddingBottom}] " +
                "translationY=${readerContainer.translationY} progression=${locator?.locations?.progression}"
        )
    }

    private fun applyReaderPadding() {
        if (!::readerViewport.isInitialized || readerViewport.width <= 0 || readerViewport.height <= 0) return
        fun horizontal(value: Float): Int =
            (readerViewport.width * value.coerceIn(0f, 100f) / 400f).toInt()
        fun vertical(value: Float): Int =
            (readerViewport.height * value.coerceIn(0f, 100f) / 400f).toInt()
        val normalTopPadding = vertical(padding.top)
        val headerTopMargin = if (::headerView.isInitialized) {
            (headerView.layoutParams as? FrameLayout.LayoutParams)?.topMargin ?: 0
        } else {
            0
        }
        val reservedTopPadding = if (::headerView.isInitialized) {
            readerHeaderReservedTopSpace(
                headerTopMargin = headerTopMargin,
                headerHeight = dpToPx(EPUB_READER_PROGRESS_FOOTER_HEIGHT_DP),
                showHeader = readerPreferences.showHeader
            )
        } else {
            0
        }
        val baseTopPadding = maxOf(normalTopPadding, reservedTopPadding)
        val (leftPercent, rightPercent) = epubHorizontalPaddingPercents(
            padding.left,
            padding.right,
            epubSpreadActive(twoPageSpreadActive, epubLayoutMode),
            fixedLayout = fixedLayoutPublication
        )
        readerContainer.setPadding(
            horizontal(leftPercent),
            baseTopPadding,
            horizontal(rightPercent),
            vertical(padding.bottom) + dpToPx(currentProgressFooterHeightDp())
        )
        if (bookmarkGeometryTraceActive) {
            logBookmarkGeometry("padding-applied", navigator?.currentLocator?.value)
        }
    }

    private fun handleReaderMarginTouch(event: MotionEvent): Boolean {
        if (!::readerContainer.isInitialized) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (
                    !isReaderMarginTouchInteractive(
                        x = event.x,
                        y = event.y,
                        width = readerContainer.width.toFloat(),
                        height = readerContainer.height.toFloat(),
                        leftPadding = readerContainer.paddingLeft.toFloat(),
                        topPadding = readerContainer.paddingTop.toFloat(),
                        rightPadding = readerContainer.paddingRight.toFloat(),
                        bottomPadding = readerContainer.paddingBottom.toFloat(),
                        exclusionPercent = readerPreferences.marginTapZoneExclusionPercent
                    )
                ) return false
                readerMarginTouchActive = true
                readerMarginTouchDownX = event.x
                readerMarginTouchDownY = event.y
                readerMarginPageSwipeStarted = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!readerMarginTouchActive) return false
                val deltaX = event.x - readerMarginTouchDownX
                val deltaY = event.y - readerMarginTouchDownY
                if (
                    !readerMarginPageSwipeStarted &&
                    epubLayoutMode == ReaderLayoutMode.PAGINATED &&
                    kotlin.math.abs(deltaX) > ViewConfiguration.get(this).scaledTouchSlop &&
                    kotlin.math.abs(deltaX) > kotlin.math.abs(deltaY)
                ) {
                    readerMarginPageSwipeStarted = true
                    pageSwipeActive = true
                    expectPageOrChapterReaderMovement()
                    endForegroundSync()
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (!readerMarginTouchActive) return false
                val deltaX = event.x - readerMarginTouchDownX
                val deltaY = event.y - readerMarginTouchDownY
                val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
                if (readerMarginPageSwipeStarted) {
                    pageSwipeActive = false
                    if (
                        kotlin.math.abs(deltaX) > ViewConfiguration.get(this).scaledPagingTouchSlop &&
                        kotlin.math.abs(deltaX) > kotlin.math.abs(deltaY)
                    ) {
                        handleReaderTapZoneAction(if (deltaX > 0f) {
                            ReaderTapZoneAction.PREVIOUS
                        } else {
                            ReaderTapZoneAction.NEXT
                        })
                    } else {
                        cancelExpectedReaderMovement()
                    }
                } else if (
                    kotlin.math.abs(deltaX) <= touchSlop &&
                    kotlin.math.abs(deltaY) <= touchSlop
                ) {
                    handleReaderMarginTap(event)
                }
                clearReaderMarginGesture()
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                if (readerMarginPageSwipeStarted) {
                    pageSwipeActive = false
                    cancelExpectedReaderMovement()
                }
                clearReaderMarginGesture()
                return true
            }
            else -> return readerMarginTouchActive
        }
    }

    private fun handleReaderMarginTap(event: MotionEvent) {
        val publicationView = navigator?.publicationView ?: return
        val width = publicationView.width.toFloat().takeIf { it > 0f } ?: return
        val height = publicationView.height.toFloat().takeIf { it > 0f } ?: return
        val action = readerTapZoneAction(
            x = (event.x - readerContainer.paddingLeft).coerceIn(0f, width),
            y = (event.y - readerContainer.paddingTop).coerceIn(0f, height),
            width = width,
            height = height,
            layout = readerPreferences.tapZoneLayout,
            readingDirection = readingDirection,
            invertMode = readerPreferences.tapZoneInvertMode
        )
        handleReaderTapZoneAction(action)
    }

    private fun handleReaderTapZoneAction(action: ReaderTapZoneAction) {
        if (action == ReaderTapZoneAction.MENU) {
            toggleChrome()
            return
        }
        expectPageOrChapterReaderMovement()
        endForegroundSync()
        val webController = continuousWebController
        val moved = when (action) {
            ReaderTapZoneAction.PREVIOUS -> if (webController != null) {
                if (!webController.canMoveBackward) false else {
                    lifecycleScope.launch { webController.moveBackward() }
                    true
                }
            } else navigator?.goBackward(readerPreferences.pageTurnAnimationEnabled) == true
            ReaderTapZoneAction.NEXT -> if (webController != null) {
                if (!webController.canMoveForward) false else {
                    lifecycleScope.launch { webController.moveForward() }
                    true
                }
            } else navigator?.goForward(readerPreferences.pageTurnAnimationEnabled) == true
            ReaderTapZoneAction.MENU -> false
        }
        if (!moved) cancelExpectedReaderMovement()
    }

    private fun clearReaderMarginGesture() {
        readerMarginTouchActive = false
        readerMarginPageSwipeStarted = false
    }

    private fun readerStatusAvailableWidthDp(): Int {
        val viewportWidth = if (::readerViewport.isInitialized && readerViewport.width > 0) {
            (readerViewport.width / resources.displayMetrics.density).toInt()
        } else {
            resources.configuration.screenWidthDp
        }
        return (viewportWidth - 16).coerceAtLeast(0)
    }

    private fun currentEpubFooterRows(): EpubReaderStatusRows {
        val status = currentProgressStatus()
        return epubReaderStatusRows(
            availableWidthDp = readerStatusAvailableWidthDp(),
            showTimeAndBattery = readerPreferences.showTimeAndBattery,
            showChapterTitle = readerPreferences.showChapterTitle,
            showPageProgress = readerPreferences.showPageProgress,
            progressReady = confirmedProgressDisplay || restoredDisplayProgress != null,
            chapterTitleAvailable = status.chapterTitle != null
        )
    }

    private fun currentProgressFooterHeightDp(rows: EpubReaderStatusRows? = null): Int = if (isPreview) {
        EPUB_READER_PROGRESS_FOOTER_HEIGHT_DP
    } else {
        epubReaderProgressFooterHeightDp(rows ?: currentEpubFooterRows())
    }

    private fun updateProgressFooterHeight(rows: EpubReaderStatusRows? = null) {
        if (!::footerView.isInitialized) return
        val params = footerView.layoutParams as? FrameLayout.LayoutParams ?: return
        val desiredHeight = dpToPx(currentProgressFooterHeightDp(rows))
        if (params.height != desiredHeight) {
            params.height = desiredHeight
            footerView.layoutParams = params
        }
    }

    private fun syncProgressFooter() {
        if (!::footerView.isInitialized) return
        val rows = currentEpubFooterRows()
        updateProgressFooterHeight(rows)
        val presentation = epubReaderFooterPresentation(
            isPreview = isPreview,
            rows = rows
        )
        footerView.visibility = if (presentation == ReaderFooterPresentation.HIDDEN) {
            View.GONE
        } else {
            View.VISIBLE
        }
        applyReaderPadding()
        syncReaderHeader()
    }

    private fun updateReaderHeaderTopMargin(view: View, insets: WindowInsetsCompat) {
        val decorLocation = IntArray(2)
        val viewportLocation = IntArray(2)
        window.decorView.getLocationOnScreen(decorLocation)
        readerViewport.getLocationOnScreen(viewportLocation)
        val visibleFrame = Rect()
        window.decorView.getWindowVisibleDisplayFrame(visibleFrame)
        val topInset = readerHeaderTopMargin(
            viewportTopOnScreen = viewportLocation[1],
            decorTopOnScreen = decorLocation[1],
            statusBarTopInset = insets.getInsetsIgnoringVisibility(
                WindowInsetsCompat.Type.statusBars()
            ).top,
            statusBarHeight = readerStatusBarHeight(this),
            visibleDisplayFrameTop = visibleFrame.top,
            statusBarVisible = !appPreferencesStore.read().hideStatusBarWhileReading
        )
        (view.layoutParams as? FrameLayout.LayoutParams)?.let { params ->
            val topMargin = topInset
            if (params.topMargin != topMargin) {
                params.topMargin = topMargin
                view.layoutParams = params
            }
        }
    }

    private fun syncReaderHeader() {
        if (!::headerView.isInitialized) return
        headerView.visibility = if (readerPreferences.showHeader) View.VISIBLE else View.GONE
        ViewCompat.getRootWindowInsets(window.decorView)?.let { insets ->
            updateReaderHeaderTopMargin(headerView, insets)
        }
        applyReaderPadding()
    }

    private fun toggleChrome() {
        if (chromeView.visibility == View.VISIBLE) hideChrome() else showChrome()
    }

    private fun showChrome() {
        hideOptions(recreateForRelayout = false)
        chromeView.visibility = View.VISIBLE
        syncProgressFooter()
    }

    private fun hideChrome() {
        chromeView.visibility = View.GONE
        syncProgressFooter()
    }

    private fun showOptions(section: String? = null) {
        readerOptionsInitialSection = section
        optionsView.visibility = View.VISIBLE
        optionsView.bringToFront()
    }

    private fun hideOptions(recreateForRelayout: Boolean = true) {
        optionsView.visibility = View.GONE
        if (recreateForRelayout && pendingEpubRelayoutAfterOptions && !isFinishing && !isDestroyed) {
            pendingEpubRelayoutAfterOptions = false
            // Readium keeps an index-based offset while its CSS reflows live. Reopen once the
            // sheet is closed so the final typography/layout pagination is applied in one pass.
            recreate()
        }
    }

    private fun showEpubBookmarks() {
        refreshEpubBookmarks(showList = true)
    }

    private fun refreshEpubBookmarks(showList: Boolean) {
        val currentBookId = bookId?.takeIf { it.isNotBlank() } ?: return
        val readerFileId = intent.getStringExtra(EXTRA_FILE_ID)?.takeIf { it.isNotBlank() } ?: return
        lifecycleScope.launch {
            try {
                epubBookmarks = epubBookmarkModule.loadBookmarks(currentBookId, readerFileId)
                if (showList) showEpubBookmarksDialog()
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                if (showList) showBookmarkActionError()
            }
        }
    }

    private fun setReaderDialog(dialog: EpubReaderDialogContent?) {
        epubReaderDialog = dialog
        if (::readerDialogHostView.isInitialized) {
            readerDialogHostView.visibility = if (dialog == null) View.GONE else View.VISIBLE
            if (dialog != null) readerDialogHostView.bringToFront()
        }
    }

    private fun dismissEpubReaderDialog() {
        pendingEpubBookmarkCreation = null
        pendingTtsPrivacyRequest = null
        setReaderDialog(null)
    }

    private fun showEpubBookmarksDialog() {
        setReaderDialog(
            EpubReaderDialogContent.BookmarkList(
                bookmarks = epubBookmarks,
                supportsEditing = epubBookmarkModule.supportsEditing
            )
        )
    }

    private fun showEpubBookmarkActions(bookmark: EpubBookmark) {
        setReaderDialog(
            EpubReaderDialogContent.BookmarkActions(
                bookmark = bookmark,
                supportsEditing = epubBookmarkModule.supportsEditing
            )
        )
    }

    private suspend fun currentEpubBookmarkCfiForHref(expectedHref: String): String? {
        val fragment = navigator ?: return null
        val openedPublication = publication ?: return null
        val readingOrderHrefs = openedPublication.readingOrder.map { it.url().toString() }
        val expectedSpineIndex = selectedSpineIndex(expectedHref, readingOrderHrefs) ?: return null
        val activeSpineIndex = selectedSpineIndex(
            fragment.currentLocator.value.href.toString(),
            readingOrderHrefs
        ) ?: return null
        if (expectedSpineIndex != activeSpineIndex) return null
        return currentEpubBookmarkCfi()
    }

    private suspend fun currentEpubBookmarkCfi(): String? {
        val fragment = navigator ?: return null
        val locator = fragment.currentLocator.value
        val locatorJson = locator.toJSON().toString()
        epubBookmarkCfiFromLocatorJson(locatorJson)?.let { return it }
        val openedPublication = publication ?: return null
        val spineIndex = selectedSpineIndex(
            selectedHref = locator.href.toString(),
            readingOrderHrefs = openedPublication.readingOrder.map { it.url().toString() }
        ) ?: return null
        val script = assets.open(FOLIATE_BOOKMARK_POINT_CFI_ASSET).bufferedReader().use { it.readText() }
        val innerPointCfi = decodeJavascriptString(fragment.evaluateJavascript(script))
        return combineEpubPointCfi(spineIndex, innerPointCfi)
    }

    private suspend fun currentEpubBookmarkPosition(): EpubBookmarkPosition? {
        val fragment = navigator ?: return null
        val currentLocator = fragment.currentLocator.value
        val cfi = currentEpubBookmarkCfi() ?: return null
        val openedPublication = publication ?: return null
        val context = runCatching {
            val script = assets.open(FOLIATE_BOOKMARK_CFI_LOCATOR_ASSET)
                .bufferedReader()
                .use { it.readText() }
            withTimeoutOrNull(5_000L) {
                decodeJavascriptString(
                    fragment.evaluateJavascript(
                        "$script\nJSON.stringify(window.bookorbitResolveBookmarkCfi(${JSONObject.quote(cfi)}));"
                    )
                )?.let { value -> runCatching { JSONObject(value) }.getOrNull() }
            }
        }.getOrNull()
        return EpubBookmarkPosition(
            cfi = cfi,
            href = currentLocator.href.toString(),
            cssSelector = context?.optString("cssSelector")?.takeIf { it.isNotBlank() },
            readingOrder = openedPublication.readingOrder.map { link ->
                EpubBookmarkResource(
                    href = link.url().toString(),
                    mediaType = link.mediaType?.toString()
                )
            }
        )
    }

    private fun promptCreateEpubBookmark() {
        setReaderDialog(null)
        pendingEpubBookmarkCreation = null
        val currentBookId = bookId?.takeIf { it.isNotBlank() } ?: return showBookmarkActionError()
        val readerFileId = intent.getStringExtra(EXTRA_FILE_ID)?.takeIf { it.isNotBlank() }
            ?: return showBookmarkActionError()
        lifecycleScope.launch {
            val position = currentEpubBookmarkPosition() ?: return@launch showBookmarkLocationUnavailable()
            val title = chapterTitles.getOrNull(currentNavigationChapter)?.takeIf { it.isNotBlank() }
                ?: getString(R.string.epub_chapter_fallback, currentNavigationChapter + 1)
            pendingEpubBookmarkCreation = PendingEpubBookmarkCreation(
                bookId = currentBookId,
                readerFileId = readerFileId,
                position = position
            )
            setReaderDialog(EpubReaderDialogContent.BookmarkCreate(initialTitle = title))
        }
    }

    private fun createEpubBookmark(title: String) {
        val pending = pendingEpubBookmarkCreation ?: return
        pendingEpubBookmarkCreation = null
        setReaderDialog(null)
        lifecycleScope.launch {
            try {
                epubBookmarkModule.createBookmark(
                    pending.bookId,
                    pending.readerFileId,
                    pending.position,
                    title
                )
                refreshEpubBookmarks(showList = true)
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                showBookmarkActionError()
            }
        }
    }

    private fun promptEditEpubBookmark(bookmark: EpubBookmark) {
        setReaderDialog(EpubReaderDialogContent.BookmarkEdit(bookmark))
    }

    private fun updateEpubBookmark(bookmark: EpubBookmark, title: String, note: String?) {
        setReaderDialog(null)
        lifecycleScope.launch {
            try {
                epubBookmarkModule.updateBookmark(
                    bookmark.bookId,
                    bookmark.id,
                    title,
                    note
                )
                refreshEpubBookmarks(showList = true)
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                showBookmarkActionError()
            }
        }
    }

    private fun confirmDeleteEpubBookmark(bookmark: EpubBookmark) {
        setReaderDialog(EpubReaderDialogContent.BookmarkDelete(bookmark))
    }

    private fun deleteEpubBookmark(bookmark: EpubBookmark) {
        setReaderDialog(null)
        lifecycleScope.launch {
            try {
                epubBookmarkModule.deleteBookmark(bookmark.bookId, bookmark.id)
                refreshEpubBookmarks(showList = true)
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                showBookmarkActionError()
            }
        }
    }

    private fun openEpubBookmark(bookmark: EpubBookmark) {
        val cfi = bookmark.cfi?.takeIf { it.startsWith("epubcfi(") && it.endsWith(")") }
        val savedLocation = bookmark.location?.takeIf {
            it.readingOrderIndex >= 0 && !it.cssSelector.isNullOrBlank()
        }
        if (cfi == null && savedLocation == null) return showBookmarkLocationUnavailable()
        val openedPublication = publication ?: return showBookmarkLocationUnavailable()
        val readingOrderLinks = openedPublication.readingOrder
        val readingOrderHrefs = readingOrderLinks.map { it.url().toString() }
        val xhtmlLinks = readingOrderLinks.filter {
            it.mediaType?.toString().equals(MediaType.XHTML.toString(), ignoreCase = true)
        }
        val href = if (cfi != null) {
            val spineIndex = epubCfiSpineIndex(cfi)?.takeIf { it in readingOrderHrefs.indices }
                ?: return showBookmarkLocationUnavailable()
            readingOrderHrefs[spineIndex]
        } else {
            xhtmlLinks.getOrNull(savedLocation!!.readingOrderIndex)?.url()?.toString()
                ?: return showBookmarkLocationUnavailable()
        }
        val targetSpineIndex = selectedSpineIndex(href, readingOrderHrefs)
            ?: return showBookmarkLocationUnavailable()
        val activeNavigator = navigator ?: return showBookmarkLocationUnavailable()
        val previousLocator = activeNavigator.currentLocator.value
        bookmarkGeometryTraceActive = BuildConfig.DEBUG
        logBookmarkGeometry("before-open", previousLocator)
        lifecycleScope.launch {
            suspend fun restorePreviousLocation() {
                if (activeNavigator.currentLocator.value != previousLocator) {
                    expectSemanticReaderMovement(previousLocator)
                    if (!activeNavigator.go(previousLocator)) cancelExpectedReaderMovement()
                }
            }

            val currentSpineIndex = selectedSpineIndex(
                activeNavigator.currentLocator.value.href.toString(),
                readingOrderHrefs
            )
            if (currentSpineIndex != targetSpineIndex) {
                val chapterLocator = runCatching {
                    Locator.fromJSON(
                        JSONObject()
                            .put("href", href)
                            .put("type", MediaType.XHTML.toString())
                    )
                }.getOrNull() ?: return@launch showBookmarkLocationUnavailable()
                if (!activeNavigator.go(chapterLocator)) {
                    restorePreviousLocation()
                    return@launch showBookmarkLocationUnavailable()
                }
                val targetResourceLoaded = withTimeoutOrNull(10_000L) {
                    activeNavigator.currentLocator.first { locator ->
                        selectedSpineIndex(locator.href.toString(), readingOrderHrefs) == targetSpineIndex
                    }
                }
                if (targetResourceLoaded == null) {
                    restorePreviousLocation()
                    return@launch showBookmarkLocationUnavailable()
                }
            }

            var resolvedContext: JSONObject? = null
            val targetLocator = if (cfi != null) {
                resolvedContext = try {
                    withTimeoutOrNull(5_000L) {
                        val script = assets.open(FOLIATE_BOOKMARK_CFI_LOCATOR_ASSET)
                            .bufferedReader()
                            .use { it.readText() }
                        val javascriptResult = activeNavigator.evaluateJavascript(
                            "$script\nJSON.stringify(window.bookorbitResolveBookmarkCfi(${JSONObject.quote(cfi)}));"
                        )
                        decodeJavascriptString(javascriptResult)
                            ?.let { value -> runCatching { JSONObject(value) }.getOrNull() }
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Throwable) {
                    null
                }
                resolvedContext?.let { context -> epubBookmarkNavigationLocatorJson(href, context) }
            } else {
                epubBookmarkLocationLocatorJson(href, savedLocation?.cssSelector)
            }
            val resolvedLocator = targetLocator?.let { json ->
                runCatching { Locator.fromJSON(json) }.getOrNull()
            }
            if (resolvedLocator == null) {
                restorePreviousLocation()
                return@launch showBookmarkLocationUnavailable()
            }

            val expectedProgression = resolvedLocator.locations.progression
            val expectedCssSelector = savedLocation?.cssSelector?.takeIf { cfi == null }
            val progressionTolerance = resolvedContext
                ?.optDouble("progressionTolerance", 0.02)
                ?.takeIf { it.isFinite() && it in 0.0..0.25 }
                ?: 0.02
            fun hasReachedTarget(locator: Locator): Boolean =
                selectedSpineIndex(locator.href.toString(), readingOrderHrefs) == targetSpineIndex &&
                    (expectedProgression == null || locator.locations.progression?.let { actual ->
                        abs(actual - expectedProgression) <= progressionTolerance
                    } == true) &&
                    (expectedCssSelector == null || locator.toJSON()
                        .optJSONObject("locations")
                        ?.optString("cssSelector") == expectedCssSelector)

            expectSemanticReaderMovement(resolvedLocator)
            val navigationAccepted = activeNavigator.go(resolvedLocator)
            if (!navigationAccepted && !hasReachedTarget(activeNavigator.currentLocator.value)) {
                cancelExpectedReaderMovement()
                restorePreviousLocation()
                return@launch showBookmarkLocationUnavailable()
            }
            val targetReached = if (hasReachedTarget(activeNavigator.currentLocator.value)) {
                activeNavigator.currentLocator.value
            } else {
                withTimeoutOrNull(5_000L) {
                    activeNavigator.currentLocator.first(::hasReachedTarget)
                }
            }
            if (targetReached == null) {
                cancelExpectedReaderMovement()
                restorePreviousLocation()
                showBookmarkLocationUnavailable()
            } else {
                logBookmarkGeometry("target-reached", targetReached)
            }
            bookmarkGeometryTraceActive = false
        }
    }

    private fun showBookmarkActionError() {
        Toast.makeText(this, R.string.epub_bookmarks_action_failed, Toast.LENGTH_LONG).show()
    }

    private fun showBookmarkLocationUnavailable() {
        bookmarkGeometryTraceActive = false
        Toast.makeText(this, R.string.epub_bookmarks_location_unavailable, Toast.LENGTH_LONG).show()
    }

    private fun enableReadMode() {
        if (!isPreview) return
        isPreview = false
        readingSessionReporter.enable(currentPercent)
        syncProgressFooter()
        pendingAnnotationReanchor = previewAnnotationLocator
        readerContainer.post {
            navigator?.currentLocator?.value?.let { locator ->
                pendingAnnotationReanchor?.let { target ->
                    pendingAnnotationReanchor = null
                    if (locator != target) {
                        expectSemanticReaderMovement(target)
                        if (navigator?.go(target) != true) cancelExpectedReaderMovement()
                    }
                }
            }
            lifecycleScope.launch { refreshHighlightDecorations() }
        }
    }

    private fun showTapZoneTutorial() {
        tapZoneTutorialHasShown = true
        tapZoneTutorialView.visibility = View.VISIBLE
        tapZoneTutorialHideJob?.cancel()
        tapZoneTutorialHideJob = lifecycleScope.launch {
            delay(READER_TAP_ZONE_TUTORIAL_DURATION_MILLIS)
            hideTapZoneTutorial()
        }
    }

    private fun hideTapZoneTutorial() {
        tapZoneTutorialHideJob?.cancel()
        tapZoneTutorialHideJob = null
        tapZoneTutorialView.visibility = View.GONE
    }

    internal fun areReaderControlsVisible(): Boolean =
        areLightweightControlsVisible() || areReaderOptionsVisible()

    internal fun areLightweightControlsVisible(): Boolean =
        ::chromeView.isInitialized && chromeView.visibility == View.VISIBLE

    internal fun areReaderOptionsVisible(): Boolean =
        ::optionsView.isInitialized && optionsView.visibility == View.VISIBLE

    internal fun isTapZoneTutorialVisible(): Boolean =
        ::tapZoneTutorialView.isInitialized && tapZoneTutorialView.visibility == View.VISIBLE

    internal fun hasShownTapZoneTutorial(): Boolean = tapZoneTutorialHasShown

    internal fun isProgressFooterVisible(): Boolean =
        ::footerView.isInitialized && footerView.visibility == View.VISIBLE

    internal fun setShowPageProgressForTest(enabled: Boolean) {
        applyReaderPreferences(readerPreferences.copy(showPageProgress = enabled))
    }

    internal fun showReaderOptionsForTest() = showOptions()

    internal fun hideReaderOptionsForTest() = hideOptions()

    internal fun readerContentBottomPaddingForTest(): Int = readerContainer.paddingBottom

    internal fun progressFooterRowsForTest(): EpubReaderStatusRows = currentEpubFooterRows()

    internal fun progressFooterHeightDpForTest(): Int = currentProgressFooterHeightDp()

    internal fun isTwoPageSpreadActive(): Boolean = twoPageSpreadActive

    /** Applies reader options the same way the options sheet does; for instrumented tests. */
    internal fun applyReaderPreferencesForTest(change: (LibraryReaderPreferences) -> LibraryReaderPreferences) =
        applyReaderPreferences(change(readerPreferences))

    internal suspend fun evaluateReaderJavascript(script: String): String? =
        navigator?.evaluateJavascript(script)

    internal fun openEpubBookmarkForTest(cfi: String) {
        openEpubBookmark(
            EpubBookmark(
                id = "instrumented-bookmark",
                bookId = "instrumented-book",
                cfi = cfi,
                title = "", // Test hook opens by CFI and does not display a title.
            )
        )
    }

    internal suspend fun currentEpubProgressLocatorJsonForExit(): String? {
        val preservedLocatorJson = passiveRecoveryGuard.positionToPreserve?.locatorJson
        val activeLocatorJson = (latestReaderLocator ?: navigator?.currentLocator?.value
            ?.takeIf { rendererHealthConfirmed })
            ?.toJSON()
            ?.toString()
        val restoredLocatorJson = restoredLocator?.toJSON()?.toString()
        val candidate = sequenceOf(preservedLocatorJson, activeLocatorJson, restoredLocatorJson)
            .mapNotNull(::boundedReaderLocatorJson)
            .firstOrNull()
            ?: return null
        if (epubBookmarkCfiFromLocatorJson(candidate) != null) return candidate

        val expectedHref = runCatching { JSONObject(candidate).optString("href") }
            .getOrNull()
            ?.takeIf(String::isNotBlank)
        val generatedCfi = expectedHref?.let { href ->
            withTimeoutOrNull(3_000L) {
                runCatching { currentEpubBookmarkCfiForHref(href) }.getOrNull()
            }
        }
        val result = epubProgressLocatorJsonForExit(
            preservedLocatorJson = preservedLocatorJson,
            activeLocatorJson = activeLocatorJson,
            restoredLocatorJson = restoredLocatorJson,
            generatedCfi = generatedCfi
        )
        ProgressSyncDiagnostics.log(
            "exit_locator generated_cfi_present=${generatedCfi != null} " +
                "locator_cfi_present=${epubBookmarkCfiFromLocatorJson(result.orEmpty()) != null}"
        )
        return result
    }

    private fun updateResult(
        reason: ReaderCompletionReason? = null,
        locatorJsonOverride: String? = null,
        seriesVolumeDirection: EpubSeriesVolumeDirection? = null
    ) {
        val preserved = passiveRecoveryGuard.positionToPreserve
        val currentLocatorJson = (latestReaderLocator ?: navigator?.currentLocator?.value
            ?.takeIf { rendererHealthConfirmed }
            ?: restoredLocator)
            ?.toJSON()?.toString()
        val progress = epubProgressResultDuringRecovery(
            preservedPosition = preserved,
            currentChapterIndex = currentChapter,
            currentPageIndex = currentPage,
            currentPageCount = currentPageCount,
            currentPercent = currentPercent,
            currentLocatorJson = currentLocatorJson
        )
        val resultLocatorJson = locatorJsonOverride ?: progress.locatorJson
        if (reason == ReaderCompletionReason.USER_CLOSED && !isPreview) {
            ProgressSyncDiagnostics.log(
                "activity_exit result_percent=${progress.percent ?: "missing"} current_percent=$currentPercent " +
                    "display_percent=$currentDisplayPercent locator_cfi_present=${epubBookmarkCfiFromLocatorJson(resultLocatorJson.orEmpty()) != null}"
            )
        }
        val data = Intent().apply {
            reason?.let { putExtra(EXTRA_READER_COMPLETION_REASON, it.name) }
            seriesVolumeDirection?.let { putExtra(EXTRA_RESULT_SERIES_VOLUME_DIRECTION, it.name) }
            if (!isPreview) {
                putExtra(EXTRA_RESULT_CHAPTER, progress.chapterIndex)
                putExtra(EXTRA_RESULT_PAGE, progress.pageIndex)
                putExtra(EXTRA_RESULT_PAGE_COUNT, progress.pageCount)
                putExtra(EXTRA_RESULT_PERCENT, progress.percent ?: Float.NaN)
                resultLocatorJson?.let { putExtra(EXTRA_RESULT_LOCATOR_JSON, it) }
            }
        }
        setResult(Activity.RESULT_OK, data)
    }

    private fun finishReader(seriesVolumeDirection: EpubSeriesVolumeDirection? = null) {
        if (finishReaderJob != null) return
        closePlaybackForReaderExit()
        endReadingSession()
        finishReaderJob = lifecycleScope.launch {
            try {
                val locatorJson = if (isPreview) null else currentEpubProgressLocatorJsonForExit()
                val reason = if (seriesVolumeDirection == null) {
                    ReaderCompletionReason.USER_CLOSED
                } else {
                    ReaderCompletionReason.ADJACENT_VOLUME
                }
                updateResult(reason, locatorJson, seriesVolumeDirection)
                flushLatestReaderPosition()
                finish()
            } catch (_: Exception) {
                finishReaderJob = null
                Toast.makeText(
                    this@ReadiumEpubReaderActivity,
                    getString(R.string.epub_progress_save_failed),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun closePlaybackForReaderExit() {
        if (readerExitPlaybackClosed) return
        readerExitPlaybackClosed = true
        closeEpubReaderPlayback(
            closeMediaOverlayPlayback = ::closeMediaOverlayPlayback,
            closeTtsPlayback = ::closeTtsPlayback
        )
    }

    private fun endReadingSession() {
        if (!readingSessionEnded && ::readingSessionReporter.isInitialized) {
            readingSessionEnded = true
            readingSessionReporter.end(progressPercentForReporting())
        }
    }

    private fun showError(message: String) {
        progressView?.visibility = View.GONE
        val root = findViewById<FrameLayout>(android.R.id.content)
        root.addView(
            TextView(this).apply {
                text = "$message\n\n${this@ReadiumEpubReaderActivity.getString(R.string.epub_error_press_back)}"
                setTextColor(Color.WHITE)
                textSize = 16f
                gravity = Gravity.CENTER
                setPadding(48, 48, 48, 48)
                setBackgroundColor(Color.BLACK)
            },
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
    }

    /** Returns the system night-mode state, or null when the platform does not expose it. */
    private fun systemDarkMode(): Boolean? {
        val mode = resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_NIGHT_MASK
        return when (mode) {
            android.content.res.Configuration.UI_MODE_NIGHT_YES -> true
            android.content.res.Configuration.UI_MODE_NIGHT_NO -> false
            else -> null
        }
    }

    @Suppress("DEPRECATION")
    private fun configureSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, true)
        val preferences = appPreferencesStore.read()
        val policy = readerSystemBarsPolicy(
            hideNavigationBar = preferences.hideNavigationBarWhileReading,
            hideStatusBar = preferences.hideStatusBarWhileReading
        )
        val contentBackground = readerContentBackgroundColor(readerPreferences)
        val lightSystemBarIcons = isLightCustomReaderBackground(contentBackground)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            if (policy.showStatusBar) show(WindowInsetsCompat.Type.statusBars())
            else hide(WindowInsetsCompat.Type.statusBars())
            if (policy.showNavigationBar) show(WindowInsetsCompat.Type.navigationBars())
            else hide(WindowInsetsCompat.Type.navigationBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            isAppearanceLightStatusBars = lightSystemBarIcons
            isAppearanceLightNavigationBars = lightSystemBarIcons
        }
        window.statusBarColor = contentBackground
        window.navigationBarColor = contentBackground
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // Keep the system from drawing a translucent contrast scrim over the custom surface
            // when the system bars are transparent (Android 10+ / edge-to-edge on Android 15+).
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }
        // Android 15 draws the status-bar strip from the window background, not statusBarColor.
        window.setBackgroundDrawable(ColorDrawable(contentBackground))
    }

    private fun navigationChapterIndexFor(spineIndex: Int): Int =
        navigationChapterIndexForSpine(spineIndex, chapterSpineIndices)

    private fun dpToPx(dp: Int): Int = (dp * resources.displayMetrics.density).toInt()

    override fun onStart() {
        super.onStart()
        if (stoppedSinceLastStart) {
            stoppedSinceLastStart = false
            syncToPositionSavedWhileStopped()
            refreshRestoredChapterMetadata()
            footerRefreshTick += 1
            if (::footerView.isInitialized) footerView.invalidate()
        }
        if (!rendererHealthConfirmed) {
            val fragment = navigator
            val openedPublication = publication
            if (fragment != null && openedPublication != null) {
                startRendererHealthCheck(fragment, openedPublication)
            }
        }
    }

    /**
     * Background read-aloud keeps saving its position while the reader is stopped. On return the
     * visual navigator still shows the old page, and Readium may re-report it after re-paginating
     * with slightly different details. Show the newer position instead, and ignore re-reports of
     * the old page until the navigator gets there (bounded, so real moves are never lost for long).
     */
    private fun syncToPositionSavedWhileStopped() {
        if (isPreview) return
        val last = lastRecordedVisualLocator ?: return
        val storedJson = legacyLocatorStore.readJson(readerKey) ?: return
        if (storedJson == last.toJSON().toString()) return
        val stored = legacyLocatorStore.read(readerKey) ?: return
        expectSemanticReaderMovement(stored)
        foregroundSyncTarget = stored
        foregroundSyncDeadline = SystemClock.elapsedRealtime() + FOREGROUND_SYNC_TIMEOUT_MILLIS
        foregroundSyncTimeoutJob?.cancel()
        foregroundSyncTimeoutJob = lifecycleScope.launch {
            delay(FOREGROUND_SYNC_TIMEOUT_MILLIS)
            expireForegroundSync()
        }
        if (!holdForegroundSyncNavigationForTest && navigator?.go(stored) != true) {
            cancelExpectedReaderMovement()
        }
    }

    /** Test barrier: catch-up starts but does not navigate until [releaseForegroundSyncNavigationForTest]. */
    internal var holdForegroundSyncNavigationForTest = false

    internal fun releaseForegroundSyncNavigationForTest() {
        holdForegroundSyncNavigationForTest = false
        foregroundSyncTarget?.let { target ->
            if (navigator?.go(target) != true) cancelExpectedReaderMovement()
        }
    }

    /**
     * The window has passed without a report reaching the newer position (for example read-aloud
     * only moved within the page shown, or the user swiped elsewhere). Any re-pagination replay is
     * over by now, so what the navigator shows is where the reader is: record it.
     */
    private fun expireForegroundSync() {
        val target = foregroundSyncTarget ?: return
        val current = navigator?.currentLocator?.value
        if (
            current != null &&
            recordSamePageForegroundSyncTarget(target, current)
        ) {
            endForegroundSync()
            return
        }
        endForegroundSync()
        // Paginated mode waits for PaginationListener so the locator and page geometry remain one
        // coherent tuple. Continuous mode can safely record the navigator's locator directly.
        current?.let(::recordVisualLocator)
    }

    private fun recordSamePageForegroundSyncTarget(target: Locator, current: Locator): Boolean {
        if (epubLayoutMode != ReaderLayoutMode.PAGINATED) return false
        if (!sameEpubRenderedLocation(target.toEpubCanonicalPosition(), current.toEpubCanonicalPosition())) {
            return false
        }
        val openedPublication = publication ?: return false
        val currentChapterIndex = openedPublication.readingOrder.indexOfFirst { link ->
            link.url().isEquivalent(current.href.removeFragment())
        }
        if (currentChapterIndex != currentChapter) return false
        val commitProgress = passiveRecoveryGuard.shouldCommitVisualUpdate(
            chapterIndex = currentChapter,
            pageIndex = currentPage,
            candidate = current.toEpubCanonicalPosition(),
            nowMillis = SystemClock.elapsedRealtime()
        )
        if (!commitProgress) return false
        val applied = applyAcceptedVisualLocator(current, commitProgress = true)
        if (applied) confirmProgressDisplay()
        return applied
    }

    private fun endForegroundSync() {
        foregroundSyncTarget = null
        foregroundSyncTimeoutJob?.cancel()
        foregroundSyncTimeoutJob = null
    }

    internal fun isForegroundSyncPendingForTest(): Boolean = foregroundSyncTarget != null

    /** Feeds a visual-navigator position report through the recording rules; for instrumented tests. */
    internal fun recordVisualLocatorForTest(locator: Locator) {
        rendererHealthConfirmed = true
        recordVisualLocator(locator)
    }

    internal fun applyEpubPaginationForTest(
        pageIndex: Int,
        pageCount: Int,
        locator: Locator,
        authoritativePageMove: Boolean = false
    ): Boolean {
        rendererHealthConfirmed = true
        val openedPublication = publication ?: return false
        if (authoritativePageMove) expectPageOrChapterReaderMovement()
        return applyEpubPagination(
            openedPublication,
            PendingEpubPagination(pageIndex, pageCount, locator)
        )
    }

    internal fun currentPageForTest(): Int = currentPage

    internal fun currentPageCountForTest(): Int = currentPageCount

    internal fun currentProgressStatusForTest(): EpubReaderProgressStatus = currentProgressStatus()

    internal fun canonicalPositionForTest(): EpubReaderPosition? = lastCanonicalPosition

    internal fun isPublicationReadyForTest(): Boolean = publication != null

    internal suspend fun flushPositionForTest(): Boolean = latestPositionWriter?.flush() ?: true

    internal fun progressResultForTest(): ReadiumEpubProgressResult {
        val locatorJson = (latestReaderLocator ?: navigator?.currentLocator?.value
            ?.takeIf { rendererHealthConfirmed }
            ?: restoredLocator)
            ?.toJSON()?.toString()
        return epubProgressResultDuringRecovery(
            preservedPosition = passiveRecoveryGuard.positionToPreserve,
            currentChapterIndex = currentChapter,
            currentPageIndex = currentPage,
            currentPageCount = currentPageCount,
            currentPercent = currentPercent,
            currentLocatorJson = locatorJson
        )
    }

    override fun onStop() {
        pageSwipeActive = false
        if (!isFinishing && !isDestroyed) beginPassiveRendererRecovery()
        rendererHealthJob?.cancel()
        rendererHealthJob = null
        if (!isChangingConfigurations) stoppedSinceLastStart = true
        // Background read-aloud owns the position again; the next start catches up afresh.
        endForegroundSync()
        if (
            shouldPauseEpubReadingSessionOnStop(
                isChangingConfigurations = isChangingConfigurations,
                ttsPlayingInForeground = hasActiveTtsSession() && ttsIsPlaying
            ) &&
            ::readingSessionReporter.isInitialized
        ) {
            readingSessionReporter.pause(progressPercentForReporting())
        }
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        refreshRestoredChapterMetadata()
        footerRefreshTick += 1
        syncProgressFooter()
        ttsServiceBinder?.state?.value?.let(::maybeShowTtsVoiceCompatibilityWarning)
        if (::readingSessionReporter.isInitialized && publication != null && !isFinishing) {
            readingSessionReporter.resume(progressPercentForReporting())
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        val positionToPreserve = epubPositionToPreserveBeforeRendererConfirmation(
            passiveRecoveryPosition = passiveRecoveryGuard.positionToPreserve,
            validatedDisplayPosition = restoredDisplayPosition,
            pendingClaimedPosition = pendingRestoredDisplayPosition
        )
        val trustedRestoredLocator = positionToPreserve
            ?.locatorJson
            ?.let(::boundedReaderLocatorJson)
            ?.let { json -> runCatching { Locator.fromJSON(JSONObject(json)) }.getOrNull() }
        val trustedRestoredPosition = positionToPreserve?.takeIf { trustedRestoredLocator != null }
        val savedStateLocator = if (positionToPreserve != null) {
            trustedRestoredLocator
        } else {
            latestReaderLocator ?: navigator?.currentLocator?.value?.takeIf { rendererHealthConfirmed } ?: restoredLocator
        }
        outState.putReaderLocator(
            savedStateLocator
        )
        outState.putLong(STATE_READER_POSITION_WRITE_MILLIS, lastPositionWriteMillis)
        outState.putInt(
            STATE_READER_POSITION_CHAPTER,
            trustedRestoredPosition?.chapterIndex ?: currentChapter
        )
        outState.putInt(
            STATE_READER_POSITION_PAGE,
            trustedRestoredPosition?.pageIndex ?: currentPage
        )
        outState.putInt(
            STATE_READER_POSITION_PAGE_COUNT,
            trustedRestoredPosition?.pageCount ?: currentPageCount
        )
        outState.putFloat(
            STATE_READER_POSITION_PERCENT,
            epubProgressPercentForSavedState(trustedRestoredPosition, currentPercent)
        )
        outState.putInt(
            STATE_READER_POSITION_OVERALL_NUMBER,
            if (trustedRestoredPosition != null) {
                trustedRestoredPosition.overallPositionNumber ?: 0
            } else {
                currentContentPosition?.number ?: 0
            }
        )
        outState.putInt(
            STATE_READER_POSITION_OVERALL_COUNT,
            if (trustedRestoredPosition != null) {
                trustedRestoredPosition.overallPositionCount ?: 0
            } else {
                currentContentPosition?.count ?: 0
            }
        )
        val trustedRenderedPageLedger = if (trustedRestoredPosition != null) {
            trustedRestoredPosition.renderedPageLayoutKey
                ?.let { layoutKey -> EpubRenderedPageLedger(layoutKey, trustedRestoredPosition.renderedPageCounts) }
        } else {
            renderedPageLedger
        }
        trustedRenderedPageLedger?.let { ledger ->
            outState.putString(STATE_READER_RENDERED_PAGE_LAYOUT_KEY, ledger.layoutKey)
            outState.putIntArray(STATE_READER_RENDERED_PAGE_COUNTS, ledger.pageCounts.toIntArray())
        }
        positionWriterLease?.let { lease ->
            outState.putLong(STATE_READER_POSITION_RESET_EPOCH, lease.resetEpoch)
        }
        outState.putEpubTtsLocator(
            ttsServiceBinder?.state?.value
                ?.takeIf { it.ownerToken == ttsOwnerToken && it.readerKey == readerKey }
                ?.locator
                ?: lastTtsLocator
        )
        outState.putBoolean(STATE_OPEN_AT_PUBLICATION_END_CONSUMED, openAtPublicationEndConsumed)
        outState.putBoolean(STATE_READER_CHROME_VISIBLE, areLightweightControlsVisible())
        outState.putBoolean(STATE_READER_OPTIONS_VISIBLE, areReaderOptionsVisible())
        outState.putBoolean(STATE_READER_TUTORIAL_SHOWN, tapZoneTutorialHasShown)
        outState.putBoolean(STATE_STALE_NARRATION_CLEANUP_PENDING, staleNarrationPositionCleanup.isPending)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        if (isFinishing && !isChangingConfigurations) {
            closePlaybackForReaderExit()
            endReadingSession()
        }
        ttsServiceStateJob?.cancel()
        ttsServiceStateJob = null
        ttsServiceConnection?.unbind()
        ttsServiceConnection = null
        ttsServiceBinder = null
        mediaOverlayPlayerListener?.let { listener ->
            mediaOverlayPlayback.player?.removeListener(listener)
        }
        mediaOverlayPlayerListener = null
        rendererHealthJob?.cancel()
        rendererHealthJob = null
        super.onDestroy()
        publication?.close()
        publication = null
        navigator = null
    }

    companion object {
        private const val EXTRA_FILE_PATH = "readium_epub_file_path"
        private const val EXTRA_REMOTE_PUBLICATION_URL = "readium_epub_remote_publication_url"
        private const val EXTRA_TITLE = "readium_epub_title"
        private const val EXTRA_AUTHOR = "readium_epub_author"
        private const val EXTRA_COVER_URL = "readium_epub_cover_url"
        private const val EXTRA_READER_KEY = "readium_epub_reader_key"
        private const val EXTRA_PUBLICATION_FINGERPRINT = "readium_epub_publication_fingerprint"
        private const val EXTRA_PERSISTENCE_SERVER = "readium_epub_persistence_server"
        private const val EXTRA_PERSISTENCE_PROFILE = "readium_epub_persistence_profile"
        private const val EXTRA_PERSISTENCE_PROVIDER = "readium_epub_persistence_provider"
        private const val EXTRA_PERSISTENCE_ACCOUNT = "readium_epub_persistence_account"
        internal const val EXTRA_TTS_OWNER_TOKEN = "readium_epub_tts_owner_token"
        private const val EXTRA_LIBRARY_ID = "readium_epub_library_id"
        private const val EXTRA_FILE_ID = "readium_epub_file_id"
        internal const val EXTRA_BOOK_ID = "readium_epub_book_id"
        internal const val EXTRA_IS_PREVIEW = "readium_epub_is_preview"
        private const val EXTRA_HAS_PREVIOUS_SERIES_VOLUME = "readium_epub_has_previous_series_volume"
        private const val EXTRA_HAS_NEXT_SERIES_VOLUME = "readium_epub_has_next_series_volume"
        private const val EXTRA_OPEN_AT_PUBLICATION_END = "readium_epub_open_at_publication_end"
        private const val EXTRA_INITIAL_CHAPTER = "readium_epub_initial_chapter"
        private const val EXTRA_INITIAL_PAGE = "readium_epub_initial_page"
        private const val EXTRA_INITIAL_PAGE_COUNT = "readium_epub_initial_page_count"
        private const val EXTRA_INITIAL_PERCENT = "readium_epub_initial_percent"
        private const val EXTRA_SERVER_PROGRESS_PERCENT = "readium_epub_server_progress_percent"
        private const val EXTRA_LAST_REPORTED_PERCENT = "readium_epub_last_reported_percent"
        private const val EXTRA_INITIAL_CFI = "readium_epub_initial_cfi"
        private const val EXTRA_INITIAL_LOCATOR_JSON = "readium_epub_initial_locator_json"
        private const val EXTRA_INITIAL_ANNOTATION_TEXT = "readium_epub_initial_annotation_text"
        private const val EXTRA_INITIAL_ANNOTATION_CHAPTER = "readium_epub_initial_annotation_chapter"
        private const val EXTRA_INITIAL_ANNOTATION_ID = "readium_epub_initial_annotation_id"
        private const val EXTRA_INITIAL_ANNOTATION_COLOR = "readium_epub_initial_annotation_color"
        private const val EXTRA_INITIAL_ANNOTATION_STYLE = "readium_epub_initial_annotation_style"
        private const val EPUB_MEDIA_OVERLAY_DECORATION_GROUP = "epub-media-overlay"
        private const val EPUB_TTS_DECORATION_GROUP = "epub-tts"
        // The PDF reader shows the same notice and shares its acknowledgement.
        internal const val TTS_PRIVACY_PREFERENCES = "epub_tts_privacy"
        internal const val TTS_PRIVACY_ACKNOWLEDGED = "network_voice_notice_acknowledged"
        private const val EXTRA_RESULT_CHAPTER = "readium_epub_result_chapter"
        private const val EXTRA_RESULT_PAGE = "readium_epub_result_page"
        private const val EXTRA_RESULT_PAGE_COUNT = "readium_epub_result_page_count"
        private const val EXTRA_RESULT_PERCENT = "readium_epub_result_percent"
        private const val EXTRA_RESULT_LOCATOR_JSON = "readium_epub_result_locator_json"
        private const val EXTRA_RESULT_SERIES_VOLUME_DIRECTION = "readium_epub_result_series_volume_direction"
        private const val NAVIGATOR_TAG = "readium_epub_navigator"
        private const val TAG = "ReadiumEpubReader"
        private const val FOLIATE_SELECTION_CFI_ASSET = "foliate-selection-cfi.js"
        private const val FOLIATE_BOOKMARK_POINT_CFI_ASSET = "foliate-bookmark-point-cfi.js"
        private const val FOLIATE_BOOKMARK_CFI_LOCATOR_ASSET = "foliate-bookmark-cfi-locator.js"
        private const val ACTION_COPY = 1000
        private const val ACTION_HIGHLIGHT = 1001
        private const val ACTION_PLAY_NARRATION = 1005
        private const val ACTION_TTS_FROM_SELECTION = 1006
        private const val ACTION_WEB_SEARCH = 1004
        private const val ACTION_TRANSLATE = 1007
        private const val ACTION_CREATE_QUOTE = 1008
        private val SELECTION_ACTIONS = setOf(
            ACTION_COPY,
            ACTION_WEB_SEARCH,
            ACTION_TRANSLATE,
            ACTION_CREATE_QUOTE,
            ACTION_PLAY_NARRATION,
            ACTION_TTS_FROM_SELECTION,
            ACTION_HIGHLIGHT
        )

        fun createIntent(
            context: Context,
            file: File? = null,
            remotePublicationUrl: String? = null,
            fileId: String? = null,
            bookId: String? = null,
            title: String,
            author: String? = null,
            coverUrl: String? = null,
            readerKey: String,
            publicationFingerprint: String? = null,
            persistenceScope: EpubReaderScope? = null,
            libraryId: String = "",
            launchMode: ReaderLaunchMode,
            initialChapter: Int,
            initialPage: Int,
            initialPageCount: Int = 1,
            initialPercent: Float? = null,
            serverProgressPercent: Float? = null,
            lastReportedProgressPercent: Float? = null,
            initialLocatorJson: String? = null,
            initialCfi: String? = null,
            initialAnnotationText: String? = null,
            initialAnnotationChapterIndex: Int? = null,
            initialAnnotationId: String? = null,
            initialAnnotationColor: String? = null,
            initialAnnotationStyle: String? = null,
            hasPreviousSeriesVolume: Boolean = false,
            hasNextSeriesVolume: Boolean = false,
            openAtPublicationEnd: Boolean = false
        ): Intent = Intent(
            context,
            if (shouldUseSoftwareEpubRendering(Build.MANUFACTURER, Build.MODEL)) {
                SoftwareRenderedEpubReaderActivity::class.java
            } else {
                ReadiumEpubReaderActivity::class.java
            }
        )
            .putExtra(EXTRA_FILE_PATH, file?.absolutePath)
            .apply {
                remotePublicationUrl?.takeIf(String::isNotBlank)?.let {
                    putExtra(EXTRA_REMOTE_PUBLICATION_URL, it)
                }
            }
            .putExtra(EXTRA_FILE_ID, fileId)
            .putExtra(EXTRA_BOOK_ID, bookId)
            .putExtra(EXTRA_TITLE, title)
            .putExtra(EXTRA_AUTHOR, author)
            .putExtra(EXTRA_COVER_URL, coverUrl)
            .putExtra(EXTRA_READER_KEY, readerKey)
            .apply {
                publicationFingerprint?.takeIf(String::isNotBlank)?.let {
                    putExtra(EXTRA_PUBLICATION_FINGERPRINT, it)
                }
            }
            .apply {
                persistenceScope?.let { scope ->
                    putExtra(EXTRA_PERSISTENCE_SERVER, scope.serverUrl)
                    putExtra(EXTRA_PERSISTENCE_PROFILE, scope.profileId)
                    putExtra(EXTRA_PERSISTENCE_PROVIDER, scope.providerId)
                    putExtra(EXTRA_PERSISTENCE_ACCOUNT, scope.accountScope)
                }
            }
            .putExtra(EXTRA_TTS_OWNER_TOKEN, UUID.randomUUID().toString())
            .putExtra(EXTRA_LIBRARY_ID, libraryId)
            .putExtra(EXTRA_IS_PREVIEW, launchMode == ReaderLaunchMode.PREVIEW)
            .putExtra(EXTRA_HAS_PREVIOUS_SERIES_VOLUME, hasPreviousSeriesVolume)
            .putExtra(EXTRA_HAS_NEXT_SERIES_VOLUME, hasNextSeriesVolume)
            .putExtra(EXTRA_OPEN_AT_PUBLICATION_END, openAtPublicationEnd)
            .putExtra(EXTRA_INITIAL_CHAPTER, initialChapter)
            .putExtra(EXTRA_INITIAL_PAGE, initialPage)
            .putExtra(EXTRA_INITIAL_PAGE_COUNT, initialPageCount)
            .apply {
                initialPercent?.let { putExtra(EXTRA_INITIAL_PERCENT, it) }
                serverProgressPercent?.let { putExtra(EXTRA_SERVER_PROGRESS_PERCENT, it) }
                lastReportedProgressPercent?.let { putExtra(EXTRA_LAST_REPORTED_PERCENT, it) }
                boundedReaderLocatorJson(initialLocatorJson)
                    ?.let { putExtra(EXTRA_INITIAL_LOCATOR_JSON, it) }
                initialCfi?.let { putExtra(EXTRA_INITIAL_CFI, it) }
                initialAnnotationText?.let { putExtra(EXTRA_INITIAL_ANNOTATION_TEXT, it) }
                initialAnnotationChapterIndex?.let { putExtra(EXTRA_INITIAL_ANNOTATION_CHAPTER, it) }
                initialAnnotationId?.let { putExtra(EXTRA_INITIAL_ANNOTATION_ID, it) }
                initialAnnotationColor?.let { putExtra(EXTRA_INITIAL_ANNOTATION_COLOR, it) }
                initialAnnotationStyle?.let { putExtra(EXTRA_INITIAL_ANNOTATION_STYLE, it) }
            }

        internal fun readRemotePublicationUrl(intent: Intent): String? =
            intent.getStringExtra(EXTRA_REMOTE_PUBLICATION_URL)?.takeIf(String::isNotBlank)

        internal fun readLocalPublicationFile(intent: Intent): File? =
            intent.getStringExtra(EXTRA_FILE_PATH)?.takeIf(String::isNotBlank)?.let(::File)

        internal fun readProgressResult(data: Intent?): ReadiumEpubProgressResult? {
            if (data == null || !data.hasExtra(EXTRA_RESULT_CHAPTER)) return null
            return ReadiumEpubProgressResult(
                chapterIndex = data.getIntExtra(EXTRA_RESULT_CHAPTER, 0).coerceAtLeast(0),
                pageIndex = data.getIntExtra(EXTRA_RESULT_PAGE, 0).coerceAtLeast(0),
                pageCount = data.getIntExtra(EXTRA_RESULT_PAGE_COUNT, 1).coerceAtLeast(1),
                percent = data.getFloatExtra(EXTRA_RESULT_PERCENT, Float.NaN).takeUnless(Float::isNaN),
                locatorJson = boundedReaderLocatorJson(data.getStringExtra(EXTRA_RESULT_LOCATOR_JSON))
            )
        }

        internal fun readSeriesVolumeHandoffDirection(data: Intent?): EpubSeriesVolumeDirection? =
            data?.getStringExtra(EXTRA_RESULT_SERIES_VOLUME_DIRECTION)
                ?.let { saved -> EpubSeriesVolumeDirection.entries.firstOrNull { it.name == saved } }

        private fun Intent.epubReaderPersistenceScope(): EpubReaderScope? {
            val serverUrl = getStringExtra(EXTRA_PERSISTENCE_SERVER)?.takeIf(String::isNotBlank)
                ?: return null
            val profileId = getStringExtra(EXTRA_PERSISTENCE_PROFILE)?.takeIf(String::isNotBlank)
                ?: return null
            val providerId = getStringExtra(EXTRA_PERSISTENCE_PROVIDER)?.takeIf(String::isNotBlank)
                ?: return null
            val accountScope = getStringExtra(EXTRA_PERSISTENCE_ACCOUNT)?.takeIf(String::isNotBlank)
                ?: return null
            return EpubReaderScope(serverUrl, profileId, providerId, accountScope)
        }
    }
}

/** Bigme B6 Color's WebView 113 can block hardware frame submission and poison later renderer starts. */
class SoftwareRenderedEpubReaderActivity : ReadiumEpubReaderActivity()

internal fun closeEpubReaderPlayback(
    closeMediaOverlayPlayback: () -> Unit,
    closeTtsPlayback: () -> Unit
) {
    closeMediaOverlayPlayback()
    closeTtsPlayback()
}

/**
 * A visual position is recorded only when the reader actually moved: a different resource or a
 * different progression within it. Readium re-reports the same place on resume, sometimes enriched
 * with `position`/`totalProgression` once positions are computed; that is not a move.
 */
internal const val FOREGROUND_SYNC_TIMEOUT_MILLIS = 5_000L

/**
 * While the reader catches up with a position saved in the background ([target]), whether a visual
 * report is Readium re-reporting the stale page the reader showed before ([lastRecorded]) rather
 * than a real position: it is in the stale page's resource and either read-aloud moved on to
 * another resource, or it is nearer the stale page than the target. Reports anywhere else, such as
 * the target or another chapter the user went to, are real.
 */
internal fun isStaleForegroundReReport(lastRecorded: Locator?, target: Locator, current: Locator): Boolean {
    fun Locator.resource() = href.removeFragment().toString()
    val last = lastRecorded ?: return false
    if (current.resource() != last.resource()) return false
    if (target.resource() != last.resource()) return true
    val currentProgression = current.locations.progression ?: return false
    val lastProgression = last.locations.progression ?: return false
    val targetProgression = target.locations.progression ?: return false
    // Re-pagination only nudges the stale page; a report nearer the target is the arrival.
    return kotlin.math.abs(currentProgression - lastProgression) <
        kotlin.math.abs(currentProgression - targetProgression)
}

internal fun shouldRecordVisualLocator(lastRecorded: Locator?, current: Locator): Boolean {
    val last = lastRecorded ?: return true
    if (last.href.removeFragment().toString() != current.href.removeFragment().toString()) return true
    val lastProgression = last.locations.progression
    val currentProgression = current.locations.progression
    if (lastProgression == null || currentProgression == null) return lastProgression != currentProgression
    return kotlin.math.abs(lastProgression - currentProgression) > 1e-6
}

/**
 * Position to restore when Android rebuilds the reader from saved instance state. The stores are
 * written on every position change, including by background read-aloud after the saved state was
 * captured, so a stored position is never older than the saved state and wins. The saved state is
 * only a fallback (for example in preview, which never writes the store). Without saved state this
 * is a fresh launch, which resolves its position from the intent and the store itself.
 */
internal fun epubRestoredLocator(savedState: Locator?, stored: Locator?): Locator? =
    savedState?.let { stored ?: it }

internal class ReadiumEpubLocatorStore(context: Context) {
    private val preferences = context.getSharedPreferences(
        "readium_epub_locations",
        Context.MODE_PRIVATE
    )

    fun read(readerKey: String): Locator? {
        if (readerKey.isBlank()) return null
        val json = preferences.getString(readerKey, null) ?: return null
        val bounded = boundedReaderLocatorJson(json) ?: return null
        return runCatching { Locator.fromJSON(JSONObject(bounded)) }.getOrNull()
    }

    fun readJson(readerKey: String): String? =
        readerKey.takeIf { it.isNotBlank() }?.let { preferences.getString(it, null) }

    fun save(readerKey: String, locator: Locator) {
        if (readerKey.isBlank()) return
        val json = boundedReaderLocatorJson(locator.toJSON().toString()) ?: return
        preferences.edit().putString(readerKey, json).apply()
    }

    fun remove(readerKey: String) {
        if (readerKey.isBlank()) return
        preferences.edit().remove(readerKey).apply()
    }

    fun removeForScope(scope: EpubReaderScope) {
        val prefix = epubReaderPersistenceScopePrefix(scope)
        val keys = preferences.all.keys.filter { key -> key.startsWith(prefix) }
        if (keys.isEmpty()) return
        val editor = preferences.edit()
        keys.forEach(editor::remove)
        check(editor.commit()) { "Unable to clear scoped EPUB locators." }
    }

    fun clear() {
        preferences.edit().clear().apply()
    }
}

internal class ReadiumEpubTtsPositionStore(context: Context) {
    private val preferences = context.getSharedPreferences(
        "readium_epub_tts_locations",
        Context.MODE_PRIVATE
    )

    fun read(readerKey: String): Locator? {
        if (readerKey.isBlank()) return null
        val json = preferences.getString(readerKey, null)?.let(::boundedReaderLocatorJson) ?: return null
        return runCatching { Locator.fromJSON(JSONObject(json)) }.getOrNull()
    }

    fun save(readerKey: String, locator: Locator) {
        if (readerKey.isBlank()) return
        val json = boundedReaderLocatorJson(locator.toJSON().toString()) ?: return
        preferences.edit().putString(readerKey, json).apply()
    }

    fun remove(readerKey: String) {
        if (readerKey.isBlank()) return
        preferences.edit().remove(readerKey).apply()
    }

    fun removeForScope(scope: EpubReaderScope) {
        val prefix = epubReaderPersistenceScopePrefix(scope)
        val keys = preferences.all.keys.filter { key -> key.startsWith(prefix) }
        if (keys.isEmpty()) return
        val editor = preferences.edit()
        keys.forEach(editor::remove)
        check(editor.commit()) { "Unable to clear scoped EPUB TTS positions." }
    }

    fun clear() {
        preferences.edit().clear().apply()
    }
}
