// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.ui.settings

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import com.sbro.emucorec.core.LocalTvUiEnvironment
import com.sbro.emucorec.tv.TvPageStart
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import com.sbro.emucorec.ui.theme.style.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sbro.emucorec.R
import com.sbro.emucorec.data.AppLanguage
import com.sbro.emucorec.ui.common.ScreenTopBar
import com.sbro.emucorec.ui.common.rememberDebouncedClick
import com.sbro.emucorec.ui.theme.ScreenHorizontalPadding
import com.sbro.emucorec.ui.theme.neon.neonShape
import com.sbro.emucorec.ui.common.FadingLazyColumn

private data class AppLanguageOption(
    val language: AppLanguage,
    val shortLabel: String,
    @param:StringRes val titleRes: Int,
    val nativeLabel: String? = null
)

private val AppLanguageOptions = listOf(
    AppLanguageOption(AppLanguage.SYSTEM, "SYS", R.string.settings_app_language_system, ""),
    AppLanguageOption(AppLanguage.ENGLISH, "EN", R.string.settings_app_language_english, "English"),
    AppLanguageOption(AppLanguage.UKRAINIAN, "UA", R.string.settings_app_language_ukrainian, "Українська"),
    AppLanguageOption(AppLanguage.RUSSIAN, "RU", R.string.settings_app_language_russian, "Русский"),
    AppLanguageOption(AppLanguage.SPANISH, "ES", R.string.settings_app_language_spanish, "Español"),
    AppLanguageOption(AppLanguage.FRENCH, "FR", R.string.settings_app_language_french, "Français"),
    AppLanguageOption(AppLanguage.GERMAN, "DE", R.string.settings_app_language_german, "Deutsch"),
    AppLanguageOption(AppLanguage.PORTUGUESE, "PT", R.string.settings_app_language_portuguese, "Português"),
    AppLanguageOption(AppLanguage.CHINESE, "繁", R.string.settings_app_language_chinese_traditional, "繁體中文"),
    AppLanguageOption(AppLanguage.HINDI, "HI", R.string.settings_app_language_hindi, "हिन्दी"),
    AppLanguageOption(AppLanguage.ITALIAN, "IT", R.string.settings_app_language_italian, "Italiano"),
    AppLanguageOption(AppLanguage.TURKISH, "TR", R.string.settings_app_language_turkish, "Türkçe"),
    AppLanguageOption(AppLanguage.ARABIC, "AR", R.string.settings_app_language_arabic, "العربية"),
    AppLanguageOption(AppLanguage.CZECH, "CS", R.string.settings_app_language_czech, "Čeština"),
    AppLanguageOption(AppLanguage.POLISH, "PL", R.string.settings_app_language_polish, "Polski"),
    AppLanguageOption(AppLanguage.JAPANESE, "JA", R.string.settings_app_language_japanese, "日本語"),
    AppLanguageOption(AppLanguage.KOREAN, "KO", R.string.settings_app_language_korean, "한국어"),
    AppLanguageOption(AppLanguage.INDONESIAN, "ID", R.string.settings_app_language_indonesian, "Bahasa Indonesia"),
    AppLanguageOption(AppLanguage.PERSIAN, "FA", R.string.settings_app_language_persian, "فارسی")
)

@Composable
@OptIn(ExperimentalLayoutApi::class)
fun AppLanguageScreen(
    onBackClick: () -> Unit,
    viewModel: SettingsViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val topInset = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val options = remember { AppLanguageOptions }
    val backClick = rememberDebouncedClick(onClick = onBackClick)

    // A TV starts at the chosen language.
    val chosen = options.indexOfFirst { it.language == uiState.appLanguage }
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = if (LocalTvUiEnvironment.current.enabled) (chosen - 1).coerceAtLeast(0) else 0
    )
    val chosenFocus = remember { FocusRequester() }
    TvPageStart { chosenFocus.requestFocus() }

    FadingLazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
        contentPadding = PaddingValues(
            start = ScreenHorizontalPadding,
            top = topInset,
            end = ScreenHorizontalPadding,
            bottom = 32.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            AppLanguageHeader(onBackClick = backClick)
        }
        items(options, key = { it.language.name }) { option ->
            AppLanguageOptionRow(
                option = option,
                selected = option.language == uiState.appLanguage,
                onClick = {
                    viewModel.updateAppLanguage(option.language)
                },
                modifier = if (option.language == uiState.appLanguage) Modifier.focusRequester(chosenFocus) else Modifier
            )
        }
    }
}

@Composable
private fun AppLanguageHeader(onBackClick: () -> Unit) {
    ScreenTopBar(
        title = stringResource(R.string.settings_language_picker_title),
        onBackClick = onBackClick,
        modifier = Modifier.padding(bottom = 8.dp)
    )
}

@Composable
private fun AppLanguageOptionRow(
    option: AppLanguageOption,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.30f)
    }
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val secondaryColor = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.74f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val subtitle = option.nativeLabel

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = neonShape(22.dp),
        color = containerColor,
        border = BorderStroke(
            1.dp,
            if (selected) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.30f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
            }
        ),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(neonShape(14.dp))
                    .background(
                        if (selected) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = option.shortLabel,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(option.titleRes),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrEmpty()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = secondaryColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (selected) {
                Spacer(
                    modifier = Modifier
                        .size(12.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape)
                )
            }
        }
    }
}
