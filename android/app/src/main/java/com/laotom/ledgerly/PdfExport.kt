package com.laotom.ledgerly

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import androidx.compose.ui.graphics.toArgb
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min

object PdfExport {
    private const val PW = 595  // A4 @72dpi
    private const val PH = 842
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF262624.toInt() }
    private val muted = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF7B7A73.toInt() }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFEBE9E2.toInt(); strokeWidth = 1f }

    suspend fun export(ctx: Context, title: String, records: List<Record>) {
        val doc = PdfDocument()
        val total = records.sumOf { it.amount }
        val byCat = records.groupBy { it.cat }.mapValues { e -> e.value.sumOf { it.amount } }
            .entries.sortedByDescending { it.value }

        // ---- 汇总页 ----
        var page = doc.startPage(PdfDocument.PageInfo.Builder(PW, PH, 1).create())
        var g = page.canvas
        var y = 56f
        ink.typeface = Typeface.DEFAULT_BOLD; ink.textSize = 20f
        g.drawText(title, 40f, y, ink); y += 30f
        muted.textSize = 12f; muted.typeface = Typeface.DEFAULT
        g.drawText("共 ${records.size} 笔 · 合计 ${fmtMoney(total)}", 40f, y, muted); y += 26f

        // 圆环图（正圆）
        if (byCat.isNotEmpty() && total > 0) {
            val d = 190f; val cx = 40f + d / 2; val cy = y + d / 2
            val rect = RectF(cx - d / 2, cy - d / 2, cx + d / 2, cy + d / 2)
            val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 30f }
            var start = -90f
            for ((cat, v) in byCat) {
                val sweep = (v / total * 360).toFloat()
                arc.color = (CAT_COLORS[cat] ?: CAT_COLORS["其他"]!!).toArgb()
                g.drawArc(rect, start + 1f, (sweep - 2f).coerceAtLeast(0.5f), false, arc)
                start += sweep
            }
            ink.typeface = Typeface.DEFAULT_BOLD; ink.textSize = 15f; ink.textAlign = Paint.Align.CENTER
            g.drawText(fmtMoney(total), cx, cy + 5f, ink); ink.textAlign = Paint.Align.LEFT
            // 图例
            var ly = y + 22f
            val dot = Paint(Paint.ANTI_ALIAS_FLAG)
            for ((cat, v) in byCat) {
                dot.color = (CAT_COLORS[cat] ?: CAT_COLORS["其他"]!!).toArgb()
                g.drawCircle(280f, ly - 4f, 5f, dot)
                ink.typeface = Typeface.DEFAULT; ink.textSize = 13f
                g.drawText(cat, 294f, ly, ink)
                muted.textSize = 13f
                g.drawText("${fmtMoney(v)}  ${String.format("%.0f%%", v / total * 100)}", 360f, ly, muted)
                ly += 24f
            }
            y += d + 34f
        }

        // ---- 明细表 ----
        ink.typeface = Typeface.DEFAULT_BOLD; ink.textSize = 12f
        g.drawText("日期", 40f, y, muted); g.drawText("类别", 130f, y, muted)
        g.drawText("说明", 190f, y, muted)
        ink.textAlign = Paint.Align.RIGHT; g.drawText("金额", PW - 40f, y, muted); ink.textAlign = Paint.Align.LEFT
        y += 8f; g.drawLine(40f, y, PW - 40f, y, line); y += 22f
        var pageNo = 1
        for (r in records) {
            if (y > PH - 60f) {
                doc.finishPage(page); pageNo++
                page = doc.startPage(PdfDocument.PageInfo.Builder(PW, PH, pageNo).create())
                g = page.canvas; y = 56f
            }
            ink.typeface = Typeface.DEFAULT; ink.textSize = 12f
            g.drawText(r.date, 40f, y, ink)
            val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = (CAT_COLORS[r.cat] ?: CAT_COLORS["其他"]!!).toArgb()
            }
            g.drawCircle(136f, y - 4f, 4f, dot)
            g.drawText(r.cat, 146f, y, ink)
            val note = if (r.note.length > 26) r.note.take(26) + "…" else r.note
            g.drawText(note, 190f, y, muted.apply { textSize = 12f })
            ink.textAlign = Paint.Align.RIGHT
            g.drawText(fmtMoney(r.amount), PW - 40f, y, ink); ink.textAlign = Paint.Align.LEFT
            y += 10f; g.drawLine(40f, y, PW - 40f, y, line); y += 20f
        }
        if (y > PH - 60f) {
            doc.finishPage(page); pageNo++
            page = doc.startPage(PdfDocument.PageInfo.Builder(PW, PH, pageNo).create())
            g = page.canvas; y = 56f
        }
        ink.typeface = Typeface.DEFAULT_BOLD; ink.textSize = 14f
        g.drawText("合计 · ${records.size} 笔", 40f, y + 6f, ink)
        ink.textAlign = Paint.Align.RIGHT
        g.drawText(fmtMoney(total), PW - 40f, y + 6f, ink); ink.textAlign = Paint.Align.LEFT
        doc.finishPage(page)

        // ---- 凭证页 ----
        val vouchers = records.filter { it.hasImage }
            .flatMap { r -> (1..r.imgCount.coerceAtLeast(1)).map { r to it } }
        for ((i, pair) in vouchers.withIndex()) {
            val (r, n) = pair
            val bmp: Bitmap = Api.image("/api/records/${r.id}/image?n=$n") ?: continue
            pageNo++
            val p = doc.startPage(PdfDocument.PageInfo.Builder(PW, PH, pageNo).create())
            val c = p.canvas
            ink.typeface = Typeface.DEFAULT_BOLD; ink.textSize = 16f
            c.drawText("凭证 ${i + 1} / ${vouchers.size}", 40f, 52f, ink)
            ink.typeface = Typeface.DEFAULT; ink.textSize = 13f
            c.drawText("${r.date}   ${r.cat}   ${fmtMoney(r.amount)}", 40f, 78f, ink)
            muted.textSize = 12f
            c.drawText(if (r.note.length > 40) r.note.take(40) + "…" else r.note, 40f, 98f, muted)
            c.drawLine(40f, 112f, PW - 40f, 112f, line)
            val bw = PW - 80f; val bh = PH - 170f
            val s = min(bw / bmp.width, bh / bmp.height)
            val w = bmp.width * s; val h = bmp.height * s
            val x = 40f + (bw - w) / 2
            c.drawBitmap(bmp, null, RectF(x, 128f, x + w, 128f + h), Paint(Paint.FILTER_BITMAP_FLAG))
            muted.textSize = 10f
            c.drawText("Ledgerly · $title · 凭证附件", 40f, PH - 28f, muted)
            doc.finishPage(p)
        }

        val dir = File(ctx.cacheDir, "pdf").apply { mkdirs() }
        val file = File(dir, "Ledgerly报销汇总.pdf")
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()

        val uri = FileProvider.getUriForFile(ctx, "com.laotom.ledgerly.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = android.content.ClipData.newRawUri(file.name, uri)
        }
        ctx.startActivity(Intent.createChooser(intent, "导出 PDF").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
