package de.igeloo.sound.core

import android.Manifest
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.util.Base64
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import de.igeloo.sound.protocol.Activity
import de.igeloo.sound.protocol.AncMode
import de.igeloo.sound.protocol.Battery
import de.igeloo.sound.protocol.Eq
import de.igeloo.sound.protocol.Lid
import de.igeloo.sound.protocol.Place
import de.igeloo.sound.protocol.PodModel
import de.igeloo.sound.protocol.PodSetting
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

enum class Link {
    /** Nichts in Sicht. */
    NONE,

    /** Nur das BLE-Signal, nicht mit diesem Handy verbunden. */
    NEARBY,

    /** Ton verbunden, Steuerung wird aufgebaut. */
    CONNECTING,

    /** Ton verbunden, aber dieses Handy kann nicht steuern. */
    BASIC,

    /** Volle Steuerung. */
    FULL,
}

data class PodsState(
    val bluetoothOn: Boolean = true,
    val link: Link = Link.NONE,
    val address: String? = null,
    val name: String? = null,
    val model: PodModel? = null,
    val left: Battery? = null,
    val right: Battery? = null,
    val case: Battery? = null,
    val single: Battery? = null,
    val worn: Int? = null,
    /** Ort des Hörers mit dem Mikrofon und des anderen. */
    val primary: Place? = null,
    val secondary: Place? = null,
    val micLeft: Boolean? = null,
    /** Empfang, 0 bis 3 Balken. */
    val signal: Int? = null,
    /** Wann zuletzt ein Akkustand kam (Uhrzeit in ms), getrennt fürs Case: Es meldet sich nur, wenn ein Hörer darin liegt. */
    val updatedAt: Long? = null,
    val caseAt: Long? = null,
    /** Deckel des Case, null wenn unbekannt. */
    val lid: Lid? = null,
    val activity: Activity? = null,
    val mode: AncMode? = null,
    val pendingMode: AncMode? = null,
    val modeRejected: Boolean = false,
    val values: Map<PodSetting, Int> = emptyMap(),
    /** Nur gesetzt, wenn die Kopfhörer einen Equalizer gemeldet haben. */
    val eq: Eq? = null,
    val devices: List<String> = emptyList(),
    val source: String? = null,
    val deviceName: String? = null,
    val firmware: String? = null,
    val pendingFirmware: String? = null,
    val serial: String? = null,
    val leftSerial: String? = null,
    val rightSerial: String? = null,
) {
    val hasBattery: Boolean get() = listOfNotNull(left, right, case, single).isNotEmpty()

    /** Die Kopfhörer nehmen Befehle erst an, wenn sie getragen werden. */
    val waitingForEar: Boolean get() = worn == 0

    val leftPlace: Place? get() = micLeft?.let { if (it) primary else secondary }
    val rightPlace: Place? get() = micLeft?.let { if (it) secondary else primary }
    val bothInCase: Boolean? get() = if (primary == null || secondary == null) null else primary == Place.CASE && secondary == Place.CASE

    /** „Aus“ fehlt, wenn es in den Kopfhörern gesperrt ist. */
    val modes: List<AncMode>
        get() = model?.modes.orEmpty().filter { it != AncMode.OFF || values[PodSetting.ALLOW_OFF] != 0 || mode == AncMode.OFF }

    /** Nächster Modus beim Durchschalten. */
    val nextMode: AncMode?
        get() {
            val mask = values[PodSetting.CYCLE]?.takeIf { it.countOneBits() >= 2 } ?: 0b1110
            val cycle = modes.filter { it.bit and mask != 0 }
            return if (cycle.size < 2) null else cycle[(cycle.indexOf(pendingMode ?: mode) + 1) % cycle.size]
        }
}

/** Fremde Kopfhörer in Reichweite. */
data class Nearby(val model: PodModel, val battery: String, val signal: Int)

/** Alle Einstellungen der App. Fehlende oder ungültige Werte fallen auf die Vorgabe zurück. */
class Settings(private val values: Map<String, Any>) {
    fun on(name: String): Boolean = get(name) as Boolean
    fun number(name: String): Int = get(name) as Int
    fun text(name: String): String = get(name) as String
    fun all(): Map<String, Any> = DEFAULTS.keys.associateWith(::get)
    fun get(name: String): Any = values[name] ?: DEFAULTS.getValue(name)

