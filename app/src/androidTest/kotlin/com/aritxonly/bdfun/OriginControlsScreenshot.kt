package com.aritxonly.bdfun

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.ui.TeakBareTheme
import com.aritxonly.teakui.*

/** 仅测试包使用的状态对照。游客可以检查危险按钮配色，点击不会执行账号操作。 */
internal fun showOriginControls(activity: SettingsActivity, onPlaceChange: (String) -> Unit = {}) {
    activity.setContent {
        CompositionLocalProvider(LocalTeakThemeMode provides ThemeMode.Origin) {
            TeakBareTheme(AppGraph.settings) { _, _ ->
                var checked by remember { mutableStateOf(true) }
                var notification by remember { mutableStateOf(true) }
                var place by remember { mutableStateOf("") }
                TeakListPage("组件预览") {
                    section("开关") {
                        Toggle("开启", true, {})
                        Toggle("关闭", false, {})
                    }
                    section("提醒") {
                        content { TeakForm.Check("准时", false, {}) }
                        content { TeakForm.Check("5 分钟前", checked, { checked = it }) }
                        content {
                            Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).selectableGroup().padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Text("提醒方式", Modifier.weight(1f), style = TeakUI.body, color = TeakUI.colors.content)
                                for ((label, value) in listOf("通知提醒" to true, "闹钟提醒" to false)) {
                                    Row(Modifier.selectable(notification == value, role = Role.RadioButton,
                                        onClick = { notification = value }).padding(4.dp),
                                        verticalAlignment = Alignment.CenterVertically) {
                                        TeakRadioButton(notification == value, null)
                                        Text(label, Modifier.padding(start = 4.dp), color = TeakUI.colors.secondaryContent)
                                    }
                                }
                            }
                        }
                        TextField("输入地点", place) { place = it; onPlaceChange(it) }
                    }
                    item {
                        Column(Modifier.fillMaxWidth().padding(top = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            TeakButton(PresetButton("删除", PresetButtonRole.ERROR) {}, Modifier.fillMaxWidth())
                            TeakButton(PresetButton("取消", PresetButtonRole.NORMAL) {}, Modifier.fillMaxWidth())
                            TeakButton("继续", {}, Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }
    }
}
