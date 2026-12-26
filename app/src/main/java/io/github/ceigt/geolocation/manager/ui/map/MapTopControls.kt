package io.github.ceigt.geolocation.manager.ui.map

import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.ceigt.geolocation.R
import io.github.ceigt.geolocation.data.model.FavoriteLocation

internal val MapOverlayBorderColor = Color(0xFFD8E7EB)
// Top controls sit directly on the map: use a quiet translucent surface and a hairline border
// instead of an elevation shadow, so the map remains the visual ground plane.
private val MapTopControlSurfaceColor = Color(0xF2FFFFFF)

@Composable
internal fun MapTopControls(
    query: String,
    searchEnabled: Boolean,
    isLoading: Boolean,
    results: List<PlaceSearchResult>,
    errorMessageRes: Int?,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onClear: () -> Unit,
    onResultClick: (PlaceSearchResult) -> Unit,
    showOptionsMenu: Boolean,
    onShowOptionsMenuChange: (Boolean) -> Unit,
    onCenterMap: () -> Unit,
    onAddFavorite: () -> Unit,
    favorites: List<FavoriteLocation>,
    showFavoritesPanel: Boolean,
    onShowFavoritesPanelChange: (Boolean) -> Unit,
    onSelectFavorite: (FavoriteLocation) -> Unit,
    onRemoveFavorite: (FavoriteLocation) -> Unit,
    onOpenTargetApps: () -> Unit,
    onOpenSettings: () -> Unit,
    onClearLocation: () -> Unit,
    clearLocationEnabled: Boolean,
    onShowSponsor: () -> Unit,
    onOpenProject: () -> Unit,
    onShowAbout: () -> Unit,
    onDismissSearch: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxWidth()) {
        MapSearchPanel(
            query = query,
            searchEnabled = searchEnabled,
            isLoading = isLoading,
            results = results,
            errorMessageRes = errorMessageRes,
            onQueryChange = onQueryChange,
            onSearch = onSearch,
            onClear = onClear,
            onResultClick = onResultClick,
            modifier = Modifier.fillMaxWidth(),
            searchFieldModifier = Modifier
                .fillMaxWidth()
                .padding(end = 132.dp)
        )

        Row(
            modifier = Modifier.align(Alignment.TopEnd),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                modifier = Modifier.size(56.dp),
                shape = CircleShape,
                color = MapTopControlSurfaceColor,
                contentColor = Color(0xFF174150),
                border = androidx.compose.foundation.BorderStroke(1.dp, MapOverlayBorderColor)
            ) {
                IconButton(onClick = {
                    onDismissSearch()
                    onShowOptionsMenuChange(false)
                    onShowFavoritesPanelChange(!showFavoritesPanel)
                }) {
                    Icon(Icons.Outlined.StarBorder, contentDescription = stringResource(R.string.screen_favorites))
                }
            }
            Surface(
                modifier = Modifier.size(56.dp),
                shape = CircleShape,
                color = MapTopControlSurfaceColor,
                contentColor = Color(0xFF174150),
                border = androidx.compose.foundation.BorderStroke(1.dp, MapOverlayBorderColor)
            ) {
                IconButton(onClick = {
                    onDismissSearch()
                    onShowOptionsMenuChange(true)
                }) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = stringResource(R.string.cd_options),
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        }
        if (showOptionsMenu) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 68.dp)
                    .width(194.dp),
                shape = RoundedCornerShape(22.dp),
                color = Color.White,
                contentColor = Color(0xFF274552),
                shadowElevation = 8.dp
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    MapOptionsMenuItem(
                        icon = MapMenuIcon.SaveAddress,
                        label = stringResource(R.string.menu_save_address)
                    ) { onShowOptionsMenuChange(false); onAddFavorite() }
                    MapOptionsMenuItem(
                        icon = MapMenuIcon.ClearLocation,
                        label = stringResource(R.string.map_clear_location),
                        enabled = clearLocationEnabled
                    ) { onShowOptionsMenuChange(false); onClearLocation() }
                    MapOptionsMenuItem(
                        icon = MapMenuIcon.Project,
                        label = stringResource(R.string.telegram)
                    ) { onShowOptionsMenuChange(false); onOpenProject() }
                    MapOptionsMenuItem(
                        icon = MapMenuIcon.Settings,
                        label = stringResource(R.string.screen_settings)
                    ) { onShowOptionsMenuChange(false); onOpenSettings() }
                    MapOptionsMenuItem(
                        icon = MapMenuIcon.Sponsor,
                        label = stringResource(R.string.sponsor_menu_title)
                    ) { onShowOptionsMenuChange(false); onShowSponsor() }
                    MapOptionsMenuItem(
                        icon = MapMenuIcon.About,
                        label = stringResource(R.string.screen_about)
                    ) { onShowOptionsMenuChange(false); onShowAbout() }
                }
            }
        }
        if (showFavoritesPanel) {
            FavoriteLocationsPanel(
                favorites = favorites,
                onSelectFavorite = onSelectFavorite,
                onRemoveFavorite = onRemoveFavorite,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = 66.dp)
            )
        }
    }
}

