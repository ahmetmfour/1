package com.ahmetm4.hyperislandpro

import android.app.*
import android.content.*
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.os.*
import android.view.*
import android.widget.*
import androidx.core.app.NotificationCompat
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import kotlin.math.abs

class IslandOverlayService : Service() {
    private lateinit var wm: WindowManager
    private var island: LinearLayout? = null
    private var expanded = false
    private var mediaController: MediaController? = null
    private var songText: TextView? = null
    private var artistText: TextView? = null
    private var panel: LinearLayout? = null
    private var downX = 0f
    private var downY = 0f
    private var params: WindowManager.LayoutParams? = null
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_BATTERY_CHANGED) {
                val level = intent.getIntExtra("level", -1)
                val scale = intent.getIntExtra("scale", 100).coerceAtLeast(1)
                val pct = level * 100 / scale
                if (intent.getIntExtra("plugged", 0) != 0) showCharging(pct)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        createChannel()
        startForeground(41, NotificationCompat.Builder(this, "island")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("HyperIsland Pro çalışıyor")
            .setContentText("Dinamik panel etkin")
            .setOngoing(true).build())
        registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        createIsland()
        observeMedia()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val ch = NotificationChannel("island", "HyperIsland", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
    }

    private fun createIsland() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(9), dp(16), dp(9))
            background = GradientDrawable().apply {
                setColor(Color.BLACK); cornerRadius = dp(32).toFloat()
                setStroke(dp(1), Color.rgb(38, 40, 45))
            }
            elevation = dp(12).toFloat()
        }
        val header = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; orientation = LinearLayout.HORIZONTAL }
        val dot = View(this).apply {
            background = GradientDrawable().apply { setColor(Color.rgb(55, 220, 135)); shape = GradientDrawable.OVAL }
            layoutParams = LinearLayout.LayoutParams(dp(7), dp(7)).apply { rightMargin = dp(9) }
        }
        val label = TextView(this).apply { text = " "; setTextColor(Color.WHITE); textSize = 12f }
        header.addView(dot); header.addView(label)
        root.addView(header)
        panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(0, dp(12), 0, 0)
        }
        songText = TextView(this).apply { text = "Medya bekleniyor"; setTextColor(Color.WHITE); textSize = 15f }
        artistText = TextView(this).apply { text = "Müzik çaldığında burada görünür"; setTextColor(Color.LTGRAY); textSize = 12f }
        val controls = LinearLayout(this).apply { gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL }
        fun control(symbol: String, action: () -> Unit) = TextView(this).apply {
            text = symbol; textSize = 22f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            setPadding(dp(15), dp(7), dp(15), dp(7)); setOnClickListener { action() }
        }
        controls.addView(control("⏮") { mediaController?.transportControls?.skipToPrevious() })
        controls.addView(control("▶/Ⅱ") {
            val state = mediaController?.playbackState?.state
            if (state == android.media.session.PlaybackState.STATE_PLAYING)
                mediaController?.transportControls?.pause()
            else mediaController?.transportControls?.play()
        })
        controls.addView(control("⏭") { mediaController?.transportControls?.skipToNext() })
        panel?.addView(songText); panel?.addView(artistText); panel?.addView(controls)
        root.addView(panel)
        root.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> { downX = event.rawX; downY = event.rawY; true }
                MotionEvent.ACTION_UP -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (abs(dx) > dp(45)) {
                        if (dx < 0) mediaController?.transportControls?.skipToNext()
                        else mediaController?.transportControls?.skipToPrevious()
                    } else if (dy < -dp(35)) collapse() else toggle()
                    true
                }
                else -> true
            }
        }
        island = root
        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
        params = WindowManager.LayoutParams(dp(116), WindowManager.LayoutParams.WRAP_CONTENT,
            type, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(8)
        }
        wm.addView(root, params)
        root.scaleX = .82f; root.scaleY = .82f; root.alpha = 0f
        root.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(420).setInterpolator(android.view.animation.OvershootInterpolator(1.1f)).start()
    }

    private fun toggle() {
        expanded = !expanded
        panel?.visibility = if (expanded) View.VISIBLE else View.GONE
        animateSize(if (expanded) dp(290) else dp(116))
    }
    private fun collapse() {
        expanded = false; panel?.visibility = View.GONE; animateSize(dp(116))
    }
    private fun animateSize(width: Int) {
        val p = params ?: return
        val view = island ?: return
        val anim = SpringAnimation(view, DynamicAnimation.SCALE_X, if (width > dp(116)) 1.08f else 1f)
        anim.spring = SpringForce(if (width > dp(116)) 1.08f else 1f).apply {
            stiffness = 420f; dampingRatio = .72f
        }
        anim.start()
        p.width = width
        wm.updateViewLayout(view, p)
    }

    private fun observeMedia() {
        try {
            val mgr = getSystemService(MEDIA_SESSION_SERVICE) as MediaSessionManager
            val cn = ComponentName(this, IslandNotificationListener::class.java)
            val sessions = mgr.getActiveSessions(cn)
            mediaController = sessions.firstOrNull()
            mediaController?.registerCallback(object : MediaController.Callback() {
                override fun onMetadataChanged(metadata: android.media.MediaMetadata?) { updateMetadata(metadata) }
                override fun onPlaybackStateChanged(state: android.media.session.PlaybackState?) {
                    island?.let { if (state?.state == android.media.session.PlaybackState.STATE_PLAYING) it.alpha = 1f }
                }
            })
            updateMetadata(mediaController?.metadata)
        } catch (_: SecurityException) { }
    }
    private fun updateMetadata(meta: android.media.MediaMetadata?) {
        songText?.text = meta?.getString(android.media.MediaMetadata.METADATA_KEY_TITLE) ?: "Medya"
        artistText?.text = meta?.getString(android.media.MediaMetadata.METADATA_KEY_ARTIST) ?: "Bilinmeyen sanatçı"
    }
    private fun showCharging(percent: Int) {
        if (!expanded) {
            songText?.text = "Şarj oluyor • $percent%"
            artistText?.text = "Pil durumu"
        }
        island?.animate()?.scaleX(1.04f)?.scaleY(1.04f)?.setDuration(180)
            ?.withEndAction { island?.animate()?.scaleX(1f)?.scaleY(1f)?.setDuration(220)?.start() }?.start()
    }
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    override fun onDestroy() {
        try { unregisterReceiver(receiver) } catch (_: Exception) {}
        island?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        super.onDestroy()
    }
    override fun onBind(intent: Intent?) = null
}
