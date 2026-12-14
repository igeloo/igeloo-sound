// Steuerprotokoll nach CAPod und LibrePods (beide GPL-3.0).
package de.igeloo.sound.protocol

enum class BatterySlot(val wire: Int) { SINGLE(1), RIGHT(2), LEFT(4), CASE(8) }

/** Gesprächsphase, gemeldet von den Kopfhörern. */
enum class Talk { START, RESUME, HOLD, STOP }

/** Drei Regler, 50 ist neutral. Ausgeschaltet gilt die normale Abstimmung. */
data class Eq(val on: Boolean, val low: Int, val mid: Int, val high: Int)

sealed interface AapEvent {
    /** Slots ohne gültigen Wert fehlen. */
    data class Batteries(val levels: Map<BatterySlot, Battery>) : AapEvent

    /** Der erste Hörer ist der mit dem Mikrofon. */
    data class Worn(val primary: Place, val secondary: Place) : AapEvent {
        val count: Int get() = listOf(primary, secondary).count { it == Place.EAR }
    }
    data class Microphone(val left: Boolean) : AapEvent
    data class Mode(val mode: AncMode) : AapEvent
    data class Setting(val setting: PodSetting, val value: Int) : AapEvent
    data class Equalizer(val eq: Eq) : AapEvent
    data class Conversation(val talk: Talk) : AapEvent
    data class Devices(val addresses: List<String>) : AapEvent

    /** Woher der Ton gerade kommt, null bei Stille. */
    data class Source(val address: String?) : AapEvent

    /** @param press 0 einmal, 1 zweimal, 2 dreimal, 3 gehalten */
    data class Stem(val press: Int, val left: Boolean) : AapEvent
    data object Asleep : AapEvent

    /** Kopfbewegungen, siehe [RtBuddyMotion]. */
    class Motion(val payload: ByteArray) : AapEvent
    data class Info(
        val name: String,
        val modelNumber: String,
        val firmware: String,
        val serial: String = "",
        val pendingFirmware: String = "",
        val leftSerial: String = "",
        val rightSerial: String = "",
    ) : AapEvent
    class Keys(val irk: ByteArray?, val enc: ByteArray?) : AapEvent
}

object Aap {
    const val PSM = 0x1001

    private const val CTRL_MODE = 0x0D

    /** Begrüßung, Benachrichtigungen einschalten, Zusatzfunktionen freischalten, Schlüssel anfragen. */
    val handshake: List<ByteArray> = listOf(
        bytes(0, 0, 4, 0, 1, 0, 2, 0, 0, 0, 0, 0, 0, 0, 0, 0),
        bytes(4, 0, 4, 0, 0x0F, 0, 0xFF, 0xFF, 0xEF, 0xFF),
        bytes(4, 0, 4, 0, 0x0F, 0, 0xFF, 0xFF, 0xFF, 0xFF),
        bytes(4, 0, 4, 0, 0x4D, 0, 0xD7, 0, 0, 0, 0, 0, 0, 0),
        bytes(4, 0, 4, 0, 0x30, 0, 5, 0),
    )

    /** Lässt die Kopfhörer Akku und Lage neu melden. */
    val askState: ByteArray = handshake[2]

    /** Antwort auf die Begrüßung. Was vorher gesendet wurde, verwerfen manche Modelle. */
    fun isWelcome(raw: ByteArray): Boolean = raw.size >= 4 && raw.u(0) == 1 && raw.u(1) == 0 && raw.u(2) == 4

    fun setMode(mode: AncMode) = bytes(4, 0, 4, 0, 9, 0, CTRL_MODE, mode.wire, 0, 0, 0)

    fun setEq(eq: Eq) = bytes(
        4, 0, 4, 0, 0x63, 0, 5, 0, 1, if (eq.on) 2 else 1,
        eq.low.coerceIn(0, 100), eq.mid.coerceIn(0, 100), eq.high.coerceIn(0, 100),
    )

    /** Ändert den Namen in den Kopfhörern. Er gilt dann für alle Geräte. */
    fun rename(name: String): ByteArray {
        val text = name.toByteArray(Charsets.UTF_8)
        require(text.size in 1..127)
        return bytes(4, 0, 4, 0, 0x1A, 0, 1, text.size, 0) + text
    }

    /** Nur Nachrichten-Pakete belegen, dass die Verbindung wirklich steht. */
    fun isMessage(raw: ByteArray): Boolean = raw.size >= 6 && raw.u(0) == 4 && raw.u(1) == 0

