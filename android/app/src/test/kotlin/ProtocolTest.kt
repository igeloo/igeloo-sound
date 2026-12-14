package de.igeloo.sound

import de.igeloo.sound.core.CaseAlert
import de.igeloo.sound.core.ChargedAlert
import de.igeloo.sound.core.EarPause
import de.igeloo.sound.core.OneBudTransparency
import de.igeloo.sound.core.PaceMeter
import de.igeloo.sound.core.PodsState
import de.igeloo.sound.protocol.Aap
import de.igeloo.sound.protocol.Activity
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
import de.igeloo.sound.protocol.Talk
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private fun hex(s: String) = s.split(" ").map { it.toInt(16).toByte() }.toByteArray()

/** BLE-Mitschnitte stammen aus den Tests von CAPod (GPL-3.0). */
class ProximityTest {
    @Test fun `Pro 2 USB-C, beide im Ohr`() {
        val f = Proximity.parse(hex("07 19 01 24 20 0B 99 8F 11 00 04 BD A7 3B FF 2D 8A 3C AF 9B 1A 7C 74 B7 A9 D1 C3"))!!
        assertEquals(PodModel.PRO_2_USBC, f.model)
        assertEquals(Battery(90, charging = false, exact = false), f.left)
        assertEquals(Battery(90, charging = false, exact = false), f.right)
        assertNull(f.case)
        assertEquals(2, f.wornCount)
        assertEquals(Lid.UNKNOWN, f.lid)
    }

    @Test fun `Pro 2 USB-C, rechter im Case`() {
        val f = Proximity.parse(hex("07 19 01 24 20 53 AA 98 32 00 05 49 0A B8 BF 8E 29 D8 70 12 0D A7 0C CE 77 56 00"))!!
        assertEquals(Battery(100, charging = false, exact = false), f.left)
        assertEquals(Battery(100, charging = true, exact = false), f.right)
        assertEquals(80, f.case!!.percent)
        assertEquals(1, f.wornCount)
        assertEquals(listOf(true, Place.EAR, Place.CASE), listOf(f.micLeft, f.primary, f.secondary))
        assertEquals(Activity.MUSIC, f.activity)
        assertEquals(Lid.OPEN, f.lid)
    }

    @Test fun `Max, getragen und abgesetzt`() {
        val worn = Proximity.parse(hex("07 19 01 0A 20 23 07 80 03 03 65 1F 28 32 D0 D9 71 43 00 9A 40 E7 6B EA 6C 2C FB"))!!
        assertEquals(PodModel.MAX, worn.model)
        assertEquals(70, worn.single!!.percent)
        assertEquals(1, worn.wornCount)
        val off = Proximity.parse(hex("07 19 01 0A 20 03 07 80 03 03 65 1F 28 32 D0 D9 71 43 00 9A 40 E7 6B EA 6C 2C FB"))!!
        assertEquals(0, off.wornCount)
    }

    @Test fun `kaputte Daten stürzen nicht ab`() {
        val good = hex("07 19 01 24 20 0B 99 8F 11 00 04 BD A7 3B FF 2D 8A 3C AF 9B 1A 7C 74 B7 A9 D1 C3")
        for (n in 0 until good.size) assertNull(Proximity.parse(good.copyOf(n)))
        assertNull(Proximity.parse(hex("10 05 01 02 03 04 05")))
    }

    @Test fun `Kennungen sind eindeutig`() {
        assertEquals(PodModel.entries.size, PodModel.entries.map { it.code }.toSet().size)
        PodModel.entries.forEach { assertEquals(it, PodModel.fromCode(it.code)) }
    }

    /** Beispielwerte aus der Bluetooth-Spezifikation (Funktion ah). */
    @Test fun `eigene Adresse wird erkannt`() {
        val irk = hex("ec 02 34 a3 57 c8 ad 05 34 10 10 a6 0a 39 7d 9b").reversedArray()
        assertTrue(AddressResolver.matches("70:81:94:0D:FB:AA", irk))
        assertFalse(AddressResolver.matches("70:81:94:0D:FB:AB", irk))
        assertFalse(AddressResolver.matches("quatsch", irk))
    }
}

class AapTest {
    private fun msg(body: String) = Aap.decode(hex("04 00 04 00 $body"))

    @Test fun `Befehle`() {
        assertArrayEquals(hex("04 00 04 00 09 00 0D 03 00 00 00"), Aap.setMode(AncMode.TRANSPARENCY))
        assertArrayEquals(hex("04 00 04 00 09 00 28 02 00 00 00"), PodSetting.CONVERSATION.encode(0))
        assertArrayEquals(hex("04 00 04 00 09 00 2E 1E 00 00 00"), PodSetting.STRENGTH.encode(70))
        assertArrayEquals(hex("04 00 04 00 09 00 24 20 03 00 00"), PodSetting.CALLS.encode(3))
        assertArrayEquals(hex("04 00 04 00 09 00 1F 0F 00 00 00"), PodSetting.CHIME.encode(0))
        assertArrayEquals(hex("04 00 04 00 63 00 05 00 01 02 46 32 32"), Aap.setEq(Eq(true, 70, 50, 50)))
        assertArrayEquals(hex("04 00 04 00 1A 00 01 03 00 41 42 43"), Aap.rename("ABC"))
    }

