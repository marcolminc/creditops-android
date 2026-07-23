package com.marcolminc.creditopsv2

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.print.pdf.PrintedPdfDocument
import java.io.File
import java.io.FileOutputStream
import java.text.NumberFormat
import java.util.Locale

object RepaymentReceiptPrinter {
    fun print(context: Context, receipt: RepaymentReceiptDto) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
        val receiptNumber = safeReceiptNumber(receipt)
        val attributes = receiptPrintAttributes()

        printManager.print(
            "CreditOps receipt $receiptNumber",
            ReceiptPrintDocumentAdapter(context, receipt, "$receiptNumber.pdf"),
            attributes
        )
    }

    fun createPdf(context: Context, receipt: RepaymentReceiptDto): File {
        val directory = File(context.cacheDir, "receipt_exports").apply { mkdirs() }
        val outputFile = File(directory, "${safeReceiptNumber(receipt)}.pdf")
        val document = PrintedPdfDocument(context, receiptPrintAttributes())
        try {
            val page = document.startPage(0)
            drawReceiptPdf(page.canvas, receipt)
            document.finishPage(page)
            FileOutputStream(outputFile).use { document.writeTo(it) }
        } finally {
            document.close()
        }
        return outputFile
    }

    private fun safeReceiptNumber(receipt: RepaymentReceiptDto): String = receipt.receiptNumber.orEmpty()
        .replace(Regex("[^A-Za-z0-9_-]"), "_")
        .ifBlank { "payment_receipt" }

    private fun receiptPrintAttributes(): PrintAttributes = PrintAttributes.Builder()
        .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
        .setResolution(
            PrintAttributes.Resolution(
                "creditops_receipt_pdf",
                "CreditOps receipt PDF",
                300,
                300
            )
        )
        .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
        .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
        .build()
}

private class ReceiptPrintDocumentAdapter(
    private val context: Context,
    private val receipt: RepaymentReceiptDto,
    private val fileName: String
) : PrintDocumentAdapter() {
    private var attributes: PrintAttributes? = null

    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes,
        cancellationSignal: CancellationSignal,
        callback: LayoutResultCallback,
        extras: Bundle?
    ) {
        if (cancellationSignal.isCanceled) {
            callback.onLayoutCancelled()
            return
        }

        attributes = newAttributes
        val info = PrintDocumentInfo.Builder(fileName)
            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
            .setPageCount(1)
            .build()
        callback.onLayoutFinished(info, oldAttributes != newAttributes)
    }

    override fun onWrite(
        pages: Array<out PageRange>,
        destination: ParcelFileDescriptor,
        cancellationSignal: CancellationSignal,
        callback: WriteResultCallback
    ) {
        if (cancellationSignal.isCanceled) {
            callback.onWriteCancelled()
            return
        }

        val printAttributes = attributes ?: PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
            .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
            .build()

        val document = PrintedPdfDocument(context, printAttributes)
        try {
            val page = document.startPage(0)
            drawReceiptPdf(page.canvas, receipt)
            document.finishPage(page)

            FileOutputStream(destination.fileDescriptor).use { output ->
                document.writeTo(output)
            }
            callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
        } catch (error: Exception) {
            callback.onWriteFailed(error.message ?: "Receipt PDF could not be created.")
        } finally {
            document.close()
        }
    }
}

