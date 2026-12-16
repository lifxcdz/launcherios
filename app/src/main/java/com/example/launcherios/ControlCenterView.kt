package com.example.launcherios

import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.util.AttributeSet
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.FloatPropertyCompat
import androidx.dynamicanimation.animation.SpringAnimation
import kotlin.math.roundToInt

/**
 * Control Center ala iOS. progress 0 = tertutup, 1 = terbuka.
 * Bisa ditarik interaktif dari status bar (dragTo) lalu dilepas dengan animasi pegas (animateTo).
 */
class ControlCenterView @JvmOverloads constructor(
    ctx: Context,
    attrs: AttributeSet? = null
) : FrameLayout(ctx, attrs) {

    var onProgressChanged: ((Float) -> Unit)? = null

    var progress: Float = 0f
        set(value) {
            val was = field
            field = value.coerceIn(0f, 1f)
            if (was <= 0f && field > 0f) refreshStates()
            applyProgress()
        }

    val isShowing: Boolean get() = progress > 0.05f

    private val d = resources.displayMetrics.density
    private fun dp(v: Int) = (v * d).toInt()

    private val gap = dp(12)
    private val contentW = minOf(resources.displayMetrics.widthPixels - dp(48), dp(380))
    private val u = (contentW - 3 * gap) / 4
    private val contentH = 5 * u + 4 * gap
    private val content = FrameLayout(ctx)

    private lateinit var airplane: ControlTile
    private lateinit var cellular: ControlTile
    private lateinit var wifi: ControlTile
    private lateinit var bluetooth: ControlTile
    private lateinit var flash: ControlTile
    private lateinit var brightness: RoundSlider
    private lateinit var volume: RoundSlider

    private val audio = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val camMgr = ctx.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    private var torchOn = false
    private var askedWriteSettings = false
    private var downY = 0f

    private val torchId: String? = try {
        camMgr.cameraIdList.firstOrNull { id ->
            val c = camMgr.getCameraCharacteristics(id)
            c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                c.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
        }
    } catch (e: Exception) {
        null
    }

    private val anim = SpringAnimation(this, PROGRESS, 0f).apply {
        spring.setDampingRatio(0.85f).setStiffness(320f)
        setMinimumVisibleChange(DynamicAnimation.MIN_VISIBLE_CHANGE_SCALE)
    }

    init {
        isClickable = true
        visibility = GONE
        content.pivotX = contentW / 2f
        content.pivotY = 0f
        addView(
            content,
            LayoutParams(contentW, contentH, Gravity.TOP or Gravity.CENTER_HORIZONTAL)
                .apply { topMargin = dp(52) }
        )
        build()
        registerTorch()
        setOnClickListener { close() }
        applyProgress()
    }

    // ------------------------------------------------------------------ API

    fun setTopInset(px: Int) {
        (content.layoutParams as LayoutParams).topMargin = px + dp(12)
        content.requestLayout()
    }

    fun dragTo(p: Float) {
        anim.cancel()
        progress = p
    }

    fun animateTo(open: Boolean) {
        if (open && visibility != VISIBLE) visibility = VISIBLE
        anim.animateToFinalPosition(if (open) 1f else 0f)
        if (!open) askedWriteSettings = false
    }

    fun close() = animateTo(false)

    fun refreshStates() {
        val airOn = Settings.Global.getInt(
            context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0
        ) == 1
        airplane.active = airOn
        cellular.active = !airOn
        wifi.active = try {
            (context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager)
                .isWifiEnabled
        } catch (e: Exception) {
            false
        }
        bluetooth.active = try {
            context.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true
        } catch (e: Exception) {
            false
        }

        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        volume.progress = audio.getStreamVolume(AudioManager.STREAM_MUSIC) / max.toFloat()

        brightness.progress = try {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f
        } catch (e: Settings.SettingNotFoundException) {
            0.5f
        }
    }

    // ------------------------------------------------------------- tampilan

    private fun applyProgress() {
        val p = progress
        visibility = if (p <= 0f) GONE else VISIBLE
        setBackgroundColor(Color.argb((p * 90).toInt(), 0, 0, 0))
        content.alpha = p
        val s = 0.86f + 0.14f * p
        content.scaleX = s
        content.scaleY = s
        content.translationY = -(1f - p) * dp(40)
        onProgressChanged?.invoke(p)
    }

    private fun roundBg(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius.toFloat()
    }

    private fun addAbs(v: View, l: Int, t: Int, w: Int, h: Int) {
        content.addView(v, LayoutParams(w, h).apply {
            leftMargin = l
            topMargin = t
        })
    }

    private fun placeCells(v: View, col: Int, row: Int, cs: Int, rs: Int) {
        val w = cs * u + (cs - 1) * gap
        val h = rs * u + (rs - 1) * gap
        addAbs(v, col * (u + gap), row * (u + gap), w, h)
    }

    private fun tile(res: Int, shp: ControlTile.Shape = ControlTile.Shape.ROUND): ControlTile =
        ControlTile(context).apply {
            this.shape = shp
            setIconRes(res)
        }

    private fun go(intent: Intent) {
        try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            close()
        } catch (e: Exception) {
            Toast.makeText(context, "Tidak tersedia di HP ini", Toast.LENGTH_SHORT).show()
        }
    }

    private fun build() {
        // ---- Blok konektivitas 2x2
        val block = View(context).apply { background = roundBg(ControlTile.INACTIVE, dp(28)) }
        placeCells(block, 0, 0, 2, 2)

        val blockSize = 2 * u + gap
        val cd = (u * 0.84f).toInt()
        fun circle(t: ControlTile, cx: Int, cy: Int) = addAbs(t, cx - cd / 2, cy - cd / 2, cd, cd)

        airplane = tile(R.drawable.ic_airplane, ControlTile.Shape.CIRCLE).apply {
            activeColor = Color.parseColor("#FF9F0A")
            activeIconColor = Color.WHITE
            onClick = { go(Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS)) }
        }
        cellular = tile(R.drawable.ic_cellular, ControlTile.Shape.CIRCLE).apply {
            activeColor = Color.parseColor("#30D158")
            activeIconColor = Color.WHITE
            onClick = { go(Intent(Settings.ACTION_WIRELESS_SETTINGS)) }
        }
        wifi = tile(R.drawable.ic_wifi, ControlTile.Shape.CIRCLE).apply {
            activeColor = Color.parseColor("#0A84FF")
            activeIconColor = Color.WHITE
            onClick = {
                go(
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
                        Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
                    else Intent(Settings.ACTION_WIFI_SETTINGS)
                )
            }
        }
        bluetooth = tile(R.drawable.ic_bluetooth, ControlTile.Shape.CIRCLE).apply {
            activeColor = Color.parseColor("#0A84FF")
            activeIconColor = Color.WHITE
            onClick = { go(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
        }
        circle(airplane, blockSize / 4, blockSize / 4)
        circle(cellular, blockSize * 3 / 4, blockSize / 4)
        circle(wifi, blockSize / 4, blockSize * 3 / 4)
        circle(bluetooth, blockSize * 3 / 4, blockSize * 3 / 4)

        // ---- Kartu media
        val media = ControlTile(context).apply {
            label = "Tidak Diputar"
            isClickable = false
        }
        placeCells(media, 2, 0, 2, 2)

        // ---- Baris 3: layar cast + alarm
        val cast = tile(R.drawable.ic_cast).apply {
            onClick = { go(Intent(Settings.ACTION_CAST_SETTINGS)) }
        }
        placeCells(cast, 0, 2, 1, 1)
        val alarm = tile(R.drawable.ic_clock).apply {
            onClick = { go(Intent(AlarmClock.ACTION_SHOW_ALARMS)) }
        }
        placeCells(alarm, 1, 2, 1, 1)

        // ---- Fokus (pil lebar)
        val focus = tile(R.drawable.ic_moon).apply {
            label = "Fokus"
            onClick = { go(Intent(Settings.ACTION_SOUND_SETTINGS)) }
        }
        placeCells(focus, 0, 3, 2, 1)

        // ---- Slider kecerahan & volume
        brightness = RoundSlider(context).apply {
            icon = ContextCompat.getDrawable(context, R.drawable.ic_sun)?.mutate()
            onChange = { setBrightness(it) }
        }
        placeCells(brightness, 2, 2, 1, 2)

        volume = RoundSlider(context).apply {
            icon = ContextCompat.getDrawable(context, R.drawable.ic_volume)?.mutate()
            onChange = {
                val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, (it * max).roundToInt(), 0)
            }
        }
        placeCells(volume, 3, 2, 1, 2)

        // ---- Baris bawah: senter, timer, kalkulator, kamera
        flash = tile(R.drawable.ic_flashlight).apply { onClick = { toggleTorch() } }
        placeCells(flash, 0, 4, 1, 1)

        val timer = tile(R.drawable.ic_timer).apply {
            onClick = { go(Intent(AlarmClock.ACTION_SHOW_TIMERS)) }
        }
        placeCells(timer, 1, 4, 1, 1)

        val calc = tile(R.drawable.ic_calculator).apply {
            onClick = {
                go(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR))
            }
        }
        placeCells(calc, 2, 4, 1, 1)

        val camera = tile(R.drawable.ic_camera).apply {
            onClick = { go(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) }
        }
        placeCells(camera, 3, 4, 1, 1)
    }

    // --------------------------------------------------------------- aksi

    private fun setBrightness(p: Float) {
        if (!Settings.System.canWrite(context)) {
            if (!askedWriteSettings) {
                askedWriteSettings = true
                Toast.makeText(
                    context, "Izinkan \"Ubah pengaturan sistem\" untuk mengatur kecerahan",
                    Toast.LENGTH_LONG
                ).show()
                go(
                    Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS)
                        .setData(Uri.parse("package:${context.packageName}"))
                )
            }
            return
        }
        val cr = context.contentResolver
        Settings.System.putInt(
            cr, Settings.System.SCREEN_BRIGHTNESS_MODE,
            Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
        )
        Settings.System.putInt(
            cr, Settings.System.SCREEN_BRIGHTNESS, (p * 255).roundToInt().coerceIn(1, 255)
        )
    }

    private fun toggleTorch() {
        val id = torchId ?: run {
            Toast.makeText(context, "Senter tidak tersedia", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            camMgr.setTorchMode(id, !torchOn)
        } catch (e: Exception) {
            Toast.makeText(context, "Senter sedang dipakai aplikasi lain", Toast.LENGTH_SHORT).show()
        }
    }

    private fun registerTorch() {
        try {
            camMgr.registerTorchCallback(object : CameraManager.TorchCallback() {
                override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                    if (cameraId == torchId) {
                        torchOn = enabled
                        flash.active = enabled
                    }
                }
            }, Handler(Looper.getMainLooper()))
        } catch (e: Exception) {
            // abaikan
        }
    }

    // ------------------------------------------------------------- sentuhan

    /** Geser ke atas di area kosong untuk menutup. */
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> downY = e.rawY
            MotionEvent.ACTION_UP -> if (downY - e.rawY > dp(60)) {
                close()
                return true
            }
        }
        return super.onTouchEvent(e)
    }

    companion object {
        private val PROGRESS = object : FloatPropertyCompat<ControlCenterView>("progress") {
            override fun getValue(o: ControlCenterView): Float = o.progress
            override fun setValue(o: ControlCenterView, value: Float) {
                o.progress = value
            }
        }
    }
}
