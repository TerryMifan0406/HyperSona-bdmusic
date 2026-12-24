package com.musicfusion.ui.teak

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp

@Stable
object TeakGlassRuntimeDiagnostics {
    var apiSupported by mutableStateOf(false)
    var materialEnabled by mutableStateOf(false)
    var backdropCreated by mutableStateOf(false)
    var backdropSupported by mutableStateOf(false)
    var sourceAttached by mutableStateOf(false)
    var blurEntered by mutableStateOf(false)
    var refractionEntered by mutableStateOf(false)
    var runtimeShaderSupported by mutableStateOf(false)
}

@Composable
fun TeakGlassDebugBadge(modifier: Modifier = Modifier) {
    val d = TeakGlassRuntimeDiagnostics
    val text = buildString {
        append(if (d.apiSupported) "A33" else "NO-A33")
        append(if (d.materialEnabled) " EN" else " NO-EN")
        append(if (d.backdropSupported) " BD" else " NO-BD")
        append(if (d.sourceAttached) " SRC" else " NO-SRC")
        append(if (d.blurEntered) " BLUR" else " NO-BLUR")
        append(if (d.refractionEntered) " REF" else " NO-REF")
        append(if (d.runtimeShaderSupported) " GPU" else " CPU")
    }
    Text(text = text, color = Color.White.copy(alpha = 0.72f), fontSize = 8.sp, modifier = modifier)
}
