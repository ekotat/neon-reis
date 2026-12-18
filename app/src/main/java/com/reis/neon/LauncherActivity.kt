package com.reis.neon

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.provider.AlarmClock
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import kotlin.math.abs

class LauncherActivity : Activity() {
    private lateinit var root: FrameLayout
    private lateinit var home: LinearLayout
    private lateinit var drawer: LinearLayout
    private lateinit var grid: GridView
    private lateinit var search: EditText
    private lateinit var dockRow: LinearLayout
    private lateinit var gestures: GestureDetector
    private val appAdapter = AppAdapter()
    private var allApps: List<AppItem> = emptyList()
    private var accent = 0

    private fun dp(v: Int) = Neon.dp(this, v)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        accent = Prefs.accent(this)
        setupWindow()

        root = FrameLayout(this).apply { background = Neon.background() }
        home = buildHome()
        drawer = buildDrawer()
        root.addView(home, FrameLayout.LayoutParams(-1, -1))
        root.addView(drawer, FrameLayout.LayoutParams(-1, -1))
        root.setOnLongClickListener {
            startActivity(Intent(this, SettingsActivity::class.java)); true
        }
        root.setOnApplyWindowInsetsListener { _, insets ->
            @Suppress("DEPRECATION") val top = insets.systemWindowInsetTop
            @Suppress("DEPRECATION") val bottom = insets.systemWindowInsetBottom
            home.setPadding(0, top, 0, bottom)
            drawer.setPadding(dp(16), top + dp(12), dp(16), bottom)
            insets
        }
        setContentView(root)

