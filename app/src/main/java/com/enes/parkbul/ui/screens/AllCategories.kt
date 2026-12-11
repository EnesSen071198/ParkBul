package com.enes.parkbul.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.enes.parkbul.data.Category
import com.enes.parkbul.data.CategoryGroup
import java.text.Normalizer
import java.util.Locale

private val TRL = Locale("tr", "TR")

/** "Kırtasiye" ile "kirtasiye" aynı sonucu versin: küçük harf + aksan/ı-i farkı yok. */
private fun String.norm(): String =
    Normalizer.normalize(lowercase(TRL).replace('ı', 'i'), Normalizer.Form.NFD).replace(Regex("\\p{M}"), "")

private fun Category.matchesQuery(q: String): Boolean {
    if (q.isBlank()) return true
    val n = q.norm()
    return label.norm().contains(n) || plural.norm().contains(n) || group.label.norm().contains(n)
}

/** Yuvarlak renkli simge + altında kategori adı (Google Haritalar'daki "Daha fazla" ızgarası gibi). */
@Composable
fun CategoryBubble(category: Category, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val dark = isSystemInDarkTheme()
    Column(
        modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background((if (dark) category.light else category.dark).copy(alpha = if (dark) 0.22f else 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(category.icon, null, tint = if (dark) category.light else category.dark, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(
            category.label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 2,
            modifier = Modifier.heightIn(min = 32.dp),
        )
    }
}

/** Gruplanmış tüm kategoriler ızgarası; 4 sütunlu bir LazyVerticalGrid içine eklenir. */
fun LazyGridScope.categoryGroups(query: String, onPick: (Category) -> Unit) {
    CategoryGroup.entries.filter { it != CategoryGroup.OTHER }.forEach { g ->
        val list = Category.searchable.filter { it.group == g && it.matchesQuery(query) }
        if (list.isEmpty()) return@forEach
        item(span = { GridItemSpan(maxLineSpan) }, key = "group-${g.name}") {
            Text(
                g.label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 2.dp),
            )
        }
        items(list, key = { "cat-${it.name}" }) { c -> CategoryBubble(c, onClick = { onPick(c) }) }
    }
}

/** Arama kutulu "Tüm kategoriler" alt sayfası. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryPickerSheet(onPick: (Category) -> Unit, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Text(
            "Ne arıyorsun?",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        Spacer(Modifier.height(12.dp))
        TextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
            placeholder = { Text("Kategori ara: kırtasiye, fırın, otopark…") },
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            trailingIcon = {
                if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Clear, "Temizle") }
            },
            singleLine = true,
            shape = CircleShape,
            colors = TextFieldDefaults.colors(
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
            ),
        )
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 32.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            categoryGroups(query, onPick)
            if (Category.searchable.none { it.matchesQuery(query) }) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        "\"$query\" için kategori yok.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        }
    }
}
