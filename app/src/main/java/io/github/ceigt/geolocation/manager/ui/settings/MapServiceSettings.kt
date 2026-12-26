package io.github.ceigt.geolocation.manager.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.ceigt.geolocation.R
import io.github.ceigt.geolocation.data.MapProvider
import io.github.ceigt.geolocation.manager.ui.openExternalLink

private const val BAIDU_AK_CONSOLE_URL = "https://lbsyun.baidu.com/apiconsole/key#/home"
private const val BAIDU_MAP_REFERER_HOST = "appassets.androidplatform.net"
private const val AMAP_CONSOLE_URL = "https://console.amap.com/dev/key/app"
private const val GOOGLE_MAPS_CONSOLE_URL = "https://console.cloud.google.com/google/maps-apis/credentials"

@Composable
internal fun MapServiceSettings(
    provider: MapProvider,
    onProviderSelected: (MapProvider) -> Unit,
    baiduMapAk: String,
    amapWebKey: String,
    amapSecurityCode: String,
    googleMapsApiKey: String,
    onSaveBaidu: (String) -> Unit,
    onSaveAmap: (String, String) -> Unit,
    onSaveGoogle: (String) -> Unit,
    onSaved: () -> Unit,
    onClearMapCache: () -> Unit
) {
    Column {
        MapProviderSelector(provider, onProviderSelected)
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = Dimensions.SPACING_MEDIUM),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        )
        when (provider) {
            MapProvider.BAIDU -> BaiduMapAkSetting(baiduMapAk, onSaveBaidu, onSaved)
            MapProvider.AMAP -> AmapCredentialSetting(
                amapWebKey,
                amapSecurityCode,
                onSaveAmap,
                onSaved
            )
            MapProvider.GOOGLE -> GoogleCredentialSetting(
                googleMapsApiKey,
                onSaveGoogle,
                onSaved
            )
        }
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = Dimensions.SPACING_MEDIUM),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        )
        MapCacheSetting(onClearMapCache)
    }
}

@Composable
private fun MapProviderSelector(
    provider: MapProvider,
    onProviderSelected: (MapProvider) -> Unit
) {
    Column(modifier = Modifier.padding(Dimensions.SPACING_MEDIUM)) {
        Text(
            text = stringResource(R.string.setting_map_provider_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = stringResource(R.string.setting_map_provider_description),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Dimensions.SPACING_EXTRA_SMALL)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = Dimensions.SPACING_MEDIUM),
            horizontalArrangement = Arrangement.spacedBy(Dimensions.SPACING_SMALL)
        ) {
            MapProvider.entries.forEach { option ->
                val selected = option == provider
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onProviderSelected(option) },
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = stringResource(
                            when (option) {
                                MapProvider.BAIDU -> R.string.map_provider_baidu
                                MapProvider.AMAP -> R.string.map_provider_amap
                                MapProvider.GOOGLE -> R.string.map_provider_google
                            }
                        ),
                        color = if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun BaiduMapAkSetting(
    baiduMapAk: String,
    onSave: (String) -> Unit,
    onSaved: () -> Unit
) {
    val context = LocalContext.current
    var draftAk by remember(baiduMapAk) { mutableStateOf(baiduMapAk) }

    Column(modifier = Modifier.padding(Dimensions.SPACING_MEDIUM)) {
        Text(
            text = stringResource(R.string.setting_map_ak_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = stringResource(R.string.setting_map_ak_description),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Dimensions.SPACING_EXTRA_SMALL)
        )
        OutlinedTextField(
            value = draftAk,
            onValueChange = { draftAk = it },
            label = { Text(stringResource(R.string.setting_map_ak_label)) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = Dimensions.SPACING_MEDIUM)
        )
        Text(
            text = stringResource(R.string.setting_map_ak_apply_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = Dimensions.SPACING_SMALL)
        )
        Row(
            modifier = Modifier.padding(top = Dimensions.SPACING_EXTRA_SMALL),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.setting_map_ak_apply_step_one),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = stringResource(R.string.setting_map_ak_open_console),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Normal,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .padding(start = Dimensions.SPACING_SMALL)
                    .clickable {
                    context.openExternalLink(BAIDU_AK_CONSOLE_URL)
                }
            )
        }
        Text(
            text = stringResource(R.string.setting_map_ak_apply_step_two),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Dimensions.SPACING_SMALL)
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(top = Dimensions.SPACING_EXTRA_SMALL)
        ) {
            Text(
                text = stringResource(R.string.setting_map_ak_apply_step_three),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = BAIDU_MAP_REFERER_HOST,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.clickable {
                    context.getSystemService(ClipboardManager::class.java)
                        .setPrimaryClip(
                            ClipData.newPlainText("Baidu Maps Referer host", BAIDU_MAP_REFERER_HOST)
                        )
                }
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = Dimensions.SPACING_EXTRA_SMALL),
            horizontalArrangement = Arrangement.End
        ) {
            Text(
                text = stringResource(R.string.setting_map_ak_save),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .padding(vertical = 2.dp)
                    .clickable {
                    onSave(draftAk.trim())
                    onSaved()
                }
            )
        }
    }

}

