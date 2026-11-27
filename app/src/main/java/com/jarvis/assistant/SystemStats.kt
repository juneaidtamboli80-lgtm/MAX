package com.jarvis.assistant

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.os.BatteryManager
import android.os.Process
import android.os.SystemClock
import org.json.JSONObject

/**
 * Step 8: real numbers for the HUD.
 * Android blocks reading system-wide CPU, so CPU here is this app's own CPU load.
 */
class SystemStats(private val ctx: Context) {
    private var lastBytes = totalBytes()
    private var lastTime = SystemClock.elapsedRealtime()
    private var lastCpu = Process.getElapsedCpuTime()

    private fun totalBytes(): Long {
        val rx = TrafficStats.getTotalRxBytes()
        val tx = TrafficStats.getTotalTxBytes()
        if (rx < 0 || tx < 0) return 0
        return rx + tx
    }

    fun battery(): Int {
        val i: Intent? = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = i?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        return if (level < 0 || scale <= 0) -1 else level * 100 / scale
    }

    private fun ramPercent(): Int {
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        if (mi.totalMem <= 0) return 0
        return ((mi.totalMem - mi.availMem) * 100 / mi.totalMem).toInt()
    }

    private fun networkState(): String {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return "OFFLINE"
        return if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) "SECURE" else "LIMITED"
    }

    @Synchronized
    fun snapshot(listening: Boolean): JSONObject {
        val now = SystemClock.elapsedRealtime()
        val dt = (now - lastTime).coerceAtLeast(1)

        val bytes = totalBytes()
        val kbps = (bytes - lastBytes).coerceAtLeast(0) / 1024.0 / (dt / 1000.0)

        val cpuNow = Process.getElapsedCpuTime()
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val cpu = ((cpuNow - lastCpu) * 100.0 / (dt * cores)).coerceIn(0.0, 100.0)

        lastBytes = bytes
        lastTime = now
        lastCpu = cpuNow

        return JSONObject()
            .put("power", battery())
            .put("cpu", Math.round(cpu).toInt())
            .put("ram", ramPercent())
            .put("net", String.format("%.1f", kbps))
            .put("network", networkState())
            .put("voice", if (listening) "LISTENING" else "ACTIVE")
            .put("phoneControl", JarvisAccessibilityService.instance != null)
    }
}