    /** Nimmt nur bekannte Namen mit gültigem Wert an. */
    fun with(name: String, value: Any?): Settings? {
        val default = DEFAULTS[name] ?: return null
        val ok = when (default) {
            is Boolean -> value is Boolean
            is Int -> value is Int && value in NUMBERS.getValue(name)
            else -> value is String && value in choices(name)
        }
        return if (ok) Settings(values + (name to value!!)) else null
    }

    override fun equals(other: Any?) = other is Settings && other.all() == all()
    override fun hashCode() = all().hashCode()

    companion object {
        /** Belegbare Tasten: links/rechts, dann einmal, zweimal, dreimal, halten. */
        val BUTTONS = listOf("L", "R").flatMap { side -> (0..3).map { "taste$side$it" } }

        val DEFAULTS: Map<String, Any> = mapOf(
            "onboarded" to false,
            "design" to "auto",
            // Reaktionen
            "autoPause" to true, "autoPlay" to true, "beimEinsetzen" to false, "einHoerer" to false,
            "einerTransparent" to false,
            "schlafPause" to true, "sprechen" to "leiser", "leiserUm" to 60,
            "autoVerbinden" to false, "verbindenWenn" to "gesehen",
            "gesten" to false,
            // Popup
            "popup" to true, "popupVerbunden" to false,
            // Akku
            "laufzeit" to true, "geladen" to false, "geladenAb" to 100, "geladenWas" to "alles", "caseLeer" to false, "caseAb" to 20,
        ) + BUTTONS.associateWith { "standard" }

        private val NUMBERS = mapOf("leiserUm" to 10..100, "geladenAb" to 50..100, "caseAb" to 10..50)

        private fun choices(name: String): Collection<String> = when (name) {
            "design" -> setOf("auto", "hell", "dunkel")
            "sprechen" -> setOf("nichts", "leiser", "pause")
            "verbindenWenn" -> setOf("gesehen", "case", "ohr")
            "geladenWas" -> setOf("alles", "hoerer", "case")
            else -> ButtonAction.entries.map { it.key }
        }
    }
}

enum class ButtonAction(val key: String) {
    /** Macht, was die Kopfhörer ab Werk tun. */
    DEFAULT("standard"),
    PLAY_PAUSE("pause"), NEXT("weiter"), PREVIOUS("zurueck"),
    LOUDER("lauter"), QUIETER("leiser"), MUTE("stumm"),
    STOP("stopp"), FORWARD("vorspulen"), REWIND("zurueckspulen"),
    CYCLE("modus"), TRANSPARENCY("transparenz"), ASSISTANT("assistent"), NOTHING("nichts"),
    ;

    companion object {
        fun of(key: String) = entries.first { it.key == key }
    }
}

/** Ein Paar, das schon einmal mit diesem Handy zu sehen war. */
class KnownPods(
    val address: String,
    val name: String?,
    val model: PodModel?,
    val seenAt: Long,
    val battery: String,
)

class PodKeys(val irk: ByteArray, val enc: ByteArray?)

/** Nie ändern, sonst sind nach einem Update alle Einstellungen weg. */
private const val SPEICHER = "igeloo_sound"

