package com.castrolabs.kbsupernova.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.castrolabs.kbsupernova.ui.theme.KbColors

/** Campo de texto de una línea con foco visible (control remoto y táctil). */
@Composable
fun KbTextField(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    maxLength: Int = 2_000,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier
            .clip(shape)
            .background(if (focused) KbColors.SurfaceHigh else KbColors.Surface)
            .border(BorderStroke(if (focused) 2.dp else 1.dp, if (focused) KbColors.Accent else KbColors.Outline), shape)
            .padding(horizontal = 18.dp, vertical = 13.dp),
    ) {
        BasicTextField(
            value = value,
            onValueChange = { onChange(it.take(maxLength)) },
            singleLine = true,
            textStyle = TextStyle(color = KbColors.TextPrimary, fontSize = 16.sp),
            cursorBrush = SolidColor(KbColors.Accent),
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
            decorationBox = { inner ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (icon != null) KbIcon(icon, if (focused) KbColors.Accent else KbColors.TextMuted, size = 20.dp)
                    Box(Modifier.weight(1f)) {
                        if (value.isEmpty()) Text(placeholder, color = KbColors.TextMuted, fontSize = 16.sp, maxLines = 1)
                        inner()
                    }
                }
            },
        )
    }
}
