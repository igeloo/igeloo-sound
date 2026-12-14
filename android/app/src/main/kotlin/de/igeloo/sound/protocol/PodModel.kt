// Modell- und Funktionsdaten nach CAPod (github.com/d4rken-org/capod, GPL-3.0).
package de.igeloo.sound.protocol

enum class AncMode(val wire: Int, val label: String, val bit: Int) {
    OFF(1, "Aus", 1),
    ON(2, "ANC", 2),
    TRANSPARENCY(3, "Transparenz", 4),
    ADAPTIVE(4, "Adaptiv", 8),
    ;

    companion object {
        fun fromWire(value: Int): AncMode? = entries.firstOrNull { it.wire == value }
    }
}

/**
 * @param code Gerätekennung aus dem BLE-Signal.
 * @param hours angegebene Laufzeit mit Geräuschkontrolle, [hoursOff] ohne.
 * @param chargeRate Ladetempo in Prozent pro Stunde.
 * @param refills so oft lädt das volle Case beide Hörer.
 */
enum class PodModel(
    val label: String,
    val code: Int,
    val dual: Boolean = false,
    val ear: Boolean = false,
    val anc: Boolean = false,
    val adaptive: Boolean = false,
    val settings: Set<PodSetting> = emptySet(),
    val gestures: Boolean = false,
    val hours: Float? = null,
    val hoursOff: Float? = hours,
    val chargeRate: Float? = null,
    val refills: Float? = null,
    val numbers: Set<String> = emptySet(),
) {
    AIRPODS_1(
        "AirPods 1", 0x0220, dual = true, ear = true, settings = PodSetting.GEN_1,
        hours = 5f, chargeRate = 240f, refills = 3.8f, numbers = setOf("A1523", "A1722"),
    ),
    AIRPODS_2(
        "AirPods 2", 0x0F20, dual = true, ear = true, settings = PodSetting.GEN_1,
        hours = 5f, chargeRate = 240f, refills = 3.8f, numbers = setOf("A2031", "A2032"),
    ),
    AIRPODS_3(
        "AirPods 3", 0x1320, dual = true, ear = true, settings = PodSetting.GEN_3,
        hours = 6f, chargeRate = 200f, refills = 4f, numbers = setOf("A2564", "A2565"),
    ),
    AIRPODS_4(
        "AirPods 4", 0x1920, dual = true, ear = true, settings = PodSetting.GEN_4, gestures = true,
        hours = 5f, chargeRate = 240f, refills = 5f, numbers = setOf("A3050", "A3053", "A3054"),
    ),
    AIRPODS_4_ANC(
        "AirPods 4 (ANC)", 0x1B20, dual = true, ear = true, anc = true, adaptive = true, settings = PodSetting.GEN_4_ANC,
        gestures = true, hours = 4f, hoursOff = 5f, chargeRate = 240f, refills = 4f, numbers = setOf("A3055", "A3056", "A3057"),
    ),
    AIRPODS_5(
        "AirPods 5", 0x3620, dual = true, ear = true, anc = true, adaptive = true, settings = PodSetting.GEN_5,
        gestures = true, hours = 4f, hoursOff = 6f, chargeRate = 200f, refills = 4f,
    ),
    AIRPODS_5_WIRELESS(
        "AirPods 5", 0x3020, dual = true, ear = true, anc = true, adaptive = true, settings = PodSetting.GEN_5_WIRELESS,
        gestures = true, hours = 4f, hoursOff = 6f, chargeRate = 200f, refills = 4f,
    ),
    PRO_1(
        "AirPods Pro", 0x0E20, dual = true, ear = true, anc = true, settings = PodSetting.PRO_1,
        hours = 4.5f, hoursOff = 5f, chargeRate = 240f, numbers = setOf("A2083", "A2084"),
    ),
    PRO_2(
        "AirPods Pro 2", 0x1420, dual = true, ear = true, anc = true, adaptive = true, settings = PodSetting.PRO_2,
        gestures = true, hours = 6f, chargeRate = 200f, refills = 4f, numbers = setOf("A2698", "A2699", "A2931"),
    ),
    PRO_2_USBC(
        "AirPods Pro 2 (USB-C)", 0x2420, dual = true, ear = true, anc = true, adaptive = true, settings = PodSetting.PRO_2,
        gestures = true, hours = 6f, chargeRate = 200f, refills = 4f, numbers = setOf("A3047", "A3048", "A3049"),
    ),
    PRO_3(
        "AirPods Pro 3", 0x2720, dual = true, ear = true, anc = true, adaptive = true, settings = PodSetting.PRO_3,
        gestures = true, hours = 8f, chargeRate = 150f, refills = 2f, numbers = setOf("A3063", "A3064", "A3065"),
    ),
    MAX(
        "AirPods Max", 0x0A20, ear = true, anc = true, settings = PodSetting.MAX_1, hours = 20f, chargeRate = 90f,
        numbers = setOf("A2096"),
    ),
    MAX_USBC(
        "AirPods Max (USB-C)", 0x1F20, ear = true, anc = true, settings = PodSetting.MAX_1, hours = 20f, chargeRate = 90f,
        numbers = setOf("A3184"),
    ),
    MAX_2(
        "AirPods Max 2", 0x2D20, ear = true, anc = true, adaptive = true, settings = PodSetting.MAX_2, gestures = true,
        hours = 20f, chargeRate = 90f, numbers = setOf("A3454"),
    ),

    BEATS_360("Beats 360", 0x3820, anc = true, settings = setOf(PodSetting.CHIME, PodSetting.CALLS), numbers = setOf("A3577")),
    BEATS_FIT_PRO(
        "Beats Fit Pro", 0x1220, dual = true, ear = true, anc = true, settings = PodSetting.GEN_1,
        numbers = setOf("A2576", "A2577", "A2578"),
    ),
    BEATS_FLEX("Beats Flex", 0x1020, numbers = setOf("A2295")),
    BEATS_SOLO_3("Beats Solo 3", 0x0620, numbers = setOf("A1796")),
    BEATS_SOLO_4("Beats Solo 4", 0x2520, numbers = setOf("A3140")),
    BEATS_SOLO_BUDS("Beats Solo Buds", 0x2620, dual = true, numbers = setOf("A3150", "A3151", "A3153")),
    BEATS_SOLO_PRO("Beats Solo Pro", 0x0C20, anc = true, numbers = setOf("A1881")),
    BEATS_STUDIO_3("Beats Studio 3", 0x0920, anc = true, numbers = setOf("A1914")),
    BEATS_STUDIO_BUDS("Beats Studio Buds", 0x1120, dual = true, anc = true, numbers = setOf("A2512", "A2513", "A2514")),
    BEATS_STUDIO_BUDS_PLUS(
        "Beats Studio Buds+", 0x1620, dual = true, anc = true, numbers = setOf("A2871", "A2872", "A2952"),
    ),
    BEATS_STUDIO_PRO("Beats Studio Pro", 0x1720, anc = true, numbers = setOf("A2924")),
    BEATS_X("BeatsX", 0x0520, numbers = setOf("A1763")),
    POWERBEATS_3("Powerbeats 3", 0x0320, numbers = setOf("A1747")),
    POWERBEATS_4("Powerbeats 4", 0x0D20, numbers = setOf("A2015")),
    POWERBEATS_PRO(
        "Powerbeats Pro", 0x0B20, dual = true, ear = true, settings = setOf(PodSetting.EAR_DETECTION),
        numbers = setOf("A2047", "A2048", "A2453", "A2454"),
    ),
    POWERBEATS_PRO_2(
        "Powerbeats Pro 2", 0x1D20, dual = true, ear = true, anc = true, settings = PodSetting.GEN_1 + PodSetting.SLEEP,
        gestures = true, numbers = setOf("A3157", "A3158", "A3159"),
    ),
    ;

    val modes: List<AncMode>
        get() = when {
            !anc -> emptyList()
            adaptive -> AncMode.entries
            else -> AncMode.entries - AncMode.ADAPTIVE
        }

    /** Welches Bild passt: assets/<bild>_links.png, bei Bügelkopfhörern assets/buegel.png. */
    val picture: String
        get() = when {
            name.startsWith("PRO_") -> "pro"
            name.startsWith("AIRPODS_") -> "klassisch"
            dual || this in setOf(BEATS_FLEX, BEATS_X, POWERBEATS_3, POWERBEATS_4) -> "knopf"
            else -> "buegel"
        }

    companion object {
        fun fromCode(code: Int): PodModel? =
            // Beats Studio 3 sendet ein wechselndes zweites Byte.
            if (code shr 8 == 0x09) BEATS_STUDIO_3 else entries.firstOrNull { it.code == code }

        fun fromNumber(number: String): PodModel? =
            number.trim().uppercase().let { n -> entries.firstOrNull { n in it.numbers } }
    }
}

/** @param exact true bei 1-%-Genauigkeit, false bei den groben 10-%-Schritten aus dem BLE-Signal. */
data class Battery(val percent: Int, val charging: Boolean, val exact: Boolean)

enum class Place { EAR, OUT, CASE, GONE }
