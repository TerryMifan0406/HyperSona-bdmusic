package com.aritxonly.bdfun.infra.bili

import java.util.concurrent.TimeUnit
import okhttp3.Dispatcher
import okhttp3.OkHttpClient

/**
 * 全 App 共用一个连接池和线程池。
 *
 * 各个业务需要不同超时时用 `HttpClients.base.newBuilder()` 派生，
 * OkHttp 的 dispatcher / connectionPool 会沿用同一份，避免每个模块各建一套线程。
 */
object HttpClients {
    val base: OkHttpClient = OkHttpClient.Builder()
        // bdFun 的 B 站数据源已关闭；保留页面外壳，让频道进入现有空/错误状态。
        .addInterceptor { chain ->
            val host = chain.request().url.host
            if (host == "bilibili.com" || host.endsWith(".bilibili.com") || host == "b23.tv" || host.endsWith(".b23.tv")) {
                throw java.io.IOException("Bilibili data source disabled")
            }
            chain.proceed(chain.request())
        }
        .dispatcher(
            Dispatcher().apply {
                maxRequests = 32
                maxRequestsPerHost = 8
            },
        )
        // API、图片和消息分别访问多个域名，避免默认的五条空闲连接被频繁挤出。
        .connectionPool(okhttp3.ConnectionPool(12, 5, TimeUnit.MINUTES))
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .callTimeout(18, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()
}
