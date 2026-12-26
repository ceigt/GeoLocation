package io.github.ceigt.geolocation.manager.ui.settings

import android.app.Activity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.ceigt.geolocation.R
import io.github.ceigt.geolocation.manager.playback.LocationMode
import io.github.ceigt.geolocation.manager.localization.LanguageOption
import io.github.ceigt.geolocation.manager.localization.LocaleController
import io.github.ceigt.geolocation.manager.map.WebMapCache
import kotlinx.coroutines.launch

internal object Dimensions {
    val SPACING_EXTRA_SMALL = 4.dp
    val SPACING_SMALL = 8.dp
    val SPACING_MEDIUM = 16.dp
    val SPACING_LARGE = 24.dp
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsBottomSheet(
    onDismissRequest: () -> Unit,
    settingsViewModel: SettingsViewModel = viewModel()
) {
    val context = LocalContext.current
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val maxSheetHeight = (screenHeight - 116.dp).coerceAtLeast(320.dp)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val focusManager = LocalFocusManager.current
    val scrollState = rememberScrollState()
    val allSettings = SettingDefinitions.getSettings(settingsViewModel)
    val failedSaveRevision by settingsViewModel.failedSaveRevision.collectAsState()
    val mapSettings by settingsViewModel.mapSettings.collectAsState()
    val categories = SettingDefinitions.getCategories()
    val selectedLanguage = LanguageOption.fromTag(settingsViewModel.languageTag.collectAsState().value)
    val snackbarHostState = remember { SnackbarHostState() }
    val cacheScope = rememberCoroutineScope()
    var missingSystemScopePackages by remember { mutableStateOf<List<String>?>(null) }
    var targetAppScopeRequired by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        settingsViewModel.saveError.collect { failed ->
            if (failed) {
                snackbarHostState.showSnackbar(context.getString(R.string.setting_save_failed))
                settingsViewModel.clearSaveError()
            }
        }
    }

    LaunchedEffect(Unit) {
        settingsViewModel.systemHooksEvents.collect { event ->
            when (event) {
                is SystemHooksEvent.UnsupportedSystemVersion ->
                    snackbarHostState.showSnackbar(context.getString(R.string.system_hooks_unsupported_version))
                is SystemHooksEvent.ModuleNotActive ->
                    snackbarHostState.showSnackbar(context.getString(R.string.system_hooks_module_inactive))
                is SystemHooksEvent.TargetAppScopeRequired ->
                    targetAppScopeRequired = true
                is SystemHooksEvent.ScopeSetupRequired ->
                    missingSystemScopePackages = event.missingPackages
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = Modifier,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = Color(0xFFF5FBFC),
        scrimColor = Color.Transparent,
        dragHandle = null
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxSheetHeight)
                .padding(horizontal = Dimensions.SPACING_MEDIUM)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() }
                    ) { focusManager.clearFocus() }
                    .padding(bottom = Dimensions.SPACING_LARGE)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.screen_settings),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                        color = Color(0xFF203F4C)
                    )
                    Surface(
                        modifier = Modifier.size(32.dp),
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFFE4F0F3),
                        contentColor = Color(0xFF55717C)
                    ) {
                        IconButton(onClick = onDismissRequest) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.cd_back))
                        }
                    }
                }

                SettingsSheetSection(stringResource(R.string.category_language)) {
                    LanguageSettingItem(
                        selectedLanguage = selectedLanguage,
                        onLanguageSelected = { option ->
                            settingsViewModel.setLanguageTag(option.tag)
                            LocaleController.persistLanguageTag(context, option.tag)
                            (context as? Activity)?.recreate()
                        }
                    )
                }
                SettingsSheetSection(stringResource(R.string.category_notifications)) {
                    BooleanSettingItem(
                        title = stringResource(R.string.setting_hide_toast_title),
                        description = stringResource(R.string.setting_hide_toast_description),
                        checked = settingsViewModel.hideFakeLocationToast.collectAsState().value,
                        onCheckedChange = settingsViewModel::setHideFakeLocationToast
                    )
                }
                SettingsSheetSection(stringResource(R.string.category_external_control)) {
                    BooleanSettingItem(
                        title = stringResource(R.string.setting_external_broadcast_title),
                        description = stringResource(R.string.setting_external_broadcast_description),
                        checked = settingsViewModel.enableBroadcastControl.collectAsState().value,
                        onCheckedChange = settingsViewModel::setEnableBroadcastControl
                    )
                }
                SettingsSheetSection(stringResource(R.string.category_location_mode)) {
                    LocationModeSelector(
                        selectedMode = settingsViewModel.locationMode.collectAsState().value,
                        onModeSelected = settingsViewModel::selectLocationMode
                    )
                }
                SettingsSheetSection(stringResource(R.string.category_map_service)) {
                    mapSettings?.let { config ->
                        if (config.provider in config.unreadable) {
                            Text(stringResource(R.string.map_credential_error))
                        }
                        MapServiceSettings(
                            provider = config.provider,
                            onProviderSelected = settingsViewModel::setMapProvider,
                            baiduMapAk = config.baidu,
                            amapWebKey = config.amap.webKey,
                            amapSecurityCode = config.amap.securityCode,
                            googleMapsApiKey = config.google,
                            onSaveBaidu = settingsViewModel::setBaiduMapAk,
                            onSaveAmap = settingsViewModel::setAmapCredentials,
                            onSaveGoogle = settingsViewModel::setGoogleMapsApiKey,
                            onSaved = {
                                cacheScope.launch {
                                    snackbarHostState.showSnackbar(context.getString(R.string.setting_save_requested))
                                }
                            },
                            onClearMapCache = {
                                cacheScope.launch {
                                    WebMapCache.clear(context)
                                    snackbarHostState.showSnackbar(context.getString(R.string.setting_map_cache_cleared))
                                }
                            }
                        )
                    }
                }
                categories.forEach { (category, settingsInCategory) ->
                    SettingsSheetSection(category) {
                        settingsInCategory.forEachIndexed { index, settingTitle ->
                            when (val setting = allSettings.find { it.title == settingTitle }) {
                                is DoubleSettingData -> DoubleSettingComposable(setting, failedSaveRevision)
                                is FloatSettingData -> FloatSettingComposable(setting, failedSaveRevision)
                                null -> Unit
                            }
                            if (index != settingsInCategory.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = Dimensions.SPACING_SMALL),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                )
                            }
                        }
                    }
                }
            }
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
        missingSystemScopePackages?.let { missingPackages ->
            AlertDialog(
                onDismissRequest = { missingSystemScopePackages = null },
                title = { Text(stringResource(R.string.system_hooks_scope_required_title)) },
                text = { Text(stringResource(R.string.system_hooks_scope_required_message, missingPackages.joinToString(", "))) },
                confirmButton = {
                    TextButton(onClick = { missingSystemScopePackages = null }) {
                        Text(stringResource(R.string.action_ok))
                    }
                }
            )
        }
        if (targetAppScopeRequired) {
            AlertDialog(
                onDismissRequest = { targetAppScopeRequired = false },
                title = { Text(stringResource(R.string.system_hooks_target_app_required_title)) },
                text = { Text(stringResource(R.string.system_hooks_target_app_required_message)) },
                confirmButton = {
                    TextButton(onClick = { targetAppScopeRequired = false }) {
                        Text(stringResource(R.string.action_ok))
                    }
                }
            )
        }
    }
}

