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
    /** En pantallas chicas muestra sólo el ícono (el texto queda como descripción accesible). */
    iconOnly: Boolean = false,
) {
    val compact = LocalKbLayout.current.compact
    Surface(
        onClick = onClick,
        modifier = modifier.touchClick(onClick).semantics { if (iconOnly) contentDescription = text },
        shape = ClickableSurfaceDefaults.shape(PillShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) KbColors.ElectricBlue.copy(alpha = 0.25f) else KbColors.Surface,
            contentColor = KbColors.TextPrimary,
            focusedContainerColor = KbColors.ElectricBlue,
            focusedContentColor = Color.White,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f),
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(1.dp, if (selected) KbColors.ElectricBlue else Color.White.copy(alpha = 0.08f)), shape = PillShape),
            focusedBorder = Border(BorderStroke(2.dp, KbColors.VioletLight), shape = PillShape),
        ),
    ) {
        Row(
            Modifier.padding(horizontal = if (iconOnly) 14.dp else if (compact) 16.dp else 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (icon != null) Text(icon, style = MaterialTheme.typography.titleMedium)
            if (!iconOnly || icon == null) Text(text, style = MaterialTheme.typography.labelLarge)
        }
    }
}
