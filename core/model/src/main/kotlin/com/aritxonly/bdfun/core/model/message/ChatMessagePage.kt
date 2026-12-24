package com.aritxonly.bdfun.core.model.message

data class ChatMessagePage(val items: List<ChatMessage>, val next: Long?, val emotes: Map<String, String> = emptyMap())
