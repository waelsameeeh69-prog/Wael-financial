package com.example.expensetracker

import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

// Writes a small real .xlsx workbook. Numbers stay numbers, so Excel can sum them.
object XlsxWriter {
    class Sheet(val name: String, val widths: List<Int>, val rows: List<List<Any>>)

    private const val HEAD = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"
    private const val MAIN = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
    private const val REL = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
    private const val PKG = "http://schemas.openxmlformats.org/package/2006"
    private const val TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml"

    fun write(out: OutputStream, sheets: List<Sheet>, rtl: Boolean) {
        ZipOutputStream(out).use { zip ->
            fun part(path: String, xml: String) {
                zip.putNextEntry(ZipEntry(path))
                zip.write((HEAD + xml).toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            val ids = sheets.indices.map { it + 1 }
            part("[Content_Types].xml", "<Types xmlns=\"$PKG/content-types\">" +
                "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
                "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
                "<Override PartName=\"/xl/workbook.xml\" ContentType=\"$TYPE.sheet.main+xml\"/>" +
                "<Override PartName=\"/xl/styles.xml\" ContentType=\"$TYPE.styles+xml\"/>" +
                ids.joinToString("") { "<Override PartName=\"/xl/worksheets/sheet$it.xml\" ContentType=\"$TYPE.worksheet+xml\"/>" } +
                "</Types>")
            part("_rels/.rels", "<Relationships xmlns=\"$PKG/relationships\">" +
                "<Relationship Id=\"rId1\" Type=\"$REL/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>")
            part("xl/workbook.xml", "<workbook xmlns=\"$MAIN\" xmlns:r=\"$REL\"><sheets>" +
                ids.joinToString("") { "<sheet name=\"${esc(sheets[it - 1].name)}\" sheetId=\"$it\" r:id=\"rId$it\"/>" } +
                "</sheets></workbook>")
            part("xl/_rels/workbook.xml.rels", "<Relationships xmlns=\"$PKG/relationships\">" +
                ids.joinToString("") { "<Relationship Id=\"rId$it\" Type=\"$REL/worksheet\" Target=\"worksheets/sheet$it.xml\"/>" } +
                "<Relationship Id=\"rId${ids.size + 1}\" Type=\"$REL/styles\" Target=\"styles.xml\"/></Relationships>")
            part("xl/styles.xml", "<styleSheet xmlns=\"$MAIN\"><fonts count=\"2\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font>" +
                "<font><b/><sz val=\"11\"/><name val=\"Calibri\"/></font></fonts>" +
                "<fills count=\"2\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill patternType=\"gray125\"/></fill></fills>" +
                "<borders count=\"1\"><border/></borders><cellStyleXfs count=\"1\"><xf/></cellStyleXfs>" +
                "<cellXfs count=\"3\"><xf xfId=\"0\"/><xf fontId=\"1\" xfId=\"0\" applyFont=\"1\"/>" +
                "<xf numFmtId=\"4\" xfId=\"0\" applyNumberFormat=\"1\"/></cellXfs></styleSheet>")
            sheets.forEachIndexed { i, s -> part("xl/worksheets/sheet${i + 1}.xml", sheetXml(s, rtl)) }
        }
    }

    private fun sheetXml(s: Sheet, rtl: Boolean): String {
        val sb = StringBuilder("<worksheet xmlns=\"$MAIN\"><sheetViews><sheetView workbookViewId=\"0\"")
        if (rtl) sb.append(" rightToLeft=\"1\"")
        sb.append("><pane ySplit=\"1\" topLeftCell=\"A2\" activePane=\"bottomLeft\" state=\"frozen\"/></sheetView></sheetViews><cols>")
        s.widths.forEachIndexed { i, w -> sb.append("<col min=\"${i + 1}\" max=\"${i + 1}\" width=\"$w\" customWidth=\"1\"/>") }
        sb.append("</cols><sheetData>")
        s.rows.forEachIndexed { r, row ->
            sb.append("<row r=\"${r + 1}\">")
            row.forEachIndexed { c, v ->
                val ref = "${'A' + c}${r + 1}"
                if (v is Number) sb.append("<c r=\"$ref\" s=\"2\"><v>$v</v></c>")
                else sb.append("<c r=\"$ref\" s=\"${if (r == 0) 1 else 0}\" t=\"inlineStr\"><is><t xml:space=\"preserve\">${esc(v.toString())}</t></is></c>")
            }
            sb.append("</row>")
        }
        return sb.append("</sheetData></worksheet>").toString()
    }

    private fun esc(t: String) = t.filter { it >= ' ' || it == '\n' || it == '\t' }
        .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
}
