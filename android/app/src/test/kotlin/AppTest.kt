package de.igeloo.sound

import android.bluetooth.BluetoothManager
import android.content.Intent
import android.os.Looper
import android.view.WindowManager
import androidx.test.core.app.ApplicationProvider
import de.igeloo.sound.core.Pace
import de.igeloo.sound.core.Permissions
import de.igeloo.sound.core.PodsService
import de.igeloo.sound.core.PodsState
import de.igeloo.sound.core.Store
import de.igeloo.sound.protocol.Battery
import de.igeloo.sound.protocol.PodModel
import de.igeloo.sound.protocol.PodSetting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowSettings
import org.robolectric.shadows.ShadowWindowManagerImpl
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 31, 36], application = SoundApp::class)
class AppTest {
    private val app get() = ApplicationProvider.getApplicationContext<SoundApp>()
    private val id = "AA:BB:CC:DD:EE:FF"
    private fun settle() = shadowOf(Looper.getMainLooper()).idleFor(2, TimeUnit.SECONDS)

    @Before fun setUp() {
        shadowOf(app.getSystemService(BluetoothManager::class.java).adapter).setEnabled(true)
    }

    @Test fun `Dienst läuft mit Mitteilung`() {
        shadowOf(app).grantPermissions(*Permissions.all.toTypedArray())
        val service = Robolectric.buildService(PodsService::class.java, Intent()).create()
        settle()
        assertNotNull(shadowOf(service.get()).lastForegroundNotification)
        service.destroy()
    }

    @Test fun `Popup öffnet und schließt`() {
        ShadowSettings.setCanDrawOverlays(true)
        val windows = Shadow.extract<ShadowWindowManagerImpl>(app.getSystemService(WindowManager::class.java))
        app.controller.onCaseOpened()
        settle()
        assertEquals(1, windows.views.size)
        app.controller.onCaseClosed()
        settle()
        assertEquals(0, windows.views.size)
        app.popup.show()
        shadowOf(Looper.getMainLooper()).idleFor(12, TimeUnit.SECONDS)
        assertEquals(0, windows.views.size)
    }

    private fun remember() = app.store.run {
        saveBluetoothName(id, "AirPods")
        saveModel(id, PodModel.PRO_3)
        saveKeys(id, ByteArray(16) { 1 }, null)
        saveSeen(id, "Links 80 %")
    }

    @Test fun `vergessen und zurückholen`() {
        remember()
        app.controller.rename(id, "Sport")
        assertEquals("Sport", app.store.known().single().name)
        val undo = app.controller.forget(id)!!
        assertTrue(app.store.known().isEmpty())
        assertNull(app.store.keys(id))
        undo()
        assertEquals("Sport", app.store.known().single().name)
        assertNotNull(app.store.keys(id))
        app.controller.rename(id, " ")
        assertEquals("AirPods", app.store.name(id))
    }

    @Test fun `Sicherung ohne Schlüssel, hin und zurück`() {
        remember()
        assertTrue(app.store.set("autoPause", false) && app.store.set("design", "dunkel") && app.store.set("tasteL1", "lauter"))
        app.store.set("gesten", true)
        val text = app.store.backup()
        assertTrue("irk" !in text)
        app.store.set("autoPause", true)
        app.store.set("design", "hell")
        app.store.set("tasteL1", "standard")
        app.store.forget(id)
        val undo = app.store.restore(text)
        assertEquals("dunkel", app.store.settings.value.text("design"))
        assertEquals("lauter", app.store.settings.value.text("tasteL1"))
        assertTrue(!app.store.settings.value.on("autoPause"))
        assertTrue("\"gesten\"" !in text)
        assertEquals(PodModel.PRO_3, app.store.known().single().model)
        undo()
        assertEquals("hell", app.store.settings.value.text("design"))
        assertTrue(app.store.known().isEmpty())
    }

    @Test fun `ungültige Werte werden abgelehnt`() {
        listOf("design" to "lila", "geladenAb" to 10, "autoPause" to 1, "gibtEsNicht" to true, "tasteL0" to null).forEach { (name, value) ->
            assertTrue(name, !app.store.set(name, value))
        }
    }

    @Test fun `Einstellungen und Lerntempo überstehen einen Neustart`() {
        app.store.set("caseAb", 30)
        app.store.saveCase(id, Battery(39, charging = true, exact = true), 1_000)
        assertEquals(Battery(39, charging = false, exact = true) to 1_000L, Store(app).lastCase(id))
        assertNull(Store(app).lastCase("AA:BB:CC:DD:EE:00"))
        app.store.saveValues(id, mapOf(PodSetting.STRENGTH to 70, PodSetting.CYCLE to 6))
        app.store.savePace(id, "-ON-L", Pace(12.5f, 3))
        val again = Store(app)
        assertEquals(30, again.settings.value.number("caseAb"))
        assertEquals(mapOf(PodSetting.STRENGTH to 70, PodSetting.CYCLE to 6), again.values(id))
        assertEquals(Pace(12.5f, 3), again.pace(id, "-ON-L"))
        again.forgetPace(id)
        assertNull(again.pace(id, "-ON-L"))
    }

    @Test fun `Widget und Popup zeichnen alle Modelle`() {
        ShadowSettings.setCanDrawOverlays(true)
        val host = android.widget.FrameLayout(app)
        app.popup.show()
        settle()
        AkkuWidget.update(app, PodsState(model = PodModel.MAX, single = Battery(40, false, true)))
        val widget = android.widget.RemoteViews(app.packageName, R.layout.widget_akku).apply(app, host)
        assertNotNull(widget.findViewById(R.id.gehaeuse))
        app.popup.close()
        settle()
    }

    @Test fun `falsche Datei ändert nichts`() {
        remember()
        val before = app.store.backup()
        listOf("", "quatsch", "{}", """{"app":"igeloo_cash"}""", before.replace(id, "../x"), before.replace("\"einstellungen\"", "\"x\"")).forEach {
            assertTrue(it, runCatching { app.store.restore(it) }.isFailure)
        }
        assertEquals(before, app.store.backup())
    }
}