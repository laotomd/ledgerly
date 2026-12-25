package com.laotom.ledgerly

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** 多格式导出：PDF 走 PdfExport，其余在此生成后走系统分享 */
object Exporter {

    suspend fun export(ctx: Context, format: String, title: String, records: List<Record>) {
        when (format) {
            "pdf" -> PdfExport.export(ctx, title, records)
            "csv" -> share(ctx, "Ledgerly报销汇总.csv", "text/csv", csv(records))
            "xlsx" -> share(ctx, "Ledgerly报销汇总.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", xlsx(title, records))
            "docx" -> share(ctx, "Ledgerly报销汇总.docx",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document", docx(title, records))
            "png" -> share(ctx, "Ledgerly报销汇总.png", "image/png", png(title, records))
        }
    }

    private fun share(ctx: Context, name: String, mime: String, bytes: ByteArray) {
        val dir = File(ctx.cacheDir, "export").apply { mkdirs() }
        val file = File(dir, name)
        FileOutputStream(file).use { it.write(bytes) }
        val uri = FileProvider.getUriForFile(ctx, "com.laotom.ledgerly.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, name)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = android.content.ClipData.newRawUri(name, uri)
        }
        ctx.startActivity(Intent.createChooser(intent, "导出").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    // ---------- CSV ----------
    private fun csvCell(s: String) = "\"" + s.replace("\"", "\"\"") + "\""
    fun csv(records: List<Record>): ByteArray {
        val sb = StringBuilder()
        sb.append("﻿日期,类别,金额,说明,凭证数\r\n")
        for (r in records) {
            sb.append("${r.date},${csvCell(r.cat)},${String.format("%.2f", r.amount)},")
                .append("${csvCell(r.note)},${if (r.hasImage) r.imgCount.coerceAtLeast(1) else 0}\r\n")
        }
        sb.append("合计,,${String.format("%.2f", records.sumOf { it.amount })},共 ${records.size} 笔,\r\n")
        return sb.toString().toByteArray(Charsets.UTF_8)
    }

    // ---------- OOXML helpers ----------
    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;")
        .replace(">", "&gt;").replace("\"", "&quot;")

    private fun zipOf(parts: Map<String, String>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            for ((name, content) in parts) {
                z.putNextEntry(ZipEntry(name))
                z.write(content.toByteArray(Charsets.UTF_8))
                z.closeEntry()
            }
        }
        return out.toByteArray()
    }

    // ---------- XLSX ----------
    fun xlsx(title: String, records: List<Record>): ByteArray {
        fun cell(ref: String, value: String, numeric: Boolean = false): String =
            if (numeric) """<c r="$ref"><v>$value</v></c>"""
            else """<c r="$ref" t="inlineStr"><is><t xml:space="preserve">${esc(value)}</t></is></c>"""
        val rows = StringBuilder()
        var rn = 1
        rows.append("""<row r="${rn++}">${cell("A1", title)}</row>""")
        rows.append("""<row r="$rn">${cell("A$rn", "日期")}${cell("B$rn", "类别")}${cell("C$rn", "金额")}${cell("D$rn", "说明")}${cell("E$rn", "凭证数")}</row>"""); rn++
        for (r in records) {
            rows.append("""<row r="$rn">${cell("A$rn", r.date)}${cell("B$rn", r.cat)}""")
                .append(cell("C$rn", String.format("%.2f", r.amount), true))
                .append(cell("D$rn", r.note))
                .append(cell("E$rn", (if (r.hasImage) r.imgCount.coerceAtLeast(1) else 0).toString(), true))
                .append("</row>"); rn++
        }
        rows.append("""<row r="$rn">${cell("A$rn", "合计")}${cell("C$rn", String.format("%.2f", records.sumOf { it.amount }), true)}${cell("D$rn", "共 ${records.size} 笔")}</row>""")
        val sheet = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><cols><col min="1" max="1" width="13"/><col min="2" max="2" width="10"/><col min="3" max="3" width="12"/><col min="4" max="4" width="42"/><col min="5" max="5" width="9"/></cols><sheetData>$rows</sheetData></worksheet>"""
        return zipOf(mapOf(
            "[Content_Types].xml" to """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/></Types>""",
            "_rels/.rels" to """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>""",
            "xl/workbook.xml" to """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="报销汇总" sheetId="1" r:id="rId1"/></sheets></workbook>""",
            "xl/_rels/workbook.xml.rels" to """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/></Relationships>""",
            "xl/worksheets/sheet1.xml" to sheet
        ))
    }

    // ---------- DOCX ----------
    fun docx(title: String, records: List<Record>): ByteArray {
        val total = records.sumOf { it.amount }
        val byCat = records.groupBy { it.cat }.mapValues { e -> e.value.sumOf { it.amount } }
            .entries.sortedByDescending { it.value }
        fun p(text: String, size: Int = 22, bold: Boolean = false, color: String = "262624") =
            """<w:p><w:r><w:rPr>${if (bold) "<w:b/>" else ""}<w:sz w:val="$size"/><w:color w:val="$color"/></w:rPr><w:t xml:space="preserve">${esc(text)}</w:t></w:r></w:p>"""
        fun tc(text: String, bold: Boolean = false) =
            """<w:tc><w:tcPr><w:tcBorders><w:top w:val="single" w:sz="4" w:color="D6D3C7"/><w:left w:val="single" w:sz="4" w:color="D6D3C7"/><w:bottom w:val="single" w:sz="4" w:color="D6D3C7"/><w:right w:val="single" w:sz="4" w:color="D6D3C7"/></w:tcBorders></w:tcPr>${p(text, 20, bold)}</w:tc>"""
        val body = StringBuilder()
        body.append(p(title, 36, true))
        body.append(p("总金额 ${fmtMoney(total)} · 共 ${records.size} 笔 · 单笔均值 ${fmtMoney(if (records.isEmpty()) 0.0 else total / records.size)} · 最大类别 ${byCat.firstOrNull()?.key ?: "-"}", 22, false, "7B7A73"))
        if (byCat.isNotEmpty()) {
            body.append(p("类别占比", 24, true))
            for ((cat, v) in byCat) {
                body.append(p("$cat  ${fmtMoney(v)}  ${if (total > 0) String.format("%.0f%%", v / total * 100) else "0%"}"))
            }
        }
        body.append(p("明细", 24, true))
        body.append("""<w:tbl><w:tblPr><w:tblW w:w="0" w:type="auto"/></w:tblPr>""")
        body.append("<w:tr>" + tc("日期", true) + tc("类别", true) + tc("金额", true) + tc("说明", true) + "</w:tr>")
        for (r in records) {
            body.append("<w:tr>" + tc(r.date) + tc(r.cat) + tc(fmtMoney(r.amount)) + tc(r.note) + "</w:tr>")
        }
        body.append("<w:tr>" + tc("合计", true) + tc("", true) + tc(fmtMoney(total), true) + tc("共 ${records.size} 笔", true) + "</w:tr>")
        body.append("</w:tbl>")
        val doc = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>$body</w:body></w:document>"""
        return zipOf(mapOf(
            "[Content_Types].xml" to """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/></Types>""",
            "_rels/.rels" to """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/package/2006/relationships/officeDocument" Target="word/document.xml"/></Relationships>""",
            "word/document.xml" to doc
        ))
    }

    // ---------- PNG summary ----------
    fun png(title: String, records: List<Record>): ByteArray {
        val total = records.sumOf { it.amount }
        val byCat = records.groupBy { it.cat }.mapValues { e -> e.value.sumOf { it.amount } }
            .entries.sortedByDescending { it.value }
        val w = 1240
        val rowH = 64
        val headH = 640
        val h = headH + (records.size + 2) * rowH + 90
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val g = Canvas(bmp)
        g.drawColor(0xFFF4F1EA.toInt())
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF262624.toInt() }
        val muted = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF7B7A73.toInt() }
        val accent = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFD97757.toInt() }
        val card = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
        g.drawRoundRect(RectF(40f, 40f, w - 40f, h - 40f), 36f, 36f, card)
        var y = 130f
        ink.typeface = Typeface.DEFAULT_BOLD; ink.textSize = 46f
        g.drawText(title, 90f, y, ink); y += 62f
        muted.textSize = 32f; muted.typeface = Typeface.DEFAULT
        g.drawText("共 ${records.size} 笔 · 单笔均值 ${fmtMoney(if (records.isEmpty()) 0.0 else total / records.size)} · 最大类别 ${byCat.firstOrNull()?.key ?: "-"}", 90f, y, muted)
        y += 40f
        // doughnut
        if (byCat.isNotEmpty() && total > 0) {
            val d = 340f; val cx = 90f + d / 2; val cy = y + d / 2
            val rect = RectF(cx - d / 2, cy - d / 2, cx + d / 2, cy + d / 2)
            val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 54f }
            var start = -90f
            for ((cat, v) in byCat) {
                val sweep = (v / total * 360).toFloat()
                arc.color = (CAT_COLORS[cat] ?: CAT_COLORS["其他"]!!).toArgb()
                g.drawArc(rect, start + 1f, (sweep - 2f).coerceAtLeast(0.5f), false, arc)
                start += sweep
            }
            ink.textSize = 44f; ink.textAlign = Paint.Align.CENTER
            g.drawText(fmtMoney(total), cx, cy + 8f, ink)
            muted.textSize = 26f
            g.drawText("总金额", cx, cy + 52f, muted)
            ink.textAlign = Paint.Align.LEFT
            var ly = y + 56f
            val dot = Paint(Paint.ANTI_ALIAS_FLAG)
            for ((cat, v) in byCat) {
                dot.color = (CAT_COLORS[cat] ?: CAT_COLORS["其他"]!!).toArgb()
                g.drawCircle(540f, ly - 11f, 11f, dot)
                ink.typeface = Typeface.DEFAULT; ink.textSize = 34f
                g.drawText(cat, 570f, ly, ink)
                muted.textSize = 32f
                g.drawText("${fmtMoney(v)}  ${String.format("%.0f%%", v / total * 100)}", 720f, ly, muted)
                ly += 58f
            }
            y += d + 70f
        } else y += 120f
        // table
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFEBE9E2.toInt(); strokeWidth = 2f }
        muted.textSize = 30f
        g.drawText("日期", 90f, y, muted); g.drawText("类别", 320f, y, muted)
        g.drawText("说明", 470f, y, muted)
        ink.textAlign = Paint.Align.RIGHT; ink.typeface = Typeface.DEFAULT; ink.textSize = 30f
        g.drawText("金额", w - 90f, y, muted); ink.textAlign = Paint.Align.LEFT
        y += 20f; g.drawLine(90f, y, w - 90f, y, line); y += rowH - 14f
        for (r in records) {
            ink.textSize = 32f
            g.drawText(r.date, 90f, y, ink)
            val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = (CAT_COLORS[r.cat] ?: CAT_COLORS["其他"]!!).toArgb()
            }
            g.drawCircle(332f, y - 11f, 10f, dot)
            g.drawText(r.cat, 356f, y, ink)
            muted.textSize = 30f
            g.drawText(if (r.note.length > 18) r.note.take(18) + "…" else r.note, 470f, y, muted)
            ink.textAlign = Paint.Align.RIGHT
            g.drawText(fmtMoney(r.amount), w - 90f, y, ink); ink.textAlign = Paint.Align.LEFT
            y += 16f; g.drawLine(90f, y, w - 90f, y, line); y += rowH - 16f
        }
        ink.typeface = Typeface.DEFAULT_BOLD; ink.textSize = 38f
        g.drawText("合计 · ${records.size} 笔", 90f, y + 8f, ink)
        ink.textAlign = Paint.Align.RIGHT; accent.textSize = 42f; accent.typeface = Typeface.DEFAULT_BOLD
        g.drawText(fmtMoney(total), w - 90f, y + 8f, accent); ink.textAlign = Paint.Align.LEFT
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        return out.toByteArray()
    }
}
