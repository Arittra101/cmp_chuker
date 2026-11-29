package org.getscol.scol_chuker.ui.overlay

import androidx.compose.runtime.Composable

/**
 * No-op twin of the real overlay — emits nothing, so the floating bug button never appears in a
 * release build.
 */
@Composable
fun CmpChuckerOverlay() {
    // Intentionally empty.
}
