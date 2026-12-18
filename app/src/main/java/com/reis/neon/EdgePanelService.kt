package com.reis.neon

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import kotlin.math.abs

class EdgePanelService : Service() {
    companion object {
        fun start(c: Context) {
            c.startForegroundService(Intent(c, EdgePanelService::class.java))
        }

        fun startIfEnabled(c: Context) {
            if (Prefs.edgeEnabled(c) && Settings.canDrawOverlays(c)) start(c)
        }
    }

    private lateinit var wm: WindowManager
    private lateinit var cm: CameraManager
    private var handle: View? = null
    private var handleLp: WindowManager.LayoutParams? = null
    private var panel: FrameLayout? = null
    private var closing = false
    private var torchId: String? = null
    private var torchOn = false
    private var torchTile: View? = null

    private val torchCb = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId == torchId) {
                torchOn = enabled
                torchTile?.let { styleTile(it, enabled) }
            }
        }
    }

    private fun dp(v: Int) = Neon.dp(this, v)
    private val accent get() = Prefs.accent(this)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        cm = getSystemService(CAMERA_SERVICE) as CameraManager
        try {
            torchId = cm.cameraIdList.firstOrNull {
                cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            cm.registerTorchCallback(torchCb, Handler(Looper.getMainLooper()))
        } catch (e: Exception) {
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        goForeground()
        if (!Settings.canDrawOverlays(this) || !Prefs.edgeEnabled(this)) {
            stopSelf(); return START_NOT_STICKY
        }
        if (handle == null) addHandle() else styleHandle()
        return START_STICKY
    }

    private fun goForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("edge", "Kenar paneli", NotificationManager.IMPORTANCE_MIN))
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, SettingsActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val n = Notification.Builder(this, "edge")
            .setSmallIcon(R.drawable.ic_neon)
            .setContentTitle("Neon panel aktif")
            .setContentText("Sağ kenardan sola kaydır")
            .setContentIntent(pi)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, n)
        }
    }

    // ---------- Kenar tutamacı ----------
    private fun styleHandle() {
        val bar = GradientDrawable().apply {
            cornerRadius = dp(6).toFloat()
            setColor(Neon.withAlpha(accent, 190))
        }
        handle?.background = InsetDrawable(bar, dp(14), 0, 0, 0)
    }

    private fun addHandle() {
        val lp = WindowManager.LayoutParams(
            dp(22), dp(130),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            y = Prefs.handleY(this@EdgePanelService)
        }
        val h = View(this)
        handle = h
        handleLp = lp
        styleHandle()

        h.setOnTouchListener(object : View.OnTouchListener {
            var downX = 0f
            var downY = 0f
            var startY = 0
            var dragging = false
            var fired = false

            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> {
                        downX = e.rawX; downY = e.rawY; startY = lp.y
                        dragging = false; fired = false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = e.rawX - downX
                        val dy = e.rawY - downY
                        if (!fired && abs(dy) > dp(14) && abs(dy) > abs(dx)) dragging = true
                        if (dragging) {
                            lp.y = startY + dy.toInt()
                            wm.updateViewLayout(v, lp)
                        } else if (!fired && dx < -dp(24)) {
                            fired = true
                            showPanel()
                        }
                    }
                    MotionEvent.ACTION_UP -> {
                        if (dragging) Prefs.setHandleY(this@EdgePanelService, lp.y)
                        else if (!fired && abs(e.rawX - downX) < dp(10) && abs(e.rawY - downY) < dp(10)) showPanel()
                    }
                }
                return true
            }
        })
        wm.addView(h, lp)
    }

    // ---------- Panel ----------
    private fun showPanel() {
        if (panel != null) return
        closing = false
        val a = accent

        val root = object : FrameLayout(this) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                    if (event.action == KeyEvent.ACTION_UP) hidePanel()
                    return true
                }
                return super.dispatchKeyEvent(event)
            }
        }
        root.setBackgroundColor(0x99000000.toInt())
        root.setOnClickListener { hidePanel() }
        root.isFocusableInTouchMode = true

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            background = Neon.card(context, a, 26, 210, 0xF20B0B16.toInt())
            setPadding(dp(16), dp(18), dp(16), dp(18))
        }

        card.addView(TextClock(this).apply {
            format24Hour = "HH:mm"; format12Hour = "HH:mm"
            textSize = 36f
            typeface = Typeface.create("sans-serif-thin", Typeface.NORMAL)
            setTextColor(Color.WHITE)
            Neon.glow(this, a, 22f)
        })
        card.addView(TextView(this).apply {
            text = "REIS PANEL"
            textSize = 11f
            letterSpacing = 0.35f
            setTextColor(Neon.withAlpha(a, 220))
        }, LinearLayout.LayoutParams(-2, -2).apply { bottomMargin = dp(14) })

        val tiles = listOf(
            Triple("🔦", "Fener") { _: View -> toggleTorch() },
            Triple("🔊", "Ses +") { _: View -> volume(AudioManager.ADJUST_RAISE) },
            Triple("🔉", "Ses −") { _: View -> volume(AudioManager.ADJUST_LOWER) },
            Triple("📳", "Titreşim") { _: View -> toggleVibrate() },
            Triple("📶", "Wi-Fi") { _: View -> openWifi() },
            Triple("ᛒ", "Bluetooth") { _: View -> openSys(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) },
            Triple("🔋", "Pil") { _: View -> openSys(Intent(Intent.ACTION_POWER_USAGE_SUMMARY)) },
            Triple("⚙", "Ayarlar") { _: View -> openSys(Intent(Settings.ACTION_SETTINGS)) },
            Triple("🎨", "Tema") { _: View -> openSys(Intent(this, SettingsActivity::class.java)) }
        )
        tiles.chunked(3).forEach { rowItems ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            rowItems.forEach { (icon, label, action) ->
                val tile = tile(icon, label)
                if (label == "Fener") { torchTile = tile; styleTile(tile, torchOn) }
                tile.setOnClickListener { action(it) }
                row.addView(tile, LinearLayout.LayoutParams(0, dp(74), 1f).apply {
                    leftMargin = dp(4); rightMargin = dp(4)
                })
            }
            card.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
        }

        card.addView(brightnessRow(a), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })

        val favs = favoriteRow()
        if (favs != null) {
            card.addView(TextView(this).apply {
                text = "FAVORİLER"
                textSize = 10f
                letterSpacing = 0.3f
                setTextColor(Neon.withAlpha(a, 180))
            }, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(14); bottomMargin = dp(6) })
            card.addView(favs)
        }

        root.addView(card, FrameLayout.LayoutParams(dp(300), -2).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            rightMargin = dp(12)
        })

        val lp = WindowManager.LayoutParams(
            -1, -1,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        panel = root
        wm.addView(root, lp)
        root.requestFocus()

        card.translationX = dp(330).toFloat()
        root.alpha = 0f
        root.animate().alpha(1f).setDuration(160).start()
        card.animate().translationX(0f).setDuration(240).setInterpolator(DecelerateInterpolator()).start()
    }

    private fun hidePanel() {
        val p = panel ?: return
        if (closing) return
        closing = true
        p.animate().alpha(0f).setDuration(140).withEndAction {
            try { wm.removeView(p) } catch (e: Exception) {}
            panel = null
            torchTile = null
            closing = false
        }.start()
    }

    private fun tile(icon: String, label: String): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        addView(TextView(context).apply { text = icon; textSize = 22f; gravity = Gravity.CENTER })
        addView(TextView(context).apply {
            text = label; textSize = 11f; gravity = Gravity.CENTER
            setTextColor(0xDDFFFFFF.toInt())
        })
        styleTile(this, false)
    }

    private fun styleTile(v: View, active: Boolean) {
        v.background = Neon.card(
            this, accent, 16, if (active) 255 else 90,
            if (active) Neon.withAlpha(accent, 70) else 0x33FFFFFF
        )
    }

    private fun brightnessRow(a: Int): View {
        if (!Settings.System.canWrite(this)) {
            return TextView(this).apply {
                text = "☀  Parlaklık için dokun ve izin ver"
                textSize = 12f
                setTextColor(0xAAFFFFFF.toInt())
                setPadding(dp(4), dp(10), dp(4), dp(10))
                setOnClickListener {
                    openSys(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,
                        android.net.Uri.parse("package:$packageName")))
                }
            }
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addView(TextView(this).apply { text = "☀"; textSize = 18f; setTextColor(Color.WHITE) })
        val cr = contentResolver
        val seek = SeekBar(this).apply {
            max = 255
            progress = try { Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS) } catch (e: Exception) { 128 }
            progressTintList = android.content.res.ColorStateList.valueOf(a)
            thumbTintList = android.content.res.ColorStateList.valueOf(a)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    try {
                        Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE,
                            Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
                        Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, p.coerceAtLeast(5))
                    } catch (e: Exception) {}
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        row.addView(seek, LinearLayout.LayoutParams(0, -2, 1f))
        return row
    }

    private fun favoriteRow(): View? {
        val comps = Prefs.dock(this).mapNotNull { ComponentName.unflattenFromString(it) }
        if (comps.isEmpty()) return null
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        comps.forEach { comp ->
            val icon = try { packageManager.getActivityIcon(comp) } catch (e: Exception) { return@forEach }
            row.addView(ImageView(this).apply {
                setImageDrawable(icon)
                setPadding(dp(6), dp(6), dp(6), dp(6))
                setOnClickListener { hidePanel(); AppRepo.launch(this@EdgePanelService, comp) }
            }, LinearLayout.LayoutParams(0, dp(52), 1f))
        }
        return row
    }

    // ---------- Eylemler ----------
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    private fun toggleTorch() {
        val id = torchId ?: run { toast("Fener bulunamadı"); return }
        try { cm.setTorchMode(id, !torchOn) } catch (e: Exception) { toast("Fener şu an kullanılamıyor") }
    }

    private fun volume(dir: Int) {
        (getSystemService(AUDIO_SERVICE) as AudioManager)
            .adjustStreamVolume(AudioManager.STREAM_MUSIC, dir, AudioManager.FLAG_SHOW_UI)
    }

    private fun toggleVibrate() {
        val am = getSystemService(AUDIO_SERVICE) as AudioManager
        try {
            if (am.ringerMode == AudioManager.RINGER_MODE_VIBRATE) {
                am.ringerMode = AudioManager.RINGER_MODE_NORMAL; toast("Zil sesi açık")
            } else {
                am.ringerMode = AudioManager.RINGER_MODE_VIBRATE; toast("Titreşim")
            }
        } catch (e: SecurityException) {
            openSys(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
        }
    }

    private fun openWifi() {
        if (Build.VERSION.SDK_INT >= 29) openSys(Intent(Settings.Panel.ACTION_WIFI))
        else openSys(Intent(Settings.ACTION_WIFI_SETTINGS))
    }

    private fun openSys(i: Intent) {
        hidePanel()
        AppRepo.start(this, i)
    }

    override fun onDestroy() {
        try { cm.unregisterTorchCallback(torchCb) } catch (e: Exception) {}
        handle?.let { try { wm.removeView(it) } catch (e: Exception) {} }
        panel?.let { try { wm.removeView(it) } catch (e: Exception) {} }
        handle = null; panel = null
        super.onDestroy()
    }
}
