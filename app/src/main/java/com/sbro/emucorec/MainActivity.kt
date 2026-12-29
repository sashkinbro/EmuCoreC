// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec

import com.sbro.emucorec.core.AppMotion
import android.content.Context
import com.sbro.emucorec.core.InterfaceScale
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import androidx.compose.runtime.CompositionLocalProvider
import com.sbro.emucorec.core.LocalTvUiEnvironment
import com.sbro.emucorec.core.TvUiPolicy
import com.sbro.emucorec.tv.TvSupport
import com.sbro.emucorec.ui.common.ShoulderButtons
import android.annotation.SuppressLint
import android.content.res.Configuration
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.fillMaxSize
import com.sbro.emucorec.ui.theme.style.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.sbro.emucorec.core.input.KeyboardMouseManager
import com.sbro.emucorec.core.UsbPortals
import com.sbro.emucorec.data.AppPreferences
import com.sbro.emucorec.data.CustomizationPreferences
import com.sbro.emucorec.core.review.AndroidInAppReviewAttemptStore
import com.sbro.emucorec.core.review.GooglePlayInAppReviewClient
import com.sbro.emucorec.core.review.InAppReviewCoordinator
import com.sbro.emucorec.core.review.PlayTimeReviewProgressSource
import com.sbro.emucorec.navigation.AppNavigation
import com.sbro.emucorec.ui.common.ImmersiveMode
import com.sbro.emucorec.ui.theme.EmuCoreCTheme
import com.sbro.emucorec.ui.theme.ThemeMode
import com.sbro.emucorec.ui.theme.isDark
import com.sbro.emucorec.data.theme.ThemePackageRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

open class MainActivity : AppCompatActivity() {
    /** Whether a TV launcher opened the app; see [TvActivity]. */
    protected open val launchedFromTv: Boolean = false
    /** The window as Android describes it, without [InterfaceScale]. */
    private var windowConfiguration = Configuration()
    private lateinit var customizationPreferences: CustomizationPreferences
    private lateinit var inAppReviewCoordinator: InAppReviewCoordinator
    private var reviewPromptJob: Job? = null
    private val pendingPs3Destination = androidx.compose.runtime.mutableStateOf<String?>(null)

    override fun attachBaseContext(newBase: Context) {
        windowConfiguration = Configuration(newBase.resources.configuration)
        super.attachBaseContext(InterfaceScale.wrap(newBase))
    }

