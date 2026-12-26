package io.github.ceigt.geolocation.manager.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.ceigt.geolocation.R

internal object SettingDefinitions {
    @Composable
    fun getCategories(): Map<String, List<String>> {
        val randomizeTitle = stringResource(R.string.setting_randomize_title)
        val horizontalAccuracyTitle = stringResource(R.string.setting_horizontal_accuracy_title)
        val verticalAccuracyTitle = stringResource(R.string.setting_vertical_accuracy_title)
        val altitudeTitle = stringResource(R.string.setting_altitude_title)
        val mslTitle = stringResource(R.string.setting_msl_title)
        val mslAccuracyTitle = stringResource(R.string.setting_msl_accuracy_title)
        val speedTitle = stringResource(R.string.setting_speed_title)
        val speedAccuracyTitle = stringResource(R.string.setting_speed_accuracy_title)

        return mapOf(
            stringResource(R.string.category_location) to listOf(
                randomizeTitle,
                horizontalAccuracyTitle,
                verticalAccuracyTitle
            ),
            stringResource(R.string.category_altitude) to listOf(
                altitudeTitle,
                mslTitle,
                mslAccuracyTitle
            ),
            stringResource(R.string.category_movement) to listOf(
                speedTitle,
                speedAccuracyTitle
            )
        )
    }

    @Composable
    fun getSettings(viewModel: SettingsViewModel): List<SettingData> = listOf(
        DoubleSettingData(
            title = stringResource(R.string.setting_randomize_title),
            description = stringResource(R.string.setting_randomize_description),
            useValueState = viewModel.useRandomize.collectAsState(),
            valueState = viewModel.randomizeRadius.collectAsState(),
            setUseValue = viewModel::setUseRandomize,
            setValue = viewModel::setRandomizeRadius,
            label = stringResource(R.string.setting_randomize_radius_label),
            unit = "m",
            minValue = 0f,
            maxValue = 2000f,
            step = 0.1f
        ),
        DoubleSettingData(
            title = stringResource(R.string.setting_horizontal_accuracy_title),
            description = stringResource(R.string.setting_horizontal_accuracy_description),
            useValueState = viewModel.useAccuracy.collectAsState(),
            valueState = viewModel.accuracy.collectAsState(),
            setUseValue = viewModel::setUseAccuracy,
            setValue = viewModel::setAccuracy,
            label = stringResource(R.string.setting_horizontal_accuracy_label),
            unit = "m",
            minValue = 0f,
            maxValue = 100f,
            step = 1f
        ),
        FloatSettingData(
            title = stringResource(R.string.setting_vertical_accuracy_title),
            description = stringResource(R.string.setting_vertical_accuracy_description),
            useValueState = viewModel.useVerticalAccuracy.collectAsState(),
            valueState = viewModel.verticalAccuracy.collectAsState(),
            setUseValue = viewModel::setUseVerticalAccuracy,
            setValue = viewModel::setVerticalAccuracy,
            label = stringResource(R.string.setting_vertical_accuracy_label),
            unit = "m",
            minValue = 0f,
            maxValue = 100f,
            step = 1f
        ),
        DoubleSettingData(
            title = stringResource(R.string.setting_altitude_title),
            description = stringResource(R.string.setting_altitude_description),
            useValueState = viewModel.useAltitude.collectAsState(),
            valueState = viewModel.altitude.collectAsState(),
            setUseValue = viewModel::setUseAltitude,
            setValue = viewModel::setAltitude,
            label = stringResource(R.string.setting_altitude_label),
            unit = "m",
            minValue = 0f,
            maxValue = 2000f,
            step = 0.5f
        ),
        DoubleSettingData(
            title = stringResource(R.string.setting_msl_title),
            description = stringResource(R.string.setting_msl_description),
            useValueState = viewModel.useMeanSeaLevel.collectAsState(),
            valueState = viewModel.meanSeaLevel.collectAsState(),
            setUseValue = viewModel::setUseMeanSeaLevel,
            setValue = viewModel::setMeanSeaLevel,
            label = stringResource(R.string.setting_msl_label),
            unit = "m",
            minValue = -400f,
            maxValue = 2000f,
            step = 0.5f
        ),
        FloatSettingData(
            title = stringResource(R.string.setting_msl_accuracy_title),
            description = stringResource(R.string.setting_msl_accuracy_description),
            useValueState = viewModel.useMeanSeaLevelAccuracy.collectAsState(),
            valueState = viewModel.meanSeaLevelAccuracy.collectAsState(),
            setUseValue = viewModel::setUseMeanSeaLevelAccuracy,
            setValue = viewModel::setMeanSeaLevelAccuracy,
            label = stringResource(R.string.setting_msl_accuracy_label),
            unit = "m",
            minValue = 0f,
            maxValue = 100f,
            step = 1f
        ),
        FloatSettingData(
            title = stringResource(R.string.setting_speed_title),
            description = stringResource(R.string.setting_speed_description),
            useValueState = viewModel.useSpeed.collectAsState(),
            valueState = viewModel.speed.collectAsState(),
            setUseValue = viewModel::setUseSpeed,
            setValue = viewModel::setSpeed,
            label = stringResource(R.string.setting_speed_label),
            unit = "m/s",
            minValue = 0f,
            maxValue = 30f,
            step = 0.1f
        ),
        FloatSettingData(
            title = stringResource(R.string.setting_speed_accuracy_title),
            description = stringResource(R.string.setting_speed_accuracy_description),
            useValueState = viewModel.useSpeedAccuracy.collectAsState(),
            valueState = viewModel.speedAccuracy.collectAsState(),
            setUseValue = viewModel::setUseSpeedAccuracy,
            setValue = viewModel::setSpeedAccuracy,
            label = stringResource(R.string.setting_speed_accuracy_label),
            unit = "m/s",
            minValue = 0f,
            maxValue = 100f,
            step = 1f
        )
    )
}

sealed class SettingData {
    abstract val title: String
    abstract val description: String
    abstract val useValueState: State<Boolean>
    abstract val setUseValue: (Boolean) -> Unit
    abstract val label: String
    abstract val unit: String
    abstract val minValue: Float
    abstract val maxValue: Float
    abstract val step: Float
}

data class DoubleSettingData(
    override val title: String,
    override val description: String,
    override val useValueState: State<Boolean>,
    val valueState: State<Double>,
    override val setUseValue: (Boolean) -> Unit,
    val setValue: (Double) -> Unit,
    override val label: String,
    override val unit: String,
    override val minValue: Float,
    override val maxValue: Float,
    override val step: Float
) : SettingData()

data class FloatSettingData(
    override val title: String,
    override val description: String,
    override val useValueState: State<Boolean>,
    val valueState: State<Float>,
    override val setUseValue: (Boolean) -> Unit,
    val setValue: (Float) -> Unit,
    override val label: String,
    override val unit: String,
    override val minValue: Float,
    override val maxValue: Float,
    override val step: Float
) : SettingData()
