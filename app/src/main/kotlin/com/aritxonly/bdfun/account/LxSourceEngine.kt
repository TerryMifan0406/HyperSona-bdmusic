package com.aritxonly.bdfun.account

import android.content.Context
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import com.whl.quickjs.android.QuickJSLoader
import com.whl.quickjs.wrapper.JSCallFunction
import com.whl.quickjs.wrapper.QuickJSContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.IOException
import java.net.URLEncoder
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/** A single running LX custom-source script hosted in QuickJS on a dedicated thread. */
internal class LxSourceEngine(
    private val context: Context,
    private val script: String,
    private val meta: LxSourceMeta,
) {
    private val thread = HandlerThread("LxSourceJs").apply { start() }
    private val handler = Handler(thread.looper)
    private val key = UUID.randomUUID().toString()
    private val initResult = CompletableDeferred<LxSourceInitInfo>()
    private val pendingRequests = ConcurrentHashMap<String, CompletableDeferred<String?>>()
    private val calls = ConcurrentHashMap<String, Call>()
    private val requestCounter = AtomicLong(0)
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(DEFAULT_REQUEST_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .readTimeout(DEFAULT_REQUEST_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .writeTimeout(DEFAULT_REQUEST_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .callTimeout(DEFAULT_REQUEST_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .build()
    @Volatile private var destroyed = false
    @Volatile private var jsContext: QuickJSContext? = null

    fun start() {
        handler.post { startOnJsThread() }
    }

    suspend fun awaitInit(timeoutMs: Long = 20_000): LxSourceInitInfo = try {
        withTimeout(timeoutMs) { initResult.await() }
    } catch (e: TimeoutCancellationException) {
        throw IllegalStateException("初始化超时", e)
    }

    suspend fun requestMusicUrl(
        source: String,
        quality: String,
        musicInfo: JSONObject,
        timeoutMs: Long = 20_000,
    ): String? {
        if (destroyed) return null
        val requestKey = "request__${requestCounter.incrementAndGet()}"
        val deferred = CompletableDeferred<String?>()
        pendingRequests[requestKey] = deferred
        val payload = JSONObject().apply {
            put("requestKey", requestKey)
            put("data", JSONObject().apply {
                put("source", source)
                put("action", "musicUrl")
                put("info", JSONObject().apply {
                    put("type", quality)
                    put("musicInfo", musicInfo)
                })
            })
        }
        handler.post {
            runCatching { callJs("request", payload.toString()) }
                .onFailure { Log.w(TAG, "callJs request failed: ${it.message}") }
        }
        return try {
            withTimeout(timeoutMs) { deferred.await() }
        } catch (error: Exception) {
            Log.w(TAG, "requestMusicUrl timeout/error source=$source quality=$quality: ${error.message}")
            null
        } finally {
            pendingRequests.remove(requestKey)
        }
    }

    fun destroy() {
        if (destroyed) return
        destroyed = true
        calls.values.forEach { it.cancel() }
        calls.clear()
        pendingRequests.values.forEach { if (!it.isCompleted) it.complete(null) }
        pendingRequests.clear()
        if (!initResult.isCompleted) initResult.completeExceptionally(IllegalStateException("音源已关闭"))
        handler.post {
            runCatching { jsContext?.destroy() }
            jsContext = null
            thread.quitSafely()
        }
    }

    private fun startOnJsThread() {
        if (destroyed) return
        try {
            initQuickJsLoader()
            val js = QuickJSContext.create()
            jsContext = js
            js.setConsole(object : QuickJSContext.Console {
                override fun log(info: String) { Log.d(TAG, info.take(512)) }
                override fun info(info: String) { Log.i(TAG, info.take(512)) }
                override fun warn(info: String) { Log.w(TAG, info.take(512)) }
                override fun error(info: String) { Log.e(TAG, info.take(512)) }
            })
            installBridges(js)
            val preload = context.assets.open(PRELOAD_ASSET).bufferedReader(Charsets.UTF_8).use { it.readText() }
            js.evaluate(preload, "lx-user-api-preload.js")
            val setup = js.getGlobalObject().getJSFunction("lx_setup")
            setup.call(key, meta.id, meta.name, meta.description, meta.version, meta.author, meta.homepage, script)
            Log.d(TAG, "script eval start chars=${script.length} name=${meta.name}")
            js.evaluate(script, "lx-source.js")
            Log.d(TAG, "script eval returned, waiting for inited event")
        } catch (error: Throwable) {
            Log.e(TAG, "script start failed: ${error.message}", error)
            if (!initResult.isCompleted) {
                initResult.completeExceptionally(IllegalStateException(error.message ?: "脚本初始化失败"))
            }
        }
    }

    private fun installBridges(js: QuickJSContext) {
        installBridge(js, "__lx_native_call__") { args -> handleNativeCall(args) }
        installBridge(js, "__lx_native_call__utils_str2b64") { args -> LxSourceCrypto.strToBase64(args.getOrNull(0)?.toString().orEmpty()) }
        installBridge(js, "__lx_native_call__utils_b642buf") { args -> LxSourceCrypto.base64ToByteArrayJson(args.getOrNull(0)?.toString().orEmpty()) }
        installBridge(js, "__lx_native_call__utils_str2md5") { args -> LxSourceCrypto.md5(args.getOrNull(0)?.toString().orEmpty()) }
        installBridge(js, "__lx_native_call__utils_aes_encrypt") { args ->
            LxSourceCrypto.aesEncrypt(
                args.getOrNull(0)?.toString().orEmpty(), args.getOrNull(1)?.toString().orEmpty(),
                args.getOrNull(2)?.toString().orEmpty(), args.getOrNull(3)?.toString().orEmpty(),
            )
        }
        installBridge(js, "__lx_native_call__utils_rsa_encrypt") { args ->
            LxSourceCrypto.rsaEncrypt(
                args.getOrNull(0)?.toString().orEmpty(), args.getOrNull(1)?.toString().orEmpty(),
                args.getOrNull(2)?.toString().orEmpty(),
            )
        }
        installBridge(js, "__lx_native_call__set_timeout") { args ->
            val id = args.getOrNull(0)
            val delay = (args.getOrNull(1) as? Number)?.toLong() ?: 0L
            if (id != null) {
                handler.postDelayed({
                    if (!destroyed) runCatching { callJs("__set_timeout__", id.toString()) }
                }, delay.coerceAtLeast(0L))
            }
            null
        }
    }

    private fun installBridge(js: QuickJSContext, name: String, fn: (Array<out Any?>) -> Any?) {
        js.getGlobalObject().setProperty(name, JSCallFunction { args -> fn(args) })
    }

    private fun handleNativeCall(args: Array<out Any?>): Any? {
        if (args.size < 2 || args[0]?.toString() != key) return null
        val action = args[1]?.toString() ?: return null
        val data = args.getOrNull(2)?.toString().orEmpty()
        when (action) {
            "init" -> handleInit(data)
            "request" -> runCatching { performHttpRequest(JSONObject(data)) }.onFailure { Log.w(TAG, "http request parse failed: ${it.message}") }
            "cancelRequest" -> cancelHttpRequest(data)
            "response" -> handleScriptResponse(data)
            "showUpdateAlert" -> Log.d(TAG, "script update alert received")
        }
        return null
    }

    private fun handleInit(data: String) {
        val obj = runCatching { JSONObject(data) }.getOrElse {
            if (!initResult.isCompleted) initResult.completeExceptionally(IllegalStateException("初始化响应无效"))
            return
        }
        if (!obj.optBoolean("status")) {
            val message = obj.optString("errorMessage").ifBlank { "脚本未完成初始化" }
            Log.w(TAG, "script init failed: $message")
            if (!initResult.isCompleted) initResult.completeExceptionally(IllegalStateException(message))
            return
        }
        val sources = obj.optJSONObject("info")?.optJSONObject("sources")
        val capabilities = linkedMapOf<String, LxSourceCapability>()
        if (sources != null) {
            for (sourceName in sources.keys()) {
                val item = sources.optJSONObject(sourceName) ?: continue
                val actions = mutableSetOf<String>()
                val qualityList = mutableListOf<String>()
                val actionArray = item.optJSONArray("actions")
                if (actionArray != null) for (i in 0 until actionArray.length()) actions += actionArray.optString(i)
                val qualityArray = item.optJSONArray("qualitys")
                if (qualityArray != null) for (i in 0 until qualityArray.length()) qualityList += qualityArray.optString(i)
                capabilities[sourceName] = LxSourceCapability(actions, qualityList)
            }
        }
        Log.d(TAG, "script init ok sources=" + capabilities.mapValues { it.value.actions to it.value.qualities })
        if (!initResult.isCompleted) initResult.complete(LxSourceInitInfo(capabilities))
    }

    private fun handleScriptResponse(data: String) {
        val obj = runCatching { JSONObject(data) }.getOrNull() ?: return
        val requestKey = obj.optString("requestKey")
        val deferred = pendingRequests.remove(requestKey) ?: return
        val status = obj.optBoolean("status")
        if (!status) {
            Log.w(TAG, "script musicUrl failed: ${obj.optString("errorMessage").take(120)}")
        }
        val url = if (status) {
            obj.optJSONObject("result")?.optJSONObject("data")?.optString("url")?.takeIf { it.isNotBlank() }
        } else null
        if (!deferred.isCompleted) deferred.complete(url)
    }

    private fun performHttpRequest(payload: JSONObject) {
        val requestKey = payload.optString("requestKey")
        val url = payload.optString("url")
        val options = payload.optJSONObject("options") ?: JSONObject()
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            postHttpResult(requestKey, "Invalid URL", null)
            return
        }
        val method = options.optString("method", "get").uppercase(Locale.ROOT).ifBlank { "GET" }
        val timeoutMs = options.optLong("timeout", DEFAULT_REQUEST_TIMEOUT_MS).coerceIn(1_000L, 60_000L)
        val headers = linkedMapOf("User-Agent" to DEFAULT_UA, "Accept" to "application/json")
        mergeHeaders(headers, options.optJSONObject("headers"))
        val endpoint = runCatching { java.net.URI(url) }.getOrNull()
            ?.let { "${it.host.orEmpty()}${it.path.orEmpty()}" }.orEmpty()
        Log.d(TAG, "script http -> $method $endpoint len=${url.length}")
        val body = buildRequestBody(method, options, headers)
        val request = runCatching {
            val builder = Request.Builder().url(url)
            headers.forEach { (name, value) -> builder.header(name, value) }
            if (body != null) builder.method(method, body)
            else if (method in REQUEST_BODY_REQUIRED) builder.method(method, ByteArray(0).toRequestBody(null))
            else builder.method(method, null)
            builder.build()
        }.getOrElse {
            postHttpResult(requestKey, it.message ?: "Invalid request", null)
            return
        }
        val client = if (timeoutMs == DEFAULT_REQUEST_TIMEOUT_MS) httpClient else httpClient.newBuilder()
            .callTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .connectTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .readTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .writeTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .build()
        val call = client.newCall(request)
        calls[requestKey] = call
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                calls.remove(requestKey)
                postHttpResult(requestKey, e.message ?: "request failed", null)
            }

            override fun onResponse(call: Call, response: Response) {
                calls.remove(requestKey)
                if (!response.isSuccessful) Log.w(TAG, "script http ${response.code} host=${call.request().url.host}")
                val payload = response.use { buildHttpResponse(it) }
                postHttpResult(requestKey, null, payload)
            }
        })
    }

    private fun cancelHttpRequest(data: String) {
        val requestKey = runCatching { JSONTokener(data).nextValue() }.getOrNull()?.toString() ?: return
        calls.remove(requestKey)?.cancel()
    }

    private fun buildHttpResponse(response: Response): JSONObject {
        val headers = JSONObject()
        for (name in response.headers.names()) {
            headers.put(name.lowercase(Locale.ROOT), response.headers.values(name).joinToString(", "))
        }
        val rawBody = response.body?.string().orEmpty()
        if (!response.isSuccessful) {
            Log.w(TAG, "script http ${response.code} body=${rawBody.take(300).replace("\n", " ")}")
        }
        return JSONObject().apply {
            put("statusCode", response.code)
            put("statusMessage", response.message)
            put("headers", headers)
            put("body", parseBody(rawBody))
        }
    }

    private fun parseBody(raw: String): Any {
        if (raw.isEmpty()) return raw
        return runCatching {
            val value = JSONTokener(raw).nextValue()
            when {
                value === JSONObject.NULL -> value
                value is JSONObject || value is JSONArray || value is String ||
                    value is Number || value is Boolean -> value
                else -> raw
            }
        }.getOrDefault(raw)
    }

    private fun postHttpResult(requestKey: String, error: String?, response: JSONObject?) {
        if (destroyed) return
        if (error != null) Log.w(TAG, "script http error: $error")
        val data = JSONObject().apply {
            put("requestKey", requestKey)
            put("error", error ?: JSONObject.NULL)
            put("response", response ?: JSONObject.NULL)
        }
        handler.post {
            if (!destroyed) runCatching { callJs("response", data.toString()) }
        }
    }

    private fun callJs(action: String, data: String?) {
        val js = jsContext ?: return
        val fn = js.getGlobalObject().getJSFunction("__lx_native__")
        fn.call(key, action, data)
    }

    private fun mergeHeaders(target: MutableMap<String, String>, custom: JSONObject?) {
        if (custom == null) return
        for (name in custom.keys()) {
            val value = custom.opt(name)?.toString() ?: continue
            target.keys.removeAll { it.equals(name, ignoreCase = true) }
            target[name] = value
        }
    }

    private fun buildRequestBody(method: String, options: JSONObject, headers: MutableMap<String, String>): RequestBody? {
        if (method == "GET" || method == "HEAD") return null
        val form = options.optJSONObject("form")
        if (form != null) {
            setHeaderIfAbsent(headers, "Content-Type", "application/x-www-form-urlencoded")
            return encodeForm(form).toRequestBody(mediaType(headers))
        }
        val formData = options.optJSONObject("formData")
        if (formData != null) return multipartBody(formData, headers)
        val body = options.opt("body")?.takeUnless { it == JSONObject.NULL } ?: return null
        val contentType = headerValue(headers, "Content-Type")
        if (contentType == null) {
            val inferred = if (body is JSONObject || body is JSONArray) "application/json" else "text/plain; charset=utf-8"
            setHeader(headers, "Content-Type", inferred)
        }
        val text = if (body is JSONObject || body is JSONArray) body.toString() else body.toString()
        return text.toRequestBody(mediaType(headers))
    }

    private fun encodeForm(form: JSONObject): String {
        val parts = mutableListOf<String>()
        for (key in form.keys()) {
            val value = form.opt(key)?.toString().orEmpty()
            parts += "${URLEncoder.encode(key, "UTF-8")}=${URLEncoder.encode(value, "UTF-8")}"
        }
        return parts.joinToString("&")
    }

    private fun multipartBody(formData: JSONObject, headers: MutableMap<String, String>): RequestBody {
        val boundary = "----HyperSonaBoundary${System.nanoTime()}"
        setHeader(headers, "Content-Type", "multipart/form-data; boundary=$boundary")
        val builder = StringBuilder()
        for (key in formData.keys()) {
            val value = formData.opt(key)?.toString().orEmpty()
            builder.append("--").append(boundary).append("\r\n")
            builder.append("Content-Disposition: form-data; name=\"").append(key).append("\"\r\n\r\n")
            builder.append(value).append("\r\n")
        }
        builder.append("--").append(boundary).append("--\r\n")
        return builder.toString().toRequestBody(mediaType(headers))
    }

    private fun headerValue(headers: Map<String, String>, name: String): String? =
        headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value

    private fun setHeaderIfAbsent(headers: MutableMap<String, String>, name: String, value: String) {
        if (headerValue(headers, name) == null) headers[name] = value
    }

    private fun setHeader(headers: MutableMap<String, String>, name: String, value: String) {
        headers.keys.removeAll { it.equals(name, ignoreCase = true) }
        headers[name] = value
    }

    private fun mediaType(headers: Map<String, String>) =
        headerValue(headers, "Content-Type")?.toMediaTypeOrNull()

    companion object {
        private const val TAG = "LxSource"
        private const val PRELOAD_ASSET = "lx-user-api-preload.js"
        private const val DEFAULT_REQUEST_TIMEOUT_MS = 13_000L
        private const val DEFAULT_UA =
            "Mozilla/5.0 (Windows NT 10.0; WOW64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/69.0.3497.100 Safari/537.36"
        private val REQUEST_BODY_REQUIRED = setOf("POST", "PUT", "PATCH", "PROPPATCH", "REPORT")
        @Volatile private var loaderReady = false

        @Synchronized
        private fun initQuickJsLoader() {
            if (loaderReady) return
            QuickJSLoader.init()
            loaderReady = true
        }
    }
}
