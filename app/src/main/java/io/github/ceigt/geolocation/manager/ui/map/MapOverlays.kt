package io.github.ceigt.geolocation.manager.ui.map

import io.github.ceigt.geolocation.data.geo.GeoPoint

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import io.github.ceigt.geolocation.R

@Composable
internal fun BaiduMapQuotaDialog(
    onDismiss: () -> Unit,
    onOpenMapService: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            shape = RoundedCornerShape(28.dp),
            color = Color(0xFFFBFDFC),
            shadowElevation = 18.dp
        ) {
            Column(modifier = Modifier.padding(start = 28.dp, top = 28.dp, end = 28.dp, bottom = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        modifier = Modifier.size(34.dp),
                        shape = CircleShape,
                        color = Color(0xFFFFF2D6),
                        contentColor = Color(0xFFA86D13)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                    Text(
                        text = stringResource(R.string.map_quota_dialog_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF1C2927),
                        modifier = Modifier.padding(start = 13.dp)
                    )
                }
                Text(
                    text = stringResource(R.string.map_quota_dialog_message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFF52615E),
                    modifier = Modifier.padding(top = 22.dp)
                )
                Text(
                    text = stringResource(R.string.map_quota_dialog_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFF52615E),
                    modifier = Modifier.padding(top = 12.dp)
                )
                HorizontalDivider(
                    color = Color(0xFFE1E8E5),
                    modifier = Modifier.padding(top = 23.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.map_quota_dialog_dismiss))
                    }
                    TextButton(onClick = onOpenMapService) {
                        Text(
                            text = stringResource(R.string.map_quota_dialog_open_settings),
                            color = Color(0xFF28766A)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ModuleInactiveBanner(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, Color(0xFFE67C68), RoundedCornerShape(18.dp)),
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFFFFE8E3),
        contentColor = Color(0xFF8B2E20),
        shadowElevation = 6.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Info,
                contentDescription = null,
                modifier = Modifier.size(24.dp)
            )
            Text(
                text = stringResource(R.string.module_inactive_banner),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
internal fun MapMyLocationButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        MapSideActionButton(MapSideAction.MyLocation, stringResource(R.string.cd_center), onClick)
        Text(stringResource(R.string.map_my_location), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = Color(0xFF58727D), modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
internal fun MapTargetAppsButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        MapSideActionButton(MapSideAction.TargetApps, stringResource(R.string.screen_target_apps), onClick)
        Text(stringResource(R.string.screen_target_apps), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = Color(0xFF58727D), modifier = Modifier.padding(top = 4.dp))
    }
}

private enum class MapSideAction { TargetApps, MyLocation }

@Composable
private fun MapSideActionButton(
    type: MapSideAction,
    contentDescription: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier.size(49.dp),
        shape = CircleShape,
        color = Color.White,
        contentColor = Color(0xFF174150),
        shadowElevation = 8.dp
    ) {
        Box(
            modifier = Modifier.fillMaxSize().clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(22.dp)) {
                val unit = size.minDimension / 24f
                fun point(x: Float, y: Float) = Offset(x * unit, y * unit)
                val stroke = Stroke(width = 1.8f * unit)
                when (type) {
                    MapSideAction.TargetApps -> {
                        listOf(5f to 5f, 14f to 5f, 5f to 14f, 14f to 14f).forEach { (x, y) ->
                            drawRoundRect(
                                color = Color(0xFF174150),
                                topLeft = point(x, y),
                                size = androidx.compose.ui.geometry.Size(5f * unit, 5f * unit),
                                cornerRadius = CornerRadius(1f * unit),
                                style = stroke
                            )
                        }
                    }
                    MapSideAction.MyLocation -> {
                        drawCircle(Color(0xFF174150), radius = 6.2f * unit, center = point(12f, 12f), style = stroke)
                        drawCircle(Color(0xFF174150), radius = 1.7f * unit, center = point(12f, 12f))
                        drawLine(Color(0xFF174150), point(12f, 2f), point(12f, 5f), strokeWidth = 1.6f * unit)
                        drawLine(Color(0xFF174150), point(12f, 19f), point(12f, 22f), strokeWidth = 1.6f * unit)
                        drawLine(Color(0xFF174150), point(2f, 12f), point(5f, 12f), strokeWidth = 1.6f * unit)
                        drawLine(Color(0xFF174150), point(19f, 12f), point(22f, 12f), strokeWidth = 1.6f * unit)
                    }
                }
            }
        }
    }
}

@Composable
internal fun MapPlayButton(
    isPlaying: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isStarting: Boolean = false
) {
    val shape = CircleShape
    val background = if (enabled) {
        Brush.linearGradient(
            if (isPlaying) listOf(Color(0xFFFF5B76), Color(0xFFE51F48))
            else listOf(Color(0xFF14B9F4), Color(0xFF8751DE))
        )
    } else {
        Brush.linearGradient(
            listOf(
                Color(0xFFDDE6E3),
                Color(0xFFC7D3D0)
            )
        )
    }
    val outerRingColor = when {
        !enabled -> Color(0x4D96AAA9)
        isPlaying -> Color(0x70FF5B76)
        else -> Color(0x7053D6F6)
    }
    Box(
        modifier = modifier
            .size(122.dp)
            .border(
                1.dp,
                outerRingColor,
                CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(96.dp)
                .shadow(18.dp, shape, clip = false)
                .clip(shape)
                .background(background)
                .border(1.dp, Color.White.copy(alpha = 0.65f), CircleShape)
                .clickable(enabled = enabled, onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (isStarting) stringResource(R.string.map_waiting_cancel) else if (isPlaying) stringResource(R.string.map_stop_simulation) else stringResource(R.string.map_start_simulation),
                style = MaterialTheme.typography.titleMedium,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = if (enabled) Color.White else Color(0xFF73817D),
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
internal fun MapLocationInfo(
    lastClickedLocation: GeoPoint?,
    selectedLocationAddress: String?,
    selectedLocationPoiTitle: String?,
    isAddressLoading: Boolean,
    addressMessageRes: Int?,
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    val title = when {
        lastClickedLocation == null -> stringResource(R.string.map_status_waiting)
        !selectedLocationPoiTitle.isNullOrBlank() -> selectedLocationPoiTitle
        !selectedLocationAddress.isNullOrBlank() -> selectedLocationAddress.toAddressLeafLabel()
        isAddressLoading -> stringResource(R.string.map_status_address_loading)
        addressMessageRes != null -> stringResource(addressMessageRes)
        else -> stringResource(R.string.map_status_address_unavailable)
    }
    val address = selectedLocationAddress?.takeIf { it.isNotBlank() }
    val coordinates = lastClickedLocation?.let {
        stringResource(R.string.map_status_coordinates, it.latitude, it.longitude)
    }
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = if (isPlaying) stringResource(R.string.map_status_active) else stringResource(R.string.map_status_selected),
            style = MaterialTheme.typography.labelSmall,
            color = if (isPlaying) Color(0xFFF14E66) else Color(0xFF168F8A),
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = Color(0xFF183B49),
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        address?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = Color(0xFF69838D), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        coordinates?.let {
            Text(it, style = MaterialTheme.typography.labelSmall, color = Color(0xFF8097A0), textAlign = TextAlign.Center)
        }
    }
}

/** The POI-formatted address is stored as the final segment after the administrative prefix. */
private fun String.toAddressLeafLabel(): String {
    val trimmed = trim()
    return trimmed.substringAfterLast(" · ").trim().ifBlank { trimmed }
}
