package com.danimorph.backupsweeper.kotlin.ui.widgets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.danimorph.backupsweeper.kotlin.ui.widgets.AppTones.card
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * The app's tonal planes, built from the Material 3 color system's
 * surface-container roles so every layer is one distinct step apart:
 *
 * ```
 *   page background  -> surfaceContainerLowest (lightest / darkest plane)
 *   content cards    -> surfaceContainer
 *   bars             -> surfaceContainerHigh (bottom tab bar, action bars)
 * ```
 *
 * Accent roles (primary/secondary/error containers) stay reserved for
 * interactive and status elements on top of these planes.
 */
object AppTones {
    /** Page/scaffold background. */
    val ColorScheme.page: Color get() = surfaceContainerLowest

    /** Content cards: rules, file tiles, sections, stats. */
    val ColorScheme.card: Color get() = surfaceContainer

    /** Interactive bars: bottom tab bar and bottom action bars. */
    val ColorScheme.bar: Color get() = surfaceContainerHigh
}

/** A small rounded icon+label pill used for metadata such as folder, pattern
 * and keep-count. */
@Composable
fun InfoPill(icon: ImageVector, label: String, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(percent = 50),
        color = scheme.secondaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = scheme.onSecondaryContainer,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelMedium.copy(color = scheme.onSecondaryContainer),
            )
        }
    }
}

/** A titled Material 3 card used to group sections in the rule editor. */
@Composable
fun SectionCard(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Card(
        modifier = modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        colors = CardDefaults.cardColors(containerColor = scheme.card),
    ) {
        Column(
            modifier = Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 16.dp),
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall.copy(color = scheme.primary),
            )
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}
