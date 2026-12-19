package com.example.data.remote

/**
 * Mã nguồn Google Apps Script để người dùng dán vào Google Sheet của chính mình
 * (Tiện ích mở rộng > Apps Script). Script tạo API GET/POST để lưu, xoá và đồng bộ hai chiều
 * với Room DB trên điện thoại.
 */
object GoogleSheetScriptTemplate {

  /** Mở trang tạo Google Sheet trống mới (lưu trong Google Drive của người dùng). */
  const val NEW_SHEET_URL = "https://sheets.new"

  /**
   * Link "tạo bản sao" của một Google Sheet mẫu đã có sẵn script này, dạng
   * https://docs.google.com/spreadsheets/d/<ID>/copy  (Sheet mẫu phải chia sẻ "Bất kỳ ai có link đều xem được").
   * Để trống thì nút "Tạo bản sao Sheet mẫu" sẽ ẩn và người dùng làm theo cách thủ công.
   * Lưu ý: bản sao có sẵn script nhưng KHÔNG có bản Deploy, người dùng vẫn phải Deploy một lần.
   */
  const val TEMPLATE_SHEET_COPY_URL = ""

  val APPS_SCRIPT_CODE = """
/**
 * ===================================================================
 * Quản lý chi tiêu - Google Sheet Web API (đồng bộ thời gian thực)
 * ===================================================================
 * Cài đặt (6 bước):
 * 1. Đăng nhập tài khoản Google của bạn.
 * 2. Mở https://sheets.new để tạo Google Sheet mới.
 * 3. Menu: Tiện ích mở rộng (Extensions) > Apps Script.
 * 4. Xoá nội dung Code.gs, dán TOÀN BỘ script này vào rồi bấm Lưu.
 * 5. Bấm 'Deploy' > 'New deployment':
 *    - Type: 'Web app'
 *    - Execute as: 'Me' (chính bạn)
 *    - Who has access: 'Anyone'
 * 6. Bấm 'Deploy', cấp quyền, rồi chép URL Web App (kết thúc bằng /exec)
 *    vào ứng dụng Quản lý chi tiêu.
 * Bảo mật: lần kết nối đầu tiên, script ghi nhớ "khoá bí mật" do ứng dụng tạo.
 * Từ đó mọi yêu cầu phải có đúng khoá, nên người khác biết URL cũng không
 * đọc/ghi được Sheet. Muốn đổi điện thoại: nhập khoá cũ vào ứng dụng mới.
 * Quên khoá: Apps Script > Project Settings (bánh răng) > Script Properties,
 * xoá thuộc tính APP_KEY; lần kết nối kế tiếp sẽ ghi nhớ khoá mới.
 * ===================================================================
 */

/** Trả về thông báo lỗi nếu khoá sai, null nếu hợp lệ. Lần đầu (chưa có khoá) thì ghi nhớ khoá. */
function checkKey(key) {
  if (!key) {
    return 'Thiếu khoá bí mật. Hãy cập nhật ứng dụng Quản lý chi tiêu lên bản mới nhất.';
  }
  const props = PropertiesService.getScriptProperties();
  const lock = LockService.getScriptLock();
  lock.waitLock(10000);
  try {
    const saved = props.getProperty('APP_KEY');
    if (!saved) {
      props.setProperty('APP_KEY', String(key));
      return null;
    }
    return saved === String(key)
      ? null
      : 'Sai khoá bí mật. Trong ứng dụng, mở Lưu trữ & Đồng bộ và nhập đúng khoá của Sheet này.';
  } finally {
    lock.releaseLock();
  }
}

function doGet(e) {
  try {
    const action = (e && e.parameter && e.parameter.action) || 'fetch';
    const keyError = checkKey(e && e.parameter && e.parameter.key);
    if (keyError) {
      return respondJson({ status: 'error', code: 'AUTH', message: keyError });
    }
    
    // Ping / Test connection
    if (action === 'ping' || action === 'test') {
      return respondJson({
        status: 'success',
        message: 'Kết nối Google Sheet thành công',
        spreadsheetName: SpreadsheetApp.getActiveSpreadsheet().getName(),
        timestamp: new Date().toISOString()
      });
    }

    // Fetch transactions & budgets
    const ss = SpreadsheetApp.getActiveSpreadsheet();
    const txSheet = getOrCreateSheet(ss, 'Transactions', getTransactionHeaders());
    const txData = txSheet.getDataRange().getValues();
    
    const transactions = [];
    // Bỏ qua dòng tiêu đề
    for (let i = 1; i < txData.length; i++) {
      const row = txData[i];
      if (row[0] === '' && row[2] === '') continue; // Bỏ dòng trống
      let id = Number(row[0]) || 0;
      if (id === 0) {
        // Dòng nhập tay trên Sheet chưa có ID: cấp ID cố định để lần tải sau không bị nhân bản.
        id = Date.now() * 10 + i;
        txSheet.getRange(i + 1, 1).setValue(id);
      }
      transactions.push({
        id: id,
        dateFormatted: String(row[1] || ''),
        title: String(row[2] || ''),
        amount: Number(row[3]) || 0,
        type: String(row[4] || 'EXPENSE'),
        category: String(row[5] || 'General'),
        paymentMethod: String(row[6] || 'Card'),
        note: String(row[7] || ''),
        // Cột J (index 9) là thời điểm giao dịch dạng epoch ms. Cột I chỉ là "lần đồng bộ cuối",
        // KHÔNG được dùng làm ngày giao dịch.
        timestamp: Number(row[9]) || (row[1] instanceof Date ? row[1].getTime() : 0),
        walletName: String(row[10] || ''),
        walletId: Number(row[11]) || 0,
        transferId: Number(row[12]) || 0
      });
    }

    return respondJson({
      status: 'success',
      count: transactions.length,
      transactions: transactions,
      spreadsheetName: ss.getName(),
      lastUpdated: new Date().toISOString()
    });

  } catch (error) {
    return respondJson({
      status: 'error',
      message: error.toString()
    });
  }
}

function doPost(e) {
  try {
    if (!e || !e.postData || !e.postData.contents) {
      return respondJson({ status: 'error', message: 'No payload received' });
    }

    const payload = JSON.parse(e.postData.contents);
    const keyError = checkKey(payload.key);
    if (keyError) {
      return respondJson({ status: 'error', code: 'AUTH', message: keyError });
    }
    const action = payload.action || 'STORE_TRANSACTION';
    const ss = SpreadsheetApp.getActiveSpreadsheet();

    if (action === 'STORE_TRANSACTION') {
      const tx = payload.transaction;
      if (!tx) {
        return respondJson({ status: 'error', message: 'No transaction object provided' });
      }

      const txSheet = getOrCreateSheet(ss, 'Transactions', getTransactionHeaders());
      const txData = txSheet.getDataRange().getValues();
      let rowIndex = -1;

      // Check if transaction ID already exists to update it
      for (let i = 1; i < txData.length; i++) {
        if (String(txData[i][0]) === String(tx.id)) {
          rowIndex = i + 1; // 1-based index
          break;
        }
      }

      const dateStr = tx.dateFormatted || formatDate(new Date(tx.timestamp || Date.now()));
      const rowValues = [
        tx.id,
        dateStr,
        tx.title,
        Number(tx.amount),
        tx.type,
        tx.category,
        tx.paymentMethod || 'Cash',
        tx.note || '',
        new Date().toISOString(),
        Number(tx.timestamp) || Date.now(),
        tx.walletName || '',
        Number(tx.walletId) || '',
        tx.transferId ? Number(tx.transferId) : ''
      ];

      if (rowIndex > 0) {
        // Update existing row
        txSheet.getRange(rowIndex, 1, 1, rowValues.length).setValues([rowValues]);
      } else {
        // Append new row
        txSheet.appendRow(rowValues);
      }

      return respondJson({
        status: 'success',
        message: 'Đã lưu giao dịch lên Google Sheet',
        transactionId: tx.id,
        action: rowIndex > 0 ? 'UPDATED' : 'INSERTED',
        timestamp: new Date().toISOString()
      });
    }

    if (action === 'DELETE_TRANSACTION') {
      const id = payload.id;
      const txSheet = getOrCreateSheet(ss, 'Transactions', getTransactionHeaders());
      const txData = txSheet.getDataRange().getValues();
      let deleted = false;

      for (let i = 1; i < txData.length; i++) {
        if (String(txData[i][0]) === String(id)) {
          txSheet.deleteRow(i + 1);
          deleted = true;
          break;
        }
      }

      return respondJson({
        status: 'success',
        message: deleted ? 'Đã xoá giao dịch trên Google Sheet' : 'Không tìm thấy dòng trên Sheet',
        deleted: deleted
      });
    }

    if (action === 'SYNC_ALL') {
      const transactions = payload.transactions || [];
      const txSheet = getOrCreateSheet(ss, 'Transactions', getTransactionHeaders());

      // Clear existing content below header
      const lastRow = txSheet.getLastRow();
      if (lastRow > 1) {
        txSheet.getRange(2, 1, lastRow - 1, txSheet.getLastColumn()).clearContent();
      }

      if (transactions.length > 0) {
        const rows = transactions.map(tx => [
          tx.id,
          tx.dateFormatted || formatDate(new Date(tx.timestamp || Date.now())),
          tx.title,
          Number(tx.amount),
          tx.type,
          tx.category,
          tx.paymentMethod || 'Card',
          tx.note || '',
          new Date().toISOString(),
          Number(tx.timestamp) || Date.now(),
          tx.walletName || '',
          Number(tx.walletId) || '',
          tx.transferId ? Number(tx.transferId) : ''
        ]);
        txSheet.getRange(2, 1, rows.length, rows[0].length).setValues(rows);
      }

      return respondJson({
        status: 'success',
        message: 'Đã đồng bộ ' + transactions.length + ' giao dịch lên Google Sheet',
        count: transactions.length,
        timestamp: new Date().toISOString()
      });
    }

    return respondJson({ status: 'error', message: 'Unknown action: ' + action });

  } catch (error) {
    return respondJson({ status: 'error', message: error.toString() });
  }
}

// Helper: Ensure sheet tab exists with beautiful header styling
function getOrCreateSheet(ss, sheetName, headers) {
  let sheet = ss.getSheetByName(sheetName);
  if (!sheet) {
    sheet = ss.insertSheet(sheetName);
    sheet.appendRow(headers);
    
    // Style headers
    const headerRange = sheet.getRange(1, 1, 1, headers.length);
    headerRange.setBackground('#0F9D58'); // Google Sheets green
    headerRange.setFontColor('#FFFFFF');
    headerRange.setFontWeight('bold');
    headerRange.setFontSize(11);
    sheet.setFrozenRows(1);
    
    // Auto-fit column widths
    for (let c = 1; c <= headers.length; c++) {
      sheet.setColumnWidth(c, 140);
    }
  } else if (sheet.getLastColumn() < headers.length) {
    // Sheet tạo bởi bản cũ (ít cột hơn): bổ sung tiêu đề các cột mới.
    sheet.getRange(1, 1, 1, headers.length).setValues([headers]);
  }
  return sheet;
}

function getTransactionHeaders() {
  return ['ID', 'Ngày', 'Tiêu đề', 'Số tiền', 'Loại', 'Danh mục', 'Phương thức', 'Ghi chú', 'Đồng bộ lúc', 'Timestamp', 'Ví', 'WalletId', 'TransferId'];
}

function formatDate(d) {
  return Utilities.formatDate(d, Session.getScriptTimeZone() || 'GMT', 'yyyy-MM-dd HH:mm');
}

function respondJson(obj) {
  return ContentService
    .createTextOutput(JSON.stringify(obj))
    .setMimeType(ContentService.MimeType.JSON);
}
""".trimIndent()
}
