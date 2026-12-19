package com.example

import com.example.data.model.TransactionEntity
import com.example.data.model.TransactionType
import com.example.util.ExcelExporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

class ExcelExporterTest {

  private fun tx(title: String, amount: Double, type: TransactionType, ts: Long, note: String = "") =
    TransactionEntity(title = title, amount = amount, type = type, category = "Other",
      paymentMethod = "Cash", timestamp = ts, note = note)

  private fun unzip(bytes: ByteArray): Map<String, String> {
    val out = mutableMapOf<String, String>()
    ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
      var e = zip.nextEntry
      while (e != null) {
        out[e.name] = zip.readBytes().toString(Charsets.UTF_8)
        e = zip.nextEntry
      }
    }
    return out
  }

  @Test
  fun buildsValidWorkbookWithIncomeAndExpenseSides() {
    val start = 1_000L
    val end = 10_000L
    val data = listOf(
      tx("Lương", 20_000_000.0, TransactionType.INCOME, 2_000L, "Tháng 12"),
      tx("Ăn & uống <tối>", 150_000.0, TransactionType.EXPENSE, 3_000L),
      tx("Chợ", 50_000.0, TransactionType.EXPENSE, 4_000L),
      tx("Ngoài khoảng", 999.0, TransactionType.EXPENSE, 20_000L)
    )

    val files = unzip(ExcelExporter.buildThuChiWorkbook(data, start, end))
    listOf(
      "[Content_Types].xml", "_rels/.rels", "xl/workbook.xml",
      "xl/_rels/workbook.xml.rels", "xl/styles.xml", "xl/worksheets/sheet1.xml"
    ).forEach { assertTrue("thiếu $it", files.containsKey(it)) }

    // Mọi phần đều là XML hợp lệ
    val factory = DocumentBuilderFactory.newInstance()
    files.values.forEach { factory.newDocumentBuilder().parse(ByteArrayInputStream(it.toByteArray())) }

    val sheet = files.getValue("xl/worksheets/sheet1.xml")
    assertTrue(sheet.contains(">THU<") && sheet.contains(">CHI<"))
    assertTrue(sheet.contains("Nội dung thu") && sheet.contains("Nội dung chi"))
    assertTrue(sheet.contains("Ăn &amp; uống &lt;tối&gt;"))
    assertFalse("giao dịch ngoài khoảng không được xuất", sheet.contains("Ngoài khoảng"))
    // 1 khoản thu, 2 khoản chi -> 2 dòng dữ liệu (6,7), dòng tổng 8
    assertTrue(sheet.contains("<f>SUM(C6:C7)</f><v>20000000</v>"))
    assertTrue(sheet.contains("<f>SUM(H6:H7)</f><v>200000</v>"))
    assertTrue(sheet.contains("<f>C8-H8</f><v>19800000</v>"))
  }

  @Test
  fun emptyRangeStillProducesValidSheet() {
    val files = unzip(ExcelExporter.buildThuChiWorkbook(emptyList(), 0L, 1L))
    val sheet = files.getValue("xl/worksheets/sheet1.xml")
    DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(ByteArrayInputStream(sheet.toByteArray()))
    assertTrue(sheet.contains("<f>SUM(C6:C6)</f><v>0</v>"))
  }

  @Test
  fun writesOpeningAndClosingBalanceWhenGiven() {
    val data = listOf(
      tx("Lương", 10_000_000.0, TransactionType.INCOME, 2_000L),
      tx("Chợ", 3_000_000.0, TransactionType.EXPENSE, 3_000L)
    )
    val sheet = unzip(ExcelExporter.buildThuChiWorkbook(data, 1_000L, 10_000L, openingBalance = 5_000_000.0))
      .getValue("xl/worksheets/sheet1.xml")
    DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(ByteArrayInputStream(sheet.toByteArray()))
    // 1 dòng dữ liệu (6), tổng ở 7; đầu kỳ 9, chênh lệch 10, cuối kỳ 11 = 5tr + 10tr − 3tr
    assertTrue(sheet.contains("SỐ DƯ ĐẦU KỲ") && sheet.contains("SỐ DƯ CUỐI KỲ"))
    assertTrue(sheet.contains("""<c r="C9" s="12"><v>5000000</v></c>"""))
    assertTrue(sheet.contains("<f>C7-H7</f><v>7000000</v>"))
    assertTrue(sheet.contains("<f>C9+C10</f><v>12000000</v>"))
  }

  @Test
  fun escapesXmlAndDropsControlChars() {
    assertEquals("a&amp;b&lt;c&gt;&quot;d", ExcelExporter.escapeXml("a&b<c>\"d\u0001"))
  }
}