@Composable
private fun MapOptionsMenuItem(
    icon: MapMenuIcon,
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        MapMenuIcon(icon, if (enabled) Color(0xFF65808A) else Color(0xFFB3C1C5), Modifier.size(25.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = if (enabled) Color(0xFF274552) else Color(0xFF9AA9AE)
        )
    }
}

private enum class MapMenuIcon { SaveAddress, ClearLocation, Settings, Sponsor, Project, About }

@Composable
private fun MapMenuIcon(icon: MapMenuIcon, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val unit = size.minDimension / 24f
        fun point(x: Float, y: Float) = Offset(x * unit, y * unit)
        val stroke = Stroke(width = 1.7f * unit)
        when (icon) {
            MapMenuIcon.SaveAddress -> {
                val pin = Path().apply {
                    moveTo(12f * unit, 21f * unit)
                    cubicTo(10.2f * unit, 18.1f * unit, 5f * unit, 14.3f * unit, 5f * unit, 9.6f * unit)
                    cubicTo(5f * unit, 5.9f * unit, 8.1f * unit, 3f * unit, 12f * unit, 3f * unit)
                    cubicTo(15.9f * unit, 3f * unit, 19f * unit, 5.9f * unit, 19f * unit, 9.6f * unit)
                    cubicTo(19f * unit, 14.3f * unit, 13.8f * unit, 18.1f * unit, 12f * unit, 21f * unit)
                    close()
                }
                drawPath(pin, color, style = stroke)
                drawCircle(color, radius = 2.1f * unit, center = point(12f, 9.5f), style = stroke)
            }
            MapMenuIcon.ClearLocation -> {
                drawCircle(color, radius = 8.6f * unit, center = point(12f, 12f), style = stroke)
                drawLine(color, point(8.5f, 8.5f), point(15.5f, 15.5f), strokeWidth = 1.7f * unit)
                drawLine(color, point(15.5f, 8.5f), point(8.5f, 15.5f), strokeWidth = 1.7f * unit)
            }
            MapMenuIcon.Settings -> {
                listOf(6f to 9f, 12f to 15f, 18f to 10f).forEach { (y, x) ->
                    drawLine(color, point(4f, y), point(20f, y), strokeWidth = 1.5f * unit)
                    drawCircle(color, radius = 2.1f * unit, center = point(x, y), style = stroke)
                }
            }
            MapMenuIcon.Sponsor -> {
                val heart = Path().apply {
                    moveTo(12f * unit, 20.2f * unit)
                    cubicTo(10f * unit, 18.2f * unit, 4.2f * unit, 14.1f * unit, 4.2f * unit, 9.1f * unit)
                    cubicTo(4.2f * unit, 5.9f * unit, 6.6f * unit, 3.7f * unit, 9.4f * unit, 3.7f * unit)
                    cubicTo(10.8f * unit, 3.7f * unit, 11.7f * unit, 4.4f * unit, 12f * unit, 5.1f * unit)
                    cubicTo(12.3f * unit, 4.4f * unit, 13.2f * unit, 3.7f * unit, 14.6f * unit, 3.7f * unit)
                    cubicTo(17.4f * unit, 3.7f * unit, 19.8f * unit, 5.9f * unit, 19.8f * unit, 9.1f * unit)
                    cubicTo(19.8f * unit, 14.1f * unit, 14f * unit, 18.2f * unit, 12f * unit, 20.2f * unit)
                    close()
                }
                drawPath(heart, color, style = stroke)
            }
            MapMenuIcon.Project -> {
                val plane = Path().apply {
                    moveTo(3.5f * unit, 10.1f * unit)
                    lineTo(20.3f * unit, 3.7f * unit)
                    lineTo(15.4f * unit, 20.3f * unit)
                    lineTo(10.4f * unit, 14.2f * unit)
                    close()
                }
                drawPath(plane, color, style = stroke)
                drawLine(color, point(10.4f, 14.2f), point(20.3f, 3.7f), strokeWidth = 1.7f * unit)
                drawLine(color, point(10.4f, 14.2f), point(9.6f, 20.1f), strokeWidth = 1.7f * unit)
            }
            MapMenuIcon.About -> {
                drawCircle(color, radius = 8.6f * unit, center = point(12f, 12f), style = stroke)
                drawCircle(color, radius = 1.05f * unit, center = point(12f, 7.8f))
                drawLine(color, point(12f, 10.7f), point(12f, 16.7f), strokeWidth = 1.7f * unit)
            }
        }
    }
}

