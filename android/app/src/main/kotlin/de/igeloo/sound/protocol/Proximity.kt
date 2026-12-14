// BLE-Format nach CAPod (github.com/d4rken-org/capod, GPL-3.0).
package de.igeloo.sound.protocol

import android.annotation.SuppressLint
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

const val APPLE_COMPANY_ID = 0x004C

enum class Lid { OPEN, CLOSED, UNKNOWN }

/** Was die Kopfhörer gerade tun, egal mit welchem Gerät. */
enum class Activity(val wire: Int) {
    DISCONNECTED(0), IDLE(4), MUSIC(5), CALL(6), RINGING(7), HANGING_UP(9);

    companion object {
        fun fromWire(value: Int) = entries.firstOrNull { it.wire == value }
    }
}

/** Inhalt eines Näherungssignals, das die Kopfhörer ständig aussenden. */
data class ProximityFrame(
    val model: PodModel,
    val left: Battery? = null,
    val right: Battery? = null,
    val case: Battery? = null,
    val single: Battery? = null,
    val wornCount: Int? = null,
    /** Ort des Hörers mit dem Mikrofon und des anderen. */
    val primary: Place? = null,
    val secondary: Place? = null,
    val micLeft: Boolean? = null,
    val lid: Lid = Lid.UNKNOWN,
    val activity: Activity? = null,
) {
    val hasBattery: Boolean get() = listOfNotNull(left, right, case, single).isNotEmpty()

    /** Liegt kein Hörer im Case, weiß niemand, ob es offen ist. */
    val caseSilent: Boolean get() = primary != Place.CASE && secondary != Place.CASE
}

object Proximity {
    private const val TYPE = 0x07
    private const val LENGTH = 25

    fun parse(manufacturerData: ByteArray, encKey: ByteArray? = null): ProximityFrame? {
        val data = findMessage(manufacturerData) ?: return null
        val model = PodModel.fromCode((data.u(1) shl 8) or data.u(2)) ?: return null

        val status = data.u(3)
        val pods = data.u(4)
        val flags = data.u(5) shr 4
        val caseNibble = data.u(5) and 0x0F
        val secret = encKey?.let { decrypt(data, it) }

        fun battery(secretPos: Int, nibble: Int, chargingBit: Int): Battery? {
            secret?.u(secretPos)?.let { raw ->
                val level = raw and 0x7F
                if (level <= 100) return Battery(level, raw and 0x80 != 0, exact = true)
            }
            if (nibble == 15) return null
            return Battery(minOf(nibble, 10) * 10, flags.bit(chargingBit), exact = false)
        }

        if (!model.dual) {
            // Max 2 hat je Ohrmuschel einen Sensor, Bit 5 ist dort immer gesetzt.
            val worn = if (model == PodModel.MAX_2) status.bit(1) || status.bit(3) else status.bit(5)
            return ProximityFrame(
                model = model,
                single = battery(1, pods and 0x0F, 0),
                wornCount = if (model.ear) (if (worn) 1 else 0) else null,
                activity = Activity.fromWire(data.u(8)),
            )
        }

        // Ist der rechte Hörer der sendende, sind links und rechts vertauscht.
        val flipped = !status.bit(5)
        val first = battery(1, pods and 0x0F, 0)
        val second = battery(2, pods shr 4, 1)

        val thisInCase = status.bit(6)
        val bothInCase = status.bit(2)
        val lid = when {
            // Nur ein Hörer im Case kennt den Deckel zuverlässig.
            !(thisInCase || bothInCase) -> Lid.UNKNOWN
            (data.u(6) shr 3) and 1 == 0 -> Lid.OPEN
            else -> Lid.CLOSED
        }
        // Bit 1 und 3 gelten für den Hörer mit dem Mikrofon und den anderen. Liegt nur einer im Case, ist es der andere.
        val oneInCase = thisInCase || status.bit(4)
        return ProximityFrame(
            model = model,
            primary = if (status.bit(1)) Place.EAR else if (bothInCase) Place.CASE else Place.OUT,
            secondary = if (status.bit(3)) Place.EAR else if (bothInCase || oneInCase) Place.CASE else Place.OUT,
            micLeft = status.bit(5) != thisInCase,
            left = if (flipped) second else first,
            right = if (flipped) first else second,
            case = battery(3, caseNibble, 2),
            wornCount = if (model.ear) listOf(status.bit(1), status.bit(3)).count { it } else null,
            lid = lid,
            activity = Activity.fromWire(data.u(8)),
        )
    }

    private fun findMessage(raw: ByteArray): ByteArray? {
        var pos = 0
        while (pos + 2 <= raw.size) {
            val type = raw.u(pos)
            val end = pos + 2 + raw.u(pos + 1)
            if (end > raw.size) return null
            if (type == TYPE && end - pos - 2 == LENGTH && raw.u(pos + 2) == 0x01) {
                return raw.copyOfRange(pos + 2, end)
            }
            pos = end
        }
        return null
    }

    @SuppressLint("GetInstance") // Vom Protokoll vorgegeben: genau ein AES-Block.
    private fun decrypt(data: ByteArray, key: ByteArray): ByteArray? = runCatching {
        Cipher.getInstance("AES/ECB/NoPadding").run {
            init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"))
            doFinal(data, data.size - 16, 16)
        }
    }.getOrNull()
}

/** Prüft, ob eine wechselnde BLE-Adresse zu einem bekannten Schlüssel (IRK) gehört. */
object AddressResolver {
    fun matches(address: String, irk: ByteArray): Boolean {
        val octets = address.split(":").mapNotNull { it.toIntOrNull(16)?.toByte() }.toByteArray()
        if (octets.size != 6 || irk.size != 16) return false
        if (hashMatches(octets, irk)) return true
        val reversed = octets.reversedArray()
        return reversed.u(0) and 0xC0 == 0x40 && hashMatches(reversed, irk)
    }

    @SuppressLint("GetInstance") // Bluetooth-Spezifikation, Funktion ah().
    private fun hashMatches(octets: ByteArray, irk: ByteArray): Boolean {
        val block = ByteArray(16)
        octets.copyInto(block, 13, 0, 3)
        val out = Cipher.getInstance("AES/ECB/NoPadding").run {
            init(Cipher.ENCRYPT_MODE, SecretKeySpec(irk.reversedArray(), "AES"))
            doFinal(block)
        }
        return out.copyOfRange(13, 16).contentEquals(octets.copyOfRange(3, 6))
    }
}

internal fun ByteArray.u(i: Int): Int = this[i].toInt() and 0xFF
internal fun Int.bit(i: Int): Boolean = (this shr i) and 1 == 1
