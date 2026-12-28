package com.ott.tv.ui.home.components

import com.ott.tv.ui.components.timeLeft
import androidx.compose.ui.graphics.Color
import com.ott.tv.ui.components.CardShape
import com.ott.tv.ui.theme.BrassHot
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.ott.tv.ui.components.focusZoom
import com.ott.tv.data.model.ContinueItem
import com.ott.tv.ui.theme.Ash
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.Brass
import com.ott.tv.ui.theme.Night3

private val CardWidth = 240.dp

@Composable
fun ContinueCard(item: ContinueItem, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(if (focused) 1.06f else 1f, label = "continueScale")
    val fraction = if (item.durationSec > 0) item.percent.coerceIn(0, 100) / 100f else 0f

    Column(modifier = modifier.width(CardWidth).focusZoom(scale)) {
        Surface(
            onClick = onClick,
            interactionSource = interactionSource,
            shape = androidx.tv.material3.ClickableSurfaceDefaults.shape(shape = CardShape),
            scale = androidx.tv.material3.ClickableSurfaceDefaults.scale(focusedScale = 1f),
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(CardShape)
                .border(2.5.dp, if (focused) BrassHot else Color.Transparent, CardShape),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                AsyncImage(
                    model = item.title.backdropUrl ?: item.title.posterUrl,
                    contentDescription = item.title.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().background(Night3),
                )
                // Same brass progress treatment as the web rail.
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth(fraction)
                        .height(3.dp)
                        .background(Brass),
                )
            }
        }
        Text(
            text = item.title.name,
            color = if (focused) Bone else Ash,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )
        Text(
            text = listOfNotNull(item.label.takeIf { it != item.title.name }, timeLeft(item.positionSec, item.durationSec)).joinToString("  ·  "),
            color = Ash,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
