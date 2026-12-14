package de.igeloo.sound

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.view.View
import android.widget.RemoteViews
import de.igeloo.sound.core.Link
import de.igeloo.sound.core.PodsService
import de.igeloo.sound.core.PodsState
import de.igeloo.sound.protocol.AncMode
import de.igeloo.sound.protocol.Battery

/** Kachel in den Schnelleinstellungen: Tippen wechselt den Geräuschmodus. */
class ModusKachel : TileService() {
    private val controller get() = (application as SoundApp).controller

    override fun onStartListening() {
        PodsService.start(this)
        show()
    }

    override fun onClick() {
        if (!controller.cycleMode()) return
        show()
    }

    private fun show() {
        val tile = qsTile ?: return
        val s = controller.state.value
        val mode = s.pendingMode ?: s.mode
        val usable = s.link == Link.FULL && s.nextMode != null
        tile.state = when {
            !usable -> Tile.STATE_UNAVAILABLE
            mode == null || mode == AncMode.OFF -> Tile.STATE_INACTIVE
            else -> Tile.STATE_ACTIVE
        }
        tile.label = "Geräusche"
        if (Build.VERSION.SDK_INT >= 29) tile.subtitle = if (usable) mode?.label else "Nicht verbunden"
        tile.updateTile()
    }

    companion object {
        /** Bei jedem Wechsel, auch wenn er an den Kopfhörern passiert. */
        fun refresh(context: Context) {
            runCatching { requestListeningState(context, ComponentName(context, ModusKachel::class.java)) }
        }
    }
}

/** Akkustand auf dem Startbildschirm: links, rechts und darunter das Case. */
class AkkuWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        PodsService.start(context)
        val app = context.applicationContext as SoundApp
        ids.forEach { manager.updateAppWidget(it, views(app, app.controller.state.value)) }
    }

    companion object {
        fun update(app: SoundApp, s: PodsState) {
            val manager = AppWidgetManager.getInstance(app) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(app, AkkuWidget::class.java)) ?: return
            if (ids.isNotEmpty()) manager.updateAppWidget(ids, views(app, s))
        }

        private fun views(app: SoundApp, s: PodsState) = RemoteViews(app.packageName, R.layout.widget_akku).apply {
            val known = app.store.known().firstOrNull()
            setTextViewText(R.id.name, s.name ?: s.model?.label ?: known?.name ?: "Kopfhörer")
            val dual = s.model?.dual != false
            fun line(id: Int, label: String, b: Battery?) =
                setTextViewText(id, "$label  " + if (b == null) "–" else "${b.percent} %" + if (b.charging) " ⚡" else "")
            setViewVisibility(R.id.rechts, if (dual) View.VISIBLE else View.GONE)
            setViewVisibility(R.id.gehaeuse, if (dual) View.VISIBLE else View.GONE)
            if (dual) {
                line(R.id.links, "Links", s.left)
                line(R.id.rechts, "Rechts", s.right)
                line(R.id.gehaeuse, "Case", s.case)
                setProgressBar(R.id.balken, 100, s.case?.percent ?: 0, false)
            } else {
                line(R.id.links, "Akku", s.single)
                setProgressBar(R.id.balken, 100, s.single?.percent ?: 0, false)
            }
            setOnClickPendingIntent(
                R.id.karte,
                PendingIntent.getActivity(app, 0, Intent(app, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE),
            )
        }
    }
}
