package com.example.launcherios

import android.annotation.SuppressLint
import android.app.ActivityOptions
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.viewpager2.widget.ViewPager2
import com.example.launcherios.databinding.ActivityMainBinding
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class MainActivity : AppCompatActivity() {

    private lateinit var b: ActivityMainBinding

    private val io = Executors.newSingleThreadExecutor()
    private val iconCache = HashMap<String, Bitmap>()

    private var allApps: List<AppInfo> = emptyList()
    private var dockApps: List<AppInfo> = emptyList()
    private var gridApps: List<AppInfo> = emptyList()

    private var statusH = 0
    private var topInset = 0
    private var bottomInset = 0
    private var dotsMargin = 0
    private var lastBlur = -1

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) = updateBattery(i)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }

        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)

        // Status bar asli disembunyikan; diganti status bar kustom di layout.
        WindowCompat.getInsetsController(window, b.root).apply {
            hide(WindowInsetsCompat.Type.statusBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        ViewCompat.setOnApplyWindowInsetsListener(b.root) { _, insets ->
            val top = max(
                insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.statusBars()).top,
                insets.getInsets(WindowInsetsCompat.Type.displayCutout()).top
            )
            val bottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            if (top != topInset || bottom != bottomInset || statusH == 0) {
                topInset = top
                bottomInset = bottom
                applyInsets()
            }
            insets
        }

        b.pager.offscreenPageLimit = 1
        b.pager.setPageTransformer { page, pos ->
            val a = abs(pos)
            page.alpha = 1f - a * 0.5f
            val s = 1f - a * 0.06f
            page.scaleX = s
            page.scaleY = s
        }
        b.pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) = updateDots(position)
        })

        b.controlCenter.onProgressChanged = { setBlur(it) }
        setupStatusBarGestures()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (b.controlCenter.isShowing) b.controlCenter.close()
                else if (b.pager.currentItem != 0) b.pager.currentItem = 0
            }
        })

        askToBeDefaultHome()
    }

    override fun onStart() {
        super.onStart()
        val sticky = ContextCompat.registerReceiver(
            this, batteryReceiver,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            ContextCompat.RECEIVER_EXPORTED
        )
        sticky?.let { updateBattery(it) }
    }

    override fun onStop() {
        super.onStop()
        unregisterReceiver(batteryReceiver)
        b.controlCenter.dragTo(0f)
    }

    override fun onResume() {
        super.onResume()
        loadApps()
        playEntryAnimation()
    }

    /** Tombol Home saat sudah di launcher: tutup Control Center dan kembali ke halaman pertama. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_MAIN) {
            if (b.controlCenter.isShowing) b.controlCenter.close()
            else b.pager.setCurrentItem(0, true)
        }
    }

    // ------------------------------------------------------------ tata letak

    private fun applyInsets() {
        statusH = if (topInset > 0) topInset else dp(40)

        b.statusBar.layoutParams.height = statusH
        b.statusBar.requestLayout()

        val dockMargin = bottomInset + dp(10)
        (b.dock.layoutParams as FrameLayout.LayoutParams).bottomMargin = dockMargin
        b.dock.requestLayout()

        dotsMargin = dockMargin + dp(84) + dp(12)
        (b.dots.layoutParams as FrameLayout.LayoutParams).bottomMargin = dotsMargin
        b.dots.requestLayout()

        b.controlCenter.setTopInset(statusH)
        renderHome()
    }

    private fun renderHome() {
        if (statusH == 0) return

        val topPad = statusH + dp(8)
        val reserved = dotsMargin + dp(28)
        val avail = resources.displayMetrics.heightPixels - topPad - reserved
        val rows = (avail / dp(102)).coerceIn(3, 6)
        val perPage = 4 * rows

        val pages = gridApps.chunked(perPage).ifEmpty { listOf(emptyList()) }
        val current = b.pager.currentItem

        b.pager.adapter = PageAdapter(pages, topPad, ::launchApp, ::showMenu)
        b.pager.setCurrentItem(min(current, pages.size - 1), false)

        buildDots(pages.size)
        buildDock()
    }

    // ---------------------------------------------------------- daftar aplikasi

    private fun loadApps() {
        io.execute {
            val pm = packageManager
            val iconPx = dp(60)
            val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)

            val infos = pm.queryIntentActivities(query, 0)
                .filter { it.activityInfo.packageName != packageName }
                .distinctBy { it.activityInfo.packageName }
                .map { ri ->
                    val pkg = ri.activityInfo.packageName
                    val cached = synchronized(iconCache) { iconCache[pkg] }
                    val bmp = cached ?: IconRenderer.render(ri.loadIcon(pm), iconPx).also {
                        synchronized(iconCache) { iconCache[pkg] = it }
                    }
                    AppInfo(ri.loadLabel(pm).toString(), pkg, bmp)
                }
                .sortedBy { it.label.lowercase() }

            runOnUiThread {
                val samePackages = infos.map { it.packageName } == allApps.map { it.packageName }
                allApps = infos
                pickDock()
                if (!samePackages || b.pager.adapter == null) renderHome()
            }
        }
    }

    /** Dock berisi aplikasi bawaan: telepon, pesan, browser, kamera. */
    private fun pickDock() {
        val wanted = listOfNotNull(
            resolvePackage(Intent(Intent.ACTION_DIAL)),
            resolvePackage(
                Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MESSAGING)
            ),
            resolvePackage(
                Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_BROWSER)
            ),
            resolvePackage(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
        ).distinct()

        val dock = wanted.mapNotNull { pkg -> allApps.firstOrNull { it.packageName == pkg } }
            .toMutableList()
        for (app in allApps) {
            if (dock.size >= 4) break
            if (dock.none { it.packageName == app.packageName }) dock.add(app)
        }
        dockApps = dock
        gridApps = allApps.filter { a -> dock.none { it.packageName == a.packageName } }
    }

    private fun resolvePackage(intent: Intent): String? {
        val ri = packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            ?: return null
        val pkg = ri.activityInfo.packageName
        return if (pkg == "android") null else pkg
    }

    // --------------------------------------------------------------- dock & dots

    private fun buildDock() {
        b.dock.removeAllViews()
        val size = dp(60)
        dockApps.forEach { app ->
            val slot = FrameLayout(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, size, 1f)
            }
            val icon = ImageView(this).apply {
                setImageBitmap(app.icon)
                contentDescription = app.label
                layoutParams = FrameLayout.LayoutParams(size, size, Gravity.CENTER)
                scaleType = ImageView.ScaleType.FIT_CENTER
                IosStyle.pressEffect(this)
                setOnClickListener { launchApp(app, this) }
                setOnLongClickListener {
                    showMenu(app, this)
                    true
                }
            }
            slot.addView(icon)
            b.dock.addView(slot)
        }
        b.dock.visibility = if (dockApps.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun buildDots(count: Int) {
        b.dots.removeAllViews()
        repeat(count) {
            val dot = View(this).apply {
                background = ContextCompat.getDrawable(context, R.drawable.dot)
                layoutParams = LinearLayout.LayoutParams(dp(7), dp(7)).apply {
                    marginStart = dp(4)
                    marginEnd = dp(4)
                }
                alpha = 0.4f
            }
            b.dots.addView(dot)
        }
        b.dots.visibility = if (count <= 1) View.INVISIBLE else View.VISIBLE
        updateDots(b.pager.currentItem)
    }

    private fun updateDots(selected: Int) {
        for (i in 0 until b.dots.childCount) {
            b.dots.getChildAt(i).animate()
                .alpha(if (i == selected) 1f else 0.4f)
                .scaleX(if (i == selected) 1.15f else 1f)
                .scaleY(if (i == selected) 1.15f else 1f)
                .setDuration(150).start()
        }
    }

    // ------------------------------------------------------------------ aksi

    private fun launchApp(app: AppInfo, anchor: View?) {
        val intent = packageManager.getLaunchIntentForPackage(app.packageName) ?: return
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val options = anchor?.let {
            ActivityOptions.makeScaleUpAnimation(it, 0, 0, it.width, it.height).toBundle()
        }
        startActivity(intent, options)
    }

    private fun showMenu(app: AppInfo, anchor: View) {
        PopupMenu(this, anchor).apply {
            menu.add(0, 1, 0, "Info Aplikasi")
            menu.add(0, 2, 1, "Hapus Aplikasi")
            setOnMenuItemClickListener { item ->
                val uri = Uri.fromParts("package", app.packageName, null)
                when (item.itemId) {
                    1 -> startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri))
                    2 -> startActivity(Intent(Intent.ACTION_DELETE, uri))
                }
                true
            }
        }.show()
    }

    private fun askToBeDefaultHome() {
        val prefs = getSharedPreferences("launcher", MODE_PRIVATE)
        if (isDefaultHome() || prefs.getBoolean("asked", false)) return
        prefs.edit().putBoolean("asked", true).apply()

        AlertDialog.Builder(this)
            .setTitle("Jadikan layar utama?")
            .setMessage("Pilih Launcher iOS sebagai aplikasi layar utama default agar tombol Home membuka tampilan ini.")
            .setPositiveButton("Buka Pengaturan") { _, _ ->
                try {
                    startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
                } catch (e: Exception) {
                    startActivity(Intent(Settings.ACTION_SETTINGS))
                }
            }
            .setNegativeButton("Nanti", null)
            .show()
    }

    private fun isDefaultHome(): Boolean {
        val ri = packageManager.resolveActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
            PackageManager.MATCH_DEFAULT_ONLY
        )
        return ri?.activityInfo?.packageName == packageName
    }

    // ----------------------------------------------------- status bar & gestur

    private fun updateBattery(i: Intent) {
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        b.battery.level = if (level < 0 || scale <= 0) 100 else level * 100 / scale
        b.battery.charging = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
    }

    /**
     * Sisi kanan status bar: tarik ke bawah untuk Control Center (mengikuti jari, dilepas dengan pegas).
     * Sisi kiri: tarik ke bawah untuk panel notifikasi.
     */
    @SuppressLint("ClickableViewAccessibility")
    private fun setupStatusBarGestures() {
        var downY = 0f
        var startProgress = 0f
        var rightSide = true
        var tracker: VelocityTracker? = null
        val travel = dp(380).toFloat()

        b.statusBar.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downY = e.rawY
                    startProgress = b.controlCenter.progress
                    rightSide = e.rawX > v.width / 2f || b.controlCenter.isShowing
                    tracker = VelocityTracker.obtain().also { it.addMovement(e) }
                }
                MotionEvent.ACTION_MOVE -> {
                    tracker?.addMovement(e)
                    if (rightSide) {
                        b.controlCenter.dragTo(startProgress + (e.rawY - downY) / travel)
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    tracker?.addMovement(e)
                    tracker?.computeCurrentVelocity(1000)
                    val vy = tracker?.yVelocity ?: 0f
                    val dy = e.rawY - downY
                    if (rightSide) {
                        val open = when {
                            vy > 1000f -> true
                            vy < -1000f -> false
                            else -> b.controlCenter.progress > 0.5f
                        }
                        b.controlCenter.animateTo(open)
                    } else if (dy > dp(30) || vy > 900f) {
                        expandNotifications()
                    }
                    tracker?.recycle()
                    tracker = null
                }
            }
            true
        }
    }

    private fun expandNotifications() {
        try {
            val sb = getSystemService("statusbar") ?: throw IllegalStateException()
            sb.javaClass.getMethod("expandNotificationsPanel").invoke(sb)
        } catch (e: Exception) {
            WindowCompat.getInsetsController(window, b.root).show(WindowInsetsCompat.Type.statusBars())
        }
    }

    /** Blur latar belakang saat Control Center terbuka (Android 12+). */
    private fun setBlur(p: Float) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val radius = (p * 50).toInt()
        if (radius == lastBlur) return
        lastBlur = radius
        val attrs = window.attributes
        if (radius > 0) {
            attrs.flags = attrs.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
            attrs.blurBehindRadius = radius
        } else {
            attrs.flags = attrs.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
            attrs.blurBehindRadius = 0
        }
        window.attributes = attrs
    }

    /** Ikon "zoom masuk" saat kembali ke layar utama. */
    private fun playEntryAnimation() {
        listOf(b.pager, b.dock, b.dots).forEach { v ->
            v.animate().cancel()
            v.alpha = 0f
            v.scaleX = 1.12f
            v.scaleY = 1.12f
            v.animate().alpha(1f).scaleX(1f).scaleY(1f)
                .setDuration(320)
                .setInterpolator(DecelerateInterpolator(2f))
                .start()
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
