package de.igeloo.sound.core

import android.annotation.SuppressLint
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.ParcelUuid
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import de.igeloo.sound.bt.AapConnection
import de.igeloo.sound.bt.HiddenApiBypass
import de.igeloo.sound.protocol.APPLE_COMPANY_ID
import de.igeloo.sound.protocol.Aap
import de.igeloo.sound.protocol.AapEvent
import de.igeloo.sound.protocol.AddressResolver
import de.igeloo.sound.protocol.AncMode
import de.igeloo.sound.protocol.Battery
import de.igeloo.sound.protocol.BatterySlot
import de.igeloo.sound.protocol.Eq
import de.igeloo.sound.protocol.Lid
import de.igeloo.sound.protocol.Place
import de.igeloo.sound.protocol.PodModel
import de.igeloo.sound.protocol.PodSetting
import de.igeloo.sound.protocol.Proximity
import de.igeloo.sound.protocol.ProximityFrame
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.lang.reflect.InvocationTargetException
import kotlin.math.roundToInt

private const val TAG = "Igeloo/Core"

/** Hält Scan, Steuerverbindung und Reaktionen zusammen. Alles läuft auf dem Main-Thread. */
@SuppressLint("MissingPermission") // start() prüft die Berechtigungen.
class PodsController(private val app: Context, val store: Store) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val adapter: BluetoothAdapter? = app.getSystemService(BluetoothManager::class.java)?.adapter
    private val power = app.getSystemService(PowerManager::class.java)
    private val media = MediaControl(app)
    private val earPause = EarPause()
    private val oneBud = OneBudTransparency()
    private val conversation = ConversationReaction(media, scope)
    private val gestures = HeadGestures(
        app, scope, media,
        ready = { _state.value.run { link == Link.FULL && worn != 0 && model?.gestures == true } },
        send = { connection?.send(it) },
    )
    private val charged = ChargedAlert()
    private val caseLow = CaseAlert()
    private val meters = mutableMapOf<String, PaceMeter>()

    private val _state = MutableStateFlow(PodsState(bluetoothOn = adapter?.isEnabled == true))
    val state: StateFlow<PodsState> = _state.asStateFlow()

    /** Fremde Kopfhörer in Reichweite. */
    private val _nearby = MutableStateFlow(emptyList<Nearby>())
    val nearby: StateFlow<List<Nearby>> = _nearby.asStateFlow()

    /** Android hat das automatische Verbinden verweigert. */
    val connectBlocked = MutableStateFlow(false)

    /** Wird gerufen, wenn der Case-Deckel aufgeht bzw. zugeht. */
    var onCaseOpened: () -> Unit = {}
    var onCaseClosed: () -> Unit = {}
    var onConnected: () -> Unit = {}
    var onAlert: (Alert) -> Unit = {}

    enum class Alert { CHARGED, CASE_LOW, ASLEEP }

    /** Ist die App offen, soll der Akkustand ohne Verzögerung kommen. */
    var foreground = false
        set(value) {
            field = value
            updateScan()
        }

    private var started = false
    private var watchers: Job? = null
    private var a2dp: BluetoothA2dp? = null
    private var connection: AapConnection? = null
    private var connectionJob: Job? = null
    private var verifyJob: Job? = null
    private var expiryJob: Job? = null
    private var caseJob: Job? = null

    /** Ob die letzte Akkumeldung das Case enthielt. */
    private var caseReported = false
    private var scanMode: Int? = null
    private var scanRetry: Job? = null
    private val scanStarts = ArrayDeque<Long>()

    /** Was auf das Einsetzen wartet. Je Einstellung zählt nur der letzte Wert. */
    private val queue = LinkedHashMap<Any, ByteArray>()
    private var queuedMode: AncMode? = null
    private var buttonsSent = false
    private var asleepAt = Long.MIN_VALUE / 2

    private var lastLid = Lid.UNKNOWN
    private var lastLidAt = 0L
    private var connectWanted = false
    private var nextConnectAt = 0L
    private val strangers = LinkedHashMap<String, Pair<Nearby, Long>>()
    private var strangersShownAt = 0L

    /** BLE-Adresse → eigenes Gerät (oder null). Die Adressen wechseln etwa alle 15 Minuten. */
    private val resolved = object : LinkedHashMap<String, String?>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String?>) = size > 200
    }

    fun start() {
        if (started || adapter == null || !Permissions.granted(app)) return
        started = true
        val filter = IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        ContextCompat.registerReceiver(app, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        onBluetooth(adapter.isEnabled)
        watchers = scope.launch {
            launch { state.collect(::watch) }
            launch {
                // Android drosselt Scans, die lange am Stück laufen.
                while (true) {
                    delay(5 * 60_000)
                    stopScan()
                    updateScan()
                }
            }
            launch {
                store.settings.collect {
                    updateScan()
                    syncGestures()
                    syncButtons()
                }
            }
        }
    }

    fun stop() {
        if (!started) return
        started = false
        watchers?.cancel()
        gestures.sync(false)
        runCatching { app.unregisterReceiver(receiver) }
        disconnected()
        stopScan()
        closeProxy()
    }

    /** Auch nach dem Erteilen der Telefon-Berechtigung rufen. */
    fun syncGestures() = gestures.sync(started && store.settings.value.on("gesten"))

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                BluetoothAdapter.ACTION_STATE_CHANGED ->
                    when (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1)) {
                        BluetoothAdapter.STATE_ON -> onBluetooth(true)
                        BluetoothAdapter.STATE_TURNING_OFF, BluetoothAdapter.STATE_OFF -> onBluetooth(false)
                    }
                BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED -> refreshConnected()
                BluetoothDevice.ACTION_BOND_STATE_CHANGED -> resolved.clear()
                else -> updateScan()
            }
        }
    }

    private fun onBluetooth(on: Boolean) {
        _state.update { it.copy(bluetoothOn = on) }
        if (on) {
            adapter?.getProfileProxy(app, proxyListener, BluetoothProfile.A2DP)
            updateScan()
        } else {
            disconnected()
            scanMode = null
            closeProxy()
            strangers.clear()
            _nearby.value = emptyList()
        }
    }

    private val proxyListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            if (!started) {
                adapter?.closeProfileProxy(profile, proxy)
                return
            }
            a2dp = proxy as? BluetoothA2dp
            refreshConnected()
        }

        override fun onServiceDisconnected(profile: Int) {
            a2dp = null
        }
    }

    private fun closeProxy() {
        a2dp?.let { adapter?.closeProfileProxy(BluetoothProfile.A2DP, it) }
        a2dp = null
    }

    // region Steuerverbindung

    private fun connectedDevice(): BluetoothDevice? =
        runCatching { a2dp?.connectedDevices.orEmpty().firstOrNull { it.isApple() } }.getOrNull()

    private fun refreshConnected() {
        val device = connectedDevice()
        if (device == null) {
            if (_state.value.link > Link.NEARBY) disconnected()
        } else if (device.address != _state.value.address || _state.value.link <= Link.NEARBY) {
            connect(device)
            onConnected()
        }
        updateScan()
    }

    /** Für den Knopf „Erneut verbinden“. */
    fun retry() {
        connectedDevice()?.let(::connect)
    }

    private fun connect(device: BluetoothDevice) {
        dropConnection()
        expiryJob?.cancel()
        val address = device.address
        if (_state.value.address != address) oneBud.reset()
        val previous = _state.value.takeIf { it.address == address } ?: PodsState()
        // Den eigenen Namen der Kopfhörer liefert gleich die Steuerverbindung, er ist aktueller als der aus der Kopplung.
        if (store.name(address) == null) runCatching { device.name }.getOrNull()?.let { nameOf(address, it) }
        val saved = store.lastCase(address)
        _state.value = PodsState(
            link = Link.CONNECTING,
            address = address,
            name = store.name(address),
            model = store.model(address) ?: previous.model,
            left = previous.left, right = previous.right, case = previous.case ?: saved?.first, single = previous.single,
            signal = previous.signal, updatedAt = previous.updatedAt, caseAt = previous.caseAt ?: saved?.second, lid = previous.lid,
            values = store.values(address),
            deviceName = previous.deviceName, firmware = previous.firmware, pendingFirmware = previous.pendingFirmware,
            serial = previous.serial, leftSerial = previous.leftSerial, rightSerial = previous.rightSerial,
        )
        connectionJob = scope.launch { keepConnected(device) }
    }

    private suspend fun keepConnected(device: BluetoothDevice) {
        var everReady = false
        var failures = 0
        while (true) {
            delay(RETRY_DELAYS[minOf(failures, RETRY_DELAYS.lastIndex)])
            val link = AapConnection(device)
            connection = link
            var wasReady = false
            try {
                link.run(
                    onReady = {
                        withContext(Dispatchers.Main) {
                            wasReady = true
                            everReady = true
                            failures = 0
                            _state.update { it.copy(link = Link.FULL) }
                            syncButtons()
                            updateScan()
                        }
                    },
                    onEvent = { event -> withContext(Dispatchers.Main) { onEvent(device.address, event) } },
                )
            } catch (e: CancellationException) {
                // Ein Zeitlimit beim Verbinden ist auch eine CancellationException, beendet uns aber nicht.
                if (e !is kotlinx.coroutines.TimeoutCancellationException) throw e
                Log.w(TAG, "Zeitlimit beim Verbinden")
            } catch (e: Exception) {
                Log.w(TAG, "Steuerverbindung fehlgeschlagen: ${e.message}")
            }
            link.close()
            buttonsSent = false
            gestures.disconnected()
            if (!wasReady) failures++
            // Nie geklappt: Dieses Handy kann es vermutlich nicht. Nicht endlos weiterfunken.
            val giveUp = !everReady && failures >= 5
            _state.update {
                it.copy(
                    link = if (giveUp) Link.BASIC else Link.CONNECTING,
                    worn = null, primary = null, secondary = null, pendingMode = null, source = null,
                )
            }
            updateScan()
            if (giveUp) return
        }
    }

    private fun dropConnection() {
        connectionJob?.cancel()
        connectionJob = null
        connection?.close()
        connection = null
        verifyJob?.cancel()
        caseJob?.cancel()
        caseReported = false
        queue.clear()
        queuedMode = null
        buttonsSent = false
        earPause.reset()
        oneBud.disconnected()
        gestures.disconnected()
        conversation.restore(resume = false)
    }

    private fun disconnected() {
        dropConnection()
        _state.update {
            it.copy(
                link = Link.NONE, worn = null, primary = null, secondary = null, micLeft = null, signal = null, mode = null,
                pendingMode = null, modeRejected = false, eq = null, devices = emptyList(), source = null, activity = null,
            )
        }
    }

    private fun onEvent(address: String, event: AapEvent) {
        if (_state.value.address != address) return
        val settings = store.settings.value
        when (event) {
            is AapEvent.Batteries -> {
                caseReported = BatterySlot.CASE in event.levels
                showBatteries(event)
            }
            is AapEvent.Worn -> {
                _state.update { it.copy(worn = event.count, primary = event.primary, secondary = event.secondary) }
                if (event.count > 0) flushQueue()
                onWorn(event.count)
                adaptToOneBud(event.count)
                askForCase(Place.CASE in listOf(event.primary, event.secondary))
            }
            is AapEvent.Microphone -> _state.update { it.copy(micLeft = event.left) }
            is AapEvent.Mode -> _state.update {
                val confirmed = it.pendingMode == event.mode
                it.copy(
                    mode = event.mode,
                    pendingMode = if (confirmed) null else it.pendingMode,
                    modeRejected = if (confirmed) false else it.modeRejected,
                )
            }
            is AapEvent.Setting -> if (event.setting !in queue) remember(event.setting, event.value)
            is AapEvent.Equalizer -> if ("eq" !in queue) _state.update { it.copy(eq = event.eq) }
            is AapEvent.Conversation -> conversation.onTalk(event.talk, settings.text("sprechen"), settings.number("leiserUm"))
            is AapEvent.Devices -> _state.update { it.copy(devices = event.addresses) }
            is AapEvent.Source -> _state.update { it.copy(source = event.address) }
            is AapEvent.Stem -> onButton(event)
            AapEvent.Asleep -> onAsleep()
            is AapEvent.Motion -> gestures.onMotion(event.payload)
            is AapEvent.Info -> {
                val model = PodModel.fromNumber(event.modelNumber)
                model?.let { store.saveModel(address, it) }
                _state.update {
                    it.copy(
                        name = nameOf(address, event.name), deviceName = event.name, model = model ?: it.model,
                        firmware = event.firmware.ifBlank { null }, pendingFirmware = event.pendingFirmware.ifBlank { null },
                        serial = event.serial.ifBlank { null }, leftSerial = event.leftSerial.ifBlank { null },
                        rightSerial = event.rightSerial.ifBlank { null },
                    )
                }
                syncButtons()
            }
            is AapEvent.Keys -> {
                store.saveKeys(address, event.irk, event.enc)
                resolved.clear()
            }
        }
    }

    private fun showBatteries(event: AapEvent.Batteries) = _state.update {
        it.copy(
            left = event.levels[BatterySlot.LEFT] ?: it.left,
            right = event.levels[BatterySlot.RIGHT] ?: it.right,
            case = event.levels[BatterySlot.CASE] ?: it.case,
            single = event.levels[BatterySlot.SINGLE] ?: it.single,
            updatedAt = if (event.levels.isEmpty()) it.updatedAt else clock(),
            caseAt = if (BatterySlot.CASE in event.levels) clock() else it.caseAt,
        )
    }

    /** Kommt ein Hörer ins Case, kennen die Kopfhörer dessen Stand oft erst nach einem Moment und melden ihn nicht von selbst. */
    private fun askForCase(inCase: Boolean) {
        caseJob?.cancel()
        if (!inCase) return
        caseJob = scope.launch {
            for (wait in ASK_DELAYS) {
                delay(wait)
                if (caseReported || _state.value.link != Link.FULL) return@launch
                connection?.send(Aap.askState)
            }
        }
    }

    private fun onWorn(count: Int) {
        val settings = store.settings.value
        when (earPause.onWorn(count, media.playing, settings.on("einHoerer"))) {
            EarPause.Action.PAUSE -> if (settings.on("autoPause")) media.pause()
            EarPause.Action.PLAY -> if (settings.on("autoPlay") && settings.on("autoPause")) media.play()
            EarPause.Action.START -> if (settings.on("beimEinsetzen")) media.play()
            null -> Unit
        }
    }

    private fun adaptToOneBud(count: Int) {
        val s = _state.value
        if (!store.settings.value.on("einerTransparent") || s.model?.dual != true || AncMode.TRANSPARENCY !in s.modes) return oneBud.reset()
        oneBud.onWorn(count, s.pendingMode ?: s.mode)?.let(::setMode)
    }

    private fun onAsleep() {
        val now = SystemClock.elapsedRealtime()
        if (!store.settings.value.on("schlafPause") || !media.playing || now - asleepAt < 5 * 60_000) return
        asleepAt = now
        media.pause()
        onAlert(Alert.ASLEEP)
    }

    // endregion
    // region Gemerkte Kopfhörer

    private fun nameOf(address: String, bluetoothName: String?): String? {
        bluetoothName?.takeIf { it.isNotBlank() }?.let { store.saveBluetoothName(address, it) }
        return store.name(address)
    }

    fun rename(address: String, name: String?) {
        store.rename(address, name)
        refreshName()
    }

    /** Ändert den Namen in den Kopfhörern selbst. */
    fun renameDevice(name: String): Boolean {
        val s = _state.value
        val text = name.trim().take(30)
        if (s.link != Link.FULL || s.address == null || text.isEmpty()) return false
        push("name", Aap.rename(text), anytime = true)
        store.saveBluetoothName(s.address, text)
        _state.update { it.copy(deviceName = text, name = store.name(s.address)) }
        return true
    }

    /** Nach Umbenennen oder Wiederherstellen. */
    fun refreshName() = _state.update { s -> s.copy(name = s.address?.let(store::name)) }

    /** Verbundene Kopfhörer lassen sich nicht vergessen, sie wären sofort wieder da. */
    fun forget(address: String): (() -> Unit)? {
        val s = _state.value
        if (s.address == address) {
            if (s.link != Link.NONE) return null
            _state.value = PodsState(bluetoothOn = s.bluetoothOn)
        }
        resolved.clear()
        return store.forget(address)
    }

    // endregion
    // region Befehle

    fun setMode(mode: AncMode) {
        val s = _state.value
        if (s.link != Link.FULL || (s.mode == mode && s.pendingMode == null)) return
        _state.update { it.copy(pendingMode = mode, modeRejected = false) }
        if (s.waitingForEar) queuedMode = mode else sendMode(mode)
    }

    private fun sendMode(mode: AncMode) {
        queuedMode = null
        verifyJob?.cancel()
        verifyJob = scope.launch {
            repeat(2) {
                // „Aus“ lehnen neuere Modelle ab, solange es nicht freigegeben ist.
                val s = _state.value
                if (mode == AncMode.OFF && s.model?.settings?.contains(PodSetting.ALLOW_OFF) == true && s.values[PodSetting.ALLOW_OFF] != 1) {
                    connection?.send(PodSetting.ALLOW_OFF.encode(1))
                }
                connection?.send(Aap.setMode(mode))
                delay(2_000)
                if (_state.value.pendingMode != mode) return@launch
            }
            _state.update { it.copy(pendingMode = null, modeRejected = it.mode != mode) }
        }
    }

    /** Zum nächsten Modus. Für Tasten und die Kachel in den Schnelleinstellungen. */
    fun cycleMode(): Boolean {
        val s = _state.value
        val next = s.nextMode
        if (s.link != Link.FULL || next == null) return false
        setMode(next)
        return true
    }

    fun setValue(setting: PodSetting, value: Int) {
        val s = _state.value
        if (s.link != Link.FULL || s.model?.settings?.contains(setting) != true || value !in setting.range) return
        if (setting == PodSetting.CYCLE && value.countOneBits() < 2) return
        remember(setting, value)
        push(setting, setting.encode(value), setting.anytime)
        when {
            setting == PodSetting.CONVERSATION && value == 0 -> conversation.restore()
            // Ein gesperrtes „Aus“ darf nicht in der Auswahl der Taste bleiben.
            setting == PodSetting.ALLOW_OFF && value == 0 -> s.values[PodSetting.CYCLE]?.let { mask ->
                if (mask and AncMode.OFF.bit != 0) {
                    val rest = mask and AncMode.OFF.bit.inv()
                    setValue(PodSetting.CYCLE, if (rest.countOneBits() >= 2) rest else AncMode.ON.bit or AncMode.TRANSPARENCY.bit)
                }
            }
        }
    }

    fun setEq(eq: Eq) {
        val s = _state.value
        if (s.link != Link.FULL || s.eq == null) return
        _state.update { it.copy(eq = eq) }
        push("eq", Aap.setEq(eq))
    }

    private fun remember(setting: PodSetting, value: Int) {
        val s = _state.value
        if (s.values[setting] == value) return
        val values = s.values + (setting to value)
        _state.update { it.copy(values = values) }
        s.address?.let { store.saveValues(it, values) }
    }

    private fun push(key: Any, packet: ByteArray, anytime: Boolean = false) {
        if (_state.value.waitingForEar && !anytime) {
            queue[key] = packet
        } else {
            scope.launch { connection?.send(packet) }
        }
    }

    private fun flushQueue() {
        queuedMode?.let(::sendMode)
        if (queue.isEmpty()) return
        val packets = queue.values.toList()
        queue.clear()
        scope.launch { packets.forEach { connection?.send(it) } }
    }

    /** Sagt den Kopfhörern, welche Druckarten ans Handy gehen sollen. Gilt für beide Seiten zugleich. */
    private fun syncButtons() {
        val s = _state.value
        if (s.link != Link.FULL || s.model?.settings?.contains(PodSetting.STEM) != true) return
        val settings = store.settings.value
        val mask = (0..3).filter { press -> listOf("L", "R").any { settings.text("taste$it$press") != ButtonAction.DEFAULT.key } }
            .fold(0) { bits, press -> bits or (1 shl press) }
        val known = s.values[PodSetting.STEM] ?: 0
        if (mask == known && (buttonsSent || mask == 0)) return
        buttonsSent = true
        setValue(PodSetting.STEM, mask)
    }

    private fun onButton(event: AapEvent.Stem) {
        val chosen = ButtonAction.of(store.settings.value.text("taste${if (event.left) "L" else "R"}${event.press}"))
        // Ist nur die andere Seite belegt, kommt der Druck trotzdem hier an. Dann gilt, was ab Werk passiert.
        val action = if (chosen == ButtonAction.DEFAULT) FACTORY[event.press] else chosen
        when (action) {
            ButtonAction.CYCLE -> cycleMode()
            ButtonAction.TRANSPARENCY ->
                setMode(if (_state.value.mode == AncMode.TRANSPARENCY) AncMode.ON else AncMode.TRANSPARENCY)
            else -> media.run(action)
        }
    }

    // endregion
    // region Akku

    private fun watch(s: PodsState) {
        val settings = store.settings.value
        if (settings.on("geladen")) {
            val what = settings.text("geladenWas")
            val batteries = buildMap {
                if (what != "case") {
                    put("L", s.left)
                    put("R", s.right)
                    put("E", s.single)
                }
                if (what != "hoerer") put("C", s.case)
            }
            if (charged.onBatteries(batteries, settings.number("geladenAb"))) onAlert(Alert.CHARGED)
        } else {
            charged.reset()
        }
        if (!settings.on("caseLeer")) {
            caseLow.reset()
        } else if (caseLow.onState(s.bothInCase, s.case, settings.number("caseAb"))) {
            onAlert(Alert.CASE_LOW)
        }
        if (settings.on("laufzeit")) {
            learn(s, "L", s.left, s.leftPlace)
            learn(s, "R", s.right, s.rightPlace)
            learn(s, "E", s.single, if ((s.worn ?: 0) > 0) Place.EAR else Place.OUT)
        }
    }

    private fun learn(s: PodsState, slot: String, battery: Battery?, place: Place?) {
        val address = s.address ?: return
        if (battery == null || !battery.exact) return
        val key = when {
            battery.charging -> paceKey(slot, null)
            // Nur Hörzeit zählt, sonst ließe sie sich nicht mit den Angaben des Herstellers vergleichen.
            s.link == Link.FULL && place == Place.EAR && s.mode != null && media.playing -> paceKey(slot, s.mode)
            else -> null
        }
        val rate = meters.getOrPut("$address$slot") { PaceMeter() }
            .onPercent(key, battery.percent, battery.charging, SystemClock.elapsedRealtime()) ?: return
        store.savePace(address, key!!, (store.pace(address, key) ?: Pace(0f, 0)).blend(rate))
    }

    /** Minuten, bis der Hörer leer ist, oder beim Laden, bis er voll ist. */
    fun minutes(s: PodsState, slot: String, battery: Battery?): Int? {
        val address = s.address ?: return null
        if (battery == null || !store.settings.value.on("laufzeit")) return null
        if (battery.charging) {
            val rate = store.pace(address, paceKey(slot, null))?.rate ?: s.model?.chargeRate ?: return null
            return if (battery.percent >= 100) null else ((100 - battery.percent) / rate * 60).roundToInt()
        }
        val mode = s.mode ?: AncMode.ON
        val hours = if (mode == AncMode.OFF) s.model?.hoursOff else s.model?.hours
        val rate = store.pace(address, paceKey(slot, mode))?.rate ?: hours?.let { 100 / it } ?: return null
        return (battery.percent / rate * 60).roundToInt()
    }

    /** Wie viel Prozent der angegebenen Hörzeit noch erreicht werden. Erst nach genug Messungen. */
    fun health(s: PodsState): Int? {
        val address = s.address ?: return null
        val hours = s.model?.hours ?: return null
        val paces = listOf("L", "R", "E").mapNotNull { store.pace(address, paceKey(it, AncMode.ON)) }.filter { it.count >= 5 }
        if (paces.isEmpty()) return null
        return (100 / paces.map { it.rate }.average() / hours * 100).roundToInt().coerceAtMost(100)
    }

    fun forgetPace() {
        meters.clear()
        _state.value.address?.let(store::forgetPace)
    }

    private fun paceKey(slot: String, mode: AncMode?) = "-${mode?.name ?: "LADEN"}-$slot"

    // endregion
    // region BLE-Signal

    private fun updateScan() {
        if (!started || adapter?.isEnabled != true) return
        val link = _state.value.link
        val settings = store.settings.value
        val wanted = when {
            // Wer das Case öffnet, will den Stand sofort sehen. Läuft Musik im Hintergrund, reicht weniger.
            power.isInteractive && (foreground || link != Link.FULL) -> ScanSettings.SCAN_MODE_LOW_LATENCY
            power.isInteractive -> ScanSettings.SCAN_MODE_BALANCED
            // Ohne Steuerverbindung kommen Ohrerkennung und Ladestand aus dem BLE-Signal.
            link == Link.BASIC -> ScanSettings.SCAN_MODE_LOW_POWER
            link <= Link.NEARBY && listOf("geladen", "caseLeer", "autoVerbinden").any(settings::on) -> ScanSettings.SCAN_MODE_LOW_POWER
            else -> null
        }
        if (wanted == scanMode) return
        // Nach fünf Starts in 30 Sekunden liefert Android stillschweigend nichts mehr.
        val now = SystemClock.elapsedRealtime()
        scanStarts.removeAll { now - it > 30_000 }
        if (wanted != null && scanStarts.size >= 4) return retryScan(30_500 - (now - scanStarts.first()))
        stopScan()
        if (wanted == null) return
        val scanner = adapter.bluetoothLeScanner ?: return
        val data = ByteArray(27).apply { this[0] = 0x07; this[1] = 25 }
        val mask = ByteArray(27).apply { this[0] = 1; this[1] = 1 }
        val filter = ScanFilter.Builder().setManufacturerData(APPLE_COMPANY_ID, data, mask).build()
        val scan = ScanSettings.Builder().setScanMode(wanted).build()
        runCatching { scanner.startScan(listOf(filter), scan, scanCallback) }
            .onSuccess {
                scanMode = wanted
                scanStarts += now
            }
            .onFailure { Log.w(TAG, "Scan nicht möglich", it) }
    }

    private fun retryScan(millis: Long) {
        scanRetry?.cancel()
        scanRetry = scope.launch {
            delay(millis)
            updateScan()
        }
    }

    private fun stopScan() {
        if (scanMode != null) runCatching { adapter?.bluetoothLeScanner?.stopScan(scanCallback) }
        scanMode = null
    }

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) = onAdvert(result)

        override fun onScanFailed(errorCode: Int) {
            Log.w(TAG, "Scan fehlgeschlagen: $errorCode")
            scanMode = null
            retryScan(10_000)
        }
    }

    /** Auf 5 Sekunden gerundet, damit nicht jedes Signal die Oberfläche neu zeichnet. */
    private fun clock() = System.currentTimeMillis() / 5_000 * 5_000

    private fun onAdvert(result: ScanResult) {
        val raw = result.scanRecord?.getManufacturerSpecificData(APPLE_COMPANY_ID) ?: return
        val plain = Proximity.parse(raw) ?: return
        val own = ownAddress(result.device.address, plain.model, result.rssi)
        if (own == null) {
            onStranger(result.device.address, plain, bars(result.rssi))
            return
        }
        strangers.remove(result.device.address)
        val frame = store.keys(own)?.enc?.let { Proximity.parse(raw, it) } ?: plain

        val s = _state.value
        // Ein zweites eigenes Paar soll das verbundene nicht überschreiben.
        if (s.link > Link.NEARBY && s.address != own) return
        if (store.model(own) == null) store.saveModel(own, frame.model)

        if (s.link == Link.FULL) {
            // Die Steuerverbindung ist genauer, nur das Case und das Mikrofon melden sich dort nicht immer.
            _state.update {
                it.copy(
                    case = fresher(it.case, frame.case), caseAt = if (frame.case != null) clock() else it.caseAt,
                    updatedAt = if (frame.hasBattery) clock() else it.updatedAt,
                    micLeft = it.micLeft ?: frame.micLeft, signal = bars(result.rssi),
                    lid = frame.lidOr(it.lid), activity = frame.activity,
                )
            }
        } else {
            showAdvert(own, frame, bars(result.rssi))
            connectIfWanted(own, frame)
        }
        onLid(frame.lid)
    }

    /** Ein Hörer außerhalb kennt den Deckel nicht, dann gilt die letzte Meldung des Hörers im Case. */
    private fun ProximityFrame.lidOr(before: Lid?) = if (lid != Lid.UNKNOWN) lid else if (caseSilent) null else before

    /** Grobe 10-%-Schritte ersetzen einen genauen Wert nur, wenn er nicht mehr dazu passt. */
    private fun fresher(old: Battery?, new: Battery?): Battery? = when {
        new == null -> old
        old != null && old.exact && !new.exact && kotlin.math.abs(old.percent - new.percent) < 10 -> old.copy(charging = new.charging)
        else -> new
    }

    private fun bars(rssi: Int) = when {
        rssi >= -60 -> 3
        rssi >= -75 -> 2
        rssi >= -88 -> 1
        else -> 0
    }

    private fun showAdvert(address: String, frame: ProximityFrame, signal: Int) {
        _state.update {
            val base = if (it.address == address) it else {
                val saved = store.lastCase(address)
                PodsState(bluetoothOn = it.bluetoothOn, case = saved?.first, caseAt = saved?.second)
            }
            base.copy(
                link = maxOf(base.link, Link.NEARBY),
                address = address,
                name = base.name ?: store.name(address) ?: nameOf(address, bonded().firstOrNull { d -> d.address == address }?.name),
                model = store.model(address) ?: frame.model,
                left = frame.left ?: base.left,
                right = frame.right ?: base.right,
                case = frame.case ?: base.case,
                single = frame.single ?: base.single,
                worn = frame.wornCount,
                primary = frame.primary, secondary = frame.secondary, micLeft = frame.micLeft,
                signal = signal, lid = frame.lidOr(base.lid), activity = frame.activity,
                updatedAt = if (frame.hasBattery) clock() else base.updatedAt,
                caseAt = if (frame.case != null) clock() else base.caseAt,
            )
        }
        if (_state.value.link == Link.BASIC) {
            frame.wornCount?.let(::onWorn)
        } else if (_state.value.link == Link.NEARBY) {
            expiryJob?.cancel()
            expiryJob = scope.launch {
                delay(30_000)
                _state.update {
                    if (it.link != Link.NEARBY) it else {
                        it.copy(
                            link = Link.NONE, worn = null, primary = null, secondary = null, micLeft = null, signal = null, activity = null,
                            // Ein geschlossenes Case schweigt nach kurzer Zeit. War es zuletzt offen, ist der Zustand unbekannt.
                            lid = it.lid.takeIf { lid -> lid == Lid.CLOSED },
                        )
                    }
                }
            }
        }
    }

    private fun onStranger(address: String, frame: ProximityFrame, signal: Int) {
        val now = SystemClock.elapsedRealtime()
        val battery = PodsState(left = frame.left, right = frame.right, case = frame.case, single = frame.single).batteryText()
        strangers[address] = Nearby(frame.model, battery, signal) to now
        if (now - strangersShownAt < 3_000) return
        strangersShownAt = now
        strangers.values.removeAll { now - it.second > 30_000 }
        _nearby.value = strangers.values.map { it.first }.sortedByDescending { it.signal }
    }

    /** Android verbindet meist selbst. Manchmal braucht es einen Anstoß. */
    private fun connectIfWanted(address: String, frame: ProximityFrame) {
        val settings = store.settings.value
        if (!settings.on("autoVerbinden") || _state.value.link != Link.NEARBY) return
        val met = when (settings.text("verbindenWenn")) {
            "case" -> !frame.model.dual || frame.lid == Lid.OPEN
            "ohr" -> frame.wornCount?.let { it >= if (frame.model.dual && !settings.on("einHoerer")) 2 else 1 } ?: true
            else -> true
        }
        val now = SystemClock.elapsedRealtime()
        if (met && !connectWanted) nextConnectAt = 0
        connectWanted = met
        if (!met || now < nextConnectAt) return
        val proxy = a2dp ?: return
        val device = bonded().firstOrNull { it.address == address } ?: return
        val accepted = try {
            HiddenApiBypass.setExemptions("Landroid/bluetooth/")
            BluetoothA2dp::class.java.getDeclaredMethod("connect", BluetoothDevice::class.java)
                .apply { isAccessible = true }.invoke(proxy, device) == true
        } catch (e: Exception) {
            val cause = (e as? InvocationTargetException)?.cause ?: e
            Log.w(TAG, "Automatisch verbinden nicht möglich: $cause")
            connectBlocked.value = true
            false
        }
        if (accepted) connectBlocked.value = false
        nextConnectAt = now + if (accepted) 15_000 else 60_000
    }

    private fun onLid(lid: Lid) {
        if (lid == Lid.UNKNOWN) return
        val now = SystemClock.elapsedRealtime()
        val before = if (now - lastLidAt > 60_000) Lid.UNKNOWN else lastLid
        lastLid = lid
        lastLidAt = now
        if (lid == before) return
        if (lid == Lid.OPEN) onCaseOpened() else onCaseClosed()
    }

    /** Findet heraus, ob ein Signal von den eigenen Kopfhörern stammt und nicht vom Sitznachbarn. */
    private fun ownAddress(bleAddress: String, model: PodModel, rssi: Int): String? {
        val bonded = bonded()
        val keyed = resolved.getOrPut(bleAddress) {
            bonded.firstOrNull { d ->
                d.address == bleAddress || store.keys(d.address)?.let { AddressResolver.matches(bleAddress, it.irk) } == true
            }?.address
        }
        if (keyed != null) return keyed
        // Ohne Schlüssel bleibt nur: passendes Modell und sehr nah.
        if (rssi < -60) return null
        return bonded.firstOrNull { d ->
            store.keys(d.address) == null && (store.model(d.address) ?: model) == model
        }?.address
    }

    private fun bonded(): List<BluetoothDevice> =
        runCatching { adapter?.bondedDevices.orEmpty().filter { it.isApple() } }.getOrDefault(emptyList())

    private fun BluetoothDevice.isApple(): Boolean = uuids.orEmpty().any { it in APPLE_UUIDS }

    // endregion

    private companion object {
        val RETRY_DELAYS = longArrayOf(1_000, 3_000, 3_000, 5_000, 10_000, 30_000, 60_000)
        val ASK_DELAYS = longArrayOf(1_000, 2_000, 4_000, 8_000, 15_000, 30_000)
        val FACTORY = listOf(ButtonAction.PLAY_PAUSE, ButtonAction.NEXT, ButtonAction.PREVIOUS, ButtonAction.CYCLE)
        val APPLE_UUIDS = setOf(
            ParcelUuid.fromString("74ec2172-0bad-4d01-8f77-997b2be0722a"),
            ParcelUuid.fromString("2a72e02b-7b99-778f-014d-ad0b7221ec74"),
        )
    }
}
