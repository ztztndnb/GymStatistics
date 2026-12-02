package com.gymstatistics.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

internal fun gymLightColorScheme(): ColorScheme = lightColorScheme(
    primary = Color(0xFF7553AA),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFF1ECF8),
    onPrimaryContainer = Color(0xFF65438D),
    secondary = Color(0xFF625A70),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFECE7F4),
    onSecondaryContainer = Color(0xFF3E3452),
    background = Color.White,
    surface = Color.White,
    onSurface = Color(0xFF202321),
    onSurfaceVariant = Color(0xFF69706B),
    surfaceVariant = Color(0xFFEDF0EC),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF8F9F7),
    surfaceContainer = Color(0xFFF4F6F3),
    surfaceContainerHigh = Color(0xFFF0F2EF),
    surfaceContainerHighest = Color(0xFFE7EAE6),
    outline = Color(0xFF727B73),
    outlineVariant = Color(0xFFE9ECE8),
    tertiary = Color(0xFF8A5B14),
    tertiaryContainer = Color(0xFFFCF6EB),
)

internal fun gymDarkColorScheme(): ColorScheme = darkColorScheme(
    primary = Color(0xFFCDB2ED),
    onPrimary = Color(0xFF261733),
    primaryContainer = Color(0xFF382A46),
    onPrimaryContainer = Color(0xFFE9DDFF),
    secondary = Color(0xFFBDC5BD),
    onSecondary = Color(0xFF242B26),
    secondaryContainer = Color(0xFF2F3631),
    onSecondaryContainer = Color(0xFFE2E8E2),
    background = Color(0xFF171A18),
    surface = Color(0xFF171A18),
    onSurface = Color(0xFFF1F3F0),
    onSurfaceVariant = Color(0xFFBDC5BD),
    surfaceVariant = Color(0xFF2B312D),
    surfaceContainerLowest = Color(0xFF111412),
    surfaceContainerLow = Color(0xFF202522),
    surfaceContainer = Color(0xFF252A27),
    surfaceContainerHigh = Color(0xFF2A302C),
    surfaceContainerHighest = Color(0xFF333A35),
    outline = Color(0xFF9AA59C),
    outlineVariant = Color(0xFF363D37),
    tertiary = Color(0xFFE7BD79),
    tertiaryContainer = Color(0xFF332B1E),
)

@Composable
internal fun gymCardColors(): CardColors =
    CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)

@Composable
internal fun GymDesignTheme(enabled: Boolean = true, content: @Composable () -> Unit) {
    if (!enabled) { content(); return }
    val colors = if (isSystemInDarkTheme()) gymDarkColorScheme() else gymLightColorScheme()
    MaterialTheme(colorScheme = colors, content = content)
}

@Composable
internal fun gymInputFieldColors(): TextFieldColors = TextFieldDefaults.colors(
    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    focusedIndicatorColor = Color.Transparent,
    unfocusedIndicatorColor = Color.Transparent,
)

@Composable
internal fun GymUnitFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        shape = RoundedCornerShape(10.dp),
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    )
}

@Composable
internal fun GymSearchField(value: String, onValueChange: (String) -> Unit, label: String,
    modifier: Modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)) {
    TextField(value, onValueChange, modifier,
        label = { Text(label) }, singleLine = true, shape = RoundedCornerShape(14.dp),
        leadingIcon = { Icon(Icons.Rounded.Search, null, Modifier.size(20.dp)) },
        trailingIcon = if (value.isNotEmpty()) {
            {
                IconButton(onClick = { onValueChange("") }) {
                    Icon(Icons.Rounded.Close, contentDescription = "清空搜索", modifier = Modifier.size(18.dp))
                }
            }
        } else null,
        colors = gymInputFieldColors())
}

@Composable
internal fun GymOptionRow(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val scroll = rememberScrollState()
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
        .then(if (options.size > 4) Modifier.horizontalScroll(scroll) else Modifier).padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        options.forEachIndexed { index, label ->
            val active = index == selected
            Box((if (options.size <= 4) Modifier.weight(1f) else Modifier.widthIn(min = 72.dp))
                .clip(RoundedCornerShape(9.dp))
                .background(if (active) MaterialTheme.colorScheme.surface else Color.Transparent)
                .selectable(active, onClick = { onSelect(index) }, role = Role.Tab)
                .heightIn(min = 40.dp).padding(horizontal = 8.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                Text(label, style = MaterialTheme.typography.labelMedium,
                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
    }
}

@Composable
internal fun NutritionItemRow(
    name: String, subtitle: String, energy: String, favorite: Boolean, favoriteEnabled: Boolean,
    onFavorite: () -> Unit, onAdd: () -> Unit, image: @Composable () -> Unit,
    addDescription: String = "添加$name", extra: @Composable () -> Unit = {},
) {
    Column {
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            image()
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    IconButton(onClick = onFavorite, enabled = favoriteEnabled, modifier = Modifier.size(48.dp)) {
                        Icon(if (favorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                            (if (favorite) "取消收藏" else "收藏") + name, Modifier.size(20.dp),
                            tint = if (favorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(energy, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    FilledTonalIconButton(onClick = onAdd, modifier = Modifier.size(48.dp), shape = RoundedCornerShape(14.dp),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                        Icon(Icons.Rounded.Add, addDescription, Modifier.size(20.dp))
                    }
                }
                extra()
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
internal fun NutritionCartBar(summary: String, energy: String, enabled: Boolean, onOpen: () -> Unit) {
    Surface(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.onSurface, contentColor = MaterialTheme.colorScheme.surface) {
        Row(Modifier.padding(start = 18.dp, end = 8.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(summary, style = MaterialTheme.typography.bodySmall)
                Text(energy, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            }
            TextButton(onClick = onOpen, enabled = enabled, colors = ButtonDefaults.textButtonColors(
                contentColor = MaterialTheme.colorScheme.surface,
                disabledContentColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.5f))) { Text("查看已选") }
        }
    }
}

@Composable
internal fun GymEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.padding(horizontal = 32.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.padding(12.dp).size(24.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline,
                    textAlign = TextAlign.Center,
                )
            }
            if (!actionLabel.isNullOrBlank() && onAction != null) {
                Spacer(Modifier.height(4.dp))
                FilledTonalButton(
                    onClick = onAction,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}
