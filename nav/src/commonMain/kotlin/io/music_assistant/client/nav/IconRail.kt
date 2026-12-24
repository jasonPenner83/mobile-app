package io.music_assistant.client.nav

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.WideNavigationRailDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/** The sidebar as a narrow strip of icons, with a line between the sections. The labels are for screen readers. */
@Composable
internal fun IconRail(sections: List<Section>, modifier: Modifier = Modifier) {
    Surface(modifier, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(
            modifier = Modifier
                .windowInsetsPadding(WideNavigationRailDefaults.windowInsets)
                .fillMaxHeight()
                .width(ICON_RAIL_WIDTH)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            sections.map { section -> section.items.filter { it.enabled } }
                .filter { it.isNotEmpty() }
                .forEachIndexed { index, items ->
                    if (index != 0) HorizontalDivider(Modifier.width(32.dp))
                    items.forEach { IconRailItem(it) }
                }
        }
    }
}

@Composable
private fun IconRailItem(item: NavigationItem) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .size(ICON_RAIL_ITEM_SIZE)
            .clip(CircleShape)
            .selectable(selected = item.selected, role = Role.Tab, onClick = item.onClick),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            Modifier.matchParentSize(),
            shape = CircleShape,
            color = if (item.selected) colors.secondaryContainer else Color.Transparent,
        ) {}
        Icon(
            item.icon,
            contentDescription = item.contentDescription ?: item.label,
            modifier = Modifier.size(28.dp),
            tint = if (item.selected) colors.onSecondaryContainer else colors.onSurfaceVariant,
        )
    }
}

private val ICON_RAIL_WIDTH = 72.dp
private val ICON_RAIL_ITEM_SIZE = 52.dp
