// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.core.ps3

import android.app.Activity
import android.app.LocaleManager
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.hardware.input.InputManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.opengl.GLSurfaceView
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.StatFs
import android.util.Log
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Surface
import android.view.SurfaceHolder
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowInsets
import android.view.Gravity
import android.view.WindowManager
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import com.sbro.emucorec.BuildConfig
import com.sbro.emucorec.MainActivity
import com.sbro.emucorec.R
import com.sbro.emucorec.core.EmulatorStorage
import com.sbro.emucorec.core.FirmwareState
import com.sbro.emucorec.core.MobileSocNameMapper
import com.sbro.emucorec.core.Ps3LaunchBridge
import com.sbro.emucorec.core.SaveStateRepository
import com.sbro.emucorec.core.formatSaveStateSize
import com.sbro.emucorec.core.formatSaveStateTimestamp
import com.sbro.emucorec.data.AppLanguage
import com.sbro.emucorec.data.AppPreferences
import com.sbro.emucorec.data.InstalledGameRepository
import com.sbro.emucorec.data.InstalledPs3Game
import com.sbro.emucorec.data.Ps3TrophyGrade
import com.sbro.emucorec.data.SaveDataRepository
import com.sbro.emucorec.data.TrophyRepository
import com.sbro.emucorec.nativeui.Ps3FirmwarePack
import com.sbro.emucorec.nativeui.Ps3FontFallback
import com.sbro.emucorec.nativeui.Ps3XmbAudio
import com.sbro.emucorec.nativeui.Ps3XmbHost
import com.sbro.emucorec.nativeui.Ps3XmbNative
import com.sbro.emucorec.ui.common.ImmersiveMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs

/**
 * Isolated native C++ PS3 XMB interface (:native_shell process).
 * Never loads libemucorec-core.so; browsing uses minimal RAM and survives Emulator sessions.
 */
class Ps3NativeShellHostActivity : Activity(), Ps3NativeLibraryMode.ReturnTarget {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var glView: GLSurfaceView
    private lateinit var loadingOverlay: View
    private lateinit var loadingLabel: TextView
    private lateinit var audio: Ps3XmbAudio
    private lateinit var xmbPrefs: android.content.SharedPreferences
    private var bgmJob: Job? = null

    @Volatile private var packDir: File? = null
    @Volatile private var glReady = false
    @Volatile private var games: List<InstalledPs3Game> = emptyList()
    @Volatile private var saveDataIds: List<String> = emptyList()
    @Volatile private var saveStateRefs: List<Pair<String, Int>> = emptyList()
    private var returnedFromGame = false
    private var launchedGame = false
    private var coldbootPlayed = false
    private var backCallback: OnBackInvokedCallback? = null
    private val gameMetaCache = ConcurrentHashMap<String, Triple<Long, String, String>>()

    private val inputListener = object : InputManager.InputDeviceListener {
        override fun onInputDeviceAdded(deviceId: Int) = syncTouchMode()
        override fun onInputDeviceRemoved(deviceId: Int) = syncTouchMode()
        override fun onInputDeviceChanged(deviceId: Int) = syncTouchMode()
    }