    /** Was gesendet wird, muss beim Zurückmelden denselben Wert ergeben. */
    @Test fun `Einstellungen hin und zurück`() {
        for (setting in PodSetting.entries) for (value in setting.range) {
            assertEquals(AapEvent.Setting(setting, value), Aap.decode(setting.encode(value)))
        }
    }

    @Test fun `Akku, 127 gilt als unbekannt`() {
        val e = msg("04 00 03 02 01 64 02 01 04 01 63 01 01 08 01 7F 02 01") as AapEvent.Batteries
        assertEquals(Battery(100, charging = false, exact = true), e.levels[BatterySlot.RIGHT])
        assertEquals(Battery(99, charging = true, exact = true), e.levels[BatterySlot.LEFT])
        assertNull(e.levels[BatterySlot.CASE])
    }

    @Test fun `Case unbekannt, solange der Hörer gerade erst drin liegt`() {
        val e = msg("04 00 03 02 01 64 02 01 04 01 64 01 01 08 01 FF 04 01") as AapEvent.Batteries
        assertEquals(setOf(BatterySlot.LEFT, BatterySlot.RIGHT), e.levels.keys)
        val later = msg("04 00 03 02 01 64 02 01 04 01 64 01 01 08 01 3A 02 01") as AapEvent.Batteries
        assertEquals(58, later.levels[BatterySlot.CASE]!!.percent)
        assertTrue(Aap.isWelcome(byteArrayOf(1, 0, 4, 0, 0, 0)))
        assertFalse(Aap.isWelcome(Aap.askState))
    }

    @Test fun `Ohrerkennung, Modus, Gespräch`() {
        assertEquals(AapEvent.Worn(Place.EAR, Place.CASE), msg("06 00 00 02"))
        assertEquals(1, (msg("06 00 00 01") as AapEvent.Worn).count)
        assertEquals(AapEvent.Microphone(left = true), msg("08 00 01 00 01 01"))
        assertEquals(AapEvent.Stem(press = 3, left = false), msg("19 00 08 02"))
        assertEquals(AapEvent.Equalizer(Eq(false, 50, 50, 50)), msg("63 00 05 00 01 01 32 32 32"))
        assertEquals(AapEvent.Devices(listOf("02:00:00:00:00:01")), msg("2E 00 00 00 01 02 00 00 00 00 01 01 00"))
        assertEquals(AapEvent.Source(null), msg("0E 00 02 00 00 00 00 01 00"))
        assertEquals(AapEvent.Mode(AncMode.ADAPTIVE), msg("09 00 0D 04 00 00 00"))
        assertEquals(AapEvent.Setting(PodSetting.CONVERSATION, 1), msg("09 00 28 01 00 00 00"))
        assertEquals(AapEvent.Conversation(Talk.START), msg("4B 00 02 00 01 01"))
        assertEquals(AapEvent.Conversation(Talk.RESUME), msg("4B 00 02 00 01 05"))
        assertEquals(AapEvent.Conversation(Talk.STOP), msg("4B 00 02 00 01 09"))
    }

    @Test fun `Schlüssel und Geräteinfo`() {
        val key = "00 11 22 33 44 55 66 77 88 99 AA BB CC DD EE FF"
        val keys = msg("31 00 02 01 00 10 00 $key 04 00 10 00 $key") as AapEvent.Keys
        assertArrayEquals(hex(key), keys.irk)
        assertArrayEquals(hex(key), keys.enc)
        val text = listOf("Meine", "A3048", "Apple Inc.", "SN", "8B34").joinToString("\u0000").toByteArray()
        val info = Aap.decode(hex("04 00 04 00 1D 00 02 ED 00 04 00") + text) as AapEvent.Info
        assertEquals(AapEvent.Info("Meine", "A3048", "8B34", serial = "SN"), info)
        assertEquals(PodModel.PRO_2_USBC, PodModel.fromNumber(info.modelNumber))
    }

    @Test fun `abgeschnittene Pakete stürzen nicht ab`() {
        for (op in 0..0xFF) for (n in 0..12) {
            Aap.decode(hex("04 00 04 00") + op.toByte() + 0 + ByteArray(n) { 0x7F })
        }
    }
}

class EarPauseTest {
    @Test fun `raus pausiert, rein spielt weiter`() {
        val e = EarPause()
        assertNull(e.onWorn(2, playing = true))
        assertEquals(EarPause.Action.PAUSE, e.onWorn(1, playing = true))
        assertEquals(EarPause.Action.PLAY, e.onWorn(2, playing = false))
        assertNull(e.onWorn(2, playing = true))
    }

    @Test fun `Aufsetzen ist etwas anderes als Fortsetzen`() {
        val e = EarPause()
        assertNull(e.onWorn(0, playing = false))
        assertEquals(EarPause.Action.START, e.onWorn(2, playing = false))
        assertNull(e.onWorn(1, playing = false))
        assertNull(e.onWorn(2, playing = false))
    }