    @SuppressLint("UseKtx")
    override fun onCreate(savedInstanceState: Bundle?) {
        val preferences = AppPreferences(this)
        customizationPreferences = CustomizationPreferences(this)
        preferences.applyAppLanguage()
        installSplashScreen()
        super.onCreate(savedInstanceState)
        if (intent?.getBooleanExtra(com.sbro.emucorec.core.ps3.Ps3NativeLibraryMode.EXIT_NATIVE_LIBRARY, false) == true) {
            com.sbro.emucorec.core.ps3.Ps3NativeLibraryMode.setSelected(this, false)
            intent.removeExtra(com.sbro.emucorec.core.ps3.Ps3NativeLibraryMode.EXIT_NATIVE_LIBRARY)
            pendingPs3Destination.value = intent.getStringExtra(com.sbro.emucorec.core.ps3.Ps3NativeLibraryMode.EXTRA_OPEN_DESTINATION)
            intent.removeExtra(com.sbro.emucorec.core.ps3.Ps3NativeLibraryMode.EXTRA_OPEN_DESTINATION)
        } else if (savedInstanceState == null &&
            com.sbro.emucorec.core.ps3.Ps3NativeLibraryMode.isSelected(this) &&
            com.sbro.emucorec.core.ps3.Ps3NativeLibraryMode.available(this)
        ) {
            startActivity(com.sbro.emucorec.core.ps3.Ps3NativeLibraryMode.intent(this))
        }
        KeyboardMouseManager.ensureInitialized(this)
        UsbPortals.watch(this)
        inAppReviewCoordinator = InAppReviewCoordinator(
            progressSource = PlayTimeReviewProgressSource(applicationContext),
            store = AndroidInAppReviewAttemptStore(applicationContext),
            client = GooglePlayInAppReviewClient(this)
        )
        enterImmersiveMode()
        lifecycleScope.launch {
            customizationPreferences.settings.map { it.interfaceScalePercent }.distinctUntilChanged().collect { percent ->
                InterfaceScale.apply(this@MainActivity, windowConfiguration, percent / 100f)
            }
        }
        AppMotion.applyToDialogs(this)
        lifecycleScope.launch {
            customizationPreferences.animationSpeeds.collect { speeds ->
                AppMotion.apply(speeds)
                AppMotion.applyToDialogs(this@MainActivity)
            }
        }
        window.setBackgroundDrawable(ColorDrawable(resolveWindowBackground(preferences)))
        lifecycleScope.launch {
            preferences.keepScreenOnFlow.collect { keepOn ->
                if (keepOn) {
                    window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }
        }
        setContent {
            val customization by customizationPreferences.settings.collectAsState()
            val themeMode by preferences.themeModeFlow.collectAsState(initial = preferences.themeMode)
            val themePackageRepository = remember { ThemePackageRepository.getInstance(applicationContext) }
            val themePackageId by preferences.themePackageIdFlow.collectAsState(initial = preferences.themePackageId)
            val installedThemePackages by themePackageRepository.installed.collectAsState(
                initial = themePackageRepository.installedSync()
            )
            // A Store "Try on" shows an installed package for a moment without saving it.
            val tryOnPackageId by com.sbro.emucorec.ui.store.ThemeTryOn.packageId.collectAsState()
            val tryOnPackage = remember(tryOnPackageId, installedThemePackages) {
                tryOnPackageId?.let { id -> installedThemePackages.firstOrNull { it.id == id } }
            }
            val savedThemePackage = remember(themePackageId, installedThemePackages) {
                installedThemePackages.firstOrNull { it.id == themePackageId }
            }
            val themePackage = tryOnPackage ?: savedThemePackage
            val effectiveThemeMode = if (tryOnPackage != null) ThemeMode.PACKAGE else themeMode
            val tvInterfaceMode by preferences.tvInterfaceModeFlow.collectAsState(initial = preferences.tvInterfaceMode)
            val tvUiEnvironment = remember(tvInterfaceMode) {
                TvUiPolicy.resolve(applicationContext, tvInterfaceMode, launchedFromTv)
            }
            CompositionLocalProvider(LocalTvUiEnvironment provides tvUiEnvironment) {
            EmuCoreCTheme(
                themeMode = effectiveThemeMode,
                customization = customization,
                themePackage = themePackage
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize()
                ) {
                    // Text drawn straight on a screen background must read on it, not on the root surface.
                    androidx.compose.runtime.CompositionLocalProvider(
                        androidx.compose.material3.LocalContentColor provides androidx.compose.material3.MaterialTheme.colorScheme.onBackground
                    ) {
                        // System back runs through the same path as the in-app back buttons.
                        com.sbro.emucorec.navigation.UniformInAppBack(this@MainActivity) {
                            TvSupport {
                                AppNavigation(
                                    pendingExternalDestination = pendingPs3Destination.value,
                                    onExternalDestinationConsumed = { pendingPs3Destination.value = null },
                                )
                            }
                        }
                    }
                }
            }
            }
        }
        window.decorView.post(::enterImmersiveMode)
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(com.sbro.emucorec.core.ps3.Ps3NativeLibraryMode.EXIT_NATIVE_LIBRARY, false)) {
            com.sbro.emucorec.core.ps3.Ps3NativeLibraryMode.setSelected(this, false)
            intent.removeExtra(com.sbro.emucorec.core.ps3.Ps3NativeLibraryMode.EXIT_NATIVE_LIBRARY)
            pendingPs3Destination.value = intent.getStringExtra(com.sbro.emucorec.core.ps3.Ps3NativeLibraryMode.EXTRA_OPEN_DESTINATION)
            intent.removeExtra(com.sbro.emucorec.core.ps3.Ps3NativeLibraryMode.EXTRA_OPEN_DESTINATION)
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        windowConfiguration = Configuration(newConfig)
        InterfaceScale.apply(this, windowConfiguration, InterfaceScale.current)
    }

    override fun onDestroy() {
        if (::customizationPreferences.isInitialized) {
            customizationPreferences.close()
        }
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        enterImmersiveMode()
        reviewPromptJob?.cancel()
        reviewPromptJob = lifecycleScope.launch {
            delay(REVIEW_PROMPT_DELAY_MS.milliseconds)
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                inAppReviewCoordinator.attempt()
            }
        }
    }

    override fun onPause() {
        reviewPromptJob?.cancel()
        reviewPromptJob = null
        KeyboardMouseManager.cancelBindingCapture()
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            enterImmersiveMode()
            KeyboardMouseManager.refreshConnectionState()
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (KeyboardMouseManager.handleKeyBindingCapture(event)) return true
        return ShoulderButtons.handle(event) || super.dispatchKeyEvent(event)
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (KeyboardMouseManager.handleMouseBindingCapture(event)) return true
        return super.dispatchTouchEvent(event)
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (KeyboardMouseManager.handleMouseBindingCapture(event)) return true
        return super.dispatchGenericMotionEvent(event)
    }

    private fun enterImmersiveMode() {
        ImmersiveMode.apply(window)
    }

    private fun resolveWindowBackground(preferences: AppPreferences): Int {
        val nightModeMask = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        val themePackage = ThemePackageRepository.getInstance(applicationContext).find(preferences.themePackageId)
        val darkTheme = preferences.themeMode.isDark(nightModeMask == Configuration.UI_MODE_NIGHT_YES, themePackage)
        return if (darkTheme) 0xFF000000.toInt() else 0xFFF4F7FB.toInt()
    }

    private companion object {
        const val REVIEW_PROMPT_DELAY_MS = 750L
    }
}
