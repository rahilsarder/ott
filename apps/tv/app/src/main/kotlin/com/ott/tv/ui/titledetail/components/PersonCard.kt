package com.ott.tv.ui.titledetail.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.ott.tv.data.model.CreditSummary
import com.ott.tv.ui.theme.Ash
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.Night3

private val CardWidth = 110.dp

/** Display-only — there is no person-detail screen to navigate to, so this is a
 *  plain (non-focusable, non-clickable) composable, unlike every other card in
 *  this app's rails. */
@Composable
fun PersonCard(credit: CreditSummary, modifier: Modifier = Modifier) {
    Column(modifier = modifier.width(CardWidth)) {
        AsyncImage(
            model = credit.profileUrl,
            contentDescription = credit.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(percent = 50))
                .background(Night3),
        )
        Text(
            text = credit.name,
            color = Bone,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )
        Text(text = credit.role, color = Ash, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