    fun decode(raw: ByteArray): AapEvent? {
        if (!isMessage(raw)) return null
        val p = raw.copyOfRange(6, raw.size)
        return when (raw.u(4) or (raw.u(5) shl 8)) {
            0x04 -> batteries(p)
            0x06 -> if (p.size < 2) null else AapEvent.Worn(place(p.u(0)), place(p.u(1)))
            0x08 -> if (p.size < 4 || p.u(1) != 0) null else when (p.u(0)) {
                1 -> AapEvent.Microphone(left = true)
                2 -> AapEvent.Microphone(left = false)
                else -> null
            }
            0x09 -> control(p)
            0x0E -> if (p.size < 7) null else AapEvent.Source(if (p.u(6) in 1..2) mac(p, 0) else null)
            0x17 -> AapEvent.Motion(p)
            0x19 -> if (p.size < 2 || p.u(0) !in 5..8 || p.u(1) !in 1..2) null else AapEvent.Stem(p.u(0) - 5, p.u(1) == 1)
            0x1D -> info(p)
            0x2E -> if (p.size < 3) null else {
                AapEvent.Devices((0 until p.u(2)).map { 3 + it * 8 }.filter { it + 8 <= p.size }.map { mac(p, it) })
            }
            0x31 -> keys(p)
            0x4B -> conversation(p)
            0x57 -> AapEvent.Asleep
            0x63 -> if (p.size < 7 || p.u(3) !in 1..2) null else {
                AapEvent.Equalizer(Eq(p.u(3) == 2, minOf(p.u(4), 100), minOf(p.u(5), 100), minOf(p.u(6), 100)))
            }
            else -> null
        }
    }

    private fun place(wire: Int) = when (wire) {
        0 -> Place.EAR
        1 -> Place.OUT
        2 -> Place.CASE
        else -> Place.GONE
    }

    private fun mac(p: ByteArray, from: Int) = (from until from + 6).joinToString(":") { "%02X".format(p.u(it)) }

    private fun batteries(p: ByteArray): AapEvent? {
        if (p.isEmpty()) return null
        val levels = mutableMapOf<BatterySlot, Battery>()
        for (i in 0 until p.u(0)) {
            val o = 1 + i * 5
            if (o + 5 > p.size) break
            val slot = BatterySlot.entries.firstOrNull { it.wire == p.u(o) } ?: continue
            val percent = p.u(o + 2)
            // 127 und 255 sind Platzhalter, Status 4 bedeutet getrennt.
            if (percent > 100 || p.u(o + 3) == 4) continue
            levels[slot] = Battery(percent, charging = p.u(o + 3) == 1 || p.u(o + 3) == 5, exact = true)
        }
        return AapEvent.Batteries(levels)
    }

    private fun control(p: ByteArray): AapEvent? = when {
        p.size < 2 -> null
        p.u(0) == CTRL_MODE -> AncMode.fromWire(p.u(1))?.let(AapEvent::Mode)
        else -> PodSetting.read(p)
    }

    private fun conversation(p: ByteArray): AapEvent? {
        val status = when {
            p.size == 1 -> p.u(0)
            p.size == 4 && p.u(0) == 2 && p.u(1) == 0 && p.u(2) == 1 -> p.u(3)
            else -> return null
        }
        return AapEvent.Conversation(
            when (status) {
                1, 2 -> Talk.START
                5 -> Talk.RESUME
                6, 8, 9 -> Talk.STOP
                else -> Talk.HOLD
            },
        )
    }

    private fun info(p: ByteArray): AapEvent? {
        // Davor stehen ein paar Binärbytes, dann nullterminierte Texte.
        val start = p.indices.firstOrNull { p.u(it) in 0x20..0x7E } ?: return null
        val parts = mutableListOf<String>()
        var from = start
        while (parts.size < 11 && from < p.size) {
            var to = from
            while (to < p.size && p[to] != 0.toByte()) to++
            if (to > from) parts += String(p, from, to - from, Charsets.UTF_8)
            from = to + 1
        }
        if (parts.size < 4) return null
        fun part(i: Int) = parts.getOrElse(i) { "" }.trim()
        val firmware = part(4)
        return AapEvent.Info(
            part(0), part(1), firmware, serial = part(3), pendingFirmware = part(5).takeIf { it != firmware }.orEmpty(),
            leftSerial = part(8), rightSerial = part(9),
        )
    }

    private fun keys(p: ByteArray): AapEvent? {
        if (p.isEmpty()) return null
        var irk: ByteArray? = null
        var enc: ByteArray? = null
        var o = 1
        for (i in 0 until p.u(0)) {
            if (o + 4 > p.size) break
            val type = p.u(o)
            val end = o + 4 + p.u(o + 2)
            if (end > p.size) break
            val key = p.copyOfRange(o + 4, end)
            if (key.size == 16) when (type) { 1 -> irk = key; 4 -> enc = key }
            o = end
        }
        return if (irk == null && enc == null) null else AapEvent.Keys(irk, enc)
    }

    private fun bytes(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }
}
