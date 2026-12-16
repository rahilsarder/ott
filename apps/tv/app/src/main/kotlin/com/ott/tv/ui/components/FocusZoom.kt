package com.ott.tv.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.scale

/**
 * Zooms a focused card at draw time. `Modifier.scale` is a graphics layer, and Compose counts
 * a layer's transform in the bounds it scrolls into view — so while the focus zoom animated, the
 * parent LazyColumn chased a growing rectangle and the whole Home screen shook on every
 * Left/Right press. Scaling inside the draw pass looks identical but is invisible to scrolling.
 * The pivot is the centre.
 */
fun Modifier.focusZoom(scale: Float): Modifier =
    drawWithContent { scale(scale) { this@drawWithContent.drawContent() } }
