package com.aritxonly.bdfun.presentation.update

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.aritxonly.bdfun.core.domain.update.UpdateRelease
import com.aritxonly.teakui.modal.AlertDialog
import com.aritxonly.teakui.modal.TextButton

@Composable
internal fun StartupUpdateDialog(release: UpdateRelease?, onDismiss: () -> Unit, onOpenUpdate: () -> Unit) {
    AlertDialog(
        show = release != null,
        miuixTitle = release?.let { "发现新版本 ${it.version.name}" },
        miuixSummary = "已有新版本可下载，是否查看更新日志？",
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                onOpenUpdate()
            }, miuixText = "查看更新") { Text("查看更新") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, miuixText = "稍后") { Text("稍后") }
        },
    )
}
