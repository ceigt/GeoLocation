package io.github.ceigt.geolocation.manager.ui.map

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ceigt.geolocation.R
import io.github.ceigt.geolocation.data.model.FavoriteLocation
import kotlin.math.roundToInt

@Composable
internal fun FavoriteLocationsPanel(
    favorites: List<FavoriteLocation>,
    onSelectFavorite: (FavoriteLocation) -> Unit,
    onRemoveFavorite: (FavoriteLocation) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.width(320.dp),
        shape = RoundedCornerShape(22.dp),
        color = Color(0xFFFFFFFF),
        contentColor = Color(0xFF264653),
        shadowElevation = 8.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, MapOverlayBorderColor)
    ) {
        Column(modifier = Modifier.padding(9.dp)) {
            Text(
                text = stringResource(R.string.screen_favorites),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF6C858E),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            )
            if (favorites.isEmpty()) {
                Text(
                    text = stringResource(R.string.favorites_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF789099),
                    modifier = Modifier.padding(10.dp)
                )
            } else {
                favorites.forEach { favorite ->
                    FavoriteLocationRow(
                        favorite = favorite,
                        onSelect = onSelectFavorite,
                        onRemove = onRemoveFavorite
                    )
                }
            }
        }
    }
}

@Composable
private fun FavoriteLocationRow(
    favorite: FavoriteLocation,
    onSelect: (FavoriteLocation) -> Unit,
    onRemove: (FavoriteLocation) -> Unit
) {
    val rowShape = RoundedCornerShape(14.dp)
    val deleteWidth = 76.dp
    val density = LocalDensity.current
    val deleteWidthPx = with(density) { deleteWidth.toPx() }
    var deleteVisible by remember(favorite) { mutableStateOf(false) }
    var isDragging by remember(favorite) { mutableStateOf(false) }
    var dragOffset by remember(favorite) { mutableFloatStateOf(0f) }
    val targetOffset = if (isDragging) {
        dragOffset
    } else if (deleteVisible) {
        -deleteWidthPx
    } else {
        0f
    }
    val foregroundOffset by animateFloatAsState(
        targetValue = targetOffset,
        // While dragging, snap to each pointer position. Once released, continue from that
        // exact position to the settled state instead of jumping back before animating.
        animationSpec = if (isDragging) snap() else tween(220, easing = FastOutSlowInEasing),
        label = "favoriteDeleteReveal"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(rowShape)
            .height(68.dp)
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(Color(0xFFC13B42))
                .clickable { onRemove(favorite) },
            contentAlignment = Alignment.CenterEnd
        ) {
            Text(
                text = stringResource(R.string.action_delete),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(deleteWidth)
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .offset { IntOffset(foregroundOffset.roundToInt(), 0) }
                .background(Color.White)
                .pointerInput(favorite, deleteWidthPx) {
                    detectHorizontalDragGestures(
                        onDragStart = {
                            isDragging = true
                            dragOffset = foregroundOffset
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            dragOffset = (dragOffset + dragAmount).coerceIn(-deleteWidthPx, 0f)
                            change.consume()
                        },
                        onDragEnd = {
                            deleteVisible = dragOffset <= -deleteWidthPx / 2f
                            isDragging = false
                        },
                        onDragCancel = { isDragging = false }
                    )
                }
                .clickable {
                    if (deleteVisible) deleteVisible = false else onSelect(favorite)
                }
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                modifier = Modifier.size(31.dp),
                shape = CircleShape,
                color = Color(0xFFD9F6F4),
                contentColor = Color(0xFF139F9B)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(17.dp))
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = favorite.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = favorite.address.ifBlank {
                        stringResource(R.string.coordinates_lat_lon, favorite.latitude, favorite.longitude)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF5F7780),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (favorite.address.isNotBlank()) {
                    Text(
                        text = stringResource(R.string.coordinates_lat_lon, favorite.latitude, favorite.longitude),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF789099),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun AddToFavoritesBottomSheet(
    mapViewModel: MapViewModel,
    onDismissRequest: () -> Unit,
    onAddFavorite: (name: String, address: String, latitude: Double, longitude: Double) -> Unit
) {
    val uiState by mapViewModel.uiState.collectAsStateWithLifecycle()
    val fields = uiState.addToFavoritesState
    MapModalSheet(onDismissRequest, stringResource(R.string.map_add_to_favorites)) {
        Text(stringResource(R.string.favorite_information), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Color(0xFF6A858D), modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
        FavoriteField(fields.name.value, { mapViewModel.updateAddToFavoritesField("name", it) }, stringResource(R.string.field_name), fields.name.errorMessageRes)
        FavoriteField(fields.latitude.value, { mapViewModel.updateAddToFavoritesField("latitude", it) }, stringResource(R.string.field_latitude), fields.latitude.errorMessageRes)
        FavoriteField(fields.longitude.value, { mapViewModel.updateAddToFavoritesField("longitude", it) }, stringResource(R.string.field_longitude), fields.longitude.errorMessageRes)
        if (uiState.favoriteSaveFailed) Text(stringResource(R.string.setting_save_failed), color = MaterialTheme.colorScheme.error)
        SaveFavoriteButton(stringResource(R.string.map_add_to_favorites), !uiState.savingFavorite) {
            mapViewModel.validateAndAddFavorite { name, latitude, longitude ->
                onAddFavorite(name, uiState.selectedLocationAddress.orEmpty(), latitude, longitude)
            }
        }
    }
}

@Composable
private fun FavoriteField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    errorMessageRes: Int?
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        isError = errorMessageRes != null,
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = Color.White,
            unfocusedContainerColor = Color.White,
            focusedBorderColor = Color(0xFFD9E8EB),
            unfocusedBorderColor = Color(0xFFD9E8EB)
        ),
        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
    )
    errorMessageRes?.let {
        Text(stringResource(it), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 14.dp, bottom = 8.dp))
    }
}

@Composable
private fun SaveFavoriteButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().height(52.dp).clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF237FE3),
        contentColor = Color.White,
        shadowElevation = 5.dp
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        }
    }
}
