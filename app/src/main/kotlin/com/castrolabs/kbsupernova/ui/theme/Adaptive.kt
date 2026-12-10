package com.castrolabs.kbsupernova.ui.theme

import android.content.res.Configuration
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Forma de la pantalla actual. La misma app corre en televisores (control remoto, horizontal)
 * y en celulares/tablets (táctil, vertical u horizontal).
 */
data class KbLayout(
    /** Televisor: se navega con control remoto y foco. */
    val tv: Boolean,
    /** Pantalla angosta o baja (celular): diseño de una columna, márgenes chicos. */
    val compact: Boolean,
    val portrait: Boolean,
) {
    val touch: Boolean get() = !tv
    val hPad: Dp get() = if (compact) 16.dp else 58.dp
    val cardWidth: Dp get() = if (compact) 148.dp else 196.dp
    val cardSpacing: Dp get() = if (compact) 12.dp else 20.dp
}

val LocalKbLayout = staticCompositionLocalOf { KbLayout(tv = true, compact = false, portrait = false) }

@Composable
fun currentKbLayout(): KbLayout {
    val c = LocalConfiguration.current
    val tv = (c.uiMode and Configuration.UI_MODE_TYPE_MASK) == Configuration.UI_MODE_TYPE_TELEVISION
    val portrait = c.screenHeightDp > c.screenWidthDp
    val compact = !tv && (c.screenWidthDp < 600 || c.screenHeightDp < 480)
    return KbLayout(tv = tv, compact = compact, portrait = portrait)
}

/**
 * Los componentes de Compose for TV sólo reaccionan al control remoto (OK/Enter).
 * Este modificador agrega toque y toque prolongado para usarlos en pantallas táctiles.
 */
fun Modifier.touchClick(onClick: () -> Unit, onLongClick: (() -> Unit)? = null): Modifier = composed {
    // Se leen los callbacks vigentes sin reiniciar el detector en cada recomposición.
    val click by rememberUpdatedState(onClick)
    val longClick by rememberUpdatedState(onLongClick)
    val hasLong = onLongClick != null
    pointerInput(hasLong) {
        detectTapGestures(
            onTap = { click() },
            onLongPress = if (hasLong) { _ -> longClick?.invoke() } else null,
        )
    }
}
