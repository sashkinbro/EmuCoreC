package com.sbro.emucorec.ui.common

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.isDirectory
import kotlin.io.path.readText
import org.junit.Assert.assertTrue
import org.junit.Test

class ImmersiveInsetsContractTest {
    @Test
    fun fullscreenScreensKeepPersistentCameraSafeInsets() {
        val sourceRoot = locateSourceRoot()
        val transientStatusInset = Regex(
            """WindowInsets\.statusBars(?!IgnoringVisibility)|\.statusBarsPadding\("""
        )

        val offenders = Files.walk(sourceRoot).use { paths ->
            paths
                .filter { it.toString().endsWith(".kt") }
                .filter { transientStatusInset.containsMatchIn(it.readText()) }
                .map { sourceRoot.relativize(it).toString() }
                .sorted()
                .toList()
        }

        assertTrue(
            "Fullscreen screens must reserve statusBarsIgnoringVisibility for camera safety: $offenders",
            offenders.isEmpty()
        )

        val emulationMenu = sourceRoot
            .resolve("com/sbro/emucorec/ui/emulation/EmulationMenu.kt")
            .readText()
        val menuLayout = sourceRoot
            .resolve("com/sbro/emucorec/ui/emulation/GameMenuLayout.kt")
            .readText()
        assertTrue(
            "The sidebar must render its content and navigation rail as separate surfaces",
            "Spacer(modifier = Modifier.width(12.dp))" in menuLayout &&
                ".width(74.dp)" in menuLayout &&
                ".widthIn(min = 300.dp, max = 420.dp)" in menuLayout
        )
        val emulationOverlay = sourceRoot
            .resolve("com/sbro/emucorec/ui/emulation/EmulationOverlay.kt")
            .readText()
        assertTrue(
            "The game menu must keep fixed spacing from the top, right and bottom edges (wider on tablets)",
            "val menuVerticalMargin = if (LocalConfiguration.current.screenHeightDp >= 600) 28.dp else 16.dp" in menuLayout &&
                "end = 16.dp + rightInset, top = menuVerticalMargin, bottom = menuVerticalMargin" in menuLayout
        )
        assertTrue(
            "The game menu spacing must not expand with system safe-area insets",
            "menuSafePadding" !in emulationOverlay &&
                "GameMenuMinimumEdgePadding" !in emulationOverlay
        )
        assertTrue(
            "The quick-bar island must stay at its original 12 dp top position",
            "modifier = modifier.padding(top = 12.dp)" in emulationMenu
        )

        listOf(
            "library/LibraryScreen.kt",
            "catalog/CatalogScreen.kt",
            "detail/GameDetailScreen.kt",
            "setup/SetupScreen.kt",
            "profile/ProfileScreen.kt",
            "saves/SaveDataScreen.kt",
            "playtime/PlayTimeScreen.kt",
            "achievements/AchievementsScreen.kt",
            "gamemanager/GameManagerScreen.kt",
            "settings/AppLanguageScreen.kt",
            "settings/GpuDriverScreen.kt",
            "settings/SettingsScreen.kt"
        ).forEach { relativePath ->
            val source = sourceRoot
                .resolve("com/sbro/emucorec/ui/$relativePath")
                .readText()
            assertTrue(
                "$relativePath must derive its top inset directly from the persistent safe area",
                Regex(
                    """val topInset = WindowInsets\.statusBarsIgnoringVisibility\.asPaddingValues\(\)\.calculateTopPadding\(\)"""
                ).containsMatchIn(source)
            )
        }
    }

    private fun locateSourceRoot(): Path {
        val workingDirectory = Path.of(System.getProperty("user.dir"))
        return sequenceOf(
            workingDirectory.resolve("src/main/java"),
            workingDirectory.resolve("app/src/main/java")
        ).firstOrNull(Path::isDirectory)
            ?: error("Unable to locate app/src/main/java from $workingDirectory")
    }
}
