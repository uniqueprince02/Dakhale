package com.example.service.docx

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.service.DocxService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Exports a `.docx` file to a high-fidelity PDF offline using Dakhale's HTML/CSS DOCX engine
 * rendered via an off-screen WebView and written page-by-page into Android's [PdfDocument].
 *
 * Uses strictly public Android SDK APIs (no reflection, no hidden print callbacks, R8-safe)
 * and blocks all network loads so document content never leaves the device.
 */
object DocxPdfExporter {

    private const val CSS_PX_PER_PT = 96f / 72f
    private const val TARGET_RENDER_DPI = 192f
    private const val MAX_BITMAP_SIDE_PX = 2400
    private const val LOAD_TIMEOUT_MS = 30_000L
    private const val JS_TIMEOUT_MS = 8_000L

    private data class PageSpec(
        val index: Int,
        val widthPt: Float,
        val heightPt: Float,
        val cssWidthPx: Float,
        val cssHeightPx: Float
    )

    @SuppressLint("SetJavaScriptEnabled")
    suspend fun exportDocxFileToPdf(
        context: Context,
        docxService: DocxService,
        sourceDocx: File,
        outputPdf: File,
        onProgress: ((String, Float) -> Unit)? = null
    ) {
        val mediaDir = File(
            context.cacheDir,
            "dakhale_docx_pdf_media_${System.nanoTime()}"
        )
        try {
            onProgress?.invoke("Preserving fonts, styles & layout...", 0.25f)
            val rendered = docxService.renderDocxToHtmlDocument(
                file = sourceDocx,
                mediaDir = mediaDir,
                fitLandscape = false,
                editable = false,
                printMode = true
            )

            onProgress?.invoke("Preparing high-resolution pages...", 0.45f)
            val pdfDoc = PdfDocument()
            var webView: WebView? = null
            try {
                val docScale = computeRenderScale(rendered.pageWidthPt, rendered.pageHeightPt)
                withTimeout(LOAD_TIMEOUT_MS) {
                    withContext(Dispatchers.Main.immediate) {
                        val wv = createOffscreenWebView(context, docScale)
                        webView = wv

                        val initCssW = (rendered.pageWidthPt * CSS_PX_PER_PT).roundToInt().coerceAtLeast(480)
                        val initCssH = (rendered.pageHeightPt * CSS_PX_PER_PT).roundToInt().coerceAtLeast(640)
                        val initViewW = (initCssW * docScale).roundToInt().coerceIn(480, MAX_BITMAP_SIDE_PX)
                        val initViewH = (initCssH * docScale).roundToInt().coerceIn(640, MAX_BITMAP_SIDE_PX)
                        measureAndLayout(wv, initViewW, initViewH)

                        loadHtmlAndWait(wv, rendered.baseUrl, rendered.html)
                        awaitFontsAndImages(wv)
                    }
                }

                val pages = withContext(Dispatchers.Main.immediate) {
                    val wv = checkNotNull(webView)
                    val measured = readPageSpecs(wv, rendered.pageWidthPt, rendered.pageHeightPt)
                    if (measured.isNotEmpty()) measured else listOf(
                        PageSpec(
                            index = 0,
                            widthPt = rendered.pageWidthPt,
                            heightPt = rendered.pageHeightPt,
                            cssWidthPx = rendered.pageWidthPt * CSS_PX_PER_PT,
                            cssHeightPx = rendered.pageHeightPt * CSS_PX_PER_PT
                        )
                    )
                }

                val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                var outPageNum = 1

                for ((pIdx, spec) in pages.withIndex()) {
                    val progress = 0.50f + 0.42f * (pIdx.toFloat() / pages.size.coerceAtLeast(1))
                    onProgress?.invoke("Rendering page ${pIdx + 1} of ${pages.size}...", progress)

                    val nominalCssW = (spec.widthPt * CSS_PX_PER_PT).coerceAtLeast(1f)
                    val nominalCssH = (spec.heightPt * CSS_PX_PER_PT).coerceAtLeast(1f)
                    val viewW = (nominalCssW * docScale).roundToInt().coerceIn(480, MAX_BITMAP_SIDE_PX)
                    val viewH = (nominalCssH * docScale).roundToInt().coerceIn(640, MAX_BITMAP_SIDE_PX)

                    // Re-measure actual page height at this page's dimensions so overflow slicing is exact.
                    val actualCssH = withContext(Dispatchers.Main.immediate) {
                        val wv = checkNotNull(webView)
                        measureAndLayout(wv, viewW, viewH)
                        isolatePageAndMeasureHeight(wv, spec.index, nominalCssW, nominalCssH)
                    }

                    val shouldFitToSinglePage = actualCssH > nominalCssH + 2f && actualCssH <= nominalCssH * 1.65f
                    val fitScale = if (shouldFitToSinglePage) {
                        (nominalCssH / actualCssH).coerceIn(0.60f, 0.999f)
                    } else {
                        1f
                    }
                    val sliceCount = if (actualCssH <= nominalCssH + 6f || shouldFitToSinglePage) {
                        1
                    } else {
                        ceil(actualCssH / nominalCssH).toInt().coerceIn(1, 30)
                    }

                    for (sliceIdx in 0 until sliceCount) {
                        val sliceTopCss = if (shouldFitToSinglePage) 0f else sliceIdx * nominalCssH
                        val bmp = withContext(Dispatchers.Main.immediate) {
                            val wv = checkNotNull(webView)
                            applySliceOffsetAndWaitForFrame(wv, sliceTopCss, fitScale)
                            val targetBmp = Bitmap.createBitmap(viewW, viewH, Bitmap.Config.ARGB_8888)
                            val bmpCanvas = Canvas(targetBmp)
                            bmpCanvas.drawColor(Color.WHITE)
                            wv.draw(bmpCanvas)
                            targetBmp
                        }

                        try {
                            val pdfW = spec.widthPt.roundToInt().coerceAtLeast(72)
                            val pdfH = spec.heightPt.roundToInt().coerceAtLeast(72)
                            val pageInfo = PdfDocument.PageInfo.Builder(pdfW, pdfH, outPageNum++).create()
                            val pdfPage = pdfDoc.startPage(pageInfo)
                            pdfPage.canvas.drawColor(Color.WHITE)
                            val srcRect = Rect(0, 0, bmp.width, bmp.height)
                            val dstRect = RectF(0f, 0f, pdfW.toFloat(), pdfH.toFloat())
                            pdfPage.canvas.drawBitmap(bmp, srcRect, dstRect, paint)
                            pdfDoc.finishPage(pdfPage)
                        } finally {
                            bmp.recycle()
                        }
                    }
                }

                onProgress?.invoke("Saving PDF file...", 0.95f)
                withContext(Dispatchers.IO) {
                    outputPdf.parentFile?.mkdirs()
                    FileOutputStream(outputPdf).use { fos ->
                        pdfDoc.writeTo(fos)
                        fos.flush()
                    }
                }
            } finally {
                pdfDoc.close()
                webView?.let { wv ->
                    withContext(Dispatchers.Main.immediate) {
                        runCatching {
                            wv.stopLoading()
                            wv.destroy()
                        }
                    }
                }
            }
        } finally {
            withContext(Dispatchers.IO) {
                runCatching { mediaDir.deleteRecursively() }
            }
        }
    }

