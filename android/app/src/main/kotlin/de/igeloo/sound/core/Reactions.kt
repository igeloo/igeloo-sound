package de.igeloo.sound.core

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.view.KeyEvent
import de.igeloo.sound.protocol.AncMode
import de.igeloo.sound.protocol.Battery
import de.igeloo.sound.protocol.Talk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Entscheidet, wann beim Herausnehmen pausiert und beim Einsetzen fortgesetzt wird. */
class EarPause {
    /** START: Es lief vorher nichts, die Kopfhörer wurden nur aufgesetzt. */
    enum class Action { PAUSE, PLAY, START }

    private var last: Int? = null

    /** So viele Hörer waren im Ohr, als wir pausiert haben. */
    private var pausedAt: Int? = null

    /** @param one Ein Hörer zählt schon als aufgesetzt, pausiert wird erst beim letzten. */
    fun onWorn(worn: Int, playing: Boolean, one: Boolean = false): Action? {
        val count = if (one) minOf(worn, 1) else worn
        val before = last
        last = count
        // Läuft schon wieder Musik, hat jemand von Hand fortgesetzt.
        if (playing) pausedAt = null
        if (before == null) return null
        if (count < before && playing) {
            pausedAt = before
            return Action.PAUSE
        }
        val resumeAt = pausedAt
        if (count > before && resumeAt != null) {
            if (count < resumeAt) return null
            pausedAt = null
            return Action.PLAY
        }
        return if (before == 0 && count > 0 && !playing) Action.START else null
    }

    fun reset() {
        last = null
        pausedAt = null
    }
}

/** Schaltet auf Transparenz, sobald nur noch ein Hörer im Ohr ist, und mit beiden wieder zurück. */
class OneBudTransparency {
    private var last: Int? = null

    /** Der Modus von vorher. Bleibt auch über das Case hinweg gemerkt, sonst hinge man in Transparenz fest. */
    private var before: AncMode? = null

    /** Liefert den Modus, der jetzt gelten soll, oder null. */
    fun onWorn(worn: Int, mode: AncMode?): AncMode? {
        val was = last
        last = worn
        if (was == 2 && worn == 1 && mode != null && mode != AncMode.TRANSPARENCY) {
            before = mode
            return AncMode.TRANSPARENCY
        }
        if (worn != 2) return null
        // Hat jemand inzwischen selbst umgeschaltet, gilt das.
        return before.takeIf { mode == AncMode.TRANSPARENCY }.also { before = null }
    }

    fun disconnected() {
        last = null
    }

    fun reset() {
        last = null
        before = null
    }
}

class MediaControl(private val context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)

    val playing: Boolean get() = audio.isMusicActive

    /** Es klingelt und kein anderes Gespräch läuft. */
    val ringing: Boolean get() = audio.mode == AudioManager.MODE_RINGTONE

    fun pause() = key(KeyEvent.KEYCODE_MEDIA_PAUSE)
    fun play() = key(KeyEvent.KEYCODE_MEDIA_PLAY)

    /** Nur Aktionen, die den Ton betreffen. Modi wechselt der [PodsController]. */
    fun run(action: ButtonAction) {
        when (action) {
            ButtonAction.PLAY_PAUSE -> if (playing) pause() else play()
            ButtonAction.NEXT -> key(KeyEvent.KEYCODE_MEDIA_NEXT)
            ButtonAction.PREVIOUS -> key(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            ButtonAction.STOP -> key(KeyEvent.KEYCODE_MEDIA_STOP)
            ButtonAction.FORWARD -> key(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD)
            ButtonAction.REWIND -> key(KeyEvent.KEYCODE_MEDIA_REWIND)
            ButtonAction.LOUDER -> adjust(AudioManager.ADJUST_RAISE)
            ButtonAction.QUIETER -> adjust(AudioManager.ADJUST_LOWER)
            ButtonAction.MUTE -> adjust(AudioManager.ADJUST_TOGGLE_MUTE)
            ButtonAction.ASSISTANT -> runCatching {
                context.startActivity(Intent(Intent.ACTION_VOICE_COMMAND).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            else -> Unit
        }
    }

    private fun key(code: Int) {
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }

    private fun adjust(direction: Int) {
        runCatching { audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI) }
    }

    var volume: Int
        get() = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        set(value) {
            // Wirft im „Nicht stören“-Modus auf manchen Geräten.
            runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, value, 0) }
        }
}

