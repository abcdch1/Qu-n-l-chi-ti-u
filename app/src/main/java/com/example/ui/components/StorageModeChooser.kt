package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.remote.StorageMode

private val DriveGreen = Color(0xFF0F9D58)

/** Hai lựa chọn nơi lưu dữ liệu, dạng thẻ chọn một. */
@Composable
fun StorageModeOptions(
  selected: StorageMode?,
  onSelect: (StorageMode) -> Unit,
  modifier: Modifier = Modifier
) {
  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
    StorageModeCard(
      number = "1",
      icon = Icons.Default.PhoneAndroid,
      title = "Chỉ lưu trên máy",
      points = listOf(
        "Không cần mạng, không cần tài khoản",
        "Riêng tư: dữ liệu không rời khỏi điện thoại",
        "Gỡ app hoặc đổi máy sẽ MẤT dữ liệu"
      ),
      isSelected = selected == StorageMode.LOCAL,
      accent = MaterialTheme.colorScheme.primary,
      onClick = { onSelect(StorageMode.LOCAL) },
      modifier = Modifier.testTag("storage_mode_local")
    )
    StorageModeCard(
      number = "2",
      icon = Icons.Default.CloudSync,
      title = "Lưu trên máy + Google Drive",
      points = listOf(
        "Mỗi giao dịch tự động ghi vào Google Sheet trong Drive của bạn",
        "Sao lưu an toàn, xem và lọc trên máy tính",
        "Cài đặt một lần, khoảng 5 phút (có hướng dẫn)"
      ),
      isSelected = selected == StorageMode.GOOGLE_SHEET,
      accent = DriveGreen,
      onClick = { onSelect(StorageMode.GOOGLE_SHEET) },
      modifier = Modifier.testTag("storage_mode_google")
    )
  }
}

@Composable
private fun StorageModeCard(
  number: String,
  icon: ImageVector,
  title: String,
  points: List<String>,
  isSelected: Boolean,
  accent: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = if (isSelected) accent.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface,
    border = BorderStroke(
      width = if (isSelected) 2.dp else 1.dp,
      color = if (isSelected) accent else MaterialTheme.colorScheme.outlineVariant
    ),
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(14.dp))
      .clickable(onClick = onClick)
  ) {
    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
      Box(
        modifier = Modifier
          .size(36.dp)
          .clip(CircleShape)
          .background(accent.copy(alpha = 0.12f)),
        contentAlignment = Alignment.Center
      ) {
        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
      }
      Spacer(modifier = Modifier.width(10.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "$number. $title",
          fontWeight = FontWeight.Bold,
          style = MaterialTheme.typography.bodyMedium
        )
        points.forEach { point ->
          Text(
            text = "• $point",
            fontSize = 12.sp,
            lineHeight = 16.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
      }
      RadioButton(selected = isSelected, onClick = onClick)
    }
  }
}

/**
 * Hộp thoại hỏi nơi lưu dữ liệu ở lần mở app đầu tiên. Không đóng được bằng cách chạm ra ngoài:
 * người dùng phải chọn (có thể đổi lại sau trong mục Lưu trữ & Đồng bộ).
 */
@Composable
fun StorageModeDialog(onConfirm: (StorageMode) -> Unit) {
  var selected by remember { mutableStateOf<StorageMode?>(null) }

  AlertDialog(
    onDismissRequest = { /* bắt buộc chọn */ },
    title = { Text("Bạn muốn lưu dữ liệu ở đâu?") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        StorageModeOptions(selected = selected, onSelect = { selected = it })
        Text(
          text = "Bạn có thể đổi lựa chọn này bất cứ lúc nào trong mục Lưu trữ & Đồng bộ.",
          fontSize = 12.sp,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { selected?.let(onConfirm) },
        enabled = selected != null,
        modifier = Modifier.testTag("btn_confirm_storage_mode")
      ) {
        Text(
          when (selected) {
            StorageMode.GOOGLE_SHEET -> "Tiếp tục: xem hướng dẫn"
            else -> "Bắt đầu"
          }
        )
      }
    }
  )
}
