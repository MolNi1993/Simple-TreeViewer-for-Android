package app.treeviewer.export

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.BufferedWriter
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.util.concurrent.CancellationException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class ExportFormat(val ext: String, val mime: String, val label: String) {
    TXT("txt", "text/plain", "TXT"),
    DOCX("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "DOCX"),
    PDF("pdf", "application/pdf", "PDF");

    companion object {
        fun fromExt(e: String) = entries.firstOrNull { it.ext == e }
    }
}

interface Exporter {
    fun write(data: ReportData, out: OutputStream, progress: LineProgress, cancelled: () -> Boolean)
}

private fun checkCancel(c: () -> Boolean) {
    if (c()) throw CancellationException("Export cancelled")
}

// =====================================================================  TXT
object TxtExporter : Exporter {
    override fun write(data: ReportData, out: OutputStream, progress: LineProgress, cancelled: () -> Boolean) {
        val w = BufferedWriter(OutputStreamWriter(out, Charsets.UTF_8), 64 * 1024)
        val title = data.title
        w.write(title); w.newLine()
        w.write("=".repeat(title.length)); w.newLine()
        val pairs = data.headerPairs()
        val pad = pairs.maxOf { it.first.length } + 2
        for ((k, v) in pairs) { w.write("${(k + ":").padEnd(pad)}$v"); w.newLine() }
        w.newLine()
        data.lines.forEachIndexed { i, line ->
            if (i and 255 == 0) { checkCancel(cancelled); progress(i) }
            w.write(line.textPrefix())
            w.write(data.displayName(line))
            val meta = data.meta(line)
            if (meta.isNotEmpty()) { w.write("  ["); w.write(meta); w.write("]") }
            w.newLine()
        }
        w.newLine()
        w.write("— ${data.texts.end(data.lines.size)} —"); w.newLine()
        w.flush()
        progress(data.lines.size)
    }
}

// =====================================================================  DOCX
object DocxExporter : Exporter {
    private fun esc(s: String): String {
        val sb = StringBuilder(s.length + 8)
        for (ch in s) {
            when {
                ch == '<' -> sb.append("&lt;")
                ch == '>' -> sb.append("&gt;")
                ch == '&' -> sb.append("&amp;")
                ch == '"' -> sb.append("&quot;")
                ch.code < 0x20 && ch != '\t' -> sb.append(' ')      // in XML unzulässig
                ch.code in 0xFFFE..0xFFFF -> sb.append(' ')
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun run(text: String, color: String? = null, bold: Boolean = false): String {
        val rpr = buildString {
            if (bold) append("<w:b/>")
            if (color != null) append("<w:color w:val=\"$color\"/>")
        }
        val rprXml = if (rpr.isEmpty()) "" else "<w:rPr>$rpr</w:rPr>"
        return "<w:r>$rprXml<w:t xml:space=\"preserve\">${esc(text)}</w:t></w:r>"
    }

    override fun write(data: ReportData, out: OutputStream, progress: LineProgress, cancelled: () -> Boolean) {
        val zip = ZipOutputStream(out)
        fun entry(name: String, content: String) {
            zip.putNextEntry(ZipEntry(name))
            zip.write(content.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        entry("[Content_Types].xml", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
<Default Extension="xml" ContentType="application/xml"/>
<Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
<Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>
<Override PartName="/docProps/core.xml" ContentType="application/vnd.openxmlformats-package.core-properties+xml"/>
<Override PartName="/docProps/app.xml" ContentType="application/vnd.openxmlformats-officedocument.extended-properties+xml"/>
</Types>""")
        entry("_rels/.rels", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
<Relationship Id="rId2" Type="http://schemas.openxmlformats.org/package/2006/relationships/metadata/core-properties" Target="docProps/core.xml"/>
<Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/extended-properties" Target="docProps/app.xml"/>
</Relationships>""")
        entry("word/_rels/document.xml.rels", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>""")
        val iso = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US)
            .apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.format(java.util.Date(data.createdAt))
        entry("docProps/core.xml", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<cp:coreProperties xmlns:cp="http://schemas.openxmlformats.org/package/2006/metadata/core-properties" xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:dcterms="http://purl.org/dc/terms/" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance">
<dc:title>${esc(data.title + " – " + data.rootName)}</dc:title>
<dc:creator>${esc(data.texts.appName)}</dc:creator>
<dcterms:created xsi:type="dcterms:W3CDTF">$iso</dcterms:created>
</cp:coreProperties>""")
        entry("docProps/app.xml", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Properties xmlns="http://schemas.openxmlformats.org/officeDocument/2006/extended-properties"><Application>${esc(data.texts.appName)}</Application></Properties>""")
        entry("word/styles.xml", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
<w:docDefaults>
<w:rPrDefault><w:rPr><w:rFonts w:ascii="Calibri" w:hAnsi="Calibri" w:eastAsia="Calibri" w:cs="Calibri"/><w:sz w:val="20"/><w:lang w:val="${data.texts.languageTag}"/></w:rPr></w:rPrDefault>
<w:pPrDefault><w:pPr><w:spacing w:after="0" w:line="240" w:lineRule="auto"/></w:pPr></w:pPrDefault>
</w:docDefaults>
<w:style w:type="paragraph" w:default="1" w:styleId="Normal"><w:name w:val="Normal"/><w:qFormat/></w:style>
<w:style w:type="paragraph" w:styleId="Title"><w:name w:val="Title"/><w:basedOn w:val="Normal"/><w:qFormat/>
<w:pPr><w:spacing w:after="120"/></w:pPr><w:rPr><w:b/><w:color w:val="3F3AC8"/><w:sz w:val="36"/></w:rPr></w:style>
<w:style w:type="paragraph" w:styleId="Meta"><w:name w:val="Meta"/><w:basedOn w:val="Normal"/>
<w:rPr><w:color w:val="475569"/><w:sz w:val="18"/></w:rPr></w:style>
<w:style w:type="paragraph" w:styleId="Tree"><w:name w:val="Tree line"/><w:basedOn w:val="Normal"/>
<w:pPr><w:spacing w:after="0" w:line="228" w:lineRule="auto"/></w:pPr>
<w:rPr><w:rFonts w:ascii="Consolas" w:hAnsi="Consolas" w:cs="Consolas" w:eastAsia="Consolas"/><w:sz w:val="17"/></w:rPr></w:style>
</w:styles>""")

        zip.putNextEntry(ZipEntry("word/document.xml"))
        val w = BufferedWriter(OutputStreamWriter(zip, Charsets.UTF_8), 64 * 1024)
        w.write("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>""")
        w.write("<w:p><w:pPr><w:pStyle w:val=\"Title\"/></w:pPr>${run(data.title)}</w:p>")
        for ((k, v) in data.headerPairs()) {
            w.write("<w:p><w:pPr><w:pStyle w:val=\"Meta\"/></w:pPr>${run("$k: ", bold = true)}${run(v)}</w:p>")
        }
        w.write("<w:p><w:pPr><w:pBdr><w:bottom w:val=\"single\" w:sz=\"6\" w:space=\"4\" w:color=\"CBD5E1\"/></w:pBdr><w:spacing w:after=\"160\"/></w:pPr></w:p>")
        data.lines.forEachIndexed { i, line ->
            if (i and 255 == 0) { checkCancel(cancelled); progress(i) }
            val sb = StringBuilder(160)
            sb.append("<w:p><w:pPr><w:pStyle w:val=\"Tree\"/></w:pPr>")
            val prefix = line.textPrefix()
            if (prefix.isNotEmpty()) sb.append(run(prefix, "94A3B8"))
            if (line.node.isDir) sb.append(run(data.displayName(line), "B45309", bold = true))
            else sb.append(run(data.displayName(line), "1E293B"))
            val meta = data.meta(line)
            if (meta.isNotEmpty()) sb.append(run("  [$meta]", "64748B"))
            sb.append("</w:p>")
            w.write(sb.toString())
        }
        w.write("<w:sectPr><w:pgSz w:w=\"11906\" w:h=\"16838\"/><w:pgMar w:top=\"850\" w:right=\"720\" w:bottom=\"850\" w:left=\"720\" w:header=\"400\" w:footer=\"400\" w:gutter=\"0\"/></w:sectPr>")
        w.write("</w:body></w:document>")
        w.flush()
        zip.closeEntry()
        zip.finish()
        zip.flush()
        progress(data.lines.size)
    }
}

// =====================================================================  PDF
object PdfExporter : Exporter {
    private const val PAGE_W = 595
    private const val PAGE_H = 842
    private const val MARGIN = 36f
    private const val LINE_H = 12.5f
    private const val FOOTER_H = 22f

    private val colorPrimary = Color.rgb(63, 58, 200)
    private val colorGuide = Color.rgb(148, 163, 184)
    private val colorText = Color.rgb(30, 41, 59)
    private val colorMeta = Color.rgb(100, 116, 139)
    private val colorFolder = Color.rgb(245, 158, 11)
    private val colorFolderDark = Color.rgb(217, 119, 6)
    private val colorError = Color.rgb(220, 38, 38)

    fun fileColor(name: String): Int {
        val ext = name.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "jpg", "jpeg", "png", "gif", "webp", "heic", "heif", "bmp", "svg", "dng", "raw" -> Color.rgb(236, 72, 153)
            "mp4", "mkv", "mov", "avi", "webm", "3gp", "m4v" -> Color.rgb(139, 92, 246)
            "mp3", "wav", "flac", "ogg", "m4a", "aac", "opus", "wma" -> Color.rgb(16, 185, 129)
            "pdf", "doc", "docx", "txt", "odt", "rtf", "md", "xls", "xlsx", "ppt", "pptx", "csv" -> Color.rgb(37, 99, 235)
            "zip", "rar", "7z", "tar", "gz", "bz2", "xz" -> Color.rgb(180, 83, 9)
            "kt", "java", "py", "js", "ts", "html", "css", "json", "xml", "c", "cpp", "h", "sh", "gradle", "kts" -> Color.rgb(8, 145, 178)
            "apk", "aab", "xapk" -> Color.rgb(22, 163, 74)
            else -> Color.rgb(100, 116, 139)
        }
    }

    /** Seitenaufteilung und Zeichenlogik – getrennt vom PdfDocument, damit sie testbar ist. */
    class Layout(val data: ReportData) {
        val contentW = PAGE_W - 2 * MARGIN
        val headerPairs = data.headerPairs()
        val headerH = 26f + headerPairs.size * 12f + 14f
        /** Einrückung an maximale Tiefe anpassen, damit tiefe Bäume nicht aus der Seite laufen. */
        val indent = if (data.maxDepth <= 0) 13f else minOf(13f, (contentW * 0.55f) / data.maxDepth)
        val firstPageLines = ((PAGE_H - 2 * MARGIN - FOOTER_H - headerH) / LINE_H).toInt()
        val otherPageLines = ((PAGE_H - 2 * MARGIN - FOOTER_H) / LINE_H).toInt()
        val total = data.lines.size
        val pageCount = if (total <= firstPageLines) 1
                        else 1 + (total - firstPageLines + otherPageLines - 1) / otherPageLines

        fun startIndex(pageNo: Int) = if (pageNo == 1) 0 else firstPageLines + (pageNo - 2) * otherPageLines
        fun endIndex(pageNo: Int) = minOf(total, startIndex(pageNo) + if (pageNo == 1) firstPageLines else otherPageLines)

        private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); textSize = 18f; color = colorPrimary
        }
        private val metaKeyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); textSize = 8.5f; color = colorText
        }
        private val metaValPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 8.5f; color = colorMeta }
        private val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 8.5f; color = colorText }
        private val dirPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 8.5f; color = colorText; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorGuide; strokeWidth = 0.7f; style = Paint.Style.STROKE
        }
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 7.5f; color = colorMeta }

        fun drawPage(c: Canvas, pageNo: Int, onLine: (Int) -> Unit = {}) {
            var y = MARGIN
            if (pageNo == 1) {
                y += 18f
                c.drawText(data.title, MARGIN, y, titlePaint)
                y += 8f
                for ((k, v) in headerPairs) {
                    y += 12f
                    c.drawText("$k:", MARGIN, y, metaKeyPaint)
                    c.drawText(ellipsize(v, metaValPaint, contentW - 60f), MARGIN + 60f, y, metaValPaint)
                }
                y += 8f
                fillPaint.color = Color.rgb(203, 213, 225)
                c.drawRect(MARGIN, y, PAGE_W - MARGIN, y + 0.8f, fillPaint)
                y += 6f
            }

            for (idx in startIndex(pageNo) until endIndex(pageNo)) {
                val line = data.lines[idx]
                val top = y
                val mid = top + LINE_H / 2f
                val bottom = top + LINE_H
                val baseline = top + LINE_H * 0.72f

                // Führungslinien der Vorfahren
                for (k in line.guides.indices) {
                    if (line.guides[k]) {
                        val gx = MARGIN + k * indent + 4f
                        c.drawLine(gx, top, gx, bottom, linePaint)
                    }
                }
                val iconX = MARGIN + line.depth * indent
                if (line.depth > 0) {
                    val px = MARGIN + (line.depth - 1) * indent + 4f
                    c.drawLine(px, top, px, if (line.isLast) mid else bottom, linePaint)
                    c.drawLine(px, mid, iconX - 1f, mid, linePaint)
                }
                // Symbol
                if (line.node.isDir) drawFolder(c, fillPaint, iconX, mid)
                else drawFile(c, fillPaint, iconX + 1f, mid, fileColor(line.node.name))
                // Wenn Unterelemente folgen: kurze Linie vom Ordnersymbol nach unten
                val next = if (idx + 1 < total) data.lines[idx + 1] else null
                if (line.node.isDir && next != null && next.depth == line.depth + 1) {
                    c.drawLine(iconX + 4f, mid + 3.5f, iconX + 4f, bottom, linePaint)
                }

                // Text
                val textX = iconX + 12f
                val meta = data.meta(line)
                var metaW = 0f
                if (meta.isNotEmpty()) {
                    metaValPaint.color = if (line.node.error != null) colorError else colorMeta
                    metaW = metaValPaint.measureText(meta)
                    c.drawText(meta, PAGE_W - MARGIN - metaW, baseline, metaValPaint)
                    metaValPaint.color = colorMeta
                }
                val p = if (line.node.isDir) dirPaint else namePaint
                val avail = (PAGE_W - MARGIN - metaW - 10f) - textX
                c.drawText(ellipsize(data.displayName(line), p, avail), textX, baseline, p)
                y += LINE_H
                onLine(idx)
            }

            // Fußzeile
            val fy = PAGE_H - MARGIN + 6f
            fillPaint.color = Color.rgb(226, 232, 240)
            c.drawRect(MARGIN, fy - 12f, PAGE_W - MARGIN, fy - 11.4f, fillPaint)
            c.drawText(ellipsize("${data.texts.appName} · ${data.rootName}", footerPaint, contentW * 0.7f), MARGIN, fy, footerPaint)
            val pageText = data.texts.page(pageNo, pageCount)
            c.drawText(pageText, PAGE_W - MARGIN - footerPaint.measureText(pageText), fy, footerPaint)
        }
    }

    override fun write(data: ReportData, out: OutputStream, progress: LineProgress, cancelled: () -> Boolean) {
        val layout = Layout(data)
        val doc = PdfDocument()
        try {
            for (pageNo in 1..layout.pageCount) {
                checkCancel(cancelled)
                val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNo).create())
                layout.drawPage(page.canvas, pageNo) { idx -> if (idx and 127 == 0) progress(idx) }
                doc.finishPage(page)
            }
            checkCancel(cancelled)
            doc.writeTo(out)
            out.flush()
        } finally {
            doc.close()
        }
        progress(data.lines.size)
    }

    private val tmpPath = Path()
    private val tmpRect = RectF()


    private fun drawFolder(c: Canvas, p: Paint, x: Float, mid: Float) {
        p.color = colorFolderDark
        tmpPath.reset()
        tmpPath.moveTo(x, mid - 3.5f)
        tmpPath.lineTo(x + 3.2f, mid - 3.5f)
        tmpPath.lineTo(x + 4.2f, mid - 2.5f)
        tmpPath.lineTo(x + 9f, mid - 2.5f)
        tmpPath.lineTo(x + 9f, mid + 3.5f)
        tmpPath.lineTo(x, mid + 3.5f)
        tmpPath.close()
        c.drawPath(tmpPath, p)
        p.color = colorFolder
        tmpRect.set(x, mid - 1.2f, x + 9f, mid + 3.5f)
        c.drawRoundRect(tmpRect, 0.8f, 0.8f, p)
    }

    private fun drawFile(c: Canvas, p: Paint, x: Float, mid: Float, color: Int) {
        p.color = color
        tmpPath.reset()
        tmpPath.moveTo(x, mid - 4f)
        tmpPath.lineTo(x + 4.5f, mid - 4f)
        tmpPath.lineTo(x + 7f, mid - 1.5f)
        tmpPath.lineTo(x + 7f, mid + 4f)
        tmpPath.lineTo(x, mid + 4f)
        tmpPath.close()
        c.drawPath(tmpPath, p)
        p.color = Color.WHITE
        c.drawRect(x + 1.3f, mid + 0.3f, x + 5.7f, mid + 0.9f, p)
        c.drawRect(x + 1.3f, mid + 1.9f, x + 5.7f, mid + 2.5f, p)
    }

    private fun ellipsize(text: String, p: Paint, maxW: Float): String {
        if (maxW <= 0f) return ""
        if (p.measureText(text) <= maxW) return text
        val ell = "…"
        var n = p.breakText(text, true, maxW - p.measureText(ell), null)
        if (n < 0) n = 0
        return text.substring(0, n) + ell
    }
}
