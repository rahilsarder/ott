package com.ott.tv.ui.titledetail.components

import com.ott.tv.ui.components.CardShape
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.ott.tv.ui.nav.NavRailContentInset
import com.ott.tv.ui.theme.Night3

/** Flat blocks shaped like the real hero + one rail — same approach as HomeSkeleton. */
@Composable
fun TitleDetailSkeleton(modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(28.dp)) {
        Box(modifier = Modifier.fillMaxWidth().height(320.dp).background(Night3))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .padding(start = NavRailContentInset)
                    .width(160.dp)
                    .height(18.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Night3),
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(start = NavRailContentInset),
            ) {
                repeat(4) {
                    Box(
                        modifier = Modifier
                            .width(216.dp)
                            .height(122.dp)
                            .clip(CardShape)
                            .background(Night3),
                    )
                }
            }
        }
    }
}
