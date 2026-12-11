package com.castrolabs.kbsupernova.ui.components

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.castrolabs.kbsupernova.ui.theme.touchClick
import com.castrolabs.kbsupernova.ui.theme.LocalKbLayout
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import androidx.tv.material3.LocalContentColor
import androidx.compose.ui.graphics.vector.ImageVector
import com.castrolabs.kbsupernova.ui.theme.KbColors

private val PillShape = RoundedCornerShape(50)

/** Botón tipo píldora con foco claramente visible. */
@Composable
fun KbButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: String? = null,
    selected: Boolean = false,
    vector: ImageVector? = null,
    /** En pantallas chicas muestra sólo el ícono (el texto queda como descripción accesible). */
    iconOnly: Boolean = false,
) {
    val compact = LocalKbLayout.current.compact
    Surface(
        onClick = onClick,
        modifier = modifier.touchClick(onClick).semantics { if (iconOnly) contentDescription = text },
        shape = ClickableSurfaceDefaults.shape(PillShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) KbColors.Accent.copy(alpha = 0.22f) else KbColors.SurfaceHigh.copy(alpha = 0.85f),
            contentColor = if (selected) KbColors.AccentLight else KbColors.TextPrimary,
            focusedContainerColor = KbColors.Focus,
            focusedContentColor = KbColors.Background,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f),
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(1.dp, if (selected) KbColors.Accent.copy(alpha = 0.7f) else KbColors.Outline), shape = PillShape),
            focusedBorder = Border(BorderStroke(2.dp, KbColors.Accent), shape = PillShape),
        ),
    ) {
        Row(
            Modifier.padding(horizontal = if (iconOnly) 14.dp else if (compact) 16.dp else 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val image = vector ?: icon?.let { KbIcons.forGlyph(it) }
            if (image != null) {
                KbIcon(image, LocalContentColor.current, size = 20.dp)
            } else if (icon != null) {
                Text(icon, style = MaterialTheme.typography.titleMedium)
            }
            if (!iconOnly || (icon == null && vector == null)) Text(text, style = MaterialTheme.typography.labelLarge)
        }
    }
}
