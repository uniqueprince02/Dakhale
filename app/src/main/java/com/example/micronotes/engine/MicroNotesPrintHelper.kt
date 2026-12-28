package com.example.micronotes.engine

import android.content.Context
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import com.example.micronotes.model.MicroDuplexMode
import com.example.micronotes.model.MicroNotesConfig
import com.example.micronotes.model.MicroOutputMode
import com.example.micronotes.model.MicroPaperSize
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Streams an already-imposed Micro Notes PDF directly to Android's PrintManager
 * without re-rasterising or double-flipping duplex orientation.
 */
object MicroNotesPrintHelper {

    fun printImposedPdf(
        context: Context,
        pdfFile: File,
        jobName: String,
        config: MicroNotesConfig,
        isLandscapeSheet: Boolean,
        pageCount: Int
    ): Result<Unit> = runCatching {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            ?: error("Printing is not supported on this device.")

        val mediaSize = resolvePrintMediaSize(config.paperSize, isLandscapeSheet)
        val attrsBuilder = PrintAttributes.Builder()
            .setMediaSize(mediaSize)
            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)

        val effectiveDuplex = if (config.outputMode == MicroOutputMode.BOOKLET) {
            MicroDuplexMode.SHORT_EDGE
        } else config.duplexMode

        // Hint Android print service to match the duplex edge our imposition already assumed.
        when (effectiveDuplex) {
            MicroDuplexMode.LONG_EDGE -> attrsBuilder.setDuplexMode(PrintAttributes.DUPLEX_MODE_LONG_EDGE)
            MicroDuplexMode.SHORT_EDGE -> attrsBuilder.setDuplexMode(PrintAttributes.DUPLEX_MODE_SHORT_EDGE)
            MicroDuplexMode.SINGLE_SIDED, MicroDuplexMode.MANUAL_DUPLEX -> attrsBuilder.setDuplexMode(PrintAttributes.DUPLEX_MODE_NONE)
        }

        val adapter = DirectPdfPrintAdapter(pdfFile = pdfFile, jobName = jobName, pageCount = pageCount)
        printManager.print(jobName, adapter, attrsBuilder.build())
    }

    private fun resolvePrintMediaSize(paper: MicroPaperSize, landscape: Boolean): PrintAttributes.MediaSize {
        val base = when (paper) {
            MicroPaperSize.A4, MicroPaperSize.CUSTOM -> PrintAttributes.MediaSize.ISO_A4
            MicroPaperSize.A3 -> PrintAttributes.MediaSize.ISO_A3
            MicroPaperSize.A5 -> PrintAttributes.MediaSize.ISO_A5
            MicroPaperSize.LETTER -> PrintAttributes.MediaSize.NA_LETTER
            MicroPaperSize.LEGAL -> PrintAttributes.MediaSize.NA_LEGAL
        }
        return if (landscape) base.asLandscape() else base.asPortrait()
    }

    private class DirectPdfPrintAdapter(
        private val pdfFile: File,
        private val jobName: String,
        private val pageCount: Int
    ) : PrintDocumentAdapter() {

        override fun onLayout(
            oldAttributes: PrintAttributes?,
            newAttributes: PrintAttributes?,
            cancellationSignal: CancellationSignal?,
            callback: LayoutResultCallback?,
            extras: Bundle?
        ) {
            if (cancellationSignal?.isCanceled == true) {
                callback?.onLayoutCancelled()
                return
            }
            val info = PrintDocumentInfo.Builder(jobName)
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(pageCount.coerceAtLeast(PrintDocumentInfo.PAGE_COUNT_UNKNOWN))
                .build()
            callback?.onLayoutFinished(info, true)
        }

        override fun onWrite(
            pages: Array<out PageRange>?,
            destination: ParcelFileDescriptor?,
            cancellationSignal: CancellationSignal?,
            callback: WriteResultCallback?
        ) {
            if (cancellationSignal?.isCanceled == true || destination == null) {
                callback?.onWriteCancelled()
                return
            }
            runCatching {
                FileInputStream(pdfFile).use { input ->
                    FileOutputStream(destination.fileDescriptor).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            if (cancellationSignal?.isCanceled == true) {
                                callback?.onWriteCancelled()
                                return
                            }
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                        }
                        output.flush()
                    }
                }
                callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            }.onFailure { err ->
                callback?.onWriteFailed(err.message ?: "Print write error")
            }
        }
    }
}
