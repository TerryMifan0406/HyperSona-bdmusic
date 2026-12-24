package com.aritxonly.bdfun.account

import android.content.Context
import com.musicfusion.platform.kugou.KugouMd3Transport
import com.musicfusion.platform.kugou.KugouMd3TransportResponse
import com.sun.jna.Library
import com.sun.jna.Native
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Starts HyperSona's embedded MD3Music Rust core and forwards platform requests to localhost. */
internal class RustKugouCore(context: Context) {
    private val appContext = context.applicationContext
    private val lock = Any()

    @Volatile private var native: NativeApi? = null
    @Volatile private var port = 0
    @Volatile private var libraryLoaded = false

    fun start(): Int = synchronized(lock) {
        val api = native ?: loadNative().also { native = it }
        val dataDir = File(appContext.filesDir, "md3-rust-core").apply { mkdirs() }.absolutePath
        val activePort = if (api.is_server_running() == 1) api.get_server_port() else api.start_server(0, dataDir)
        check(activePort > 0) { "MD3Music 本地服务未能启动" }
        port = activePort
        activePort
    }

    private fun loadNative(): NativeApi {
        if (!libraryLoaded) {
            System.loadLibrary("kugou_server")
            libraryLoaded = true
        }
        return Native.load("kugou_server", NativeApi::class.java)
    }

    private interface NativeApi : Library {
        fun start_server(port: Int, dataDir: String): Int
        fun is_server_running(): Int
        fun get_server_port(): Int
    }
}

/** Blocking adapter: repository calls already run on Dispatchers.IO. */
internal class Md3RustKugouTransport(private val core: RustKugouCore) : KugouMd3Transport {
    override fun execute(
        method: String,
        path: String,
        query: List<Pair<String, String>>,
        body: String?,
        cookieHeader: String?,
        bypassCache: Boolean,
    ): KugouMd3TransportResponse {
        val port = core.start()
        val queryString = query.joinToString("&") { (key, value) -> "${encode(key)}=${encode(value)}" }
        val suffix = if (queryString.isBlank()) "" else "?$queryString"
        val connection = (URL("http://127.0.0.1:$port$path$suffix").openConnection() as HttpURLConnection).apply {
            requestMethod = method.uppercase()
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "HyperSona-MD3Core/1.0")
            if (bypassCache) setRequestProperty("x-apicache-bypass", "1")
            if (!cookieHeader.isNullOrBlank()) {
                setRequestProperty("Cookie", cookieHeader)
                setRequestProperty("Authorization", cookieHeader)
            }
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        try {
            if (body != null) connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val responseBody = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (path == "/register/dev" || path == "/search/lyric" || path == "/lyric") {
                com.aritxonly.bdfun.data.LogCollector.record(
                    "MUSIC_LYRICS",
                    "rust_route path=$path http=$status responseBytes=${responseBody.toByteArray(Charsets.UTF_8).size}",
                )
            }
            return KugouMd3TransportResponse(status, responseBody)
        } catch (error: Exception) {
            if (path == "/register/dev" || path == "/search/lyric" || path == "/lyric") {
                com.aritxonly.bdfun.data.LogCollector.record(
                    "MUSIC_LYRICS",
                    "rust_route_exception path=$path type=${error.javaClass.simpleName}",
                )
            }
            throw error
        } finally {
            connection.disconnect()
        }
    }

    private fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())
}
