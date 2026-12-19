package com.example

import com.example.data.remote.GoogleSheetScriptTemplate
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
}
