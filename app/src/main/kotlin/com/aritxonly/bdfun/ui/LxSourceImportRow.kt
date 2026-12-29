package com.aritxonly.bdfun.ui

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.account.LxImportResult
import com.aritxonly.bdfun.account.LxSourceManager
import com.aritxonly.bdfun.account.LxSourceState
import com.aritxonly.bdfun.account.LxSourceSummary
import com.aritxonly.bdfun.account.MusicPlayback
import com.aritxonly.bdfun.core.model.settings.Setting
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.material.TeakSlotButton
import com.aritxonly.teakui.modal.TeakOverlaySheet
import com.aritxonly.teakui.settings.TeakSettingsActionRow
import com.aritxonly.teakui.settings.TeakSettingsSwitchRow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.LocalContentColor
import top.yukonga.miuix.kmp.theme.MiuixTheme

private const val MAX_IMPORT_CHARS = 4 * 1024 * 1024

@Composable
internal fun LxSourceSwitchRow(entry: Setting) {
    val context = LocalContext.current
    val enabled by LxSourceManager.enabled.collectAsState()
    LaunchedEffect(Unit) { LxSourceManager.ensureLoaded(context) }
    TeakSettingsSwitchRow(
        title = entry.title,
        description = entry.subtitle.orEmpty(),
        checked = enabled,
        onCheckedChange = {
            LxSourceManager.setEnabled(context.applicationContext, it)
            MusicPlayback.onSourceRoutingChanged(context.applicationContext)
        },
    )
}

@Composable
internal fun LxSourceImportRow(entry: Setting) {
    val context = LocalContext.current
    val state by LxSourceManager.state.collectAsState()
    val scope = rememberCoroutineScope()
    var showSheet by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var urlDraft by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { LxSourceManager.ensureLoaded(context) }

    fun finish(result: LxImportResult) {
        busy = false
        when (result) {
            is LxImportResult.Success -> {
                message = null
                showSheet = false
                context.showToast("音源已初始化：${result.name}")
            }
            is LxImportResult.Failure -> {
                message = result.message
                context.showToast(result.message)
            }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data
        if (result.resultCode != Activity.RESULT_OK || uri == null || busy) return@rememberLauncherForActivityResult
        busy = true
        message = null
        scope.launch { finish(importLocalFile(context, uri)) }
    }
    val activate: (String) -> Unit = { id ->
        if (!busy) {
            busy = true
            message = null
            scope.launch { finish(activateSource(context, id)) }
        }
    }
    val retry: () -> Unit = {
        if (!busy) {
            busy = true
            message = null
            scope.launch { finish(retryInitialize(context)) }
        }
    }
    val remove: (String) -> Unit = { id ->
        if (!busy) {
            message = null
            val wasActive = LxSourceManager.state.value.activeId == id
            if (LxSourceManager.deleteSource(context, id)) {
                if (wasActive) MusicPlayback.onSourceRoutingChanged(context.applicationContext)
                context.showToast("已删除音源")
            }
        }
    }

    TeakSettingsActionRow(
        title = entry.title,
        trailing = lxSourceTrailing(state),
        onClick = { message = null; showSheet = true },
    )
    LxSourceImportSheet(
        visible = showSheet,
        busy = busy,
        status = lxSourceStatusText(state),
        error = message ?: state.error?.let { "初始化失败：$it" },
        canRetry = message == null && state.hasScript && state.error != null,
        history = state.history,
        activeId = state.activeId,
        url = urlDraft,
        onUrlChange = { urlDraft = it.take(2048) },
        onDismiss = { if (!busy) showSheet = false },
        onPickLocal = {
            runCatching { picker.launch(documentPickerIntent(context)) }
                .onFailure { message = "无法打开文件选择器：${it.message ?: "未知错误"}" }
        },
        onRetry = retry,
        onActivate = activate,
        onDelete = remove,
        onImportOnline = {
            if (!busy && urlDraft.isNotBlank()) {
                busy = true
                message = null
                scope.launch { finish(importOnlineSource(context, urlDraft)) }
            }
        },
    )
}

@Composable
private fun LxSourceImportSheet(
    visible: Boolean,
    busy: Boolean,
    status: String,
    error: String?,
    canRetry: Boolean,
    history: List<LxSourceSummary>,
    activeId: String,
    url: String,
    onUrlChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onPickLocal: () -> Unit,
    onRetry: () -> Unit,
    onActivate: (String) -> Unit,
    onDelete: (String) -> Unit,
    onImportOnline: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    TeakOverlaySheet(visible = visible, title = "落雪音源", onDismiss = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp)
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(status, color = colors.onBackground, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            if (!error.isNullOrBlank()) Text(error, color = colors.error, fontSize = 13.sp)
            if (canRetry) {
                TeakSlotButton(onClick = onRetry, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Text(if (busy) "处理中…" else "重试初始化", fontSize = 15.sp)
                }
            }
            LxSourceHistorySection(history, activeId, !busy, onActivate, onDelete)
            TeakSlotButton(onClick = onPickLocal, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                AppGlyph(teakIcons.Download, tint = LocalContentColor.current, size = 17.dp)
                Spacer(Modifier.width(6.dp))
                Text(if (busy) "处理中…" else "从本地文件导入", fontSize = 15.sp)
            }
            LxOnlineImportSection(url, busy, onUrlChange, onImportOnline)
        }
    }
}