/** Macht die Musik leiser oder pausiert sie, solange du sprichst. */
class ConversationReaction(private val media: MediaControl, private val scope: CoroutineScope) {
    private var original: Int? = null
    private var ducked = 0
    private var paused = false
    private var timer: Job? = null

    /** @param action „leiser“, „pause“ oder „nichts“ */
    fun onTalk(talk: Talk, action: String, percent: Int) {
        when (talk) {
            Talk.START -> {
                if (original == null && !paused && media.playing) {
                    when (action) {
                        "leiser" -> {
                            val now = media.volume
                            original = now
                            val quiet = (now * (100 - percent) / 100f).roundToInt()
                            ducked = if (percent < 100 && now > 0) quiet.coerceAtLeast(1) else quiet
                            media.volume = ducked
                        }
                        "pause" -> {
                            paused = true
                            media.pause()
                        }
                    }
                }
                restoreAfter(120_000)
            }
            Talk.RESUME -> restoreAfter(120_000)
            // Das Ende-Signal geht mit nur einem Hörer verloren, darum die kurze Frist.
            Talk.HOLD -> restoreAfter(6_000)
            Talk.STOP -> restore()
        }
    }

    private fun restoreAfter(millis: Long) {
        timer?.cancel()
        if (original == null && !paused) return
        timer = scope.launch {
            delay(millis)
            restore()
        }
    }

    /** @param resume false, wenn die Kopfhörer weg sind: Dann soll das Handy nicht laut losspielen. */
    fun restore(resume: Boolean = true) {
        // Hat jemand zwischendurch selbst geregelt, gilt das.
        original?.let { if (media.volume == ducked) media.volume = it }
        original = null
        if (paused && resume && !media.playing) media.play()
        paused = false
        timer?.cancel()
        timer = null
    }
}

/** Meldet einmal pro Ladevorgang, wenn alles Ladende den Zielwert erreicht hat. */
class ChargedAlert {
    private val charging = mutableSetOf<String>()

    fun onBatteries(batteries: Map<String, Battery?>, target: Int): Boolean {
        batteries.forEach { (slot, battery) ->
            when {
                battery == null -> Unit
                battery.charging && battery.percent < target -> charging += slot
                // Vor dem Ziel herausgenommen
                !battery.charging && battery.percent < target -> charging -= slot
            }
        }
        if (charging.isEmpty() || charging.any { (batteries[it]?.percent ?: 0) < target }) return false
        charging.clear()
        return true
    }

    fun reset() = charging.clear()
}

/** Erinnert ans Laden, wenn beide Hörer zurück in ein fast leeres Case kommen. Regeln nach CAPod (GPL-3.0). */
class CaseAlert {
    private var armed = false

    fun onState(bothInCase: Boolean?, case: Battery?, limit: Int): Boolean {
        if (bothInCase == false) armed = true
        if (!armed || bothInCase != true || case == null) return false
        armed = false
        return !case.charging && case.percent <= limit
    }

    fun reset() {
        armed = false
    }
}

/** @param rate Prozent pro Stunde, @param count Anzahl der Messungen. */
data class Pace(val rate: Float, val count: Int) {
    fun blend(new: Float) = Pace(if (count == 0) new else rate * 0.7f + new * 0.3f, count + 1)
}

/**
 * Lernt, wie schnell ein Akku leer oder voll wird. Eine Messung beginnt immer genau dann,
 * wenn die Anzeige umspringt, sonst wäre der erste Prozentpunkt ungenau.
 */
class PaceMeter {
    private var key: String? = null
    private var last = 0
    private var from: Pair<Long, Int>? = null

    /** @param newKey wofür gemessen wird, null bei ungeeignetem Zustand. Liefert Prozent pro Stunde. */
    fun onPercent(newKey: String?, percent: Int, rising: Boolean, now: Long): Float? {
        if (newKey != key) {
            key = newKey
            from = null
            last = percent
            return null
        }
        if (newKey == null || percent == last) return null
        val forward = (percent > last) == rising
        last = percent
        val start = from
        if (!forward || start == null) {
            from = now to percent
            return null
        }
        val points = kotlin.math.abs(percent - start.second)
        val minutes = (now - start.first) / 60_000f
        if (points < 3 || minutes < 3) return null
        from = now to percent
        return (points / minutes * 60).takeIf { it in if (rising) 10f..600f else 1f..100f }
    }
}