@Composable
private fun MapSearchPanel(
    query: String,
    searchEnabled: Boolean,
    isLoading: Boolean,
    results: List<PlaceSearchResult>,
    errorMessageRes: Int?,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onClear: () -> Unit,
    onResultClick: (PlaceSearchResult) -> Unit,
    modifier: Modifier = Modifier,
    searchFieldModifier: Modifier = Modifier
) {
    var isSearchFocused by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .imePadding(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = query,
            enabled = searchEnabled,
            onValueChange = onQueryChange,
            modifier = searchFieldModifier
                .height(58.dp)
                .onFocusChanged { isSearchFocused = it.isFocused },
            singleLine = true,
            shape = RoundedCornerShape(29.dp),
            placeholder = { Text(stringResource(R.string.map_search_placeholder)) },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = stringResource(R.string.cd_search_place),
                    modifier = Modifier.size(26.dp),
                    tint = Color(0xFF5D6B68)
                )
            },
            trailingIcon = {
                when {
                    isLoading -> CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp
                    )

                    query.isNotEmpty() -> IconButton(onClick = onClear) {
                        Icon(
                            imageVector = Icons.Default.Clear,
                            contentDescription = stringResource(R.string.cd_clear_search)
                        )
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch() }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MapTopControlSurfaceColor,
                unfocusedContainerColor = MapTopControlSurfaceColor,
                focusedBorderColor = MapOverlayBorderColor,
                unfocusedBorderColor = MapOverlayBorderColor,
                cursorColor = MaterialTheme.colorScheme.primary
            )
        )

        if (searchEnabled && isSearchFocused && (results.isNotEmpty() || errorMessageRes != null)) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = Color.White,
                contentColor = MaterialTheme.colorScheme.onSurface,
                tonalElevation = 3.dp,
                shadowElevation = 6.dp
            ) {
                if (results.isNotEmpty()) {
                    Column {
                        results.forEach { result ->
                            PlaceSearchResultRow(result = result, onClick = { onResultClick(result) })
                        }
                    }
                } else if (errorMessageRes != null) {
                    Text(
                        text = stringResource(errorMessageRes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PlaceSearchResultRow(
    result: PlaceSearchResult,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp)
    ) {
        Text(
            text = result.name,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = result.address,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = stringResource(
                R.string.map_status_coordinates,
                result.latitude,
                result.longitude
            ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
