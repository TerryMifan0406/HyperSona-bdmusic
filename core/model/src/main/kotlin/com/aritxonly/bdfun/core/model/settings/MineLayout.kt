package com.aritxonly.bdfun.core.model.settings

data class MineLayout(
    val history: Boolean = false,
    val favorites: Boolean = false,
    val watchLater: Boolean = false,
    val order: List<MineSection> = MineSection.entries,
) {
    fun visibleSections(showSentHistory: Boolean) = order.filter {
        when (it) {
            MineSection.Shortcuts -> true
            MineSection.History -> history
            MineSection.Favorites -> favorites
            MineSection.WatchLater -> watchLater
            MineSection.Sent -> showSentHistory
        }
    }
}

enum class MineSection(val key: String) {
    Shortcuts("shortcuts"), History("history"), Favorites("favorites"),
    WatchLater("watch_later"), Sent("sent_history_entry");

    companion object {
        fun restoreOrder(value: String?): List<MineSection> {
            val saved = value.orEmpty().split(',').mapNotNull { key -> entries.find { it.key == key } }
            return (saved + entries).distinct()
        }
    }
}
