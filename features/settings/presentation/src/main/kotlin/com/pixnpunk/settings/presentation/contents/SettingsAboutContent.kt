package com.pixnpunk.settings.presentation.contents

import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Balance
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.pm.PackageInfoCompat
import com.pixnpunk.settings.presentation.LegalDocument
import com.pixnpunk.settings.presentation.R
import com.pixnpunk.settings.presentation.RealSettingsComponent
import me.zhanghai.compose.preference.preference

private const val PRIVACY_POLICY_URL = "https://qsp.org/articles/6-quasporium-privacy-policy"
private const val SOURCE_CODE_URL = "https://github.com/QSPFoundation/quasporium"

@Composable
fun SettingsAboutContent(
    moveToChild: (RealSettingsComponent.ChildConfig) -> Unit
) {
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

    Column {
        LazyColumn(modifier = Modifier.weight(1f)) {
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
            preference(
                key = "licensePref",
                icon = {
                    Icon(
                        imageVector = Icons.Filled.Balance,
                        contentDescription = null
                    )
                },
                title = { Text(stringResource(R.string.about_license_title)) },
                onClick = { moveToChild(RealSettingsComponent.ChildConfig.Legal(LegalDocument.LICENSE)) }
            )
            preference(
                key = "licenseExceptionPref",
                icon = {
                    Icon(
                        imageVector = Icons.Filled.Extension,
                        contentDescription = null
                    )
                },
                title = { Text(stringResource(R.string.about_exception_title)) },
                onClick = { moveToChild(RealSettingsComponent.ChildConfig.Legal(LegalDocument.LICENSE_EXCEPTION)) }
            )
        }
        Text(
            text = stringResource(R.string.about_copyright),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}
