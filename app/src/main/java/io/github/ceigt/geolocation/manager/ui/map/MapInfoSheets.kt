package io.github.ceigt.geolocation.manager.ui.map

import io.github.ceigt.geolocation.manager.ui.openExternalLink
import android.widget.ImageView
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.ceigt.geolocation.R
import io.github.ceigt.geolocation.BuildConfig

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun GeoLocationAboutSheet(
    onDismissRequest: () -> Unit,
    onShowSponsor: () -> Unit
) {
    MapModalSheet(
        onDismissRequest = onDismissRequest,
        title = stringResource(R.string.screen_about),
        skipPartiallyExpanded = true
    ) {
        Surface(
            modifier = Modifier.size(64.dp).align(Alignment.CenterHorizontally),
            shape = CircleShape,
            color = Color.Transparent
        ) {
            AndroidView(
                factory = { context ->
                    ImageView(context).apply {
                        setImageResource(R.mipmap.ic_launcher)
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        contentDescription = context.getString(R.string.app_name)
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }
        Text(
            text = "${stringResource(R.string.app_name)} · GeoLocation",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF264653),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
        )
        Text(
            text = "${stringResource(R.string.about_version_label)} ${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFF607981),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 18.dp)
        )
        Text(
            text = stringResource(R.string.about_dialog_summary),
            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp),
            color = Color(0xFF607981)
        )
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 18.dp)
                .height(54.dp)
                .clickable(onClick = onShowSponsor),
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFFE8F6EE),
            contentColor = Color(0xFF227A4A)
        ) {
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.FavoriteBorder, contentDescription = null, modifier = Modifier.size(20.dp))
                Column(modifier = Modifier.padding(start = 12.dp).weight(1f)) {
                    Text(stringResource(R.string.sponsor_entry_title), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.sponsor_entry_summary), style = MaterialTheme.typography.bodySmall, color = Color(0xFF5C8570))
                }
            }
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun GeoLocationSponsorSheet(onDismissRequest: () -> Unit) {
    val context = LocalContext.current
    val paymentUrl = stringResource(R.string.sponsor_paypal_url)
    MapModalSheet(
        onDismissRequest = onDismissRequest,
        title = stringResource(R.string.sponsor_title),
        skipPartiallyExpanded = true
    ) {
        Text(
            text = stringResource(R.string.sponsor_dialog_summary),
            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp),
            color = Color(0xFF607981)
        )
        TextButton(
            onClick = {
                context.openExternalLink(paymentUrl)
            },
            modifier = Modifier.fillMaxWidth().padding(top = 14.dp)
        ) {
            Text(stringResource(R.string.sponsor_paypal_action))
        }
        Text(
            text = stringResource(R.string.sponsor_disclaimer),
            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
            color = Color(0xFF71878E),
            modifier = Modifier.padding(top = 14.dp)
        )
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun MapModalSheet(
    onDismissRequest: () -> Unit,
    title: String,
    skipPartiallyExpanded: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val scrollState = rememberScrollState()
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = skipPartiallyExpanded
    )
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = Modifier,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = Color(0xFFF5FBFC),
        scrimColor = Color(0x33000000),
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .padding(start = 20.dp, top = 18.dp, end = 20.dp, bottom = 28.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, color = Color(0xFF203F4C), modifier = Modifier.weight(1f))
                Surface(modifier = Modifier.size(32.dp), shape = CircleShape, color = Color(0xFFE4F0F3), contentColor = Color(0xFF55717C)) {
                    IconButton(onClick = onDismissRequest) { Icon(Icons.Default.Clear, contentDescription = stringResource(R.string.cd_back)) }
                }
            }
            content()
        }
    }
}
