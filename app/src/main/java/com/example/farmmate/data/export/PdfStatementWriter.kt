package com.example.farmmate.data.export

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.text.TextPaint
import android.text.TextUtils
import androidx.annotation.RequiresApi
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.farmmate.R
import com.example.farmmate.data.local.entity.Statement
import com.example.farmmate.domain.BsCalendar
import com.example.farmmate.domain.Dates
import com.example.farmmate.domain.MoneyCalculator
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate

/**
 * Draws a customer statement into an A4 PDF using Android's built-in PdfDocument (no extra library).
 *
 * Text is drawn with the bundled Mukta font so Nepali (Devanagari) text is shaped correctly and looks the
 * same as in the app. Labels come from the given [Context], so the PDF follows the app language.
 */
object PdfStatementWriter {

    private const val PAGE_W = 595
    private const val PAGE_H = 842
    private const val MARGIN = 40f
    private const val RIGHT = PAGE_W - MARGIN
    private const val BOTTOM = PAGE_H - 55f
    private val GREY = Color.rgb(90, 90, 90)
    private val GREEN = Color.rgb(31, 107, 58)

    private class Pen(context: Context) {
        private val regular: Typeface = ResourcesCompat.getFont(context, R.font.mukta_regular) ?: Typeface.DEFAULT
        private val bold: Typeface = ResourcesCompat.getFont(context, R.font.mukta_bold) ?: Typeface.DEFAULT_BOLD

