package com.vangeaux.lagrange

import android.graphics.PointF
import android.graphics.RectF
import android.view.View
import java.net.URI
import kotlin.math.roundToInt

import com.github.barteksc.pdfviewer.PDFView
import com.shockwave.pdfium.PdfDocument
import com.shockwave.pdfium.PdfiumCore
import java.lang.reflect.Field
import org.readium.adapter.pdfium.navigator.PdfiumDocumentFragment
import org.readium.adapter.pdfium.navigator.PdfiumNavigatorFragment
import org.readium.r2.navigator.input.InputListener
import org.readium.r2.navigator.input.TapEvent
import org.readium.r2.shared.ExperimentalReadiumApi

internal sealed interface PdfHyperlinkTarget {
    data class External(val uri: String) : PdfHyperlinkTarget
    data class Internal(val pageIndex: Int) : PdfHyperlinkTarget
}

internal fun classifyPdfHyperlink(
    destinationPageIndex: Int?,
    uri: String?
): PdfHyperlinkTarget? = when {
    destinationPageIndex != null && destinationPageIndex >= 0 ->
        PdfHyperlinkTarget.Internal(destinationPageIndex)
    else -> uri?.trim()?.let { value ->
        val parsed = runCatching { URI(value) }.getOrNull() ?: return@let null
        if (parsed.scheme.equals("http", ignoreCase = true) ||
            parsed.scheme.equals("https", ignoreCase = true) ||
            parsed.scheme.equals("mailto", ignoreCase = true)
        ) {
            PdfHyperlinkTarget.External(value)
        } else {
            null
        }
    }
}

internal fun routePdfTap(
    target: PdfHyperlinkTarget?,
    openExternal: (String) -> Boolean,
    openInternal: (Int) -> Boolean,
    fallback: () -> Boolean
): Boolean {
    when (target) {
        is PdfHyperlinkTarget.External -> openExternal(target.uri)
        is PdfHyperlinkTarget.Internal -> openInternal(target.pageIndex)
        null -> return fallback()
    }
    return true
}

@OptIn(ExperimentalReadiumApi::class)
internal class PdfHyperlinkTapHandler(
    private val navigator: PdfiumNavigatorFragment,
    private val onExternalLink: (String) -> Boolean,
    private val onInternalLink: (Int) -> Boolean = { false },
    private val fallback: InputListener,
    /** Whether the viewer holds the pages in reverse order, see [pdfiumPagesAreReversed]. */
    private val pagesReversed: () -> Boolean = { false }
) : InputListener {
    override fun onTap(event: TapEvent): Boolean {
        return routePdfTap(
            target = findTarget(event.point),
            openExternal = onExternalLink,
            openInternal = onInternalLink,
            fallback = { fallback.onTap(event) }
        )
    }

    private fun findTarget(point: PointF): PdfHyperlinkTarget? {
        val documentFragment = navigator.childFragmentManager.fragments
            .filterIsInstance<PdfiumDocumentFragment>()
            .firstOrNull() ?: return null
        val pdfView = documentFragment.view as? PDFView ?: return null
        val pdfDocument = pdfiumDocumentForViewer(pdfView) as? PdfDocument ?: return null
        val pdfiumCore = pdfView.privateField<PdfiumCore>("pdfiumCore") ?: return null
        // The viewer's index places the page on screen; the document's own index finds its links.
        val pageIndex = pdfView.currentPage
        val documentPageIndex = pdfiumMirroredPageIndex(
            pageIndex = pageIndex,
            pageCount = pdfView.pageCount,
            reversed = pagesReversed()
        )
        val links = runCatching { pdfiumCore.getPageLinks(pdfDocument, documentPageIndex) }
            .getOrNull() ?: return null
        val pageSize = pdfView.getPageSize(pageIndex)
        val displayWidth = pageSize.width * pdfView.zoom
        val displayHeight = pageSize.height * pdfView.zoom
        if (displayWidth <= 0f || displayHeight <= 0f) return null
        val pageOffset = pdfiumPageOffsetForViewer(pdfView, pageIndex, pdfView.zoom) ?: return null
        val isVertical = pdfView.privateField<Boolean>("swipeVertical") != false
        val pageLeft = if (isVertical) {
            pdfView.currentXOffset
        } else {
            pdfView.currentXOffset + pageOffset
        }
        val pageTop = if (isVertical) {
            pdfView.currentYOffset + pageOffset
        } else {
            pdfView.currentYOffset
        }
        val touchSlop = 12f * pdfView.resources.displayMetrics.density
        val link = links.firstOrNull { item ->
            val mappedBounds = runCatching {
                pdfiumCore.mapRectToDevice(
                    pdfDocument,
                    documentPageIndex,
                    pageLeft.roundToInt(),
                    pageTop.roundToInt(),
                    displayWidth.roundToInt(),
                    displayHeight.roundToInt(),
                    0,
                    item.bounds
                )
            }.getOrNull() ?: return@firstOrNull false
            RectF(mappedBounds).apply {
                inset(-touchSlop, -touchSlop)
            }.contains(point.x, point.y)
        } ?: return null
        return classifyPdfHyperlink(
            destinationPageIndex = link.destPageIdx,
            uri = link.uri
        )
    }
}

internal fun pdfiumDocumentForViewer(viewer: Any): Any? =
    viewer.privateField<Any>("pdfFile")?.privateField<Any>("pdfDocument")

internal fun pdfiumPageOffsetForViewer(viewer: Any, pageIndex: Int, zoom: Float): Float? =
    viewer.privateField<Any>("pdfFile")?.invokeDeclaredFloat("getPageOffset", pageIndex, zoom)

/**
 * Stops a snap or fling still running in the viewer. The viewer only does this itself for an
 * animated jump; after an instant one the running animation would carry on and move the view back.
 */
internal fun stopPdfViewerAnimations(viewer: Any) {
    val animationManager = viewer.privateField<Any>("animationManager") ?: return
    runCatching {
        animationManager.javaClass.declaredMethods
            .firstOrNull { method -> method.name == "stopAll" && method.parameterCount == 0 }
            ?.apply { isAccessible = true }
            ?.invoke(animationManager)
    }
}

internal fun pdfDocumentView(navigator: PdfiumNavigatorFragment): View? =
    navigator.childFragmentManager.fragments
        .filterIsInstance<PdfiumDocumentFragment>()
        .firstOrNull()
        ?.view

private fun Any.invokeDeclaredFloat(name: String, vararg args: Any?): Float? = runCatching {
    javaClass.declaredMethods.firstOrNull { method ->
        method.name == name && method.parameterCount == args.size
    }?.apply { isAccessible = true }?.invoke(this, *args) as? Float
}.getOrNull()

private inline fun <reified T> Any.privateField(name: String): T? = runCatching {
    var type: Class<*>? = javaClass
    var field: Field? = null
    while (type != null && field == null) {
        field = type.declaredFields.firstOrNull { it.name == name }
        type = type.superclass
    }
    field ?: return@runCatching null
    field.isAccessible = true
    field.get(this) as? T
}.getOrNull()
