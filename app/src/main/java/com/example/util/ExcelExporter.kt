package com.example.util

import com.example.data.model.TransactionEntity
import com.example.data.model.TransactionType
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.roundToLong

/**
 * Xuất báo cáo THU / CHI ra file Excel (.xlsx) mà không cần thư viện ngoài (Apache POI quá nặng cho Android).
 * File .xlsx thực chất là một file zip chứa các file XML theo chuẩn Office Open XML.
 *
 * Bố cục sheet "Thu chi":
 *   Dòng 1: BÁO CÁO THU CHI
 *   Dòng 2: Từ ngày ... đến ngày ...
 *   Dòng 4: [        THU (A:D)        ]   [        CHI (F:I)        ]
 *   Dòng 5:  STT | Nội dung thu | Số tiền | Ghi chú     STT | Nội dung chi | Số tiền | Ghi chú
 *   Dòng 6+: dữ liệu, sắp theo thời gian tăng dần, hai bên độc lập
 *   Tiếp theo: dòng Tổng thu / Tổng chi (công thức SUM), rồi phần kết dư:
 *     Số dư đầu kỳ | Chênh lệch (Thu - Chi) | Số dư cuối kỳ = đầu kỳ + thu − chi
 */
object ExcelExporter {

  const val MIME_TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

  private const val FIRST_DATA_ROW = 6

  // Chỉ số style trong styles.xml (cellXfs)
  private const val S_TITLE = 1
  private const val S_SUBTITLE = 2
  private const val S_GROUP_THU = 3
  private const val S_GROUP_CHI = 4
  private const val S_HEADER = 5
  private const val S_TEXT = 6
  private const val S_CENTER = 7
  private const val S_MONEY = 8
  private const val S_TOTAL_LABEL = 9
  private const val S_TOTAL_MONEY = 10
  private const val S_SUMMARY_LABEL = 11
  private const val S_SUMMARY_MONEY = 12

  /** Tên file gợi ý, ví dụ "ThuChi_01-12-2026_den_31-12-2026.xlsx" */
  fun suggestFileName(startMillis: Long, endMillis: Long): String =
    "ThuChi_${DateUtils.formatDate(startMillis).replace('/', '-')}_den_${DateUtils.formatDate(endMillis).replace('/', '-')}.xlsx"

  /**
   * Tạo nội dung file .xlsx cho các giao dịch nằm trong [startMillis]..[endMillis] (tính cả hai đầu).
   */
  fun buildThuChiWorkbook(
    transactions: List<TransactionEntity>,
    startMillis: Long,
    endMillis: Long,
    /** Ghi thêm vào dòng phụ đề, vd "Ví: Tiền mặt" hoặc "Tất cả ví". null = không ghi. */
    walletLabel: String? = null,
    /** Khác null: nội dung ghi kèm tên ví, vd "Lương tháng (Tài khoản ngân hàng)". */
    walletNameOf: ((TransactionEntity) -> String)? = null,
    /** Số dư đầu kỳ (trước [startMillis]). Khác null thì ghi thêm Số dư đầu kỳ / Số dư cuối kỳ. */
    openingBalance: Double? = null
  ): ByteArray {
    val inRange = transactions
      .filter { it.timestamp in startMillis..endMillis }
      .sortedBy { it.timestamp }
    val income = inRange.filter { it.type == TransactionType.INCOME }
    val expense = inRange.filter { it.type == TransactionType.EXPENSE }

    val sheet = buildSheetXml(income, expense, startMillis, endMillis, walletLabel, walletNameOf, openingBalance)

    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { zip ->
      fun put(name: String, content: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
      }
      put("[Content_Types].xml", CONTENT_TYPES)
      put("_rels/.rels", ROOT_RELS)
      put("xl/workbook.xml", WORKBOOK)
      put("xl/_rels/workbook.xml.rels", WORKBOOK_RELS)
      put("xl/styles.xml", STYLES)
      put("xl/worksheets/sheet1.xml", sheet)
    }
    return out.toByteArray()
  }

  // ---------------------------------------------------------------------------