@Composable
private fun AmapCredentialSetting(
    webKey: String,
    securityCode: String,
    onSave: (String, String) -> Unit,
    onSaved: () -> Unit
) {
    val context = LocalContext.current
    var draftKey by remember(webKey) { mutableStateOf(webKey) }
    var draftSecurityCode by remember(securityCode) { mutableStateOf(securityCode) }
    CredentialSection(
        title = stringResource(R.string.setting_amap_credentials_title),
        description = stringResource(R.string.setting_amap_credentials_description),
        fields = listOf(
            CredentialField(stringResource(R.string.setting_amap_web_key), draftKey) {
                draftKey = it
            },
            CredentialField(stringResource(R.string.setting_amap_security_code), draftSecurityCode) {
                draftSecurityCode = it
            }
        ),
        onOpenConsole = { context.openExternalLink(AMAP_CONSOLE_URL) },
        onSave = {
            onSave(draftKey.trim(), draftSecurityCode.trim())
            onSaved()
        }
    )
}

@Composable
private fun GoogleCredentialSetting(
    apiKey: String,
    onSave: (String) -> Unit,
    onSaved: () -> Unit
) {
    val context = LocalContext.current
    var draftKey by remember(apiKey) { mutableStateOf(apiKey) }
    CredentialSection(
        title = stringResource(R.string.setting_google_credentials_title),
        description = stringResource(R.string.setting_google_credentials_description),
        fields = listOf(
            CredentialField(stringResource(R.string.setting_google_api_key), draftKey) {
                draftKey = it
            }
        ),
        onOpenConsole = {
            context.openExternalLink(GOOGLE_MAPS_CONSOLE_URL)
        },
        onSave = {
            onSave(draftKey.trim())
            onSaved()
        }
    )
}

private data class CredentialField(
    val label: String,
    val value: String,
    val onValueChange: (String) -> Unit
)

@Composable
private fun CredentialSection(
    title: String,
    description: String,
    fields: List<CredentialField>,
    onOpenConsole: () -> Unit,
    onSave: () -> Unit
) {
    Column(modifier = Modifier.padding(Dimensions.SPACING_MEDIUM)) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(
            description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Dimensions.SPACING_EXTRA_SMALL)
        )
        fields.forEach { field ->
            OutlinedTextField(
                value = field.value,
                onValueChange = field.onValueChange,
                label = { Text(field.label) },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = Dimensions.SPACING_SMALL)
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = Dimensions.SPACING_SMALL),
            horizontalArrangement = Arrangement.End
        ) {
            Text(
                text = stringResource(R.string.setting_map_open_console),
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier
                    .padding(horizontal = Dimensions.SPACING_MEDIUM, vertical = 4.dp)
                    .clickable(onClick = onOpenConsole)
            )
            Text(
                text = stringResource(R.string.setting_map_ak_save),
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier
                    .padding(vertical = 4.dp)
                    .clickable(onClick = onSave)
            )
        }
    }
}

@Composable
private fun MapCacheSetting(onClearMapCache: () -> Unit) {
    Column(modifier = Modifier.padding(Dimensions.SPACING_MEDIUM)) {
        Text(
            text = stringResource(R.string.setting_map_cache_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = stringResource(R.string.setting_map_cache_description),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Dimensions.SPACING_EXTRA_SMALL)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = Dimensions.SPACING_EXTRA_SMALL),
            horizontalArrangement = Arrangement.End
        ) {
            Text(
                text = stringResource(R.string.setting_map_cache_clear),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .padding(vertical = 2.dp)
                    .clickable(onClick = onClearMapCache)
            )
        }
    }
}