        fun make(
            size: Float,
            isBold: Boolean = false,
            color: Int = Color.BLACK,
            align: Paint.Align = Paint.Align.LEFT,
        ): TextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            typeface = if (isBold) bold else regular
            this.color = color
            textAlign = align
        }
    }

    /** Hands out pages and moves to a new one when the current page is full. */
    private class Pages(private val doc: PdfDocument, private val footerText: (Int) -> String, private val footerPaint: TextPaint) {
        private var number = 0
        private var page: PdfDocument.Page? = null
        lateinit var canvas: Canvas
            private set
        var y = 0f

        fun startPage() {
            finishPage()
            number += 1
            val info = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, number).create()
            val p = doc.startPage(info)
            page = p
            canvas = p.canvas
            y = MARGIN + 12f
        }

        /** Makes sure [height] points fit on this page; otherwise starts a new page and calls [onNewPage]. */
        fun ensure(height: Float, onNewPage: () -> Unit = {}) {
            if (y + height > BOTTOM) {
                startPage()
                onNewPage()
            }
        }

        fun finishPage() {
            val p = page ?: return
            canvas.drawText(footerText(number), RIGHT, PAGE_H - 28f, footerPaint)
            doc.finishPage(p)
            page = null
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    fun write(context: Context, st: Statement): File {
        val res = context.resources
        val pen = Pen(context)
        val months = res.getStringArray(R.array.bs_months)
        val symbol = context.getString(R.string.currency_symbol)

        @RequiresApi(Build.VERSION_CODES.O)
        fun bs(date: LocalDate): String? =
            BsCalendar.fromAd(date)?.let { "${it.day} ${months[it.month - 1]} ${it.year}" }
        @RequiresApi(Build.VERSION_CODES.O)
        fun bsIso(iso: String): String? = runCatching { LocalDate.parse(iso) }.getOrNull()?.let { bs(it) }
        fun money(paisa: Long) = "$symbol ${MoneyCalculator.formatRupees(paisa)}"
        fun litres(ml: Long) = "${MoneyCalculator.formatLitres(ml)} ${context.getString(R.string.label_litres)}"
        fun periodName(p: String) =
            context.getString(if (p == "MORNING") R.string.label_morning else R.string.label_evening)
        fun methodName(m: String) = context.getString(
            when (m) {
                "CASH" -> R.string.payment_cash
                "BANK_TRANSFER" -> R.string.payment_bank
                "DIGITAL_WALLET" -> R.string.payment_wallet
                else -> R.string.payment_other
            }
        )
        fun fit(text: String, paint: TextPaint, width: Float): String =
            TextUtils.ellipsize(text, paint, width, TextUtils.TruncateAt.END).toString()

        val titleP = pen.make(22f, isBold = true, color = GREEN)
        val farmP = pen.make(13f, isBold = true, color = GREY)
        val h2 = pen.make(15f, isBold = true)
        val body = pen.make(11f)
        val bodyBold = pen.make(11f, isBold = true)
        val bodyRight = pen.make(11f, align = Paint.Align.RIGHT)
        val bodyBoldRight = pen.make(11f, isBold = true, align = Paint.Align.RIGHT)
        val colHead = pen.make(10f, isBold = true, color = GREY)
        val colHeadRight = pen.make(10f, isBold = true, color = GREY, align = Paint.Align.RIGHT)
        val small = pen.make(9f, color = GREY)
        val footerP = pen.make(9f, color = GREY, align = Paint.Align.RIGHT)
        val line = Paint().apply { color = Color.LTGRAY; strokeWidth = 0.8f }
        val strongLine = Paint().apply { color = Color.BLACK; strokeWidth = 1.2f }

        val generated = context.getString(R.string.statement_generated, LocalDate.now(Dates.zone).toString())
        val doc = PdfDocument()
        val pages = Pages(doc, { n -> "$generated  ·  ${context.getString(R.string.statement_page, n)}" }, footerP)

        try {
            pages.startPage()

            // ---- Header
            if (st.farmName.isNotBlank()) {
                pages.canvas.drawText(fit(st.farmName, farmP, RIGHT - MARGIN), MARGIN, pages.y + 12f, farmP)
                pages.y += 22f
            }
            pages.canvas.drawText(context.getString(R.string.statement_title), MARGIN, pages.y + 20f, titleP)
            pages.y += 38f

            pages.canvas.drawText(fit(st.customerName, h2, RIGHT - MARGIN), MARGIN, pages.y + 12f, h2)
            pages.y += 20f
            val contact = listOfNotNull(st.customerCode, st.phone?.takeIf { it.isNotBlank() }, st.address?.takeIf { it.isNotBlank() })
                .joinToString("  ·  ")
            pages.canvas.drawText(fit(contact, body, RIGHT - MARGIN), MARGIN, pages.y + 10f, body)
            pages.y += 18f

            val bsFrom = bs(st.from)
            val bsTo = bs(st.to)
            pages.canvas.drawText(
                "${context.getString(R.string.statement_period)}: ${st.from} – ${st.to}",
                MARGIN, pages.y + 10f, bodyBold,
            )
            pages.y += 16f
            if (bsFrom != null && bsTo != null) {
                pages.canvas.drawText("$bsFrom – $bsTo", MARGIN, pages.y + 10f, body)
                pages.y += 16f
            }
            pages.y += 8f

            // ---- Summary
            fun summaryRow(label: String, value: String, strong: Boolean = false) {
                pages.ensure(20f)
                pages.canvas.drawText(label, MARGIN, pages.y + 12f, if (strong) bodyBold else body)
                pages.canvas.drawText(value, RIGHT, pages.y + 12f, if (strong) bodyBoldRight else bodyRight)
                pages.y += 20f
            }
            pages.canvas.drawLine(MARGIN, pages.y, RIGHT, pages.y, line)
            pages.y += 4f
            summaryRow(context.getString(R.string.statement_opening), money(st.openingPaisa))
            summaryRow(context.getString(R.string.statement_milk_supplied), litres(st.totalMl))
            summaryRow(context.getString(R.string.statement_total_sales), money(st.salesPaisa))
            summaryRow(context.getString(R.string.statement_total_paid), money(st.paidPaisa))
            pages.canvas.drawLine(MARGIN, pages.y, RIGHT, pages.y, strongLine)
            pages.y += 4f
            summaryRow(context.getString(R.string.statement_closing), money(st.closingPaisa), strong = true)
            pages.y += 10f

            if (st.isEmpty) {
                pages.ensure(24f)
                pages.canvas.drawText(context.getString(R.string.statement_none), MARGIN, pages.y + 12f, body)
                pages.y += 24f
            }

            // ---- Deliveries
            if (st.deliveries.isNotEmpty()) {
                fun deliveryHeader() {
                    pages.canvas.drawText(context.getString(R.string.col_date), MARGIN, pages.y + 10f, colHead)
                    pages.canvas.drawText(context.getString(R.string.delivery_period), 190f, pages.y + 10f, colHead)
                    pages.canvas.drawText(context.getString(R.string.col_qty), 340f, pages.y + 10f, colHeadRight)
                    pages.canvas.drawText(context.getString(R.string.col_rate), 430f, pages.y + 10f, colHeadRight)
                    pages.canvas.drawText(context.getString(R.string.col_amount), RIGHT, pages.y + 10f, colHeadRight)
                    pages.y += 16f
                    pages.canvas.drawLine(MARGIN, pages.y, RIGHT, pages.y, strongLine)
                    pages.y += 4f
                }
                pages.ensure(70f)
                pages.canvas.drawText(context.getString(R.string.statement_deliveries), MARGIN, pages.y + 14f, h2)
                pages.y += 24f
                deliveryHeader()
                for (d in st.deliveries) {
                    pages.ensure(32f) { deliveryHeader() }
                    pages.canvas.drawText(d.date, MARGIN, pages.y + 11f, body)
                    bsIso(d.date)?.let { pages.canvas.drawText(it, MARGIN, pages.y + 22f, small) }
                    pages.canvas.drawText(periodName(d.period), 190f, pages.y + 11f, body)
                    pages.canvas.drawText(litres(d.quantityMl.toLong()), 340f, pages.y + 11f, bodyRight)
                    pages.canvas.drawText(money(d.pricePaisaPerLitre.toLong()), 430f, pages.y + 11f, bodyRight)
                    pages.canvas.drawText(money(d.totalPaisa), RIGHT, pages.y + 11f, bodyRight)
                    pages.y += 28f
                    pages.canvas.drawLine(MARGIN, pages.y - 3f, RIGHT, pages.y - 3f, line)
                }
                pages.y += 10f
            }

            // ---- Payments
            if (st.payments.isNotEmpty()) {
                fun paymentHeader() {
                    pages.canvas.drawText(context.getString(R.string.col_date), MARGIN, pages.y + 10f, colHead)
                    pages.canvas.drawText(context.getString(R.string.col_method), 190f, pages.y + 10f, colHead)
                    pages.canvas.drawText(context.getString(R.string.col_notes), 300f, pages.y + 10f, colHead)
                    pages.canvas.drawText(context.getString(R.string.col_amount), RIGHT, pages.y + 10f, colHeadRight)
                    pages.y += 16f
                    pages.canvas.drawLine(MARGIN, pages.y, RIGHT, pages.y, strongLine)
                    pages.y += 4f
                }
                pages.ensure(70f)
                pages.canvas.drawText(context.getString(R.string.statement_payments), MARGIN, pages.y + 14f, h2)
                pages.y += 24f
                paymentHeader()
                for (p in st.payments) {
                    pages.ensure(32f) { paymentHeader() }
                    pages.canvas.drawText(p.date, MARGIN, pages.y + 11f, body)
                    bsIso(p.date)?.let { pages.canvas.drawText(it, MARGIN, pages.y + 22f, small) }
                    pages.canvas.drawText(methodName(p.method), 190f, pages.y + 11f, body)
                    p.notes?.takeIf { it.isNotBlank() }?.let {
                        pages.canvas.drawText(fit(it, body, 150f), 300f, pages.y + 11f, body)
                    }
                    pages.canvas.drawText(money(p.amountPaisa), RIGHT, pages.y + 11f, bodyRight)
                    pages.y += 28f
                    pages.canvas.drawLine(MARGIN, pages.y - 3f, RIGHT, pages.y - 3f, line)
                }
            }

            pages.finishPage()

            val dir = File(context.cacheDir, "statements").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() } // only the latest statement is kept
            val safeCode = st.customerCode.replace(Regex("[^A-Za-z0-9_-]"), "")
            val file = File(dir, "Statement_${safeCode}_${st.from}_${st.to}.pdf")
            FileOutputStream(file).use { doc.writeTo(it) }
            return file
        } finally {
            doc.close()
        }
    }

    /** Opens the system share sheet for a PDF created by [write]. */
    fun share(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, context.getString(R.string.statement_share_title)))
    }
}