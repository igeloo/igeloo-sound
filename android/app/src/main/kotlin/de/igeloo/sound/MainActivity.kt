package de.igeloo.sound

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import de.igeloo.sound.core.Permissions
import de.igeloo.sound.core.PodsService
import de.igeloo.sound.core.PodsState
import de.igeloo.sound.protocol.AncMode
import de.igeloo.sound.protocol.Battery
import de.igeloo.sound.protocol.Eq
import de.igeloo.sound.protocol.PodSetting
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** Gegenstück zu lib/daten.dart. */
class MainActivity : FlutterActivity() {
    private val app get() = application as SoundApp
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var kanal: MethodChannel? = null
    private var rechteAntwort: MethodChannel.Result? = null
    private var rueckgaengig: (() -> Unit)? = null

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        kanal = MethodChannel(flutterEngine.dartExecutor.binaryMessenger, "igeloo/sound").also { k ->
            k.setMethodCallHandler { ruf, antwort ->
                when (ruf.method) {
                    "rechte" -> rechteFragen(Permissions.all, ANFRAGE, antwort)
                    "telefonRechte" -> rechteFragen(Permissions.calls, ANFRAGE_TELEFON, antwort)
                    else -> antwort.success(ausfuehren(ruf))
                }
            }
        }
        scope.launch {
            combine(
                app.controller.state, app.store.settings, app.store.revision, app.controller.nearby, app.controller.connectBlocked,
            ) { _, _, _, _, _ -> }.collect { melden() }
        }
    }

    override fun cleanUpFlutterEngine(flutterEngine: FlutterEngine) {
        kanal?.setMethodCallHandler(null)
        kanal = null
        super.cleanUpFlutterEngine(flutterEngine)
    }

    override fun onStart() {
        super.onStart()
        app.inForeground = true
        PodsService.start(this)
    }

    override fun onResume() {
        super.onResume()
        melden() // In den Handy-Einstellungen kann sich etwas geändert haben.
    }

    override fun onStop() {
        app.inForeground = false
        super.onStop()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun melden() {
        kanal?.invokeMethod("stand", stand())
    }

    private fun ausfuehren(ruf: MethodCall): Any? {
        val c = app.controller
        val s = app.store
        when (ruf.method) {
            "stand" -> return stand()
            "modus" -> AncMode.entries.firstOrNull { it.name == ruf.arguments }?.let(c::setMode)
            "wert" -> PodSetting.entries.firstOrNull { it.name == ruf.argument<String>("name") }
                ?.let { c.setValue(it, ruf.argument<Int>("wert")!!) }
            "equalizer" -> (ruf.arguments as List<*>).let { (an, tief, mitte, hoch) ->
                c.setEq(Eq(an == true, tief as Int, mitte as Int, hoch as Int))
            }
            "kopfhoererName" -> return c.renameDevice(ruf.arguments as String)
            "laufzeitVergessen" -> c.forgetPace()
            "erneut" -> c.retry()
            "setzen" -> return s.set(ruf.argument("name")!!, ruf.argument<Any>("wert"))
            "umbenennen" -> c.rename(ruf.argument("id")!!, ruf.argument("name"))
            "vergessen" -> {
                rueckgaengig = c.forget(ruf.arguments as String) ?: return false
                return true
            }
            "sicherung" -> return s.backup()
            "einspielen" -> {
                rueckgaengig = runCatching { s.restore(ruf.arguments as String) }.getOrNull() ?: return false
                c.refreshName()
                return true
            }
            "rueckgaengig" -> {
                rueckgaengig?.invoke()
                rueckgaengig = null
                c.refreshName()
            }
            "popupZeigen" -> app.popup.show()
            "link" -> {
                val ziel = Uri.parse(ruf.arguments as String)
                return when (ziel.scheme) {
                    "https" -> oeffnen(Intent(Intent.ACTION_VIEW, ziel))
                    "mailto" -> oeffnen(Intent(Intent.ACTION_SENDTO, ziel))
                    else -> false
                }
            }
            "oeffnen" -> return oeffnen(
                when (ruf.arguments) {
                    "bluetooth" -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
                    "ueberlagern" -> Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, paket())
                    "akku" -> Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                    else -> Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, paket())
                },
            )
        }
        return null
    }

    private fun paket() = Uri.parse("package:$packageName")

    private fun oeffnen(i: Intent) = runCatching { startActivity(i) }.isSuccess

    // ---- Berechtigungen --------------------------------------------------

    /** Antwortet mit „ja“, „nein“ oder „gesperrt“, wenn Android nicht mehr fragt. */
    private fun rechteFragen(rechte: List<String>, anfrage: Int, antwort: MethodChannel.Result) {
        rechteAntwort?.success("nein")
        rechteAntwort = antwort
        requestPermissions(rechte.toTypedArray(), anfrage)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        if (requestCode != ANFRAGE && requestCode != ANFRAGE_TELEFON) return super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        val gebraucht = if (requestCode == ANFRAGE) Permissions.required else Permissions.calls
        val ergebnis = when {
            Permissions.granted(this, gebraucht) -> {
                if (requestCode == ANFRAGE) {
                    app.store.set("onboarded", true)
                    PodsService.start(this)
                } else {
                    app.controller.syncGestures()
                }
                "ja"
            }
            grantResults.isEmpty() -> "nein" // Abfrage unterbrochen
            gebraucht.none { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED && shouldShowRequestPermissionRationale(it) } ->
                "gesperrt"
            else -> "nein"
        }
        rechteAntwort?.success(ergebnis)
        rechteAntwort = null
    }

    // ---- Stand für die Oberfläche ----------------------------------------

    private fun stand(): Map<String, Any?> {
        val z: PodsState = app.controller.state.value
        val e = app.store.settings.value
        return mapOf(
            "bereit" to (e.on("onboarded") && Permissions.granted(this)),
            "ueberlagern" to Settings.canDrawOverlays(this),
            "akkuFrei" to getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName),
            "telefon" to Permissions.granted(this, Permissions.calls), "gestenMoeglich" to (Build.VERSION.SDK_INT >= 31),
            "einstellungen" to e.all(), "verbindenGesperrt" to app.controller.connectBlocked.value,
            "handy" to "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}",
            "bluetooth" to z.bluetoothOn, "verbindung" to z.link.name, "id" to z.address, "name" to z.name,
            "modell" to z.model?.label, "bild" to (z.model?.picture ?: "pro"), "paar" to (z.model?.dual != false), "erkenntOhr" to (z.model?.ear == true),
            "links" to akku(z, "L", z.left), "rechts" to akku(z, "R", z.right), "case" to akku(z, null, z.case), "einzeln" to akku(z, "E", z.single),
            "ortLinks" to z.leftPlace?.name, "ortRechts" to z.rightPlace?.name, "mikroLinks" to z.micLeft, "aktualisiert" to z.updatedAt, "caseAktualisiert" to z.caseAt,
            "deckel" to z.lid?.name, "taetigkeit" to z.activity?.name, "empfang" to z.signal,
            "ladungen" to z.case?.let { c -> z.model?.refills?.let { it.toDouble() * c.percent / 100 } },
            "gesundheit" to app.controller.health(z),
            "werte" to z.values.filterKeys { it in z.model?.settings.orEmpty() }.mapKeys { it.key.name },
            "kann" to z.model?.settings.orEmpty().map { it.name }, "kannGesten" to (z.model?.gestures == true),
            "equalizer" to z.eq?.let { listOf(it.on, it.low, it.mid, it.high) },
            "verbundene" to z.devices, "tonquelle" to z.source,
            "fremde" to app.controller.nearby.value.map { mapOf("modell" to it.model.label, "akku" to it.battery, "empfang" to it.signal) },
            "imOhr" to z.worn, "modi" to z.modes.map { it.name }, "modus" to z.mode?.name,
            "modusWartet" to z.pendingMode?.name, "modusAbgelehnt" to z.modeRejected,
            "kopfhoererName" to z.deviceName, "firmware" to z.firmware, "firmwareNeu" to z.pendingFirmware,
            "seriennummer" to z.serial, "seriennummerLinks" to z.leftSerial, "seriennummerRechts" to z.rightSerial,
            "geraete" to app.store.known().map {
                mapOf("id" to it.address, "name" to it.name, "modell" to it.model?.label, "paar" to (it.model?.dual != false), "gesehen" to it.seenAt, "akku" to it.battery)
            },
        )
    }

    private fun akku(z: PodsState, hoerer: String?, b: Battery?) =
        b?.let { listOf(it.percent, it.charging, it.exact, hoerer?.let { h -> app.controller.minutes(z, h, b) }) }

    private companion object {
        const val ANFRAGE = 4711
        const val ANFRAGE_TELEFON = 4712
    }
}