package com.reis.neon

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

class SettingsActivity : Activity() {
    private lateinit var edgeSwitch: Switch
    private var accent = 0
    private var pendingEdge = false
    private var silent = false

    private fun dp(v: Int) = Neon.dp(this, v)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        accent = Prefs.accent(this)
        window.statusBarColor = Neon.BG_TOP

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(36), dp(22), dp(40))
        }
        col.addView(TextView(this).apply {
            text = "NEON REIS"
            textSize = 30f
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.15f
            setTextColor(Color.WHITE)
            Neon.glow(this, accent, 24f)
        })
        col.addView(TextView(this).apply {
            text = "Tema ve kontrol merkezi"
            setTextColor(Neon.withAlpha(accent, 200))
            textSize = 14f
        })

        section(col, "Vurgu rengi")
        val colors = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        Neon.ACCENTS.forEach { c ->
            val dot = View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(c)
                    if (c == accent) setStroke(dp(3), Color.WHITE)
                }
                setOnClickListener {
                    Prefs.setAccent(this@SettingsActivity, c)
                    EdgePanelService.startIfEnabled(this@SettingsActivity)
                    recreate()
                }
            }
            colors.addView(dot, LinearLayout.LayoutParams(dp(42), dp(42)).apply { rightMargin = dp(12) })
        }
        col.addView(colors)

        section(col, "Ana ekran")
        button(col, "Neon Reis'i varsayılan ana ekran yap") {
            AppRepo.start(this, Intent(Settings.ACTION_HOME_SETTINGS))
        }
        note(col, "Ana ekranda: yukarı kaydır = uygulamalar, aşağı kaydır = bildirimler, boş yere uzun bas = bu ayarlar. Saate dokun = alarmlar.")

        section(col, "Kenar paneli")
        edgeSwitch = Switch(this).apply {
            text = "Sağ kenar paneli"
            textSize = 16f
            setTextColor(Color.WHITE)
            thumbTintList = Neon.checkedTint(accent)
            trackTintList = Neon.checkedTint(Neon.withAlpha(accent, 120))
            isChecked = Prefs.edgeEnabled(context) && Settings.canDrawOverlays(context)
            setPadding(0, dp(8), 0, dp(8))
            setOnCheckedChangeListener { _, on -> if (!silent) onEdgeToggle(on) }
        }
        col.addView(edgeSwitch)
        button(col, "Parlaklık kontrolüne izin ver") {
            AppRepo.start(this, Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName")))
        }
        button(col, "Pil / arka plan izinleri") {
            AppRepo.openInfo(this, packageName)
        }
        note(col, "ColorOS paneli kapatmasın diye: Uygulama bilgisi → Pil kullanımı → 'Arka planda çalışmaya izin ver' ve 'Otomatik başlatma'yı aç. Son uygulamalar ekranında Neon Reis'i kilitlemek de işe yarar.")

        setContentView(ScrollView(this).apply {
            background = Neon.background()
            isFillViewport = true
            addView(col)
        })
    }

    private fun onEdgeToggle(on: Boolean) {
        if (on && !Settings.canDrawOverlays(this)) {
            pendingEdge = true
            Toast.makeText(this, "'Diğer uygulamaların üzerinde göster' iznini aç", Toast.LENGTH_LONG).show()
            AppRepo.start(this, Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            setSwitch(false)
            return
        }
        if (on && Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 7)
        }
        Prefs.setEdgeEnabled(this, on)
        if (on) EdgePanelService.start(this) else stopService(Intent(this, EdgePanelService::class.java))
    }

    private fun setSwitch(v: Boolean) {
        silent = true; edgeSwitch.isChecked = v; silent = false
    }

    override fun onResume() {
        super.onResume()
        if (pendingEdge && Settings.canDrawOverlays(this)) {
            pendingEdge = false
            setSwitch(true)
            onEdgeToggle(true)
        }
    }

    private fun section(col: LinearLayout, title: String) {
        col.addView(TextView(this).apply {
            text = title.uppercase(Neon.TR)
            textSize = 12f
            letterSpacing = 0.2f
            setTextColor(Neon.withAlpha(accent, 220))
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(30); bottomMargin = dp(10) })
    }

    private fun button(col: LinearLayout, label: String, onClick: () -> Unit) {
        col.addView(TextView(this).apply {
            text = label
            textSize = 15f
            gravity = Gravity.CENTER_VERTICAL
            setTextColor(Color.WHITE)
            background = Neon.card(context, accent, 16)
            setPadding(dp(18), dp(15), dp(18), dp(15))
            setOnClickListener { onClick() }
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
    }

    private fun note(col: LinearLayout, s: String) {
        col.addView(TextView(this).apply {
            text = s
            textSize = 12.5f
            setTextColor(0x99FFFFFF.toInt())
            setLineSpacing(0f, 1.2f)
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
    }
}
