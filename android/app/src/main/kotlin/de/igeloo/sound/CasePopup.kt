package de.igeloo.sound

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.toColorInt
import de.igeloo.sound.core.PodsController
import de.igeloo.sound.core.PodsState
import de.igeloo.sound.core.Store
import de.igeloo.sound.protocol.Battery
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Karte, die beim Öffnen des Case von unten über die laufende App gleitet. */
class CasePopup(private val context: Context, private val controller: PodsController, private val store: Store) {
    private val handler = Handler(Looper.getMainLooper())
    private val windows = context.getSystemService(WindowManager::class.java)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var window: View? = null
    private var card: View? = null
    private var updates: Job? = null
    private var closing = false

    fun show() {
        if (window != null && !closing) return
        if (!Settings.canDrawOverlays(context)) return
        if (!context.getSystemService(PowerManager::class.java).isInteractive) return
        remove()
        runCatching { attach() }.onFailure {
            Log.w("Igeloo/Popup", "Popup nicht möglich", it)
            remove()
        }
    }

    fun close() {
        val view = card ?: return
        if (closing) return
        closing = true
        handler.removeCallbacksAndMessages(null)
        view.animate().translationY(view.height + 200f).alpha(0f).setDuration(260).setInterpolator(null)
        handler.postDelayed(::remove, 300)
    }

    private fun remove() {
        handler.removeCallbacksAndMessages(null)
        updates?.cancel()
        window?.let { if (it.parent != null) windows.removeViewImmediate(it) }
        window = null
        card = null
        closing = false
    }

    @SuppressLint("ClickableViewAccessibility") // Beobachtet nur Berührungen außerhalb.
    private fun attach() {
        val content = PopupView(context, isDark(), onClose = ::close)
        val frame = FrameLayout(context).apply {
            val m = content.dp(12)
            setPadding(m, content.dp(24), m, content.dp(16)) // Platz für den weichen Schatten
            clipToPadding = false
            addView(content, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
            setOnTouchListener { _, event ->
                if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) close()
                false
            }
        }
        val metrics = context.resources.displayMetrics
        val params = LayoutParams(
            minOf(metrics.widthPixels, content.dp(440)),
            LayoutParams.WRAP_CONTENT,
            LayoutParams.TYPE_APPLICATION_OVERLAY,
            LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL }
        updates = scope.launch { controller.state.collect(content::bind) }
        window = frame
        card = content
        content.translationY = content.dp(340).toFloat()
        windows.addView(frame, params)
        content.animate().translationY(0f).setDuration(420).setInterpolator(OvershootInterpolator(0.8f))
        handler.postDelayed(::close, 10_000)
    }

    private fun isDark() = when (store.settings.value.text("design")) {
        "hell" -> false
        "dunkel" -> true
        else -> context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    }
}

@SuppressLint("ViewConstructor")
private class PopupView(context: Context, private val dark: Boolean, onClose: () -> Unit) : LinearLayout(context) {
    private val label = if (dark) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()
    private val label2 = if (dark) "#AEAEB2".toColorInt() else "#6C6C70".toColorInt()
    private val name = text(20f, label, 600)
    private val rings = LinearLayout(context).apply { gravity = Gravity.CENTER }
    private val left = Ring("Links")
    private val right = Ring("Rechts")
    private val single = Ring("Akku")
    private val case = CaseRow()

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        val p = dp(22)
        setPadding(p, p, p, p)
        background = GradientDrawable().apply {
            setColor(if (dark) "#1C1C1E".toColorInt() else 0xFFFFFFFF.toInt())
            cornerRadius = dp(34).toFloat()
        }
        elevation = dp(12).toFloat()