/** Einstellungen und die eigenen Kopfhörer. Bleibt auf dem Gerät. */
class Store(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences(SPEICHER, Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(
        prefs.all.entries.fold(Settings(emptyMap())) { s, (name, value) -> s.with(name, value) ?: s },
    )

    /** Zählt hoch, sobald sich an den gemerkten Kopfhörern etwas ändert. */
    val revision = MutableStateFlow(0)
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    fun set(name: String, value: Any?): Boolean {
        save(_settings.value.with(name, value) ?: return false)
        return true
    }

    private fun save(s: Settings) {
        _settings.value = s
        prefs.edit { s.all().forEach { (name, value) -> putAny(name, value) } }
    }

    fun keys(address: String): PodKeys? {
        val irk = bytes("irk.$address") ?: return null
        return PodKeys(irk, bytes("enc.$address"))
    }

    fun saveKeys(address: String, irk: ByteArray?, enc: ByteArray?) = prefs.edit {
        irk?.let { putString("irk.$address", Base64.encodeToString(it, Base64.NO_WRAP)) }
        enc?.let { putString("enc.$address", Base64.encodeToString(it, Base64.NO_WRAP)) }
    }

    fun model(address: String): PodModel? =
        prefs.getString("model.$address", null)?.let { name -> PodModel.entries.firstOrNull { it.name == name } }

    fun saveModel(address: String, model: PodModel) = prefs.edit { putString("model.$address", model.name) }

    /** Zuletzt bekannte Einstellungen der Kopfhörer. Manche melden sie nie von selbst. */
    fun values(address: String): Map<PodSetting, Int> =
        prefs.getString("werte.$address", null).orEmpty().split(";").mapNotNull { pair ->
            val (name, value) = pair.split("=").takeIf { it.size == 2 } ?: return@mapNotNull null
            val setting = PodSetting.entries.firstOrNull { it.name == name } ?: return@mapNotNull null
            value.toIntOrNull()?.let { setting to it }
        }.toMap()

    fun saveValues(address: String, values: Map<PodSetting, Int>) =
        prefs.edit { putString("werte.$address", values.entries.joinToString(";") { "${it.key.name}=${it.value}" }) }

    /** Gelerntes Entlade- und Ladetempo: Prozent pro Stunde und Anzahl der Messungen. */
    fun pace(address: String, key: String): Pace? =
        prefs.getString("tempo$key.$address", null)?.split(";")?.let { (rate, count) -> Pace(rate.toFloat(), count.toInt()) }

    fun savePace(address: String, key: String, pace: Pace) = prefs.edit { putString("tempo$key.$address", "${pace.rate};${pace.count}") }

    fun forgetPace(address: String) {
        prefs.edit { prefs.all.keys.filter { it.startsWith("tempo") && it.endsWith(".$address") }.forEach(::remove) }
        revision.value++
    }

    /** Eigener Name, sonst der aus Bluetooth. */
    fun name(address: String): String? =
        prefs.getString("eigenname.$address", null) ?: prefs.getString("btname.$address", null)

    fun saveBluetoothName(address: String, name: String) {
        if (prefs.getString("btname.$address", null) == name) return
        prefs.edit { putString("btname.$address", name) }
        revision.value++
    }

    fun rename(address: String, name: String?) {
        prefs.edit { if (name.isNullOrBlank()) remove("eigenname.$address") else putString("eigenname.$address", name.trim().take(40)) }
        revision.value++
    }

    fun saveSeen(address: String, battery: String, at: Long = System.currentTimeMillis()) {
        if (prefs.getString("akku.$address", null) == battery && at - prefs.getLong("gesehen.$address", 0) < 60_000) return
        prefs.edit { putString("akku.$address", battery).putLong("gesehen.$address", at) }
        revision.value++
    }

    /** Das Case meldet sich nur, wenn ein Hörer drin liegt. Darum bleibt der letzte Stand auch über einen Neustart. */
    fun lastCase(address: String): Pair<Battery, Long>? =
        prefs.getString("case.$address", null)?.split(";")?.takeIf { it.size == 3 }?.let { (percent, exact, at) ->
            Battery(percent.toIntOrNull() ?: return null, charging = false, exact = exact == "true") to (at.toLongOrNull() ?: return null)
        }

    fun saveCase(address: String, case: Battery, at: Long) {
        val old = lastCase(address)
        if (old != null && old.first == case.copy(charging = false) && at - old.second < 60_000) return
        prefs.edit { putString("case.$address", "${case.percent};${case.exact};$at") }
    }

    fun known(): List<KnownPods> = prefs.all.keys.filter { it.startsWith("gesehen.") }.map {
        val address = it.removePrefix("gesehen.")
        KnownPods(address, name(address), model(address), prefs.getLong(it, 0), prefs.getString("akku.$address", null).orEmpty())
    }.sortedByDescending { it.seenAt }

    /** Vergisst ein Paar. Das Ergebnis macht es rückgängig. */
    fun forget(address: String): () -> Unit {
        val old = prefs.all.filterKeys { it.endsWith(".$address") }
        prefs.edit { old.keys.forEach(::remove) }
        revision.value++
        return { put(old) }
    }

    // Sicherung: Einstellungen und Namen. Die Schlüssel bleiben hier, die Kopfhörer liefern sie beim Verbinden neu.

    fun backup(): String {
        val pods = JSONArray()
        known().forEach { p ->
            pods.put(
                JSONObject().put("id", p.address).put("eigenname", prefs.getString("eigenname.${p.address}", null))
                    .put("btname", prefs.getString("btname.${p.address}", null)).put("modell", p.model?.name)
                    .put("akku", p.battery).put("gesehen", p.seenAt),
            )
        }
        return JSONObject().put("app", SPEICHER).put("format", 1)
            .put("einstellungen", JSONObject(_settings.value.all() - LOCAL))
            .put("kopfhoerer", pods).toString(2)
    }

    /** Spielt eine Sicherung ein. Prüft erst alles, bevor sich etwas ändert. Das Ergebnis macht es rückgängig. */
    fun restore(text: String): () -> Unit {
        val json = JSONObject(text)
        require(json.optString("app") == SPEICHER) { "Keine Sicherung dieser App" }
        val before = _settings.value
        val saved = json.getJSONObject("einstellungen")
        var after = LOCAL.fold(Settings(emptyMap())) { s, name -> s.with(name, before.get(name))!! }
        // Unbekannte Namen stammen aus einer neueren Version und werden übergangen.
        saved.keys().asSequence().filter { it !in LOCAL }.forEach { name -> after = after.with(name, saved.get(name)) ?: after }
        val values = mutableMapOf<String, Any>()
        val pods = json.getJSONArray("kopfhoerer")
        for (i in 0 until pods.length()) {
            val p = pods.getJSONObject(i)
            val id = p.getString("id")
            require(ADDRESS.matches(id)) { "Unbekannte Kennung" }
            fun text(key: String) = if (p.isNull(key)) null else p.getString(key).take(80)
            text("eigenname")?.let { values["eigenname.$id"] = it }
            text("btname")?.let { values["btname.$id"] = it }
            text("modell")?.takeIf { m -> PodModel.entries.any { it.name == m } }?.let { values["model.$id"] = it }
            values["akku.$id"] = text("akku").orEmpty()
            values["gesehen.$id"] = p.getLong("gesehen")
        }
        val old = prefs.all.filterKeys { key -> PODS.any(key::startsWith) }
        prefs.edit { old.keys.forEach(::remove) }
        put(values)
        save(after)
        return {
            prefs.edit { values.keys.forEach(::remove) }
            put(old)
            save(before)
        }
    }

    private fun put(values: Map<String, Any?>) {
        prefs.edit { values.forEach { (key, value) -> putAny(key, value) } }
        revision.value++
    }

    private fun SharedPreferences.Editor.putAny(key: String, value: Any?) {
        when (value) {
            is Boolean -> putBoolean(key, value)
            is Int -> putInt(key, value)
            is Long -> putLong(key, value)
            is String -> putString(key, value)
        }
    }

    private companion object {
        val ADDRESS = Regex("([0-9A-F]{2}:){5}[0-9A-F]{2}")
        val PODS = listOf("eigenname.", "btname.", "model.", "akku.", "gesehen.")

        /** Hängt an Berechtigungen dieses Handys und gehört nicht in die Sicherung. */
        val LOCAL = setOf("onboarded", "gesten")
    }

    private fun bytes(key: String) = prefs.getString(key, null)?.let { Base64.decode(it, Base64.NO_WRAP) }
}

object Permissions {
    /** Ohne diese geht nichts. */
    val required: List<String> =
        if (Build.VERSION.SDK_INT >= 31) {
            listOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN)
        } else {
            listOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }

    val all: List<String> =
        if (Build.VERSION.SDK_INT >= 33) required + Manifest.permission.POST_NOTIFICATIONS else required

    /** Nur für Kopfgesten. Wird erst gefragt, wenn jemand sie einschaltet. */
    val calls: List<String> = listOf(Manifest.permission.READ_PHONE_STATE, Manifest.permission.ANSWER_PHONE_CALLS)

    fun granted(context: Context, list: List<String> = required): Boolean = list.all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }
}
