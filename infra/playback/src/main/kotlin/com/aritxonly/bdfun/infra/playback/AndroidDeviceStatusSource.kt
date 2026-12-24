package com.aritxonly.bdfun.infra.playback

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.BatteryManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine

/**
 * 全屏顶栏要展示的设备状态。
 *
 * 只区分 WiFi / 蜂窝；不做 4G/5G 细分（那要 READ_PHONE_STATE，应用没声明也不该为此申请权限）。
 * `batteryPercent < 0` 表示还没读到电量。
 */
data class AndroidDeviceStatus(
    val wifi: Boolean = false,
    val cellular: Boolean = false,
    val batteryPercent: Int = -1,
    val charging: Boolean = false,
)

/**
 * 设备状态的事件源：注册电量广播与默认网络回调，收集结束时立即注销。
 *
 * 刻意不用 `BatteryManager.BATTERY_PROPERTY_CAPACITY` 轮询：那会引入定时器，
 * 而全屏控件即使被 offset 隐藏也仍在组合里，轮询会一直跑。这里全部依赖系统回调。
 */
class AndroidDeviceStatusSource(context: Context?) {
    private val context = context?.applicationContext

    fun observe(): Flow<AndroidDeviceStatus> =
        combine(batteryState(), networkState()) { (percent, charging), (wifi, cellular) ->
            AndroidDeviceStatus(wifi, cellular, percent, charging)
        }

    /** 电量：sticky 广播给初值，之后每次系统电量变化再推。 */
    private fun batteryState(): Flow<Pair<Int, Boolean>> = callbackFlow {
        val app = context
        if (app == null) {
            trySend(-1 to false)
            awaitClose()
            return@callbackFlow
        }
        var percent = -1
        var charging = false
        fun read(intent: Intent?) {
            if (intent == null) return
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            if (level >= 0 && scale > 0) percent = level * 100 / scale
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
            val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
            charging = plugged != 0 || status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
        }
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        // 传 null receiver 拿到的是 sticky 的当前电量，不必等下一次系统广播。
        read(app.registerReceiver(null, filter))
        trySend(percent to charging)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                read(intent)
                trySend(percent to charging)
            }
        }
        // 电量是系统受保护广播，NOT_EXPORTED 也能收到，且不会给第三方 App 留伪造入口。
        // 注册失败只影响这一项，不能让整条 flow 抛出去（顶栏组件会因此崩）。
        runCatching {
            ContextCompat.registerReceiver(
                app, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }
        awaitClose { runCatching { app.unregisterReceiver(receiver) } }
    }

    /** 网络：先读当前默认网络，之后只跟默认网络的能力回调。 */
    private fun networkState(): Flow<Pair<Boolean, Boolean>> = callbackFlow {
        val app = context
        if (app == null) {
            trySend(false to false)
            awaitClose()
            return@callbackFlow
        }
        fun state(capabilities: NetworkCapabilities?) =
            (capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true) to
                (capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true)

        val connectivity = app.getSystemService(ConnectivityManager::class.java)
        trySend(state(connectivity?.let { it.getNetworkCapabilities(it.activeNetwork) }))
        var currentNetwork: Network? = null
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                // 记下默认网络身份：换网时 onLost(旧网络) 可能晚于新网络的回调，
                // 只有丢掉的是当前默认网络才清空状态。
                currentNetwork = network
            }

            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                currentNetwork = network
                trySend(state(capabilities))
            }

            override fun onLost(network: Network) {
                if (network == currentNetwork) {
                    currentNetwork = null
                    trySend(false to false)
                }
            }
        }
        runCatching { connectivity?.registerDefaultNetworkCallback(callback) }
        awaitClose { runCatching { connectivity?.unregisterNetworkCallback(callback) } }
    }
}
