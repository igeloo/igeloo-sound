package de.igeloo.sound

import android.annotation.SuppressLint
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import androidx.core.app.NotificationCompat
import de.igeloo.sound.core.PodsController
import de.igeloo.sound.core.PodsController.Alert
import de.igeloo.sound.core.Store
import de.igeloo.sound.core.batteryText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch

class SoundApp : Application() {
    val store by lazy { Store(this) }
    val controller by lazy { PodsController(this, store) }
    val popup by lazy { CasePopup(this, controller, store) }

    /** Ist die App offen, braucht es kein Popup. */
    var inForeground = false
        set(value) {
            field = value
            controller.foreground = value
        }

    override fun onCreate() {
        super.onCreate()
        controller.onCaseOpened = { if (store.settings.value.on("popup") && !inForeground) popup.show() }
        controller.onCaseClosed = { popup.close() }
        controller.onConnected = { if (store.settings.value.on("popupVerbunden") && !inForeground) popup.show() }
        controller.onAlert = ::alert
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        scope.launch {
            controller.state.collect { s -> if (s.address != null && s.updatedAt != null) store.saveSeen(s.address, s.batteryText(), s.updatedAt) }
        }
        scope.launch {
            controller.state.distinctUntilChangedBy { listOf(it.address, it.case, it.caseAt) }
                .collect { s -> s.case?.let { case -> if (s.address != null && s.caseAt != null) store.saveCase(s.address, case, s.caseAt) } }
        }
        scope.launch {
            controller.state.distinctUntilChangedBy { listOf(it.name, it.left, it.right, it.case, it.single) }
                .collect { AkkuWidget.update(this@SoundApp, it) }
        }
        scope.launch {
            controller.state.distinctUntilChangedBy { listOf(it.link, it.mode, it.pendingMode) }
                .collect { ModusKachel.refresh(this@SoundApp) }
        }
    }

    @SuppressLint("MissingPermission") // Ohne Erlaubnis zeigt Android die Mitteilung einfach nicht.
    private fun alert(kind: Alert) {
        val s = controller.state.value
        val name = s.name ?: s.model?.label ?: "Deine Kopfhörer"
        val (title, text) = when (kind) {
            Alert.CHARGED -> "$name: geladen" to s.batteryText()
            Alert.CASE_LOW -> "Case aufladen" to "Das Case von $name hat nur noch ${s.case?.percent} %."
            Alert.ASLEEP -> "Musik pausiert" to "Deine Kopfhörer haben gemerkt, dass du eingeschlafen bist."
        }
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("hinweise", "Laden und Schlafen", NotificationManager.IMPORTANCE_DEFAULT))
        manager.notify(
            10 + kind.ordinal,
            NotificationCompat.Builder(this, "hinweise")
                .setSmallIcon(R.drawable.ic_note)
                .setContentTitle(title)
                .setContentText(text)
                .setSilent(kind == Alert.ASLEEP)
                .setAutoCancel(true)
                .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
                .build(),
        )
    }
}
