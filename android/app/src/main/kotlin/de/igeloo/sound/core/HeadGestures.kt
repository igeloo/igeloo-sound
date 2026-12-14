// Ablauf nach CAPod (github.com/d4rken-org/capod, GPL-3.0).
package de.igeloo.sound.core

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.telecom.TelecomManager
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.util.Log
import androidx.annotation.RequiresApi
import de.igeloo.sound.protocol.RtBuddyMotion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Nicken nimmt einen Anruf an, Kopfschütteln lehnt ihn ab. Die Sensoren laufen nur, solange es klingelt. */
@SuppressLint("MissingPermission") // sync() prüft die Berechtigungen.
class HeadGestures(
    private val app: Context,
    private val scope: CoroutineScope,
    private val media: MediaControl,
    private val ready: () -> Boolean,
    private val send: suspend (ByteArray) -> Unit,
) {
    private val detector = HeadGestureDetector()
    private var serviceId: Int? = null
    private var callback: Any? = null
    private var state: Int? = null
    private var episode: Job? = null
    private var streaming = false
    private var sequence = 0
    private var lastSequence: Int? = null

    /** An- oder abmelden, je nach Schalter und Berechtigung. */
    fun sync(wanted: Boolean) {
        if (Build.VERSION.SDK_INT < 31) return
        val on = wanted && Permissions.granted(app, Permissions.calls)
        val telephony = app.getSystemService(TelephonyManager::class.java) ?: return
        val old = callback as? TelephonyCallback
        if (on == (old != null)) return
        if (old != null) {
            telephony.unregisterTelephonyCallback(old)
            callback = null
            state = null
            stop()
        } else {
            val new = CallListener()
            runCatching { telephony.registerTelephonyCallback(app.mainExecutor, new) }
                .onSuccess { callback = new }
                .onFailure { Log.w("Igeloo/Gesten", "Anrufe nicht beobachtbar", it) }
        }
    }

    @RequiresApi(31)
    private inner class CallListener : TelephonyCallback(), TelephonyCallback.CallStateListener {
        override fun onCallStateChanged(state: Int) = onCall(state)
    }

    private fun onCall(new: Int) {
        val before = state
        state = new
        stop()
        // Klingelt es während eines anderen Gesprächs, bleiben die Gesten aus.
        if (before == TelephonyManager.CALL_STATE_IDLE && new == TelephonyManager.CALL_STATE_RINGING) start()
    }

    private fun start() {
        episode = scope.launch {
            // Der Klingelmodus folgt manchmal etwas später.
            repeat(15) { if (!media.ringing) delay(100) }
            val id = serviceId
            if (!media.ringing || !ready() || id == null) return@launch
            detector.reset()
            lastSequence = null
            streaming = true
            send(RtBuddyMotion.encodeStreamControl(id, ++sequence, start = true))
            delay(30_000)
            finish()
        }
    }

    private fun stop() {
        episode?.cancel()
        episode = null
        finish()
    }

    private fun finish() {
        if (!streaming) return
        streaming = false
        val id = serviceId ?: return
        scope.launch { send(RtBuddyMotion.encodeStreamControl(id, ++sequence, start = false)) }
    }

    /** Nach einer Trennung vergeben die Kopfhörer neue Kennungen. */
    fun disconnected() {
        streaming = false
        serviceId = null
        episode?.cancel()
    }

    fun onMotion(payload: ByteArray) {
        RtBuddyMotion.decodeDirectory(payload)?.let { directory ->
            serviceId = directory.motionServiceId ?: serviceId?.takeUnless { it in directory.otherServiceIds }
        }
        if (!streaming) return
        val sample = RtBuddyMotion.decode(payload, serviceId) as? RtBuddyMotion.Frame.Sample ?: return
        val last = lastSequence
        if (last != null && sample.sequence - last !in 1..3) detector.reset()
        lastSequence = sample.sequence
        val gesture = detector.process(sample.rate2, sample.rate3, SystemClock.elapsedRealtime()) ?: return
        if (state != TelephonyManager.CALL_STATE_RINGING || !media.ringing) return
        stop()
        act(gesture)
    }

    @Suppress("DEPRECATION") // Der einzige Weg ohne eigene Telefon-App.
    private fun act(gesture: HeadGestureDetector.Gesture) {
        val telecom = app.getSystemService(TelecomManager::class.java) ?: return
        runCatching {
            when (gesture) {
                HeadGestureDetector.Gesture.NOD -> telecom.acceptRingingCall()
                HeadGestureDetector.Gesture.SHAKE -> if (Build.VERSION.SDK_INT >= 28) telecom.endCall()
            }
        }.onFailure { Log.w("Igeloo/Gesten", "Anruf nicht steuerbar", it) }
    }
}
