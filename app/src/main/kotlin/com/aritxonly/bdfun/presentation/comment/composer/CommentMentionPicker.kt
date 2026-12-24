package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.interaction.teakDismissKeyboardOnBlank

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.model.user.SearchUser
import kotlinx.coroutines.delay

@Composable
internal fun CommentMentionPicker(
    search: suspend (String) -> Outcome<List<SearchUser>>,
    onSelect: (String, Long) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var users by remember { mutableStateOf(emptyList<SearchUser>()) }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(query) {
        val keyword = query.trim()
        users = emptyList()
        failed = false
        if (keyword.isEmpty()) { loading = false; return@LaunchedEffect }
        loading = true
        delay(350)
        when (val result = search(keyword)) {
            is Outcome.Success -> users = result.value
            is Outcome.Failure -> failed = true
        }
        loading = false
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择要 @ 的用户") },
        text = {
            Column(Modifier.teakDismissKeyboardOnBlank()) {
                OutlinedTextField(value = query, onValueChange = { query = it },
                    singleLine = true, label = { Text("搜索用户名") }, modifier = Modifier.fillMaxWidth())
                when {
                    loading -> Text("搜索中…", modifier = Modifier.padding(top = 12.dp))
                    failed -> Text("搜索失败，请重试", modifier = Modifier.padding(top = 12.dp))
                    query.isNotBlank() && users.isEmpty() -> Text("没有找到用户", modifier = Modifier.padding(top = 12.dp))
                }
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 280.dp)) {
                    items(users, key = { it.mid }) { user ->
                        Column(Modifier.fillMaxWidth().clickable { onSelect(user.name, user.mid) }.padding(vertical = 10.dp)) {
                            Text(user.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (user.sign.isNotBlank()) Text(user.sign, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
