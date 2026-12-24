package com.aritxonly.bdfun

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.aritxonly.teakui.TeakTab

internal typealias Destination = TeakTab

@Composable
internal fun rememberMainDestinations(): List<Destination> {
    val icons = teakIcons
    return remember(icons) {
        listOf(
            Destination("home", "首页", icons.Home),
            Destination("mine", "我的", icons.ContactsCircle),
        )
    }
}
