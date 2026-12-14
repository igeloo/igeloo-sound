package de.igeloo.sound.core

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import de.igeloo.sound.MainActivity
import de.igeloo.sound.SoundApp
import de.igeloo.sound.R
import de.igeloo.sound.protocol.Battery
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Hält die App im Hintergrund am Leben und zeigt den Akkustand als Mitteilung. */
class PodsService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val controller get() = (application as SoundApp).controller

    override fun onCreate() {
        super.onCreate()
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Akkustand", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) },
        )
        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE else 0
        try {
            ServiceCompat.startForeground(this, ID, notification(controller.state.value.summary()), type)
        } catch (e: Exception) {
            Log.w("Igeloo/Service", "Dienst darf gerade nicht starten", e)
            stopSelf()
            return
        }
        controller.start()
        scope.launch {
            controller.state.map { it.summary() }.distinctUntilChanged().collect {
                manager.notify(ID, notification(it))
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        scope.cancel()
        controller.stop()
        super.onDestroy()
    }

    private fun notification(content: Pair<String, String>): Notification =
        NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_note)
            .setContentTitle(content.first)
            .setContentText(content.second)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(
                PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE),
            )
            .build()

    companion object {
        private const val CHANNEL = "battery"
        private const val ID = 1

        fun start(context: Context) {
            val app = context.applicationContext as SoundApp
            if (!app.store.settings.value.on("onboarded") || !Permissions.granted(context)) return
            runCatching { ContextCompat.startForegroundService(context, Intent(context, PodsService::class.java)) }
                .onFailure { Log.w("Igeloo/Service", "Start aus dem Hintergrund abgelehnt", it) }
        }
    }
}

/** Zum Beispiel „Links 87 %  ·  Rechts 84 %“. */
fun PodsState.batteryText(): String {
    fun Battery?.text(label: String) = this?.let { "$label $percent %" }
    return listOfNotNull(left.text("Links"), right.text("Rechts"), case.text("Case"), single.text("Akku")).joinToString("  ·  ")
}

private fun PodsState.summary(): Pair<String, String> {
    val title = name ?: model?.label ?: "Igeloo Sound"
    if (!bluetoothOn) return "Igeloo Sound" to "Bluetooth ist aus"
    if (link == Link.NONE) return "Igeloo Sound" to "Wartet auf deine Kopfhörer"
    return title to batteryText().ifEmpty { "Verbunden" }
}

/** Startet den Dienst nach dem Einschalten und sobald sich ein Bluetooth-Gerät verbindet. */
class StartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action in ACTIONS) PodsService.start(context)
    }

    private companion object {
        val ACTIONS = setOf(Intent.ACTION_BOOT_COMPLETED, android.bluetooth.BluetoothDevice.ACTION_ACL_CONNECTED)
    }
}
