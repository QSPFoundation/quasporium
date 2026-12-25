package com.pixnpunk.settings.presentation.contents

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Height
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.core.os.LocaleListCompat
import com.pixnpunk.dto.AppThemeMode
import com.pixnpunk.dto.BinaryPrefFormat
import com.pixnpunk.dto.NativeLib
import com.pixnpunk.settings.domain.model.PrefKeys
import com.pixnpunk.settings.presentation.AppLanguage
import com.pixnpunk.settings.presentation.R
import me.zhanghai.compose.preference.ListPreference
import me.zhanghai.compose.preference.listPreference
import me.zhanghai.compose.preference.switchPreference

@Composable
fun SettingsGeneralContent(
    isLocalSettings: Boolean,
    isTelemetryAvailable: Boolean
) {
    val themeLabels = mapOf(
        AppThemeMode.SYSTEM to stringResource(R.string.settings_theme_system),
        AppThemeMode.LIGHT to stringResource(R.string.settings_theme_light),
        AppThemeMode.DARK to stringResource(R.string.settings_theme_dark)
    )
    val legacyEngineLabel = stringResource(R.string.settings_engine_legacy, "5.7.0")
    val languageLabels = mapOf(
        AppLanguage.SYSTEM to stringResource(R.string.settings_language_system),
        AppLanguage.ENGLISH to stringResource(R.string.settings_language_english),
        AppLanguage.RUSSIAN to stringResource(R.string.settings_language_russian)
    )
    val sizeUnitLabels = mapOf(
        BinaryPrefFormat.SI to stringResource(R.string.settings_size_units_si),
        BinaryPrefFormat.ISO to stringResource(R.string.settings_size_units_iso)
    )

    LazyColumn {
        if (!isLocalSettings) {
            listPreference(
                key = PrefKeys.APP_THEME,
                icon = {
                    Icon(
                        imageVector = Icons.Default.DarkMode,
                        contentDescription = null
                    )
                },
                defaultValue = AppThemeMode.SYSTEM.toString(),
                values = AppThemeMode.entries.map { it.toString() },
                valueToText = {
                    AnnotatedString(
                        themeLabels.getValue(AppThemeMode.valueOf(it))
                    )
                },
                title = { Text(stringResource(R.string.theme_list_title)) }
            )
            item {
                var language by remember {
                    mutableStateOf(
                        AppLanguage.fromLanguageTags(
                            AppCompatDelegate.getApplicationLocales().toLanguageTags()
                        )
                    )
                }
                ListPreference(
                    value = language,
                    onValueChange = {
                        language = it
                        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(it.tag))
                    },
                    values = AppLanguage.entries,
                    title = { Text(stringResource(R.string.settings_language_title)) },
                    icon = {
                        Icon(
                            imageVector = Icons.Default.Language,
                            contentDescription = null
                        )
                    },
                    summary = { Text(languageLabels.getValue(language)) },
                    valueToText = { AnnotatedString(languageLabels.getValue(it)) }
                )
            }
        }
        listPreference(
            key = PrefKeys.LIB_VERSION,
            icon = {
                Icon(
                    imageVector = Icons.Default.Book,
                    contentDescription = null
                )
            },
            defaultValue = NativeLib.QSPLEGACY.name,
            values = NativeLib.entries.map { it.toString() },
            valueToText = {
                AnnotatedString(
                    when (NativeLib.valueOf(it)) {
                        NativeLib.QSPNEW -> "5.9.6"
                        NativeLib.QSP -> "5.9.5"
                        NativeLib.QSPLEGACY -> legacyEngineLabel
                    }
                )
            },
            title = {
                Text(
                    if (isLocalSettings) {
                        stringResource(R.string.local_library_version_list_title)
                    } else {
                        stringResource(R.string.global_library_version_list_title)
                    }
                )
            }
        )
        listPreference(
            key = PrefKeys.BINARY_PREF,
            icon = {
                Icon(
                    imageVector = Icons.Default.Code,
                    contentDescription = null
                )
            },
            defaultValue = BinaryPrefFormat.SI.name,
            values = BinaryPrefFormat.entries.map { it.toString() },
            valueToText = {
                AnnotatedString(
                    sizeUnitLabels.getValue(BinaryPrefFormat.valueOf(it))
                )
            },
            title = { Text(stringResource(R.string.prefixes_list_title)) }
        )
        listPreference(
            key = PrefKeys.ACTS_COUNT,
            icon = {
                Icon(
                    imageVector = Icons.Default.Height,
                    contentDescription = null
                )
            },
            defaultValue = 3,
            values = listOf(3, 4, 5, 6),
            title = { Text(stringResource(R.string.count_action_list_title)) }
        )
        switchPreference(
            key = PrefKeys.IMMERSIVE_MODE,
            icon = {
                Icon(
                    imageVector = Icons.Default.Fullscreen,
                    contentDescription = null
                )
            },
            defaultValue = true,
            title = { Text(stringResource(R.string.immersive_switch_title)) }
        )
        if (isLocalSettings) {
            switchPreference(
                key = PrefKeys.LINK_CONFIRM,
                icon = {
                    Icon(
                        imageVector = Icons.Default.Link,
                        contentDescription = null
                    )
                },
                defaultValue = true,
                title = { Text(stringResource(R.string.link_confirm_switch_title)) }
            )
        }

        if (!isLocalSettings && isTelemetryAvailable) {
            switchPreference(
                key = PrefKeys.USAGE_STATS,
                icon = {
                    Icon(
                        imageVector = Icons.Default.QueryStats,
                        contentDescription = null
                    )
                },
                defaultValue = false,
                title = { Text(stringResource(R.string.usage_stats_switch_title)) },
            )
            switchPreference(
                key = PrefKeys.CRASH_REPORTS,
                icon = {
                    Icon(
                        imageVector = Icons.Default.BugReport,
                        contentDescription = null
                    )
                },
                defaultValue = true,
                title = { Text(stringResource(R.string.crash_reports_switch_title)) },
            )
        }
    }
}
