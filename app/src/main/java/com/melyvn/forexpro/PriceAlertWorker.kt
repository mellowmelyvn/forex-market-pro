package com.melyvn.forexpro

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Worker
import androidx.work.WorkerParameters
import org.json.JSONObject
import java.net.URL
import kotlin.math.abs

class PriceAlertWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val prefs = applicationContext.getSharedPreferences("forex_alerts", Context.MODE_PRIVATE)
        val symbol = prefs.getString("symbol", "XAUUSD") ?: "XAUUSD"
        return try {
            val connection = URL("https://biquote.io/api/$symbol").openConnection()
            connection.connectTimeout = 8000
            connection.readTimeout = 8000
            val json = JSONObject(connection.getInputStream().bufferedReader().use { it.readText() })
            val price = json.optDouble("mid", 0.0)
            if (price <= 0.0) return Result.retry()
            fun inRange(lowKey: String, highKey: String): Boolean {
                val low = prefs.getString(lowKey, "")?.toDoubleOrNull() ?: return false
                val high = prefs.getString(highKey, "")?.toDoubleOrNull() ?: return false
                return price >= minOf(low, high) && price <= maxOf(low, high)
            }
            val ob = prefs.getBoolean("ob_enabled", true) && inRange("ob_low", "ob_high")
            val fvg = prefs.getBoolean("fvg_enabled", true) && inRange("fvg_low", "fvg_high")
            val liqLevel = prefs.getString("liquidity_level", "")?.toDoubleOrNull()
            val liq = prefs.getBoolean("liquidity_enabled", true) && liqLevel != null && abs(price - liqLevel) <= abs(liqLevel) * 0.00005
            val hit = when {
                ob -> "Order Block zone"
                fvg -> "Fair Value Gap zone"
                liq -> "Liquidity level"
                else -> ""
            }
            val previous = prefs.getString("last_background_hit", "") ?: ""
            if (hit.isNotEmpty() && hit != previous) {
                if (Build.VERSION.SDK_INT < 33 || applicationContext.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
                    val notification = NotificationCompat.Builder(applicationContext, "market_alerts")
                        .setSmallIcon(android.R.drawable.ic_dialog_info)
                        .setContentTitle("Forex Market Pro · $symbol")
                        .setContentText("$hit reached near $price")
                        .setPriority(NotificationCompat.PRIORITY_HIGH)
                        .setAutoCancel(true).build()
                    NotificationManagerCompat.from(applicationContext).notify(7001, notification)
                }
            }
            prefs.edit().putString("last_background_hit", hit).apply()
            Result.success()
        } catch (_: Exception) { Result.retry() }
    }
}