        gestures = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
                if (e1 == null) return false
                val dy = e2.y - e1.y
                val dx = e2.x - e1.x
                if (abs(dy) < abs(dx) || abs(dy) < dp(60)) return false
                if (drawer.visibility != View.VISIBLE) {
                    if (dy < 0) openDrawer() else expandNotifications()
                    return true
                }
                if (dy > 0 && !grid.canScrollVertically(-1)) {
                    closeDrawer(); return true
                }
                return false
            }
        })
    }

    private fun setupWindow() {
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
    }

    // ---------- Ana ekran ----------
    private fun buildHome(): LinearLayout {
        val h = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        val clock = TextClock(this).apply {
            format24Hour = "HH:mm"; format12Hour = "HH:mm"
            textSize = 78f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-thin", Typeface.NORMAL)
            Neon.glow(this, accent, 30f)
            setOnClickListener { AppRepo.start(context, Intent(AlarmClock.ACTION_SHOW_ALARMS)) }
        }
        val date = TextClock(this).apply {
            format24Hour = "d MMMM, EEEE"; format12Hour = "d MMMM, EEEE"
            textSize = 16f
            letterSpacing = 0.08f
            setTextColor(Neon.withAlpha(accent, 230))
            setOnClickListener {
                AppRepo.start(context, Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR))
            }
        }
        h.addView(clock, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(56) })
        h.addView(date)
        h.addView(View(this), LinearLayout.LayoutParams(-1, 0, 1f))

        val hint = TextView(this).apply {
            text = "︿\nuygulamalar"
            gravity = Gravity.CENTER
            textSize = 11f
            letterSpacing = 0.2f
            setTextColor(Neon.withAlpha(accent, 150))
            setPadding(dp(24), dp(6), dp(24), dp(10))
            setOnClickListener { openDrawer() }
        }
        h.addView(hint)

        dockRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = Neon.card(context, accent, 28)
            setPadding(dp(8), dp(6), dp(8), dp(6))
        }
        h.addView(dockRow, LinearLayout.LayoutParams(-1, -2).apply {
            leftMargin = dp(18); rightMargin = dp(18); bottomMargin = dp(22)
        })
        return h
    }

    private fun renderDock() {
        dockRow.removeAllViews()
        val map = allApps.associateBy { it.key }
        val items = Prefs.dock(this).mapNotNull { map[it] }
        if (items.isEmpty()) {
            dockRow.addView(TextView(this).apply {
                text = "Bir uygulamaya uzun bas → Dock'a ekle"
                setTextColor(0x99FFFFFF.toInt())
                textSize = 13f
                gravity = Gravity.CENTER
                setPadding(0, dp(16), 0, dp(16))
            }, LinearLayout.LayoutParams(-1, -2))
            return
        }
        items.forEach { app ->
            val iv = ImageView(this).apply {
                setImageDrawable(app.icon)
                setPadding(dp(9), dp(9), dp(9), dp(9))
                setOnClickListener { AppRepo.launch(context, app.component) }
                setOnLongClickListener { showAppMenu(it, app); true }
            }
            dockRow.addView(iv, LinearLayout.LayoutParams(0, dp(66), 1f))
        }
    }

    // ---------- Uygulama çekmecesi ----------
    private fun buildDrawer(): LinearLayout {
        val d = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            isClickable = true
            setBackgroundColor(0xF2060610.toInt())
        }
        search = EditText(this).apply {
            hint = "Uygulama ara…"
            setHintTextColor(0x66FFFFFF)
            setTextColor(Color.WHITE)
            textSize = 16f
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_GO
            background = Neon.card(context, accent, 24)
            setPadding(dp(20), dp(13), dp(20), dp(13))
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) = filter(s?.toString() ?: "")
            })
            setOnEditorActionListener { _, _, _ ->
                appAdapter.items.firstOrNull()?.let { launchApp(it) }
                true
            }
        }
        d.addView(search, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(16) })

        grid = GridView(this).apply {
            numColumns = 4
            verticalSpacing = dp(20)
            selector = ColorDrawable(Color.TRANSPARENT)
            isVerticalScrollBarEnabled = false
            clipToPadding = false
            setPadding(0, 0, 0, dp(24))
            adapter = appAdapter
            setOnItemClickListener { _, _, pos, _ -> launchApp(appAdapter.items[pos]) }
            setOnItemLongClickListener { _, v, pos, _ -> showAppMenu(v, appAdapter.items[pos]); true }
        }
        d.addView(grid, LinearLayout.LayoutParams(-1, 0, 1f))
        return d
    }

    private fun openDrawer() {
        if (drawer.visibility == View.VISIBLE) return
        drawer.visibility = View.VISIBLE
        drawer.alpha = 0f
        drawer.translationY = root.height * 0.25f
        drawer.animate().alpha(1f).translationY(0f).setDuration(220)
            .setInterpolator(DecelerateInterpolator()).start()
    }

    private fun closeDrawer() {
        if (drawer.visibility != View.VISIBLE) return
        hideKeyboard()
        drawer.animate().alpha(0f).translationY(root.height * 0.25f).setDuration(170).withEndAction {
            drawer.visibility = View.GONE
            search.setText("")
            grid.setSelection(0)
        }.start()
    }

    private fun launchApp(app: AppItem) {
        AppRepo.launch(this, app.component)
        closeDrawer()
    }

    private fun filter(q: String) {
        val t = q.trim().lowercase(Neon.TR)
        appAdapter.items = if (t.isEmpty()) allApps else allApps.filter { it.label.lowercase(Neon.TR).contains(t) }
        appAdapter.notifyDataSetChanged()
    }

    private fun showAppMenu(anchor: View, app: AppItem) {
        val inDock = Prefs.dock(this).contains(app.key)
        val pm = PopupMenu(this, anchor)
        pm.menu.add(0, 1, 0, if (inDock) "Dock'tan çıkar" else "Dock'a ekle")
        pm.menu.add(0, 2, 1, "Uygulama bilgisi")
        pm.menu.add(0, 3, 2, "Kaldır")
        pm.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> toggleDock(app)
                2 -> AppRepo.openInfo(this, app.component.packageName)
                3 -> AppRepo.uninstall(this, app.component.packageName)
            }
            true
        }
        pm.show()
    }

    private fun toggleDock(app: AppItem) {
        val l = Prefs.dock(this)
        if (!l.remove(app.key)) {
            if (l.size >= 5) {
                Toast.makeText(this, "Dock en fazla 5 uygulama alır", Toast.LENGTH_SHORT).show(); return
            }
            l.add(app.key)
        }
        Prefs.setDock(this, l)
        renderDock()
    }

    private fun loadApps() {
        Thread {
            val apps = AppRepo.load(this)
            runOnUiThread {
                allApps = apps
                filter(search.text.toString())
                renderDock()
            }
        }.start()
    }

    private fun expandNotifications() {
        try {
            val sbs = getSystemService("statusbar") ?: return
            sbs.javaClass.getMethod("expandNotificationsPanel").invoke(sbs)
        } catch (e: Exception) {
        }
    }

    private fun hideKeyboard() {
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager)
            .hideSoftInputFromWindow(search.windowToken, 0)
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        gestures.onTouchEvent(ev)
        return super.dispatchTouchEvent(ev)
    }

    override fun onResume() {
        super.onResume()
        if (Prefs.accent(this) != accent) { recreate(); return }
        loadApps()
        EdgePanelService.startIfEnabled(this)
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        closeDrawer()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (drawer.visibility == View.VISIBLE) closeDrawer()
    }

    inner class AppAdapter : BaseAdapter() {
        var items: List<AppItem> = emptyList()
        override fun getCount() = items.size
        override fun getItem(p: Int): Any = items[p]
        override fun getItemId(p: Int) = p.toLong()
        override fun getView(p: Int, convert: View?, parent: ViewGroup?): View {
            val cell = (convert as? LinearLayout) ?: LinearLayout(this@LauncherActivity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                addView(ImageView(context), LinearLayout.LayoutParams(dp(54), dp(54)))
                addView(TextView(context).apply {
                    setTextColor(0xDDFFFFFF.toInt())
                    textSize = 11.5f
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    gravity = Gravity.CENTER
                }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
            }
            val app = items[p]
            (cell.getChildAt(0) as ImageView).setImageDrawable(app.icon)
            (cell.getChildAt(1) as TextView).text = app.label
            return cell
        }
    }
}
