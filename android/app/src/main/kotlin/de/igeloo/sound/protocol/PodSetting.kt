// Kennungen und Werte nach CAPod (github.com/d4rken-org/capod, GPL-3.0).
package de.igeloo.sound.protocol

/**
 * Einstellungen, die in den Kopfhörern selbst gespeichert sind.
 * Nach außen gilt: Schalter sind 0 oder 1, alles andere hat seinen Zahlenwert.
 */
enum class PodSetting(val id: Int, val range: IntRange, private val kind: Kind = Kind.NUMBER) {
    MIC(0x01, 0..2),
    EAR_DETECTION(0x0A, 0..1, Kind.SWITCH),
    PRESS_SPEED(0x17, 0..2),
    HOLD(0x18, 0..2),

    /** Bitmaske aus [AncMode.bit]. */
    CYCLE(0x1A, 0..15),
    ONE_BUD(0x1B, 0..1, Kind.SWITCH),
    CHIME(0x1F, 15..100),
    SWIPE_LENGTH(0x23, 0..2),

    /** 3: einmal drücken schaltet stumm, zweimal legt auf. 2: umgekehrt. */
    CALLS(0x24, 2..3, Kind.CALLS),
    SWIPE(0x25, 0..1, Kind.SWITCH),
    PERSONAL_VOLUME(0x26, 0..1, Kind.SWITCH),
    CONVERSATION(0x28, 0..1, Kind.SWITCH),

    /** 100 = stärkste Dämpfung. Auf dem Funkweg ist es andersherum. */
    STRENGTH(0x2E, 0..100, Kind.INVERTED),
    ALLOW_OFF(0x34, 0..1, Kind.SWITCH),
    SLEEP(0x35, 0..1, Kind.SWITCH),

    /** Bitmaske der Druckarten, die an das Handy statt an die Kopfhörer gehen. */
    STEM(0x39, 0..15),
    CHARGE_LIMIT(0x3B, 0..1, Kind.SWITCH),
    ;

    enum class Kind { SWITCH, NUMBER, INVERTED, CALLS }

    /** Wird im geschlossenen Case gebraucht, darf also nicht auf das Einsetzen warten. */
    val anytime: Boolean get() = this == CHARGE_LIMIT

    fun encode(value: Int): ByteArray {
        val v = value.coerceIn(range)
        val (a, b) = when (kind) {
            Kind.SWITCH -> (if (v == 1) 1 else 2) to 0
            Kind.NUMBER -> v to 0
            Kind.INVERTED -> 100 - v to 0
            Kind.CALLS -> 0x20 to v
        }
        return byteArrayOf(4, 0, 4, 0, 9, 0, id.toByte(), a.toByte(), b.toByte(), 0, 0)
    }

    private fun decode(p: ByteArray): Int? = when (kind) {
        Kind.SWITCH -> when (p.u(1)) { 1 -> 1; 2 -> 0; else -> null }
        Kind.NUMBER -> p.u(1).takeIf { it in range }
        Kind.INVERTED -> 100 - p.u(1).coerceIn(0, 100)
        Kind.CALLS -> if (p.size < 3) null else when (p.u(1)) {
            0x00, 0x20 -> p.u(2).takeIf { it in range }
            0x21 -> when (p.u(2)) { 0x23 -> 3; 0x22 -> 2; else -> null }
            else -> null
        }
    }

    companion object {
        fun read(p: ByteArray): AapEvent.Setting? {
            val setting = entries.firstOrNull { it.id == p.u(0) } ?: return null
            return setting.decode(p)?.let { AapEvent.Setting(setting, it) }
        }

        private val PRESS = setOf(PRESS_SPEED, HOLD)
        private val MODES = setOf(CYCLE, ALLOW_OFF)
        val GEN_1 = setOf(MIC, EAR_DETECTION)
        val GEN_3 = GEN_1 + PRESS + CHIME + CALLS
        val GEN_4 = GEN_3 + SLEEP
        val GEN_4_ANC = GEN_4 + MODES + CONVERSATION + ONE_BUD + PERSONAL_VOLUME + STRENGTH + STEM
        val GEN_5 = PRESS + MODES + CONVERSATION + STRENGTH
        val GEN_5_WIRELESS = GEN_5 + SWIPE + SWIPE_LENGTH
        val PRO_1 = GEN_3 + MODES + ONE_BUD
        val PRO_2 = GEN_4_ANC + SWIPE + SWIPE_LENGTH
        val PRO_3 = PRO_2 + CHARGE_LIMIT
        val MAX_1 = PRESS + MODES + CHIME + EAR_DETECTION
        val MAX_2 = MAX_1 + CONVERSATION + PERSONAL_VOLUME + STRENGTH
    }
}
