package com.aritxonly.bdfun.core.application

import com.aritxonly.bdfun.core.domain.MineLayoutPreferences
import com.aritxonly.bdfun.core.model.settings.MineLayout
import com.aritxonly.bdfun.core.model.settings.MineSection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class MineLayoutStateHolder(private val preferences: MineLayoutPreferences) {
    private val mutable = MutableStateFlow(preferences.read())
    val state = mutable.asStateFlow()
    fun setHistory(enabled: Boolean) = save(mutable.value.copy(history = enabled))
    fun setFavorites(enabled: Boolean) = save(mutable.value.copy(favorites = enabled))
    fun setWatchLater(enabled: Boolean) = save(mutable.value.copy(watchLater = enabled))
    fun move(section: MineSection, delta: Int) {
        val layout = mutable.value
        val order = layout.order.toMutableList()
        val index = order.indexOf(section)
        if (index < 0 || delta !in listOf(-1, 1) || index + delta !in order.indices) return
        order.add(index + delta, order.removeAt(index))
        save(layout.copy(order = order))
    }

    private fun save(layout: MineLayout) {
        preferences.write(layout)
        mutable.value = layout
    }
}