    private fun computeRenderScale(widthPt: Float, heightPt: Float): Float {
        val cssW = (widthPt * CSS_PX_PER_PT).coerceAtLeast(1f)
        val cssH = (heightPt * CSS_PX_PER_PT).coerceAtLeast(1f)
        val desiredScale = TARGET_RENDER_DPI / 96f
        val maxScaleW = MAX_BITMAP_SIDE_PX.toFloat() / cssW
        val maxScaleH = MAX_BITMAP_SIDE_PX.toFloat() / cssH
        return min(desiredScale, min(maxScaleW, maxScaleH)).coerceAtLeast(0.75f)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createOffscreenWebView(context: Context, renderScale: Float): WebView {
        com.example.PaperlyApplication.ensureWebViewWholeDocumentDraw()
        return WebView(context).apply {
            setBackgroundColor(Color.WHITE)
            setLayerType(View.LAYER_TYPE_SOFTWARE, null)
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            setInitialScale((renderScale * 100f).roundToInt().coerceIn(50, 300))
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = false
                databaseEnabled = false
                allowFileAccess = true
                allowContentAccess = false
                @Suppress("DEPRECATION")
                allowFileAccessFromFileURLs = false
                @Suppress("DEPRECATION")
                allowUniversalAccessFromFileURLs = false
                blockNetworkLoads = true
                blockNetworkImage = false
                cacheMode = WebSettings.LOAD_NO_CACHE
                useWideViewPort = false
                loadWithOverviewMode = false
                builtInZoomControls = false
                displayZoomControls = false
                textZoom = 100
                defaultTextEncodingName = "UTF-8"
            }
        }
    }

