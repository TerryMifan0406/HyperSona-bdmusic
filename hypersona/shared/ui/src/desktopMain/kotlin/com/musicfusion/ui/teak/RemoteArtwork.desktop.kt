package com.musicfusion.ui.teak

import java.net.HttpURLConnection
import java.net.URL

internal actual suspend fun loadRemoteArtworkBytes(url: String): ByteArray? = runCatching {
    val connection = URL(url).openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 8_000
        connection.readTimeout = 8_000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "HyperSona/1.3")
        if (connection.responseCode !in 200..299) return@runCatching null
        connection.inputStream.use { it.readBytes() }
    } finally {
        connection.disconnect()
    }
}.getOrNull()
