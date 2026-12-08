package com.enes.parkbul.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.enes.parkbul.data.Place
import com.enes.parkbul.data.formatDistance
import com.enes.parkbul.data.formatTravel

class DetailActions(
    val onDismiss: () -> Unit,
    val onDirections: (Place) -> Unit,
    val onShowOnMap: (Place) -> Unit,
    val onCall: (String) -> Unit,
    val onWeb: (String) -> Unit,
    val onShare: (Place) -> Unit,
    val onToggleFavorite: (Place) -> Unit,
)

/** OSM etiketlerinden okunur özellik listesi. */
private fun highlights(p: Place): List<String> = buildList {
    if (p.tag("internet_access") in setOf("wlan", "yes", "wifi")) add("📶 Wi-Fi")
    if (p.tag("outdoor_seating") == "yes") add("🌤️ Dış mekan")
    if (p.tag("takeaway") in setOf("yes", "only")) add("🥡 Paket servis")
    if (p.tag("delivery") == "yes") add("🛵 Eve teslim")
    if (p.tag("wheelchair") == "yes") add("♿ Engelli erişimi")
    if (p.tag("wheelchair") == "limited") add("♿ Kısmi engelli erişimi")
    if (p.tag("emergency") == "yes") add("🚑 Acil servis")
    if (p.tag("drive_through") == "yes") add("🚗 Arabaya servis")
    if (p.tag("dog") == "yes") add("🐕 Evcil hayvan dostu")
    if (p.tag("lit") == "yes") add("💡 Aydınlatmalı")
    if (p.tag("fee") == "no") add("🆓 Ücretsiz")
    p.tag("cuisine")?.let { add("🍽️ " + it.replace(';', ',').replace('_', ' ')) }
    p.tag("brand")?.let { if (it != p.name) add("🏷️ $it") }
    p.tag("operator")?.let { if (it != p.name && it != p.tag("brand")) add("🏢 $it") }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DetailSheet(place: Place, isFavorite: Boolean, actions: DetailActions) {
    val scheme = MaterialTheme.colorScheme
    val c = place.category
    ModalBottomSheet(
        onDismissRequest = actions.onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CategoryAvatar(c, size = 56.dp, container = c.dark, content = Color.White)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        place.displayName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                    )
                    Text(c.label, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                }
                IconButton(onClick = { actions.onToggleFavorite(place) }) {
                    Icon(
                        if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = "Favori",
                        tint = if (isFavorite) Color(0xFFE91E63) else scheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DistancePill(place.distanceMeters)
                WalkInfo(place)
                OpenBadge(place)
            }

            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { actions.onDirections(place) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = c.dark, contentColor = Color.White),
                ) {
                    Icon(Icons.Filled.Navigation, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Yol tarifi")
                }
                FilledTonalButton(
                    onClick = { actions.onShowOnMap(place) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Icon(Icons.Filled.Map, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Haritada aç")
                }
            }

            Spacer(Modifier.height(12.dp))
            HorizontalDivider()

            place.openingHours?.let { InfoRow(Icons.Filled.Schedule, "Çalışma saatleri", it) }
            place.address?.let { InfoRow(Icons.Filled.Place, "Adres", it) }
            place.phone?.let { phone ->
                InfoRow(Icons.Filled.Call, "Telefon", phone, action = "Ara") { actions.onCall(phone) }
            }
            place.website?.let { web ->
                InfoRow(Icons.Filled.Language, "Web sitesi", web.removePrefix("https://").removePrefix("http://"), action = "Aç") {
                    actions.onWeb(web)
                }
            }
            InfoRow(Icons.Filled.Share, "Paylaş", "Konumu bir arkadaşına gönder", action = "Paylaş") { actions.onShare(place) }

            val tags = highlights(place)
            if (tags.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Text("Özellikler", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    tags.forEach { AssistChip(onClick = {}, label = { Text(it) }) }
                }
            }
            if (place.openingHours == null && place.phone == null && place.address == null && tags.isEmpty()) {
                Spacer(Modifier.height(12.dp))
                Text(
                    "Bu yer için OpenStreetMap'te ek bilgi yok. Detaylar için Google Haritalar'da açabilirsin.",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "${formatDistance(place.distanceMeters)} · ${formatTravel(place)} · Veri: © OpenStreetMap",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun InfoRow(icon: ImageVector, title: String, value: String, action: String? = null, onAction: (() -> Unit)? = null) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = scheme.primary)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface)
        }
        if (action != null && onAction != null) {
            FilledTonalButton(onClick = onAction, shape = RoundedCornerShape(12.dp)) { Text(action) }
        }
    }
}
