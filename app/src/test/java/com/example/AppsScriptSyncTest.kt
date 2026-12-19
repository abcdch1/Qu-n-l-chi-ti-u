package com.example

import com.example.data.remote.GoogleSheetScriptTemplate
import com.example.data.remote.GoogleSheetSyncManager
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * apps-script/Code.gs (để người dùng mở/copy trên máy tính) phải giống hệt mã nhúng trong app
 * (GoogleSheetScriptTemplate.APPS_SCRIPT_CODE). Sửa một bên thì phải sửa bên kia.
 */
class AppsScriptSyncTest {
  @Test
  fun codeGsMatchesEmbeddedScript() {
    // Unit test Gradle chạy với thư mục làm việc là module app/
    val file = listOf(File("../apps-script/Code.gs"), File("apps-script/Code.gs")).firstOrNull { it.exists() }
    assertTrue("Không tìm thấy apps-script/Code.gs", file != null)
    assertEquals(
      GoogleSheetScriptTemplate.APPS_SCRIPT_CODE.trim(),
      file!!.readText().trim()
    )
  }

  @Test
  fun scriptRejectsRequestsWithoutTheSecretKey() {
    val code = GoogleSheetScriptTemplate.APPS_SCRIPT_CODE
    assertTrue(code.contains("function checkKey(key)"))
    assertTrue(code.contains("checkKey(e && e.parameter && e.parameter.key)"))
    assertTrue(code.contains("checkKey(payload.key)"))
  }

  @Test
  fun generatedKeysAreReadableAndRandom() {
    val a = GoogleSheetSyncManager.generateKey()
    val b = GoogleSheetSyncManager.generateKey()
    assertTrue(a, Regex("^[A-HJ-NP-Z2-9]{4}(-[A-HJ-NP-Z2-9]{4}){4}$").matches(a))
    assertNotEquals(a, b)
  }
}
