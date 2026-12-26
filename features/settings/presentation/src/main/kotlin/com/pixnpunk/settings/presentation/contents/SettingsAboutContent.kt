package com.pixnpunk.settings.presentation.contents

import android.widget.Toast
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.core.content.pm.PackageInfoCompat
import com.pixnpunk.settings.presentation.R
import me.zhanghai.compose.preference.preference

private const val PRIVACY_POLICY_URL = "https://qsp.org/articles/6-quasporium-privacy-policy"
private const val SOURCE_CODE_URL = "https://github.com/QSPFoundation/quasporium"

@Composable
fun SettingsAboutContent() {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val noBrowserMessage = stringResource(R.string.about_no_browser)

    val appName = remember(context) {
        context.applicationInfo.loadLabel(context.packageManager).toString()
    }
    val packageInfo = remember(context) {
        context.packageManager.getPackageInfo(context.packageName, 0)
    }

    val openUrl: (String) -> Unit = { url ->
        try {
            uriHandler.openUri(url)
        } catch (_: IllegalArgumentException) {
            Toast.makeText(context, noBrowserMessage, Toast.LENGTH_SHORT).show()
        }
    }

    LazyColumn {
        preference(
            key = "versionPref",
            icon = {
                Icon(
                    imageVector = Icons.Filled.Info,
                    contentDescription = null
                )
            },
            title = { Text(appName) },
            summary = {
                Text(
                    stringResource(
                        R.string.about_version,
                        packageInfo.versionName.orEmpty(),
                        PackageInfoCompat.getLongVersionCode(packageInfo)
                    )
                )
            }
        )
        preference(
            key = "sourceCodePref",
            icon = {
                Icon(
                    imageVector = Icons.Filled.Code,
                    contentDescription = null
                )
            },
            title = { Text(stringResource(R.string.about_source_title)) },
            onClick = { openUrl(SOURCE_CODE_URL) }
        )
        preference(
            key = "privacyPolicyPref",
            icon = {
                Icon(
                    imageVector = Icons.Filled.Policy,
                    contentDescription = null
                )
            },
            title = { Text(stringResource(R.string.about_privacy_policy_title)) },
            onClick = { openUrl(PRIVACY_POLICY_URL) }
        )
    }
}