        val head = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        head.addView(
            ImageView(context).apply {
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                runCatching { context.assets.open("flutter_assets/assets/igel.png").use { setImageBitmap(BitmapFactory.decodeStream(it)) } }
                background = GradientDrawable().apply { cornerRadius = dp(14).toFloat() }
                outlineProvider = ViewOutlineProvider.BACKGROUND
                clipToOutline = true
            },
            LayoutParams(dp(56), dp(56)),
        )
        name.maxLines = 1
        name.ellipsize = android.text.TextUtils.TruncateAt.END
        head.addView(name, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(14) })
        addView(head, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        listOf(left, right, single).forEach { rings.addView(it, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)) }
        addView(rings, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { topMargin = dp(20) })
        addView(case, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { topMargin = dp(20) })

        addView(
            text(17f, 0xFFFFFFFF.toInt(), 600).apply {
                text = "Schließen"
                gravity = Gravity.CENTER
                minHeight = dp(50)
                background = GradientDrawable().apply {
                    setColor(if (dark) "#0091FF".toColorInt() else "#0088FF".toColorInt())
                    cornerRadius = dp(25).toFloat()
                }
                isClickable = true
                setOnClickListener { onClose() }
            },
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { topMargin = dp(22) },
        )
    }

    fun bind(s: PodsState) {
        name.text = s.name ?: s.model?.label ?: "Kopfhörer"
        val dual = s.model?.dual != false
        val picture = s.model?.picture ?: "pro"
        listOf(left to s.left, right to s.right).forEach { (ring, battery) ->
            ring.visibility = if (dual) View.VISIBLE else View.GONE
            ring.bind(battery, "${picture}_${if (ring === left) "links" else "rechts"}")
        }
        single.visibility = if (dual) View.GONE else View.VISIBLE
        single.bind(s.single, if (picture == "buegel") picture else "${picture}_links")
        case.visibility = if (dual && s.case != null) View.VISIBLE else View.GONE
        s.case?.let(case::bind)
    }

    fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun text(size: Float, color: Int, weight: Int) = TextView(context).apply {
        textSize = size
        setTextColor(color)
        includeFontPadding = false
        typeface = runCatching { Typeface.createFromAsset(context.assets, "flutter_assets/fonts/Inter-$weight.ttf") }
            .getOrDefault(if (weight >= 600) Typeface.DEFAULT_BOLD else Typeface.DEFAULT)
    }

    private fun picture(name: String) =
        runCatching { context.assets.open("flutter_assets/assets/$name.png").use(BitmapFactory::decodeStream) }.getOrNull()

    private fun spoken(title: String, battery: Battery?) = if (battery == null) "$title: unbekannt" else {
        "$title: ${battery.percent} Prozent" + if (battery.charging) ", lädt" else ""
    }

    private fun Battery?.shown() = if (this == null) "–" else (if (exact) "" else "≈ ") + "$percent %" + if (charging) " ⚡" else ""

    private fun levelColor(b: Battery) = when {
        b.percent <= 20 && !b.charging -> if (dark) "#FF4245".toColorInt() else "#FF383C".toColorInt()
        dark -> "#30D158".toColorInt()
        else -> "#34C759".toColorInt()
    }

    /** Case mit Balken, immer unter den beiden Hörern. */
    private inner class CaseRow : LinearLayout(context) {
        private val bar = Bar()
        private val value = text(17f, label, 600)

        init {
            gravity = Gravity.CENTER_VERTICAL
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            addView(ImageView(context).apply { setImageBitmap(picture("case")); setColorFilter(label) }, LayoutParams(dp(48), dp(48)))
            addView(text(15f, label2, 400).apply { text = "Case" }, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { marginStart = dp(12) })
            addView(bar, LayoutParams(0, dp(8), 1f).apply { marginStart = dp(12); marginEnd = dp(12) })
            addView(value)
        }

        fun bind(battery: Battery) {
            bar.battery = battery
            bar.invalidate()
            value.text = battery.shown()
            contentDescription = spoken("Case", battery)
        }
    }

    private inner class Bar : View(context) {
        var battery: Battery? = null
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        override fun onDraw(canvas: Canvas) {
            val r = height / 2f
            paint.color = if (dark) 0x3D767680 else 0x1F767680
            canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), r, r, paint)
            val b = battery ?: return
            paint.color = levelColor(b)
            if (b.percent > 0) canvas.drawRoundRect(0f, 0f, maxOf(width * b.percent / 100f, height.toFloat()), height.toFloat(), r, r, paint)
        }
    }

    private inner class Ring(private val title: String) : LinearLayout(context) {
        private val arc = Arc()
        private var shownPicture: String? = null
        private val image = ImageView(context).apply { setColorFilter(label) }
        private val value = text(17f, label, 600)

        init {
            orientation = VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            addView(
                FrameLayout(context).apply {
                    addView(arc, FrameLayout.LayoutParams(dp(104), dp(104)))
                    addView(image, FrameLayout.LayoutParams(dp(60), dp(60), Gravity.CENTER))
                },
                LayoutParams(dp(104), dp(104)),
            )
            addView(value, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
            addView(
                text(13f, label2, 400).apply { text = title },
                LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { topMargin = dp(3) },
            )
        }

        fun bind(battery: Battery?, picture: String) {
            if (picture != shownPicture) image.setImageBitmap(picture(picture))
            shownPicture = picture
            arc.battery = battery
            arc.invalidate()
            value.text = battery.shown()
            contentDescription = spoken(title, battery)
        }
    }

    private inner class Arc : View(context) {
        var battery: Battery? = null
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }

        override fun onDraw(canvas: Canvas) {
            val w = dp(7).toFloat()
            val b = battery
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = w
            paint.color = if (dark) 0x3D767680 else 0x1F767680
            canvas.drawArc(w / 2, w / 2, width - w / 2, height - w / 2, 0f, 360f, false, paint)
            if (b == null) return
            if (b.percent > 0) {
                paint.color = levelColor(b)
                canvas.drawArc(w / 2, w / 2, width - w / 2, height - w / 2, -90f, 3.6f * b.percent, false, paint)
            }
        }
    }
}