    @Test fun `Ein-Hörer-Modus pausiert erst beim letzten`() {
        val e = EarPause()
        e.onWorn(2, playing = true, one = true)
        assertNull(e.onWorn(1, playing = true, one = true))
        assertEquals(EarPause.Action.PAUSE, e.onWorn(0, playing = true, one = true))
        assertEquals(EarPause.Action.PLAY, e.onWorn(1, playing = false, one = true))
    }

    @Test fun `von Hand fortgesetzt`() {
        val e = EarPause()
        e.onWorn(2, playing = true)
        e.onWorn(1, playing = true)
        assertNull(e.onWorn(1, playing = true))
        assertNull(e.onWorn(2, playing = false))
    }
}
class OneBudTest {
    @Test fun `hin und zurück`() {
        val o = OneBudTransparency()
        assertNull(o.onWorn(2, AncMode.ON))
        assertEquals(AncMode.TRANSPARENCY, o.onWorn(1, AncMode.ON))
        assertEquals(AncMode.ON, o.onWorn(2, AncMode.TRANSPARENCY))
        assertNull(o.onWorn(2, AncMode.ON))
    }

    @Test fun `selbst umgeschaltet bleibt`() {
        val o = OneBudTransparency()
        o.onWorn(2, AncMode.ON)
        o.onWorn(1, AncMode.ON)
        assertNull(o.onWorn(2, AncMode.ADAPTIVE))
    }

    @Test fun `Transparenz war schon an`() {
        val o = OneBudTransparency()
        o.onWorn(2, AncMode.TRANSPARENCY)
        assertNull(o.onWorn(1, AncMode.TRANSPARENCY))
        assertNull(o.onWorn(2, AncMode.TRANSPARENCY))
    }

    @Test fun `auch nach dem Case zurück`() {
        val o = OneBudTransparency()
        o.onWorn(2, AncMode.ADAPTIVE)
        o.onWorn(1, AncMode.ADAPTIVE)
        o.onWorn(0, AncMode.TRANSPARENCY)
        o.disconnected()
        // Nur einer eingesetzt: kein Wechsel
        assertNull(o.onWorn(1, AncMode.TRANSPARENCY))
        assertEquals(AncMode.ADAPTIVE, o.onWorn(2, AncMode.TRANSPARENCY))
    }
}

class BatteryTest {
    private fun b(percent: Int, charging: Boolean = false) = Battery(percent, charging, exact = true)

    @Test fun `geladen meldet einmal pro Ladevorgang`() {
        val a = ChargedAlert()
        assertFalse(a.onBatteries(mapOf("L" to b(100), "R" to b(100)), 100))
        assertFalse(a.onBatteries(mapOf("L" to b(90, true), "R" to b(80, true)), 100))
        assertFalse(a.onBatteries(mapOf("L" to b(100, true), "R" to b(95, true)), 100))
        assertTrue(a.onBatteries(mapOf("L" to b(100), "R" to b(100, true)), 100))
        assertFalse(a.onBatteries(mapOf("L" to b(100), "R" to b(100, true)), 100))
        a.onBatteries(mapOf("L" to b(50, true)), 80)
        assertFalse(a.onBatteries(mapOf("L" to b(55)), 80))
        assertFalse(a.onBatteries(mapOf("L" to b(90)), 80))
    }

    @Test fun `Case-Erinnerung nur beim Zurücklegen`() {
        val a = CaseAlert()
        assertFalse(a.onState(true, b(10), 20))
        a.onState(false, b(10), 20)
        assertFalse(a.onState(null, b(10), 20))
        assertTrue(a.onState(true, b(10), 20))
        assertFalse(a.onState(true, b(10), 20))
        a.onState(false, b(10), 20)
        assertFalse(a.onState(true, b(10, charging = true), 20))
        a.onState(false, b(50), 20)
        assertFalse(a.onState(true, b(50), 20))
    }

    @Test fun `Tempo beginnt beim ersten Sprung`() {
        val m = PaceMeter()
        val minute = 60_000L
        assertNull(m.onPercent("x", 90, false, 0))
        assertNull(m.onPercent("x", 89, false, 1 * minute))
        assertNull(m.onPercent("x", 88, false, 6 * minute))
        assertNull(m.onPercent("x", 87, false, 11 * minute))
        assertEquals(12f, m.onPercent("x", 86, false, 16 * minute)!!, 0.01f)
        assertNull(m.onPercent("y", 80, false, 20 * minute))
    }

    @Test fun `Durchschalten folgt der Auswahl`() {
        val s = PodsState(model = PodModel.PRO_3, mode = AncMode.ON, values = mapOf(PodSetting.CYCLE to 6))
        assertEquals(AncMode.TRANSPARENCY, s.nextMode)
        assertEquals(AncMode.ON, s.copy(mode = AncMode.TRANSPARENCY).nextMode)
        assertFalse(AncMode.OFF in s.copy(values = mapOf(PodSetting.ALLOW_OFF to 0)).modes)
        assertNull(PodsState(model = PodModel.AIRPODS_2).nextMode)
    }
}