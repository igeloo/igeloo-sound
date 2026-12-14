// Verbindungsaufbau nach CAPod (github.com/d4rken-org/capod, GPL-3.0).
package de.igeloo.sound.bt

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.util.Log
import de.igeloo.sound.protocol.Aap
import de.igeloo.sound.protocol.AapEvent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.IOException
import java.lang.reflect.InvocationTargetException
import kotlin.concurrent.thread

private const val TAG = "Igeloo/Aap"

/** Eine direkte Steuerverbindung (L2CAP) zu den Kopfhörern. */
@SuppressLint("MissingPermission")
class AapConnection(private val device: BluetoothDevice) {

    @Volatile private var socket: BluetoothSocket? = null
    private val writeLock = Mutex()

    /** Läuft, bis die Verbindung endet. Wirft, wenn sie gar nicht erst zustande kommt. */
    suspend fun run(onReady: suspend () -> Unit, onEvent: suspend (AapEvent) -> Unit) = withContext(Dispatchers.IO) {
        val sock = openSocket(device)
        socket = sock
        try {
            connect(sock)
            Aap.handshake.forEach { write(it) }
            coroutineScope {
                // Antwortet niemand, hinge read() sonst ewig.
                val watchdog = launch {
                    delay(10_000)
                    closeQuietly(sock)
                }
                var ready = false
                var welcomed = false
                val buffer = ByteArray(2048)
                while (true) {
                    val length = try {
                        sock.inputStream.read(buffer)
                    } catch (e: IOException) {
                        if (!ready) throw IOException("Keine Antwort der Kopfhörer", e)
                        break
                    }
                    if (length < 0) break
                    val raw = buffer.copyOf(length)
                    if (!welcomed && Aap.isWelcome(raw)) {
                        welcomed = true
                        Aap.handshake.drop(1).forEach { write(it) }
                    }
                    if (!ready && Aap.isMessage(raw)) {
                        ready = true
                        watchdog.cancel()
                        onReady()
                    }
                    Aap.decode(raw)?.let { onEvent(it) }
                }
                watchdog.cancel()
                if (!ready) throw IOException("Verbindung vor der Antwort beendet")
            }
        } finally {
            close()
        }
    }

    suspend fun send(packet: ByteArray): Boolean = withContext(Dispatchers.IO) {
        runCatching { write(packet) }.onFailure { Log.w(TAG, "Senden fehlgeschlagen", it) }.isSuccess
    }

    fun close() {
        socket?.let(::closeQuietly)
        socket = null
    }

    private suspend fun write(packet: ByteArray) = writeLock.withLock {
        val out = (socket ?: throw IOException("Nicht verbunden")).outputStream
        out.write(packet)
        out.flush()
    }

    /** connect() blockiert ohne Zeitlimit, darum ein eigener Thread. */
    private suspend fun connect(sock: BluetoothSocket) {
        val result = CompletableDeferred<Result<Unit>>()
        thread(isDaemon = true, name = "ohrwerk-l2cap") { result.complete(runCatching { sock.connect() }) }
        withTimeout(5_000) { result.await() }.getOrThrow()
    }

    private fun closeQuietly(sock: BluetoothSocket) {
        runCatching { sock.close() }
    }

    private fun openSocket(device: BluetoothDevice): BluetoothSocket =
        openPublic(device) ?: openHidden(device)

    /** Offizielle Schnittstelle neuerer Android-Versionen. Per Reflection, weil wir ab Android 8 laufen. */
    private fun openPublic(device: BluetoothDevice): BluetoothSocket? = try {
        val int = Int::class.javaPrimitiveType
        val bool = Boolean::class.javaPrimitiveType
        val type = Class.forName("android.bluetooth.BluetoothSocketSettings")
        val builderType = Class.forName("android.bluetooth.BluetoothSocketSettings\$Builder")
        val builder = builderType.getDeclaredConstructor().newInstance()
        builderType.getMethod("setSocketType", int).invoke(builder, BluetoothSocket.TYPE_L2CAP)
        builderType.getMethod("setL2capPsm", int).invoke(builder, Aap.PSM)
        builderType.getMethod("setAuthenticationRequired", bool).invoke(builder, false)
        builderType.getMethod("setEncryptionRequired", bool).invoke(builder, false)
        BluetoothDevice::class.java.getMethod("createUsingSocketSettings", type)
            .invoke(device, builderType.getMethod("build").invoke(builder)) as BluetoothSocket
    } catch (e: Exception) {
        val cause = (e as? InvocationTargetException)?.cause ?: e
        if (cause is SecurityException) throw cause
        Log.d(TAG, "Offizieller L2CAP-Weg nicht verfügbar: $cause")
        null
    }

    private fun openHidden(device: BluetoothDevice): BluetoothSocket = try {
        HiddenApiBypass.setExemptions("Landroid/bluetooth/")
        BluetoothDevice::class.java
            .getDeclaredMethod("createInsecureL2capSocket", Int::class.javaPrimitiveType)
            .invoke(device, Aap.PSM) as BluetoothSocket
    } catch (e: Exception) {
        val cause = (e as? InvocationTargetException)?.cause ?: e
        throw IOException("L2CAP auf diesem Gerät nicht möglich: $cause", cause)
    }
}