    private fun measureAndLayout(webView: WebView, widthPx: Int, heightPx: Int) {
        val wSpec = View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY)
        val hSpec = View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY)
        webView.measure(wSpec, hSpec)
        webView.layout(0, 0, widthPx, heightPx)
    }

    private suspend fun loadHtmlAndWait(
        webView: WebView,
        baseUrl: String?,
        html: String
    ) = suspendCancellableCoroutine<Unit> { cont ->
        var finished = false
        fun finishOk() {
            if (!finished) {
                finished = true
                if (cont.isActive) cont.resume(Unit)
            }
        }
        fun finishErr(t: Throwable) {
            if (!finished) {
                finished = true
                if (cont.isActive) cont.resumeWithException(t)
            }
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = true

            override fun onPageFinished(view: WebView?, url: String?) {
                finishOk()
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                // Ignore non-main-frame subresource misses (e.g. an optional missing image); main frame only.
                if (request?.isForMainFrame == true) {
                    finishErr(IllegalStateException("WebView load failed: ${error?.description ?: "unknown"}"))
                }
            }

            override fun onRenderProcessGone(
                view: WebView?,
                detail: RenderProcessGoneDetail?
            ): Boolean {
                finishErr(IllegalStateException("WebView render process stopped during PDF export"))
                return true
            }
        }

        webView.loadDataWithBaseURL(
            baseUrl ?: "about:blank",
            html,
            "text/html",
            "UTF-8",
            null
        )
    }

    private suspend fun awaitFontsAndImages(webView: WebView) {
        runCatching {
            withTimeout(JS_TIMEOUT_MS) {
                evalJsString(
                    webView,
                    """
                    (function(){
                        window.__dakhaleReady = false;
                        var imgs = Array.prototype.slice.call(document.images || []);
                        var imgWaits = imgs.map(function(img){
                            if (img.complete) return Promise.resolve();
                            return new Promise(function(res){
                                img.addEventListener('load', res, {once:true});
                                img.addEventListener('error', res, {once:true});
                                setTimeout(res, 1500);
                            });
                        });
                        var fontWait = (document.fonts && document.fonts.ready)
                            ? Promise.race([document.fonts.ready, new Promise(function(res){ setTimeout(res, 2000); })])
                            : Promise.resolve();
                        Promise.all([fontWait].concat(imgWaits)).then(function(){
                            window.__dakhaleReady = true;
                        }, function(){
                            window.__dakhaleReady = true;
                        });
                        return 'started';
                    })();
                    """.trimIndent()
                )
                val deadline = System.currentTimeMillis() + 3500L
                while (System.currentTimeMillis() < deadline) {
                    val ready = evalJsString(webView, "String(window.__dakhaleReady === true)")
                    if (ready.trim('"', ' ') == "true") break
                    awaitMainDelay(60L)
                }
            }
        }
        awaitVisualCommit(webView, 90L)
    }

    private suspend fun readPageSpecs(
        webView: WebView,
        fallbackWidthPt: Float,
        fallbackHeightPt: Float
    ): List<PageSpec> {
        val raw = runCatching {
            withTimeout(JS_TIMEOUT_MS) {
                evalJsString(
                    webView,
                    """
                    (function(){
                        var pages = Array.prototype.slice.call(document.querySelectorAll('.docx-page'));
                        return JSON.stringify(pages.map(function(el, i){
                            var r = el.getBoundingClientRect();
                            return {
                                index: i,
                                widthPt: parseFloat(el.getAttribute('data-page-width-pt')) || $fallbackWidthPt,
                                heightPt: parseFloat(el.getAttribute('data-page-height-pt')) || $fallbackHeightPt,
                                cssWidthPx: r.width || el.offsetWidth || 0,
                                cssHeightPx: Math.max(r.height || 0, el.scrollHeight || 0, el.offsetHeight || 0)
                            };
                        }));
                    })();
                    """.trimIndent()
                )
            }
        }.getOrNull() ?: return emptyList()

        return runCatching {
            val arr = JSONArray(decodeJsStringLiteral(raw))
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val wPt = obj.optDouble("widthPt", fallbackWidthPt.toDouble()).toFloat().coerceAtLeast(72f)
                    val hPt = obj.optDouble("heightPt", fallbackHeightPt.toDouble()).toFloat().coerceAtLeast(72f)
                    val cssW = obj.optDouble("cssWidthPx", (wPt * CSS_PX_PER_PT).toDouble()).toFloat()
                    val cssH = obj.optDouble("cssHeightPx", (hPt * CSS_PX_PER_PT).toDouble()).toFloat()
                    add(PageSpec(obj.optInt("index", i), wPt, hPt, cssW, cssH))
                }
            }
        }.getOrDefault(emptyList())
    }

    private suspend fun isolatePageAndMeasureHeight(
        webView: WebView,
        pageIndex: Int,
        nominalCssW: Float,
        nominalCssH: Float
    ): Float {
        val raw = runCatching {
            withTimeout(JS_TIMEOUT_MS) {
                evalJsString(
                    webView,
                    """
                    (function(){
                        var pages = document.querySelectorAll('.docx-page');
                        var target = null;
                        for (var i = 0; i < pages.length; i++) {
                            var show = (i === $pageIndex);
                            pages[i].style.display = show ? 'block' : 'none';
                            if (show) target = pages[i];
                        }
                        var vp = document.querySelector('meta[name="viewport"]');
                        if (vp) {
                            vp.setAttribute('content', 'width=' + Math.round($nominalCssW) + ', minimum-scale=0.1, maximum-scale=5.0, user-scalable=no');
                        }
                        var wrap = document.querySelector('.page-wrap');
                        if (wrap) {
                            wrap.style.transformOrigin = 'top center';
                            wrap.style.transform = 'translateY(0px) scale(1)';
                            wrap.style.width = Math.round($nominalCssW) + 'px';
                        }
                        window.scrollTo(0, 0);
                        if (!target) return String($nominalCssH);
                        // Force synchronous reflow so scrollHeight matches this page's true rendered height
                        void target.offsetHeight;
                        var h = Math.max(target.scrollHeight || 0, target.getBoundingClientRect().height || 0, $nominalCssH);
                        return String(h);
                    })();
                    """.trimIndent()
                )
            }
        }.getOrNull() ?: return nominalCssH

        return decodeJsStringLiteral(raw).toFloatOrNull()?.coerceAtLeast(nominalCssH) ?: nominalCssH
    }

    private suspend fun applySliceOffsetAndWaitForFrame(
        webView: WebView,
        sliceTopCss: Float,
        fitScale: Float = 1f
    ) {
        runCatching {
            withTimeout(JS_TIMEOUT_MS) {
                evalJsString(
                    webView,
                    """
                    (function(){
                        window.__dakhaleFrameReady = false;
                        var wrap = document.querySelector('.page-wrap');
                        if (wrap) {
                            wrap.style.transformOrigin = 'top center';
                            if ($fitScale < 0.999) {
                                wrap.style.transform = 'scale($fitScale)';
                            } else {
                                wrap.style.transform = 'translateY(' + (-$sliceTopCss) + 'px)';
                            }
                        }
                        window.scrollTo(0, 0);
                        requestAnimationFrame(function(){
                            requestAnimationFrame(function(){
                                window.__dakhaleFrameReady = true;
                            });
                        });
                        return 'ok';
                    })();
                    """.trimIndent()
                )
                val deadline = System.currentTimeMillis() + 600L
                while (System.currentTimeMillis() < deadline) {
                    val ready = evalJsString(webView, "String(window.__dakhaleFrameReady === true)")
                    if (ready.trim('"', ' ') == "true") break
                    awaitMainDelay(24L)
                }
            }
        }
        awaitVisualCommit(webView, 70L)
    }

    private suspend fun evalJsString(webView: WebView, script: String): String =
        suspendCancellableCoroutine { cont ->
            webView.evaluateJavascript(script) { value ->
                if (cont.isActive) cont.resume(value ?: "")
            }
        }

    private suspend fun awaitVisualCommit(webView: WebView, settleDelayMs: Long) {
        // Wait for two animation frames when supported, plus a visual state callback and brief settle delay
        // so Chromium commits the software layer before WebView.draw(canvas).
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching {
                withTimeout(1200L) {
                    suspendCancellableCoroutine<Unit> { cont ->
                        webView.postVisualStateCallback(
                            System.nanoTime(),
                            object : WebView.VisualStateCallback() {
                                override fun onComplete(requestId: Long) {
                                    if (cont.isActive) cont.resume(Unit)
                                }
                            }
                        )
                    }
                }
            }
        }
        awaitMainDelay(settleDelayMs)
    }

    private suspend fun awaitMainDelay(ms: Long) = suspendCancellableCoroutine<Unit> { cont ->
        val handler = Handler(Looper.getMainLooper())
        val r = Runnable {
            if (cont.isActive) cont.resume(Unit)
        }
        handler.postDelayed(r, ms)
        cont.invokeOnCancellation { handler.removeCallbacks(r) }
    }

    private fun decodeJsStringLiteral(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.length >= 2 && trimmed.first() == '"' && trimmed.last() == '"') {
            return runCatching {
                JSONArray("[$trimmed]").getString(0)
            }.getOrElse {
                trimmed.substring(1, trimmed.length - 1).replace("\\\"", "\"")
            }
        }
        return trimmed
    }
}
