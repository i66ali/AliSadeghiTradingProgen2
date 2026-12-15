package com.alisadeghi.tradingpro

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** سرویس Foreground که حتی با بسته‌بودن اپ، هر pollSeconds یک‌بار همه نمادها را اسکن می‌کند. */
class AlertService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val notif = SignalNotifications.let {
            SignalNotifications.ensureChannels(this)
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
            val b = if (android.os.Build.VERSION.SDK_INT >= 26)
                androidx.core.app.NotificationCompat.Builder(this, "signals")
            else androidx.core.app.NotificationCompat.Builder(this, "legacy")
            b.setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("پایش سیگنال فعال است")
                .setPriority(androidx.core.app.NotificationCompat.PRIORITY_LOW).build()
            nm
        }
        startForeground(1001, notif)

        scope.launch {
            while (isActive) {
                if (Prefs.alertsEnabled && Prefs.serviceEnabled) {
                    val symbols = SymbolRepository.all(applicationContext)
                        .filter { Prefs.isWatched(it.name) }
                    val tfs = listOf("5m", "15m", "1h")
                    AlertsEngine.scanWatchlist(applicationContext, symbols, tfs, Prefs.indicator)
                }
                delay(Prefs.pollSeconds * 1000L)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    companion object {
        fun start(context: Context) {
            context.startForegroundService(Intent(context, AlertService::class.java))
        }
        fun stop(context: Context) {
            context.stopService(Intent(context, AlertService::class.java))
        }
    }
}