@Composable
private fun LxSourceHistorySection(
    history: List<LxSourceSummary>,
    activeId: String,
    enabled: Boolean,
    onActivate: (String) -> Unit,
    onDelete: (String) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    Text("已导入音源", color = colors.onBackground, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    if (history.isEmpty()) {
        Text("暂无导入记录，导入后的音源会显示在这里", color = colors.onSurfaceVariantSummary, fontSize = 13.sp)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        history.forEach { item ->
            key(item.id) {
                LxSourceHistoryRow(item, item.id == activeId, enabled, onActivate, onDelete)
            }
        }
    }
}

@Composable
private fun LxSourceHistoryRow(
    item: LxSourceSummary,
    active: Boolean,
    enabled: Boolean,
    onActivate: (String) -> Unit,
    onDelete: (String) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val background = if (active) colors.primary.copy(alpha = 0.12f) else colors.surfaceContainerHigh
    val detail = lxHistoryDetail(item)
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(background)
            .clickable(enabled = enabled) { onActivate(item.id) }
            .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(item.name, color = colors.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (active) Text("当前", color = colors.primary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }
            if (detail.isNotBlank()) {
                Text(detail, color = colors.onSurfaceVariantSummary, fontSize = 12.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Box(
            modifier = Modifier.size(40.dp)
                .semantics { contentDescription = "删除音源" }
                .clickable(enabled = enabled) { onDelete(item.id) },
            contentAlignment = Alignment.Center,
        ) {
            AppGlyph(teakIcons.Delete, tint = colors.error, size = 18.dp)
        }
    }
}

@Composable
private fun LxOnlineImportSection(
    url: String,
    busy: Boolean,
    onUrlChange: (String) -> Unit,
    onImportOnline: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    Text("在线链接", color = colors.onBackground, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    BasicTextField(
        value = url,
        onValueChange = onUrlChange,
        singleLine = true,
        enabled = !busy,
        textStyle = TextStyle(color = colors.onSurface, fontSize = 15.sp),
        cursorBrush = SolidColor(colors.primary),
        modifier = Modifier.fillMaxWidth(),
        decorationBox = { inner ->
            Box(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .background(colors.surfaceContainerHigh).padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                if (url.isEmpty()) {
                    Text("输入 http/https 音源脚本链接", color = colors.onSurfaceVariantSummary, fontSize = 15.sp)
                }
                inner()
            }
        },
    )
    TeakSlotButton(
        onClick = onImportOnline,
        enabled = !busy && url.isNotBlank(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        AppGlyph(teakIcons.Download, tint = LocalContentColor.current, size = 17.dp)
        Spacer(Modifier.width(6.dp))
        Text(if (busy) "处理中…" else "在线导入并初始化", fontSize = 15.sp)
    }
}

private fun lxHistoryDetail(item: LxSourceSummary): String = buildList {
    if (item.version.isNotBlank()) add("v${item.version.removePrefix("v")}")
    if (item.author.isNotBlank()) add(item.author)
    when {
        item.origin.startsWith("http://") || item.origin.startsWith("https://") -> add("在线")
        item.origin.isNotBlank() -> add("本地")
    }
}.joinToString(" · ")

private fun lxSourceTrailing(state: LxSourceState): String = when {
    state.initializing -> "初始化中…"
    state.initialized -> state.name.ifBlank { "已初始化" }
    state.hasScript && state.error != null -> "初始化失败"
    state.hasScript -> "已导入"
    state.history.isNotEmpty() -> "未选择"
    else -> "未导入"
}

private fun lxSourceStatusText(state: LxSourceState): String = when {
    state.initializing -> "正在初始化音源…"
    state.initialized -> "当前音源：${state.name.ifBlank { "已导入音源" }}（已初始化）"
    state.hasScript && state.error != null -> "当前音源：${state.name.ifBlank { "已导入音源" }}，初始化失败"
    state.hasScript -> "当前音源：${state.name.ifBlank { "已导入音源" }}，尚未初始化"
    state.history.isNotEmpty() -> "当前未选择音源，请点击下方已导入音源切换"
    else -> "尚未导入落雪音源脚本"
}

private suspend fun retryInitialize(context: Context): LxImportResult = try {
    LxSourceManager.retryInitialize(context.applicationContext)
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (error: Exception) {
    LxImportResult.Failure("初始化失败：${error.message ?: "未知错误"}")
}

private suspend fun activateSource(context: Context, id: String): LxImportResult = try {
    LxSourceManager.activateSource(context.applicationContext, id)
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (error: Exception) {
    LxImportResult.Failure("切换音源失败：${error.message ?: "未知错误"}")
}

private suspend fun importLocalFile(context: Context, uri: Uri): LxImportResult = try {
    val raw = withContext(Dispatchers.IO) { readUriText(context, uri) }
    LxSourceManager.importScript(context.applicationContext, raw, uri.toString())
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (error: Exception) {
    LxImportResult.Failure("本地导入失败：${error.message ?: "无法读取文件"}")
}

private suspend fun importOnlineSource(context: Context, url: String): LxImportResult = try {
    LxSourceManager.importOnline(context.applicationContext, url)
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (error: Exception) {
    LxImportResult.Failure("在线导入失败：${error.message ?: "未知错误"}")
}

private val NATIVE_DOCUMENTS_PACKAGES = listOf(
    "com.google.android.documentsui",
    "com.android.documentsui",
)

private val AOSP_DOCUMENT_PICK_ACTIVITIES = listOf(
    ComponentName("com.google.android.documentsui", "com.android.documentsui.picker.PickActivity"),
    ComponentName("com.android.documentsui", "com.android.documentsui.picker.PickActivity"),
    ComponentName("com.android.documentsui", "com.android.documentsui.DocumentsActivity"),
    ComponentName("com.android.documentsui", "com.android.documentsui.files.FilesActivity"),
)

/**
 * Prefer AOSP DocumentsUI over an OEM picker such as ColorOS My Files.
 * ColorOS registers its own file manager for ACTION_OPEN_DOCUMENT, so an implicit intent
 * always opens it even when the native DocumentsUI package is still installed.
 */
private fun documentPickerIntent(context: Context): Intent {
    val base = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
        addCategory(Intent.CATEGORY_OPENABLE)
        type = "*/*"
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
    }
    val pm = context.packageManager
    val handlers = runCatching {
        pm.queryIntentActivities(base, PackageManager.MATCH_DEFAULT_ONLY)
    }.getOrDefault(emptyList())
    for (pkg in NATIVE_DOCUMENTS_PACKAGES) {
        val preferred = handlers.firstOrNull { info ->
            val activity = info.activityInfo ?: return@firstOrNull false
            activity.packageName == pkg && activity.name.endsWith("PickActivity")
        } ?: handlers.firstOrNull { it.activityInfo?.packageName == pkg }
        val activity = preferred?.activityInfo
        if (activity != null) {
            return Intent(base).setComponent(ComponentName(activity.packageName, activity.name))
        }
    }
    for (component in AOSP_DOCUMENT_PICK_ACTIVITIES) {
        val info = runCatching { pm.getActivityInfo(component, 0) }.getOrNull() ?: continue
        if (info.exported) return Intent(base).setComponent(component)
    }
    return base
}

private fun readUriText(context: Context, uri: Uri): String {
    val input = context.contentResolver.openInputStream(uri)
        ?: throw IllegalStateException("无法读取所选文件")
    return input.use { stream ->
        val reader = stream.bufferedReader(Charsets.UTF_8)
        val builder = StringBuilder()
        val buffer = CharArray(4096)
        var total = 0
        while (true) {
            val count = reader.read(buffer)
            if (count < 0) break
            total += count
            if (total > MAX_IMPORT_CHARS) throw IllegalStateException("音源文件超过 4MB 限制")
            builder.append(buffer, 0, count)
        }
        builder.toString()
    }
}