    private val statusReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            pushStatus()
        }
    }

    override fun attachBaseContext(base: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            super.attachBaseContext(base)
            return
        }
        val lang = runCatching { AppPreferences(base).appLanguage }.getOrNull()
        val tag = lang?.takeIf { it != AppLanguage.SYSTEM }?.languageTag
        if (tag.isNullOrEmpty()) {
            super.attachBaseContext(base)
            return
        }
        val locale = Locale.forLanguageTag(tag)
        Locale.setDefault(locale)
        val cfg = Configuration(base.resources.configuration).apply { setLocale(locale) }
        super.attachBaseContext(base.createConfigurationContext(cfg))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        ImmersiveMode.apply(window)

        xmbPrefs = getSharedPreferences("emucorec_ps3_xmb", MODE_PRIVATE)
        returnedFromGame = intent?.getBooleanExtra(Ps3NativeLibraryMode.EXTRA_RETURNED_FROM_GAME, false) == true
        coldbootPlayed = savedInstanceState?.getBoolean("coldboot_played", false) == true
        audio = Ps3XmbAudio(this)

        if (!Ps3XmbNative.load()) {
            Toast.makeText(this, getString(R.string.ps3_mode_open_failed), Toast.LENGTH_LONG).show()
            exitToLibrary()
            return
        }

        // Pre-resolve existing pack if already built during onboarding/setup
        packDir = Ps3FirmwarePack.activePackDir(this, EmulatorStorage.ps3Root(this))

        installHostListeners()
        glView = createGlSurface()
        val root = FrameLayout(this).apply {
            setBackgroundColor(0xFF050A14.toInt())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) defaultFocusHighlightEnabled = false
            addView(
                glView,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT,
                ),
            )
            loadingLabel = TextView(this@Ps3NativeShellHostActivity).apply {
                setText(R.string.install_dialog_preparing_ps3_ui)
                setTextColor(0xEBFFFFFF.toInt())
                textSize = 15f
                gravity = Gravity.CENTER
                setPadding(32, 24, 32, 0)
            }
            loadingOverlay = LinearLayout(this@Ps3NativeShellHostActivity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setBackgroundColor(0xE6050A14.toInt())
                visibility = if (packDir == null) View.VISIBLE else View.GONE
                addView(
                    ProgressBar(this@Ps3NativeShellHostActivity).apply { isIndeterminate = true },
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                    ),
                )
                addView(loadingLabel)
            }
            addView(
                loadingOverlay,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT,
                ),
            )
        }
        setContentView(root)

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            @Suppress("DEPRECATION")
            addAction(ConnectivityManager.CONNECTIVITY_ACTION)
            addAction("android.media.VOLUME_CHANGED_ACTION")
        }
        runCatching { registerReceiver(statusReceiver, filter) }
        (getSystemService(INPUT_SERVICE) as? InputManager)?.registerInputDeviceListener(
            inputListener, Handler(Looper.getMainLooper())
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val cb = OnBackInvokedCallback {
                if (::glView.isInitialized) glView.queueEvent { Ps3XmbNative.nativeKey(5) }
            }
            backCallback = cb
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, cb)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(Ps3NativeLibraryMode.EXTRA_RETURNED_FROM_GAME, false)) {
            returnedFromGame = true
            glView.queueEvent {
                if (glReady) Ps3XmbNative.nativeTriggerTransition(1)
            }
            refreshAllData()
        }
    }

    override fun onResume() {
        super.onResume()
        ImmersiveMode.apply(window)
        if (::glView.isInitialized) {
            glView.onResume()
            glView.requestFocus()
        }
        pushStatus()
        syncTouchMode()
        if (glReady) {
            if (launchedGame || returnedFromGame) {
                launchedGame = false
                returnedFromGame = false
                glView.queueEvent { Ps3XmbNative.nativeTriggerTransition(1) }
            } else {
                // Guard against returning from app switcher after a cancelled shutdown transition
                glView.queueEvent { Ps3XmbNative.nativeTriggerTransition(-1) }
            }
            refreshAllData()
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (glReady) {
            val lang = resolveCurrentAppLanguage(AppPreferences(this))
            glView.queueEvent {
                pushLocalizedStrings(localizedContextFor(lang))
                pushSettings()
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("coldboot_played", coldbootPlayed)
    }

    override fun onPause() {
        savePosition()
        audio.stopBgm()
        audio.stopColdboot()
        if (::glView.isInitialized) glView.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        savePosition()
        runCatching { unregisterReceiver(statusReceiver) }
        (getSystemService(INPUT_SERVICE) as? InputManager)?.unregisterInputDeviceListener(inputListener)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            backCallback?.let { runCatching { onBackInvokedDispatcher.unregisterOnBackInvokedCallback(it) } }
            backCallback = null
        }
        Ps3XmbHost.clearListeners()
        audio.release()
        scope.cancel()
        if (::glView.isInitialized) {
            glView.queueEvent { Ps3XmbNative.nativeShutdown() }
        }
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (::glView.isInitialized) {
            glView.queueEvent { Ps3XmbNative.nativeKey(5) }
        } else {
            super.onBackPressed()
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (Ps3XmbHost.handleKeyEvent(event)) return true
        return super.dispatchKeyEvent(event)
    }

    private fun createGlSurface(): GLSurfaceView {
        var downX = 0f
        var downY = 0f
        var gestureHandled = false
        var longPress: Runnable? = null
        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop.toFloat()
        val tapSlop = maxOf(38f, touchSlop * 1.5f)
        val moveSlop = maxOf(34f, touchSlop)

        return GLSurfaceView(this).apply {
            setEGLContextClientVersion(3)
            setEGLConfigChooser(buildMsaaEglConfigChooser())
            preserveEGLContextOnPause = true
            isFocusable = true
            isFocusableInTouchMode = true
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) defaultFocusHighlightEnabled = false
            holder.addCallback(object : SurfaceHolder.Callback {
                override fun surfaceCreated(holder: SurfaceHolder) = request60fps(holder)
                override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = request60fps(holder)
                override fun surfaceDestroyed(holder: SurfaceHolder) = Unit
            })
            setRenderer(object : GLSurfaceView.Renderer {
                override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
                    val existing = packDir
                    if (existing != null) {
                        initNativeWithPack(existing)
                    } else {
                        // Build pack lazily on IO thread if firmware was installed before this update
                        glReady = false
                        startLazyPackBuild()
                    }
                }

                override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
                    Ps3XmbNative.nativeResize(width, height)
                    pushSafeArea()
                    request60fps(holder)
                }

                override fun onDrawFrame(gl: GL10?) {
                    if (glReady) Ps3XmbNative.nativeDraw()
                }
            })
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
            setOnApplyWindowInsetsListener { _, insets ->
                pushSafeArea(insets)
                insets
            }
            setOnTouchListener { v, event ->
                if (!xmbPrefs.getBoolean("touch_controls", true)) return@setOnTouchListener true
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downX = event.x
                        downY = event.y
                        gestureHandled = false
                        longPress?.let(v::removeCallbacks)
                        val lp = Runnable {
                            if (!gestureHandled) {
                                gestureHandled = true
                                queueEvent { Ps3XmbNative.nativeKey(6) } // Options
                            }
                        }
                        longPress = lp
                        v.postDelayed(lp, 420L)
                        true
                    }
                    MotionEvent.ACTION_POINTER_DOWN -> {
                        if (event.pointerCount >= 2 && !gestureHandled) {
                            longPress?.let(v::removeCallbacks)
                            gestureHandled = true
                            queueEvent { Ps3XmbNative.nativeKey(5) } // Back
                        }
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (!gestureHandled && (abs(event.x - downX) > moveSlop || abs(event.y - downY) > moveSlop)) {
                            longPress?.let(v::removeCallbacks)
                        }
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        longPress?.let(v::removeCallbacks)
                        if (!gestureHandled) {
                            val dx = event.x - downX
                            val dy = event.y - downY
                            val ax = abs(dx)
                            val ay = abs(dy)
                            if (ax < tapSlop && ay < tapSlop) {
                                val nx = if (v.width > 0) event.x / v.width.toFloat() else 0.5f
                                val ny = if (v.height > 0) event.y / v.height.toFloat() else 0.5f
                                queueEvent { Ps3XmbNative.nativeTouchTap(nx, ny) }
                            } else {
                                val dir = if (ax > ay) (if (dx > 0) 3 else 2) else (if (dy > 0) 1 else 0)
                                queueEvent { Ps3XmbNative.nativeTouchSwipe(dir) }
                            }
                        }
                        true
                    }
                    MotionEvent.ACTION_CANCEL -> {
                        longPress?.let(v::removeCallbacks)
                        gestureHandled = true
                        true
                    }
                    else -> true
                }
            }
        }
    }

    private fun startLazyPackBuild() {
        runOnUiThread {
            if (::loadingOverlay.isInitialized) loadingOverlay.visibility = View.VISIBLE
        }
        scope.launch {
            val baseLabel = getString(R.string.install_dialog_preparing_ps3_ui)
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    Ps3FirmwarePack.ensureBuilt(
                        this@Ps3NativeShellHostActivity,
                        EmulatorStorage.ps3Root(this@Ps3NativeShellHostActivity),
                    ) { pct, _ ->
                        runOnUiThread {
                            if (::loadingLabel.isInitialized) {
                                loadingLabel.text = "$baseLabel ($pct%)"
                            }
                        }
                    }
                }
            }
            result.onSuccess { built ->
                packDir = built
                glView.queueEvent { initNativeWithPack(built) }
            }.onFailure {
                Toast.makeText(this@Ps3NativeShellHostActivity, R.string.ps3_mode_requires_firmware, Toast.LENGTH_LONG).show()
                exitToLibrary()
            }
        }
    }

    private fun initNativeWithPack(dir: File) {
        val rootPath = dir.absolutePath
        Ps3FontFallback.setFonts(rootPath)
        audio.init(rootPath)
        val ok = Ps3XmbNative.nativeInit(rootPath)
        glReady = ok
        if (!ok) {
            runOnUiThread {
                Toast.makeText(this, getString(R.string.ps3_mode_open_failed), Toast.LENGTH_LONG).show()
                exitToLibrary()
            }
            return
        }
        runOnUiThread {
            if (::loadingOverlay.isInitialized) loadingOverlay.visibility = View.GONE
        }
        Ps3XmbNative.nativeResize(glView.width.coerceAtLeast(1), glView.height.coerceAtLeast(1))
        pushSafeArea()
        pushSettings()
        pushLocalizedStrings()
        pushSystemInfo()
        pushStatus()
        syncTouchMode()
        Ps3XmbNative.nativeSetState(xmbPrefs.getInt("cat", 5), xmbPrefs.getInt("item", 0))
        if (returnedFromGame) {
            returnedFromGame = false
            Ps3XmbNative.nativeTriggerTransition(1)
        } else if (!coldbootPlayed) {
            coldbootPlayed = true
            Ps3XmbNative.nativeTriggerTransition(0)
            audio.playColdboot(rootPath)
        } else {
            Ps3XmbNative.nativeTriggerTransition(-1)
        }
        refreshAllData()
    }

    private fun pushSafeArea(insets: WindowInsets? = null) {
        val wi = insets ?: runCatching { window.decorView.rootWindowInsets }.getOrNull() ?: return
        val cutout = wi.displayCutout
        var l = cutout?.safeInsetLeft?.toFloat() ?: 0f
        val t = cutout?.safeInsetTop?.toFloat() ?: 0f
        var r = cutout?.safeInsetRight?.toFloat() ?: 0f
        val b = cutout?.safeInsetBottom?.toFloat() ?: 0f
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val tl = wi.getRoundedCorner(android.view.RoundedCorner.POSITION_TOP_LEFT)?.radius ?: 0
            val bl = wi.getRoundedCorner(android.view.RoundedCorner.POSITION_BOTTOM_LEFT)?.radius ?: 0
            val tr = wi.getRoundedCorner(android.view.RoundedCorner.POSITION_TOP_RIGHT)?.radius ?: 0
            val br = wi.getRoundedCorner(android.view.RoundedCorner.POSITION_BOTTOM_RIGHT)?.radius ?: 0
            l = maxOf(l, maxOf(tl, bl) * 0.45f)
            r = maxOf(r, maxOf(tr, br) * 0.45f)
        }
        glView.queueEvent { Ps3XmbNative.nativeSetSafeArea(l, t, r, b) }
    }

    private fun installHostListeners() {
        Ps3XmbHost.onPlaySoundListener = { audio.play(it) }
        Ps3XmbHost.onKeyListener = { code ->
            if (::glView.isInitialized) glView.queueEvent { Ps3XmbNative.nativeKey(code) }
        }
        Ps3XmbHost.onGameFocusedListener = { idx ->
            bgmJob?.cancel()
            val game = games.getOrNull(idx)
            if (game == null || !audio.bgmEnabled) {
                audio.fadeOutBgm()
            } else {
                bgmJob = scope.launch {
                    delay(350L)
                    val wavPath = withContext(Dispatchers.IO) {
                        val assets = Ps3GameAssetReader.loadForGame(this@Ps3NativeShellHostActivity, game)
                        if (assets.snd0Path.isEmpty()) return@withContext null
                        val bgmDir = File(cacheDir, "ps3_xmb_bgm").apply { mkdirs() }
                        val wav = File(bgmDir, "${game.titleId}.wav")
                        if (!wav.isFile || wav.length() <= 44L) {
                            val ok = runCatching {
                                Ps3XmbNative.nativeDecodeAt3ToWav(assets.snd0Path, wav.absolutePath)
                            }.getOrDefault(false)
                            if (!ok) {
                                runCatching { wav.delete() }
                                return@withContext null
                            }
                        }
                        wav.absolutePath
                    }
                    if (wavPath != null && audio.bgmEnabled) {
                        audio.playBgm(wavPath)
                    } else {
                        audio.stopBgm()
                    }
                }
            }
        }
        Ps3XmbHost.onGameSelectedListener = { idx ->
            runOnUiThread {
                val game = games.getOrNull(idx)
                if (game == null) {
                    glView.queueEvent { Ps3XmbNative.nativeTriggerTransition(-1) }
                    return@runOnUiThread
                }
                savePosition()
                audio.stopBgm()
                launchedGame = true
                val res = Ps3LaunchBridge.launchInstalledTitle(this, game.titleId, game.installPath)
                if (res != Ps3LaunchBridge.LaunchResult.Success) {
                    launchedGame = false
                    val msg = if (res == Ps3LaunchBridge.LaunchResult.MissingFirmware) {
                        R.string.game_launch_requires_firmware
                    } else {
                        R.string.game_launch_failed
                    }
                    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                    glView.queueEvent { Ps3XmbNative.nativeTriggerTransition(-1) }
                }
            }
        }
        Ps3XmbHost.onSaveStateSelectedListener = { idx ->
            runOnUiThread {
                val ref = saveStateRefs.getOrNull(idx)
                if (ref == null) {
                    glView.queueEvent { Ps3XmbNative.nativeTriggerTransition(-1) }
                    return@runOnUiThread
                }
                savePosition()
                audio.stopBgm()
                launchedGame = true
                val res = Ps3LaunchBridge.launchSaveState(this, ref.first, ref.second)
                if (res != Ps3LaunchBridge.LaunchResult.Success) {
                    launchedGame = false
                    val msg = if (res == Ps3LaunchBridge.LaunchResult.MissingFirmware) {
                        R.string.game_launch_requires_firmware
                    } else {
                        R.string.game_launch_failed
                    }
                    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                    glView.queueEvent { Ps3XmbNative.nativeTriggerTransition(-1) }
                }
            }
        }
        Ps3XmbHost.onDeleteGameListener = { idx ->
            val game = games.getOrNull(idx)
            if (game != null) {
                scope.launch(Dispatchers.IO) {
                    InstalledGameRepository().deleteByTitleId(this@Ps3NativeShellHostActivity, game.titleId)
                    refreshAllData()
                }
            }
        }
        Ps3XmbHost.onDeleteSaveDataListener = { idx ->
            val id = saveDataIds.getOrNull(idx)
            if (id != null) {
                scope.launch(Dispatchers.IO) {
                    SaveDataRepository().delete(this@Ps3NativeShellHostActivity, id)
                    refreshAllData()
                }
            }
        }
        Ps3XmbHost.onDeleteSaveStateListener = { idx ->
            val ref = saveStateRefs.getOrNull(idx)
            if (ref != null) {
                scope.launch(Dispatchers.IO) {
                    SaveStateRepository(this@Ps3NativeShellHostActivity).delete(ref.first, ref.second)
                    refreshAllData()
                }
            }
        }
        Ps3XmbHost.onOpenInstallerListener = {
            runOnUiThread {
                exitToLibrary(Ps3NativeLibraryMode.DEST_SETUP)
            }
        }
        Ps3XmbHost.onOpenFirmwareUpdateListener = {
            runOnUiThread {
                exitToLibrary(Ps3NativeLibraryMode.DEST_SETUP)
            }
        }
        Ps3XmbHost.onOpenBrowserListener = { url ->
            runOnUiThread {
                runCatching {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
        }
        Ps3XmbHost.onSettingsChangedListener = { arr ->
            if (arr.size >= 16) {
                val appPrefs = AppPreferences(this)
                val prevLang = resolveCurrentAppLanguage(appPrefs).storageValue
                xmbPrefs.edit()
                    .putInt("theme_style", arr[0])
                    .putInt("color_index", arr[1])
                    .putInt("bg_mode", arr[2])
                    .putInt("wave_mode", arr[3])
                    .putBoolean("sparkles", arr[4] != 0)
                    .putBoolean("key_tone", arr[5] != 0)
                    .putBoolean("coldboot_sound", arr[6] != 0)
                    .putBoolean("game_bgm", arr[7] != 0)
                    .putInt("date_format", arr[8])
                    .putBoolean("time_24h", arr[9] != 0)
                    .putBoolean("swap_confirm", arr[10] != 0)
                    .putInt("power_save_dim", arr[11])
                    .putInt("aspect_mode", arr[12])
                    .putBoolean("touch_controls", arr[13] != 0)
                    .putInt("language_index", arr[14])
                    .putInt("safe_area_pct", arr[15])
                    .apply()
                applyAudioAndConfirm(arr)
                if (arr[14] != prevLang) {
                    val newLang = AppLanguage.fromStorageValue(arr[14])
                    appPrefs.appLanguage = newLang
                    runOnUiThread {
                        appPrefs.applyAppLanguage()
                        if (::glView.isInitialized && glReady) {
                            glView.queueEvent {
                                if (glReady) pushLocalizedStrings(localizedContextFor(newLang))
                            }
                        }
                    }
                }
            }
        }
        Ps3XmbHost.onExitRequestedListener = {
            runOnUiThread { exitToLibrary() }
        }
    }

    private fun applyAudioAndConfirm(arr: IntArray) {
        audio.keyToneEnabled = arr[5] != 0
        audio.coldbootEnabled = arr[6] != 0
        audio.bgmEnabled = arr[7] != 0
        if (!audio.bgmEnabled) audio.stopBgm()
        Ps3XmbHost.swapConfirmButton = arr[10] != 0
    }

    private fun resolveCurrentAppLanguage(appPrefs: AppPreferences): AppLanguage {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val locales = getSystemService(LocaleManager::class.java)?.applicationLocales
            val tag = if (locales != null && !locales.isEmpty) locales.get(0).language else ""
            if (tag.isNotBlank()) {
                val matched = AppLanguage.entries.firstOrNull {
                    it != AppLanguage.SYSTEM && (it.languageTag.equals(tag, true) ||
                        (tag.equals("in", true) && it == AppLanguage.INDONESIAN))
                }
                if (matched != null) return matched
            }
            return AppLanguage.SYSTEM
        }
        return appPrefs.appLanguage
    }

    private fun pushSettings() {
        val arr = intArrayOf(
            xmbPrefs.getInt("theme_style", 0),
            xmbPrefs.getInt("color_index", 0),
            xmbPrefs.getInt("bg_mode", 0),
            xmbPrefs.getInt("wave_mode", 0),
            if (xmbPrefs.getBoolean("sparkles", true)) 1 else 0,
            if (xmbPrefs.getBoolean("key_tone", true)) 1 else 0,
            if (xmbPrefs.getBoolean("coldboot_sound", true)) 1 else 0,
            if (xmbPrefs.getBoolean("game_bgm", true)) 1 else 0,
            xmbPrefs.getInt("date_format", 0),
            if (xmbPrefs.getBoolean("time_24h", true)) 1 else 0,
            if (xmbPrefs.getBoolean("swap_confirm", false)) 1 else 0,
            xmbPrefs.getInt("power_save_dim", 0),
            xmbPrefs.getInt("aspect_mode", 0),
            if (xmbPrefs.getBoolean("touch_controls", true)) 1 else 0,
            resolveCurrentAppLanguage(AppPreferences(this)).storageValue,
            xmbPrefs.getInt("safe_area_pct", 100),
        )
        applyAudioAndConfirm(arr)
        Ps3XmbNative.nativeSetSettings(arr)
    }

    private fun localizedContextFor(lang: AppLanguage): Context {
        val locale = if (lang == AppLanguage.SYSTEM) {
            android.content.res.Resources.getSystem().configuration.locales.get(0) ?: Locale.getDefault()
        } else {
            Locale.forLanguageTag(lang.languageTag)
        }
        val cfg = Configuration(resources.configuration).apply { setLocale(locale) }
        return createConfigurationContext(cfg)
    }

    private fun pushLocalizedStrings(ctx: Context = this) {
        val bindings = listOf(
            "cat_users" to R.string.ps3_xmb_cat_users,
            "cat_settings" to R.string.ps3_xmb_cat_settings,
            "cat_photo" to R.string.ps3_xmb_cat_photo,
            "cat_music" to R.string.ps3_xmb_cat_music,
            "cat_video" to R.string.ps3_xmb_cat_video,
            "cat_game" to R.string.ps3_xmb_cat_game,
            "cat_network" to R.string.ps3_xmb_cat_network,
            "cat_psn" to R.string.ps3_xmb_cat_psn,
            "cat_friends" to R.string.ps3_xmb_cat_friends,
            "exit_ps3_mode" to R.string.ps3_xmb_exit_ps3_mode,
            "exit_ps3_sub" to R.string.ps3_xmb_exit_ps3_sub,
            "user_active_sub" to R.string.ps3_xmb_user_active_sub,
            "set_update" to R.string.ps3_xmb_set_update,
            "set_game" to R.string.ps3_xmb_set_game,
            "set_video" to R.string.ps3_xmb_set_video,
            "set_music" to R.string.ps3_xmb_set_music,
            "set_theme" to R.string.ps3_xmb_set_theme,
            "set_datetime" to R.string.ps3_xmb_set_datetime,
            "set_power" to R.string.ps3_xmb_set_power,
            "set_display" to R.string.ps3_xmb_set_display,
            "set_sound" to R.string.ps3_xmb_set_sound,
            "set_system" to R.string.ps3_xmb_set_system,
            "set_theme_style" to R.string.ps3_xmb_set_theme_style,
            "set_color" to R.string.ps3_xmb_set_color,
            "set_background" to R.string.ps3_xmb_set_background,
            "set_wave" to R.string.ps3_xmb_set_wave,
            "set_sparkles" to R.string.ps3_xmb_set_sparkles,
            "set_key_tone" to R.string.ps3_xmb_set_key_tone,
            "set_coldboot_sound" to R.string.ps3_xmb_set_coldboot_sound,
            "set_game_bgm" to R.string.ps3_xmb_set_game_bgm,
            "set_aspect" to R.string.ps3_xmb_set_aspect,
            "set_touch_controls" to R.string.ps3_xmb_set_touch_controls,
            "set_safe_area" to R.string.ps3_xmb_set_safe_area,
            "set_date_fmt" to R.string.ps3_xmb_set_date_fmt,
            "set_time_fmt" to R.string.ps3_xmb_set_time_fmt,
            "set_auto_dim" to R.string.ps3_xmb_set_auto_dim,
            "set_language" to R.string.ps3_xmb_set_language,
            "set_confirm_btn" to R.string.ps3_xmb_set_confirm_btn,
            "set_sys_info" to R.string.ps3_xmb_set_sys_info,
            "set_restore" to R.string.ps3_xmb_set_restore,
            "theme_original" to R.string.ps3_xmb_theme_original,
            "theme_classic" to R.string.ps3_xmb_theme_classic,
            "theme_airpaint" to R.string.ps3_xmb_theme_airpaint,
            "color_auto" to R.string.ps3_xmb_color_auto,
            "bg_original" to R.string.ps3_xmb_bg_original,
            "bg_classic" to R.string.ps3_xmb_bg_classic,
            "bg_dark" to R.string.ps3_xmb_bg_dark,
            "wave_normal" to R.string.ps3_xmb_wave_normal,
            "wave_slow" to R.string.ps3_xmb_wave_slow,
            "wave_static" to R.string.ps3_xmb_wave_static,
            "opt_on" to R.string.ps3_xmb_opt_on,
            "opt_off" to R.string.ps3_xmb_opt_off,
            "opt_full" to R.string.ps3_xmb_opt_full,
            "lang_auto" to R.string.ps3_xmb_lang_auto,
            "btn_cross" to R.string.ps3_xmb_btn_cross,
            "btn_circle" to R.string.ps3_xmb_btn_circle,
            "month_jan" to R.string.ps3_xmb_month_jan,
            "month_feb" to R.string.ps3_xmb_month_feb,
            "month_mar" to R.string.ps3_xmb_month_mar,
            "month_apr" to R.string.ps3_xmb_month_apr,
            "month_may" to R.string.ps3_xmb_month_may,
            "month_jun" to R.string.ps3_xmb_month_jun,
            "month_jul" to R.string.ps3_xmb_month_jul,
            "month_aug" to R.string.ps3_xmb_month_aug,
            "month_sep" to R.string.ps3_xmb_month_sep,
            "month_oct" to R.string.ps3_xmb_month_oct,
            "month_nov" to R.string.ps3_xmb_month_nov,
            "month_dec" to R.string.ps3_xmb_month_dec,
            "game_data_util" to R.string.ps3_xmb_game_data_util,
            "savedata_util" to R.string.ps3_xmb_savedata_util,
            "quick_saves" to R.string.ps3_xmb_quick_saves,
            "trophy_collection" to R.string.ps3_xmb_trophy_collection,
            "package_manager" to R.string.ps3_xmb_package_manager,
            "online_manuals" to R.string.ps3_xmb_online_manuals,
            "internet_browser" to R.string.ps3_xmb_internet_browser,
            "internet_search" to R.string.ps3_xmb_internet_search,
            "psn_notice" to R.string.ps3_xmb_psn_notice,
            "friends_notice" to R.string.ps3_xmb_friends_notice,
            "no_images" to R.string.ps3_xmb_no_images,
            "no_tracks" to R.string.ps3_xmb_no_tracks,
            "no_videos" to R.string.ps3_xmb_no_videos,
            "list_empty" to R.string.ps3_xmb_list_empty,
            "opt_start" to R.string.ps3_xmb_opt_start,
            "opt_load" to R.string.ps3_xmb_opt_load,
            "opt_info" to R.string.ps3_xmb_opt_info,
            "opt_delete" to R.string.ps3_xmb_opt_delete,
            "yes" to R.string.ps3_xmb_yes,
            "no" to R.string.ps3_xmb_no,
            "ok" to R.string.ps3_xmb_ok,
            "exit_title" to R.string.ps3_xmb_exit_title,
            "exit_body" to R.string.ps3_xmb_exit_body,
            "delete_game_confirm" to R.string.ps3_xmb_delete_game_confirm,
            "delete_save_confirm" to R.string.ps3_xmb_delete_save_confirm,
            "restore_confirm" to R.string.ps3_xmb_restore_confirm,
            "defaults_restored" to R.string.ps3_xmb_defaults_restored,
            "browser_confirm" to R.string.ps3_xmb_browser_confirm,
            "feature_unavailable" to R.string.ps3_xmb_feature_unavailable,
            "hidden_trophy" to R.string.ps3_xmb_hidden_trophy,
            "locked" to R.string.ps3_xmb_locked,
            "info_title_id" to R.string.ps3_xmb_info_title_id,
            "info_save_id" to R.string.ps3_xmb_info_save_id,
            "info_version" to R.string.ps3_xmb_info_version,
            "info_size" to R.string.ps3_xmb_info_size,
            "info_updated" to R.string.ps3_xmb_info_updated,
            "info_fw" to R.string.ps3_xmb_info_fw,
            "info_storage" to R.string.ps3_xmb_info_storage,
            "info_device" to R.string.ps3_xmb_info_device,
            "hint_enter" to R.string.ps3_xmb_hint_enter,
            "hint_back" to R.string.ps3_xmb_hint_back,
            "hint_options" to R.string.ps3_xmb_hint_options,
            "coldboot_sub" to R.string.ps3_xmb_coldboot_sub,
            "touch_guide_title" to R.string.ps3_xmb_touch_guide_title,
            "touch_guide_body" to R.string.ps3_xmb_touch_guide_body,
        )
        val keys = Array(bindings.size) { bindings[it].first }
        val vals = Array(bindings.size) { ctx.getString(bindings[it].second) }
        Ps3XmbNative.nativeSetStrings(keys, vals)
    }

    private fun pushSystemInfo() {
        val fw = FirmwareState.version.value?.takeIf(String::isNotBlank) ?: "4.93"
        val dev = MobileSocNameMapper.currentDeviceName()
        val free = formatFreeSpace()
        Ps3XmbNative.nativeSetSystemInfo(BuildConfig.VERSION_NAME, fw, dev, free)
    }

    private fun formatFreeSpace(): String = runCatching {
        val stat = StatFs(EmulatorStorage.ps3Root(this).absolutePath)
        android.text.format.Formatter.formatShortFileSize(this, stat.availableBytes)
    }.getOrDefault("-")

    private fun pushStatus() {
        if (!glReady || !::glView.isInitialized) return
        val batIntent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, 100) ?: 100
        val scale = batIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val status = batIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val pct = if (scale > 0) (level * 100) / scale else 100
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val wifi = runCatching {
            val cm = getSystemService(CONNECTIVITY_SERVICE) as? ConnectivityManager
            cm?.activeNetwork?.let { cm.getNetworkCapabilities(it)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) } == true
        }.getOrDefault(false)
        val bt = runCatching {
            (getSystemService(BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter?.isEnabled == true
        }.getOrDefault(false)
        val muted = runCatching {
            ((getSystemService(AUDIO_SERVICE) as? AudioManager)?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 1) <= 0
        }.getOrDefault(false)
        val free = formatFreeSpace()
        glView.queueEvent {
            Ps3XmbNative.nativeSetStatus(pct, charging, wifi, bt, muted, "User 1", free)
        }
    }

    private fun hasGamepad(): Boolean = runCatching {
        InputDevice.getDeviceIds().any { id ->
            val d = InputDevice.getDevice(id) ?: return@any false
            if (d.isVirtual) return@any false
            val s = d.sources
            ((s and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
                (s and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK) &&
                d.hasKeys(KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_UP).any { it }
        }
    }.getOrDefault(false)

    private fun syncTouchMode() {
        if (!::glView.isInitialized || !glReady) return
        val touchActive = !hasGamepad()
        val showTut = touchActive && !xmbPrefs.getBoolean("touch_tutorial_shown", false)
        if (showTut) xmbPrefs.edit().putBoolean("touch_tutorial_shown", true).apply()
        glView.queueEvent { Ps3XmbNative.nativeSetTouchMode(touchActive, showTut) }
    }

    private fun refreshAllData() {
        scope.launch {
            val ctx = this@Ps3NativeShellHostActivity
            val loaded = withContext(Dispatchers.IO) {
                val gList = InstalledGameRepository().loadInstalledGames(ctx)
                val gAssets = gList.map { Ps3GameAssetReader.loadForGame(ctx, it) }
                val gMeta = gList.map { computeGameMeta(it.installPath) }
                val trophies = TrophyRepository().list(ctx)
                val saves = SaveDataRepository().list(ctx)
                val ssRepo = SaveStateRepository(ctx)
                val gameMap = gList.associateBy { it.titleId }
                val states = ssRepo.gamesWithSlots().flatMap { tid ->
                    ssRepo.listSlots(tid).map { slot -> tid to (gameMap[tid]?.title ?: tid) to slot }
                }
                Triple(Triple(gList, gAssets, gMeta), trophies, saves to states)
            }
            val (gameTriple, trophies, savePair) = loaded
            games = gameTriple.first
            val assets = gameTriple.second
            val gameMeta = gameTriple.third
            val saves = savePair.first
            val states = savePair.second
            saveDataIds = saves.map { it.saveId }
            saveStateRefs = states.map { it.first.first to it.second.slot }
            val firstLaunchWithGames = games.isNotEmpty() && !xmbPrefs.contains("cat") && !xmbPrefs.contains("item")

            glView.queueEvent {
                Ps3XmbNative.nativeSetGames(
                    Array(games.size) { games[it].titleId },
                    Array(games.size) { games[it].title },
                    Array(games.size) { games[it].version ?: "01.00" },
                    Array(games.size) { "${games[it].titleId}  •  v${games[it].version ?: "01.00"}" },
                    Array(games.size) { assets[it].iconPath },
                    Array(games.size) { assets[it].pic0Path },
                    Array(games.size) { assets[it].pic1Path },
                    Array(games.size) { gameMeta[it].first },
                    Array(games.size) { gameMeta[it].second },
                )
                if (firstLaunchWithGames) {
                    Ps3XmbNative.nativeSetState(5, 5)
                }

                val counts = IntArray(trophies.size * 6)
                val packed = Array(trophies.size) { i ->
                    val set = trophies[i]
                    var p = 0; var g = 0; var s = 0; var b = 0
                    val sb = StringBuilder()
                    set.trophies.forEach { t ->
                        when (t.grade) {
                            Ps3TrophyGrade.Platinum -> p++
                            Ps3TrophyGrade.Gold -> g++
                            Ps3TrophyGrade.Silver -> s++
                            else -> b++
                        }
                        val dt = t.unlockedAtEpochSeconds?.let { formatSaveStateTimestamp(it * 1000L) }.orEmpty()
                        sb.append(
                            when (t.grade) {
                                Ps3TrophyGrade.Platinum -> 0
                                Ps3TrophyGrade.Gold -> 1
                                Ps3TrophyGrade.Silver -> 2
                                else -> 3
                            }
                        ).append('\t')
                            .append(if (t.hidden) "1" else "0").append('\t')
                            .append(if (t.unlocked) "1" else "0").append('\t')
                            .append(t.name.replace('\t', ' ').replace('\n', ' ')).append('\t')
                            .append(t.detail.replace('\t', ' ').replace('\n', ' ')).append('\t')
                            .append(dt.replace('\t', ' ')).append('\t')
                            .append(t.iconPath.orEmpty())
                            .append('\n')
                    }
                    counts[i * 6 + 0] = p
                    counts[i * 6 + 1] = g
                    counts[i * 6 + 2] = s
                    counts[i * 6 + 3] = b
                    counts[i * 6 + 4] = set.unlockedCount
                    counts[i * 6 + 5] = set.trophyCount
                    sb.toString()
                }
                Ps3XmbNative.nativeSetTrophies(
                    Array(trophies.size) { trophies[it].communicationId },
                    Array(trophies.size) { trophies[it].gameTitle.ifBlank { trophies[it].setName } },
                    Array(trophies.size) { trophies[it].gameIconPath.orEmpty() },
                    counts,
                    packed,
                )

                Ps3XmbNative.nativeSetSaveData(
                    Array(saves.size) { saves[it].saveId },
                    Array(saves.size) { saves[it].title },
                    Array(saves.size) { saves[it].iconPath.orEmpty() },
                    Array(saves.size) { formatSaveStateSize(saves[it].sizeBytes) },
                    Array(saves.size) { formatSaveStateTimestamp(saves[it].updatedAtMillis) },
                )

                Ps3XmbNative.nativeSetSaveStates(
                    Array(states.size) { states[it].first.first },
                    Array(states.size) { states[it].first.second },
                    Array(states.size) { "Slot ${states[it].second.slot}" },
                    Array(states.size) { states[it].second.thumbnailPath.orEmpty() },
                    Array(states.size) { formatSaveStateSize(states[it].second.sizeBytes) },
                    Array(states.size) { formatSaveStateTimestamp(states[it].second.timestamp) },
                    IntArray(states.size) { states[it].second.slot },
                )
            }
        }
    }

    private fun request60fps(holder: SurfaceHolder?) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && holder != null) {
            runCatching {
                holder.surface?.setFrameRate(60f, Surface.FRAME_RATE_COMPATIBILITY_DEFAULT)
            }
        }
    }

    private fun buildMsaaEglConfigChooser(): GLSurfaceView.EGLConfigChooser =
        GLSurfaceView.EGLConfigChooser { egl, display ->
            val es3Bit = 0x0040
            val candidates = listOf(
                4 to intArrayOf(
                    EGL10.EGL_RENDERABLE_TYPE, es3Bit,
                    EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8, EGL10.EGL_ALPHA_SIZE, 8,
                    EGL10.EGL_SAMPLE_BUFFERS, 1, EGL10.EGL_SAMPLES, 4,
                    EGL10.EGL_NONE,
                ),
                2 to intArrayOf(
                    EGL10.EGL_RENDERABLE_TYPE, es3Bit,
                    EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8, EGL10.EGL_ALPHA_SIZE, 8,
                    EGL10.EGL_SAMPLE_BUFFERS, 1, EGL10.EGL_SAMPLES, 2,
                    EGL10.EGL_NONE,
                ),
                0 to intArrayOf(
                    EGL10.EGL_RENDERABLE_TYPE, es3Bit,
                    EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8, EGL10.EGL_ALPHA_SIZE, 8,
                    EGL10.EGL_NONE,
                ),
                0 to intArrayOf(
                    EGL10.EGL_RENDERABLE_TYPE, es3Bit,
                    EGL10.EGL_RED_SIZE, 5, EGL10.EGL_GREEN_SIZE, 6, EGL10.EGL_BLUE_SIZE, 5,
                    EGL10.EGL_NONE,
                ),
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfig = IntArray(1)
            for ((samples, spec) in candidates) {
                if (egl.eglChooseConfig(display, spec, configs, 1, numConfig) && numConfig[0] > 0 && configs[0] != null) {
                    Log.i("Ps3NativeShell", "EGL config: msaa=${samples}x")
                    return@EGLConfigChooser configs[0]
                }
            }
            Log.w("Ps3NativeShell", "Falling back to default EGL config")
            val anySpec = intArrayOf(EGL10.EGL_NONE)
            egl.eglChooseConfig(display, anySpec, configs, 1, numConfig)
            configs[0] ?: throw IllegalStateException("No compatible EGLConfig found")
        }

    private fun computeGameMeta(installPath: String): Pair<String, String> = runCatching {
        val f = File(installPath)
        if (!f.exists()) return@runCatching "" to ""
        val lm = f.lastModified()
        gameMetaCache[installPath]?.let { (cachedLm, sizeStr, updatedStr) ->
            if (cachedLm == lm) return@runCatching sizeStr to updatedStr
        }
        val bytes = if (f.isFile) {
            f.length()
        } else {
            var total = 0L
            var visited = 0
            f.walkTopDown().maxDepth(5).forEach { child ->
                if (visited++ < 2500 && child.isFile) total += child.length()
            }
            total
        }
        val sizeStr = if (bytes > 0L) formatSaveStateSize(bytes) else ""
        val updatedStr = if (lm > 0L) formatSaveStateTimestamp(lm) else ""
        gameMetaCache[installPath] = Triple(lm, sizeStr, updatedStr)
        sizeStr to updatedStr
    }.getOrDefault("" to "")

    private fun savePosition() {
        if (!glReady) return
        runCatching {
            val st = Ps3XmbNative.nativeGetState()
            if (st.size >= 2) {
                xmbPrefs.edit().putInt("cat", st[0]).putInt("item", st[1]).apply()
            }
        }
    }

    private fun exitToLibrary(openDestination: String? = null) {
        Ps3NativeLibraryMode.setSelected(this, false)
        startActivity(Intent(this, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_LAUNCHER)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            putExtra(Ps3NativeLibraryMode.EXIT_NATIVE_LIBRARY, true)
            if (openDestination != null) {
                putExtra(Ps3NativeLibraryMode.EXTRA_OPEN_DESTINATION, openDestination)
            }
        })
        finish()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }
}
