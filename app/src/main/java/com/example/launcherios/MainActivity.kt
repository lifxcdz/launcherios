package com.example.launcherios

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.GridLayoutManager
import com.example.launcherios.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var adapter: AppAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Beri ruang untuk status bar dan navigation bar.
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.appGrid.setPadding(
                binding.appGrid.paddingLeft,
                bars.top + dp(16),
                binding.appGrid.paddingRight,
                bars.bottom + dp(140)
            )
            (binding.dock.layoutParams as ViewGroup.MarginLayoutParams).bottomMargin =
                bars.bottom + dp(12)
            insets
        }

        adapter = AppAdapter(emptyList(), ::launchApp, ::openAppInfo)
        binding.appGrid.layoutManager = GridLayoutManager(this, GRID_COLUMNS)
        binding.appGrid.adapter = adapter
    }

    override fun onResume() {
        super.onResume()
        loadApps()
    }

    /** Tombol Home saat sudah di launcher: kembali ke atas. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_MAIN) {
            binding.appGrid.scrollToPosition(0)
        }
    }

    /** Launcher tidak boleh tertutup oleh tombol Back. */
    @Suppress("OVERRIDE_DEPRECATION")
    override fun onBackPressed() {
        // sengaja kosong
    }

    private fun loadApps() {
        val pm = packageManager
        val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)

        val apps = pm.queryIntentActivities(query, 0)
            .filter { it.activityInfo.packageName != packageName }
            .map {
                AppInfo(
                    label = it.loadLabel(pm).toString(),
                    packageName = it.activityInfo.packageName,
                    icon = it.loadIcon(pm)
                )
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }

        val dockApps = apps.take(DOCK_SIZE)
        val gridApps = apps.drop(DOCK_SIZE)

        adapter.submit(gridApps)
        buildDock(dockApps)
    }

    private fun buildDock(dockApps: List<AppInfo>) {
        binding.dock.removeAllViews()
        val size = dp(60)
        dockApps.forEach { app ->
            val icon = ImageView(this).apply {
                setImageDrawable(app.icon)
                contentDescription = app.label
                layoutParams = LinearLayout.LayoutParams(0, size, 1f).apply {
                    marginStart = dp(6)
                    marginEnd = dp(6)
                }
                scaleType = ImageView.ScaleType.FIT_CENTER
                setOnClickListener { launchApp(app) }
                setOnLongClickListener {
                    openAppInfo(app)
                    true
                }
            }
            IosStyle.roundIcon(icon)
            IosStyle.pressEffect(icon)
            binding.dock.addView(icon)
        }
        binding.dock.visibility = if (dockApps.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun launchApp(app: AppInfo) {
        packageManager.getLaunchIntentForPackage(app.packageName)?.let { intent ->
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
        }
    }

    /** Tekan lama membuka halaman info aplikasi (untuk copot, dll.). */
    private fun openAppInfo(app: AppInfo) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", app.packageName, null)
        }
        startActivity(intent)
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val GRID_COLUMNS = 4
        private const val DOCK_SIZE = 4
    }
}