private fun drawReceiptPdf(canvas: Canvas, receipt: RepaymentReceiptDto) {
    val scale = (canvas.width / 595f).coerceAtLeast(1f)
    fun pt(value: Float): Float = value * scale

    val left = pt(42f)
    val right = canvas.width - pt(42f)
    var y = pt(58f)

    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
    }

    fun text(
        value: String,
        x: Float,
        baseline: Float,
        size: Float,
        bold: Boolean = false,
        align: Paint.Align = Paint.Align.LEFT,
        color: Int = Color.BLACK
    ) {
        paint.textSize = pt(size)
        paint.typeface = Typeface.create(Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL)
        paint.textAlign = align
        paint.color = color
        canvas.drawText(value, x, baseline, paint)
    }

    fun divider() {
        paint.color = Color.LTGRAY
        paint.strokeWidth = pt(0.8f)
        canvas.drawLine(left, y, right, y, paint)
        y += pt(18f)
    }

    fun row(label: String, value: String, emphasized: Boolean = false) {
        text(label, left, y, if (emphasized) 11f else 9.5f, bold = emphasized, color = Color.DKGRAY)
        text(value, right, y, if (emphasized) 11f else 9.5f, bold = true, align = Paint.Align.RIGHT)
        y += pt(if (emphasized) 20f else 17f)
    }

    text("CreditOps payment receipt", left, y, 18f, bold = true)
    y += pt(20f)
    text(
        listOfNotNull(receipt.branch?.name, receipt.region?.name)
            .joinToString(" • ")
            .ifBlank { "Official customer receipt" },
        left,
        y,
        9f,
        color = Color.DKGRAY
    )
    y += pt(20f)
    divider()

    text(receipt.receiptNumber ?: "Receipt pending", left, y, 13f, bold = true)
    y += pt(18f)
    text(receiptPdfDateTime(receipt.repayment?.collectedAt ?: receipt.issuedAt), left, y, 9f, color = Color.DKGRAY)
    y += pt(24f)

    row("Customer", receipt.customer?.name ?: "Customer #${receipt.customer?.id ?: "-"}")
    receipt.customer?.phone?.takeIf { it.isNotBlank() }?.let { row("Phone", it) }
    row("Loan", "#${receipt.loan?.id ?: receipt.repayment?.id ?: "-"}")
    row("Payment method", receiptPdfPaymentMethod(receipt.repayment?.method))
    receipt.repayment?.reference?.takeIf { it.isNotBlank() }?.let { row("Reference", it) }

    y += pt(4f)
    divider()
    row("Amount paid", receiptPdfMoney(receipt.repayment?.amountPaid), emphasized = true)
    row("Total paid to date", receiptPdfMoney(receipt.loan?.totalPaidToDate), emphasized = true)
    row("Outstanding balance", receiptPdfMoney(receipt.loan?.outstandingBalance), emphasized = true)

    y += pt(4f)
    divider()
    row("Collected by", receipt.collector?.name ?: "Field Officer")
    row(
        "Branch",
        listOfNotNull(receipt.branch?.name, receipt.branch?.code)
            .joinToString(" • ")
            .ifBlank { "-" }
    )

    y += pt(16f)
    paint.color = Color.rgb(220, 252, 247)
    canvas.drawRoundRect(left, y, right, y + pt(70f), pt(8f), pt(8f), paint)
    text("Verification code", left + pt(14f), y + pt(24f), 9f, color = Color.DKGRAY)
    text(
        receipt.verificationCode ?: "Unavailable",
        left + pt(14f),
        y + pt(47f),
        12f,
        bold = true
    )

    text(
        "Generated by CreditOps",
        canvas.width / 2f,
        canvas.height - pt(34f),
        8f,
        align = Paint.Align.CENTER,
        color = Color.GRAY
    )
}

private fun receiptPdfMoney(amount: Double?): String = "TZS " + NumberFormat
    .getNumberInstance(Locale.US)
    .apply { maximumFractionDigits = 0 }
    .format(amount ?: 0.0)

private fun receiptPdfPaymentMethod(method: String?): String = when (method?.lowercase()) {
    "mobile_money" -> "Mobile money"
    "bank" -> "Bank"
    else -> "Cash"
}

private fun receiptPdfDateTime(value: String?): String {
    if (value.isNullOrBlank()) return "Date unavailable"
    val date = value.substringBefore('T').split('-')
    val time = value.substringAfter('T', "").take(5)
    val day = if (date.size == 3) "${date[2]}/${date[1]}/${date[0]}" else value.substringBefore('T')
    return if (time.isBlank()) day else "$day • $time"
}
