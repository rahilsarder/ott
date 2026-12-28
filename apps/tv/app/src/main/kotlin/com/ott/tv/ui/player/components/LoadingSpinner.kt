package com.ott.tv.ui.player.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.ott.tv.ui.components.PillShape
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.BrassHot
import com.ott.tv.ui.theme.Night

/** The "still working" mark in the middle of the player: at the start, after a jump, on a stall. */
@Composable
fun LoadingSpinner(label: String, modifier: Modifier = Modifier) {
    val angle by rememberInfiniteTransition(label = "spinner").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 900, easing = LinearEasing)),
        label = "spinnerAngle",
    )

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Canvas(modifier = Modifier.size(56.dp)) {
            val width = 4.dp.toPx()
            val inset = Offset(width / 2, width / 2)
            val arcSize = Size(size.width - width, size.height - width)
            drawCircle(color = Night.copy(alpha = 0.8f))
            drawArc(Bone.copy(alpha = 0.3f), 0f, 360f, useCenter = false, topLeft = inset, size = arcSize, style = Stroke(width))
            drawArc(BrassHot, angle, 90f, useCenter = false, topLeft = inset, size = arcSize, style = Stroke(width))
        }
        Text(
            text = label,
            color = Bone,
            fontSize = 13.sp,
            modifier = Modifier.clip(PillShape).background(Night.copy(alpha = 0.8f)).padding(horizontal = 12.dp, vertical = 3.dp),
        )
    }
}
