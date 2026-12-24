package com.aritxonly.bdfun

import androidx.compose.runtime.Composable
import com.aritxonly.bdfun.account.HyperSonaAccountStore
import com.aritxonly.bdfun.account.HyperSonaProvider
import com.aritxonly.teakui.TeakMenuItem
import com.aritxonly.teakui.navigation.TeakMorphMenuHost
import com.aritxonly.teakui.navigation.TeakMorphMenuState

@Composable
internal fun PlatformSwitchMenu(
    state: TeakMorphMenuState,
    onSelected: (HyperSonaProvider) -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val store = androidx.compose.runtime.remember { HyperSonaAccountStore(context.applicationContext) }
    TeakMorphMenuHost(state) { dismiss ->
        listOf(
            HyperSonaProvider.KUGOU to "酷狗音乐",
            HyperSonaProvider.NETEASE to "网易云音乐",
            HyperSonaProvider.QQ to "QQ 音乐",
        ).forEach { (provider, label) ->
            TeakMenuItem(text = label, onClick = {
                dismiss {
                    store.activateProvider(provider)
                    onSelected(provider)
                }
            })
        }
    }
}