  private fun buildSheetXml(
    income: List<TransactionEntity>,
    expense: List<TransactionEntity>,
    startMillis: Long,
    endMillis: Long,
    walletLabel: String?,
    walletNameOf: ((TransactionEntity) -> String)?,
    openingBalance: Double?
  ): String {
    val rows = StringBuilder()
    val merges = mutableListOf("A1:I1", "A2:I2", "A4:D4", "F4:I4")

    rows.row(1, 26.0) { textCell("A1", "BÁO CÁO THU CHI", S_TITLE) }
    rows.row(2) {
      val range = "Từ ngày ${DateUtils.formatDate(startMillis)} đến ngày ${DateUtils.formatDate(endMillis)}"
      textCell("A2", if (walletLabel != null) "$range • $walletLabel" else range, S_SUBTITLE)
    }
    rows.row(4, 22.0) {
      textCell("A4", "THU", S_GROUP_THU) + emptyCells(listOf("B4", "C4", "D4"), S_GROUP_THU) +
        textCell("F4", "CHI", S_GROUP_CHI) + emptyCells(listOf("G4", "H4", "I4"), S_GROUP_CHI)
    }
    rows.row(5, 20.0) {
      textCell("A5", "STT", S_HEADER) + textCell("B5", "Nội dung thu", S_HEADER) +
        textCell("C5", "Số tiền (₫)", S_HEADER) + textCell("D5", "Ghi chú", S_HEADER) +
        textCell("F5", "STT", S_HEADER) + textCell("G5", "Nội dung chi", S_HEADER) +
        textCell("H5", "Số tiền (₫)", S_HEADER) + textCell("I5", "Ghi chú", S_HEADER)
    }

    val dataRows = maxOf(income.size, expense.size, 1)
    for (i in 0 until dataRows) {
      val r = FIRST_DATA_ROW + i
      rows.row(r) {
        side(income.getOrNull(i), i, r, listOf("A", "B", "C", "D"), walletNameOf) +
          side(expense.getOrNull(i), i, r, listOf("F", "G", "H", "I"), walletNameOf)
      }
    }

    val lastDataRow = FIRST_DATA_ROW + dataRows - 1
    val totalRow = lastDataRow + 1
    val totalIncome = income.sumOf { it.amount.roundToLong() }
    val totalExpense = expense.sumOf { it.amount.roundToLong() }
    merges += "A$totalRow:B$totalRow"
    merges += "F$totalRow:G$totalRow"
    rows.row(totalRow, 20.0) {
      textCell("A$totalRow", "TỔNG THU", S_TOTAL_LABEL) + emptyCells(listOf("B$totalRow"), S_TOTAL_LABEL) +
        formulaCell("C$totalRow", "SUM(C$FIRST_DATA_ROW:C$lastDataRow)", totalIncome, S_TOTAL_MONEY) +
        emptyCells(listOf("D$totalRow"), S_TOTAL_LABEL) +
        textCell("F$totalRow", "TỔNG CHI", S_TOTAL_LABEL) + emptyCells(listOf("G$totalRow"), S_TOTAL_LABEL) +
        formulaCell("H$totalRow", "SUM(H$FIRST_DATA_ROW:H$lastDataRow)", totalExpense, S_TOTAL_MONEY) +
        emptyCells(listOf("I$totalRow"), S_TOTAL_LABEL)
    }

    var summaryRow = totalRow + 2
    fun summary(label: String, moneyCell: (String) -> String, highlight: Boolean = false) {
      val r = summaryRow++
      merges += "A$r:B$r"
      val labelStyle = if (highlight) S_TOTAL_LABEL else S_SUMMARY_LABEL
      rows.row(r, 20.0) {
        textCell("A$r", label, labelStyle) + emptyCells(listOf("B$r"), labelStyle) + moneyCell("C$r")
      }
    }

    val diff = totalIncome - totalExpense
    if (openingBalance == null) {
      summary("CHÊNH LỆCH (THU - CHI)", { ref -> formulaCell(ref, "C$totalRow-H$totalRow", diff, S_SUMMARY_MONEY) })
    } else {
      val opening = openingBalance.roundToLong()
      val openingRow = summaryRow
      summary("SỐ DƯ ĐẦU KỲ", { ref -> numberCell(ref, opening, S_SUMMARY_MONEY) })
      val diffRow = summaryRow
      summary("CHÊNH LỆCH (THU - CHI)", { ref -> formulaCell(ref, "C$totalRow-H$totalRow", diff, S_SUMMARY_MONEY) })
      summary(
        "SỐ DƯ CUỐI KỲ (KẾT DƯ)",
        { ref -> formulaCell(ref, "C$openingRow+C$diffRow", opening + diff, S_TOTAL_MONEY) },
        highlight = true
      )
    }

    val generatedRow = summaryRow
    merges += "A$generatedRow:D$generatedRow"
    rows.row(generatedRow) {
      textCell(
        "A$generatedRow",
        "Xuất từ ứng dụng Quản lý chi tiêu lúc ${DateUtils.formatDateTime(System.currentTimeMillis())}",
        S_SUBTITLE
      )
    }

    return buildString {
      append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
      append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" """)
      append("""xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""")
      append("""<sheetPr><pageSetUpPr fitToPage="1"/></sheetPr>""")
      append("""<dimension ref="A1:I$generatedRow"/>""")
      append("""<sheetViews><sheetView workbookViewId="0">""")
      append("""<pane ySplit="5" topLeftCell="A6" activePane="bottomLeft" state="frozen"/>""")
      append("""</sheetView></sheetViews>""")
      append("""<sheetFormatPr defaultRowHeight="15"/>""")
      append("<cols>")
      listOf(6.0, 34.0, 16.0, 30.0, 3.0, 6.0, 34.0, 16.0, 30.0).forEachIndexed { idx, width ->
        append("""<col min="${idx + 1}" max="${idx + 1}" width="$width" customWidth="1"/>""")
      }
      append("</cols>")
      append("<sheetData>").append(rows).append("</sheetData>")
      append("""<mergeCells count="${merges.size}">""")
      merges.forEach { append("""<mergeCell ref="$it"/>""") }
      append("</mergeCells>")
      append("""<pageMargins left="0.4" right="0.4" top="0.5" bottom="0.5" header="0.3" footer="0.3"/>""")
      append("""<pageSetup paperSize="9" orientation="landscape" fitToWidth="1" fitToHeight="0"/>""")
      append("</worksheet>")
    }
  }

  /** Bốn ô (STT, Nội dung, Số tiền, Ghi chú) của một bên THU hoặc CHI. Hết dữ liệu thì để ô trống có viền. */
  private fun side(
    tx: TransactionEntity?,
    index: Int,
    row: Int,
    cols: List<String>,
    walletNameOf: ((TransactionEntity) -> String)?
  ): String {
    val (cStt, cContent, cAmount, cNote) = cols
    if (tx == null) {
      return emptyCells(listOf("$cStt$row", "$cContent$row"), S_TEXT) +
        emptyCells(listOf("$cAmount$row"), S_MONEY) + emptyCells(listOf("$cNote$row"), S_TEXT)
    }
    return numberCell("$cStt$row", (index + 1).toLong(), S_CENTER) +
      textCell("$cContent$row", if (walletNameOf != null) "${tx.title} (${walletNameOf(tx)})" else tx.title, S_TEXT) +
      numberCell("$cAmount$row", tx.amount.roundToLong(), S_MONEY) +
      textCell("$cNote$row", tx.note, S_TEXT)
  }

  private inline fun StringBuilder.row(index: Int, height: Double? = null, cells: () -> String) {
    append("""<row r="$index"""")
    if (height != null) append(""" ht="$height" customHeight="1"""")
    append(">").append(cells()).append("</row>")
  }

  private fun textCell(ref: String, value: String, style: Int): String =
    if (value.isEmpty()) {
      """<c r="$ref" s="$style"/>"""
    } else {
      """<c r="$ref" s="$style" t="inlineStr"><is><t xml:space="preserve">${escapeXml(value)}</t></is></c>"""
    }

  private fun numberCell(ref: String, value: Long, style: Int): String =
    """<c r="$ref" s="$style"><v>$value</v></c>"""

  private fun formulaCell(ref: String, formula: String, cachedValue: Long, style: Int): String =
    """<c r="$ref" s="$style"><f>$formula</f><v>$cachedValue</v></c>"""

  private fun emptyCells(refs: List<String>, style: Int): String =
    refs.joinToString("") { """<c r="$it" s="$style"/>""" }

  /** Escape ký tự đặc biệt XML và bỏ ký tự điều khiển không hợp lệ trong XML 1.0. */
  internal fun escapeXml(text: String): String = buildString(text.length) {
    for (ch in text) {
      when {
        ch == '&' -> append("&amp;")
        ch == '<' -> append("&lt;")
        ch == '>' -> append("&gt;")
        ch == '"' -> append("&quot;")
        ch == '\t' || ch == '\n' || ch == '\r' -> append(ch)
        ch < ' ' -> Unit
        else -> append(ch)
      }
    }
  }

  // ---------------------------------------------------------------------------
  // Các phần cố định của file .xlsx

  private const val CONTENT_TYPES =
    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
      """<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""" +
      """<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""" +
      """<Default Extension="xml" ContentType="application/xml"/>""" +
      """<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""" +
      """<Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""" +
      """<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""" +
      """</Types>"""

  private const val ROOT_RELS =
    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
      """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
      """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>""" +
      """</Relationships>"""

  private const val WORKBOOK =
    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
      """<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" """ +
      """xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""" +
      """<sheets><sheet name="Thu chi" sheetId="1" r:id="rId1"/></sheets>""" +
      """<calcPr calcId="0" fullCalcOnLoad="1"/>""" +
      """</workbook>"""

  private const val WORKBOOK_RELS =
    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
      """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
      """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>""" +
      """<Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""" +
      """</Relationships>"""

  /**
   * fonts: 0 thường, 1 đậm, 2 đậm 16, 3 nghiêng xám, 4 đậm trắng
   * fills: 0 none, 1 gray125 (bắt buộc), 2 xanh lá (THU), 3 đỏ (CHI), 4 xám nhạt (tiêu đề cột), 5 vàng nhạt (tổng)
   * borders: 0 none, 1 viền mảnh 4 cạnh
   * numFmt 164: #,##0 (1.250.000 theo cài đặt vùng của Excel)
   */
  private const val STYLES =
    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
      """<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""" +
      """<numFmts count="1"><numFmt numFmtId="164" formatCode="#,##0"/></numFmts>""" +
      """<fonts count="5">""" +
      """<font><sz val="11"/><name val="Arial"/></font>""" +
      """<font><b/><sz val="11"/><name val="Arial"/></font>""" +
      """<font><b/><sz val="16"/><name val="Arial"/></font>""" +
      """<font><i/><sz val="10"/><color rgb="FF666666"/><name val="Arial"/></font>""" +
      """<font><b/><sz val="12"/><color rgb="FFFFFFFF"/><name val="Arial"/></font>""" +
      """</fonts>""" +
      """<fills count="6">""" +
      """<fill><patternFill patternType="none"/></fill>""" +
      """<fill><patternFill patternType="gray125"/></fill>""" +
      """<fill><patternFill patternType="solid"><fgColor rgb="FF2E7D32"/><bgColor indexed="64"/></patternFill></fill>""" +
      """<fill><patternFill patternType="solid"><fgColor rgb="FFC62828"/><bgColor indexed="64"/></patternFill></fill>""" +
      """<fill><patternFill patternType="solid"><fgColor rgb="FFEEEEEE"/><bgColor indexed="64"/></patternFill></fill>""" +
      """<fill><patternFill patternType="solid"><fgColor rgb="FFFFF8E1"/><bgColor indexed="64"/></patternFill></fill>""" +
      """</fills>""" +
      """<borders count="2">""" +
      """<border><left/><right/><top/><bottom/><diagonal/></border>""" +
      """<border><left style="thin"><color rgb="FF999999"/></left><right style="thin"><color rgb="FF999999"/></right>""" +
      """<top style="thin"><color rgb="FF999999"/></top><bottom style="thin"><color rgb="FF999999"/></bottom><diagonal/></border>""" +
      """</borders>""" +
      """<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>""" +
      """<cellXfs count="13">""" +
      // 0 mặc định
      """<xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>""" +
      // 1 tiêu đề lớn
      """<xf numFmtId="0" fontId="2" fillId="0" borderId="0" xfId="0" applyFont="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>""" +
      // 2 dòng phụ (ngày, ghi chú cuối)
      """<xf numFmtId="0" fontId="3" fillId="0" borderId="0" xfId="0" applyFont="1" applyAlignment="1"><alignment horizontal="center"/></xf>""" +
      // 3 nhóm THU
      """<xf numFmtId="0" fontId="4" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>""" +
      // 4 nhóm CHI
      """<xf numFmtId="0" fontId="4" fillId="3" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>""" +
      // 5 tiêu đề cột
      """<xf numFmtId="0" fontId="1" fillId="4" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1"/></xf>""" +
      // 6 ô chữ
      """<xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1" applyAlignment="1"><alignment vertical="top" wrapText="1"/></xf>""" +
      // 7 ô STT
      """<xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="top"/></xf>""" +
      // 8 ô tiền
      """<xf numFmtId="164" fontId="0" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyBorder="1" applyAlignment="1"><alignment vertical="top"/></xf>""" +
      // 9 nhãn dòng tổng
      """<xf numFmtId="0" fontId="1" fillId="5" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>""" +
      // 10 tiền dòng tổng
      """<xf numFmtId="164" fontId="1" fillId="5" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment vertical="center"/></xf>""" +
      // 11 nhãn chênh lệch
      """<xf numFmtId="0" fontId="1" fillId="0" borderId="1" xfId="0" applyFont="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>""" +
      // 12 tiền chênh lệch
      """<xf numFmtId="164" fontId="1" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyBorder="1" applyAlignment="1"><alignment vertical="center"/></xf>""" +
      """</cellXfs>""" +
      """<cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles>""" +
      """</styleSheet>"""
}