@Composable
private fun SettingsSheetSection(
    title: String,
    content: @Composable () -> Unit
) {
    CategoryHeader(title)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = Dimensions.SPACING_MEDIUM),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) { content() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LanguageSettingItem(
    selectedLanguage: LanguageOption,
    onLanguageSelected: (LanguageOption) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(Dimensions.SPACING_SMALL)
    ) {
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = !expanded }
        ) {
            Row(
                modifier = Modifier
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled = true)
                    .fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.setting_language_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = stringResource(R.string.setting_language_description),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = Dimensions.SPACING_EXTRA_SMALL)
                    )
                }
                Text(
                    text = stringResource(selectedLanguage.labelRes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
            }
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                LanguageOption.entries.forEach { option ->
                    DropdownMenuItem(
                        text = {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(option.labelRes),
                                    modifier = Modifier.weight(1f)
                                )
                                if (option == selectedLanguage) {
                                    Text(
                                        text = "✓",
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        },
                        onClick = {
                            expanded = false
                            onLanguageSelected(option)
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun CategoryHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = Color(0xFF617570),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 6.dp, bottom = Dimensions.SPACING_SMALL)
    )
}

@Composable
private fun LocationModeSelector(
    selectedMode: LocationMode,
    onModeSelected: (LocationMode) -> Unit
) {
    Column(modifier = Modifier.padding(Dimensions.SPACING_SMALL)) {
        LocationModeOption(
            title = stringResource(R.string.location_mode_application_title),
            description = stringResource(R.string.location_mode_application_description),
            selected = selectedMode == LocationMode.APPLICATION_HOOK,
            onClick = { onModeSelected(LocationMode.APPLICATION_HOOK) }
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        LocationModeOption(
            title = stringResource(R.string.location_mode_system_title),
            description = stringResource(R.string.location_mode_system_description),
            selected = selectedMode == LocationMode.SYSTEM_HOOK,
            onClick = { onModeSelected(LocationMode.SYSTEM_HOOK) }
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        LocationModeOption(
            title = stringResource(R.string.location_mode_mock_provider_title),
            description = stringResource(R.string.location_mode_mock_provider_description),
            selected = selectedMode == LocationMode.MOCK_PROVIDER,
            onClick = { onModeSelected(LocationMode.MOCK_PROVIDER) }
        )
    }
}

@Composable
private fun LocationModeOption(
    title: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = Dimensions.SPACING_MEDIUM),
        verticalAlignment = Alignment.Top
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
            modifier = Modifier.padding(end = Dimensions.SPACING_SMALL)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Dimensions.SPACING_EXTRA_SMALL)
            )
        }
    }
}
