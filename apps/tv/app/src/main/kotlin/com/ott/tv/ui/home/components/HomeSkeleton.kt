package com.ott.tv.ui.home.components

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

/** Flat blocks in the shape of the real thing — matches the web title page's approach. */
@Composable
fun HomeSkeleton(modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(28.dp)) {
        Box(modifier = Modifier.fillMaxWidth().height(340.dp).background(Night3))
        repeat(2) {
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
                    repeat(6) {
                        Box(
                            modifier = Modifier
                                .width(150.dp)
                                .height(225.dp)
                                .clip(CardShape)
                                .background(Night3),
                        )
                    }
                }
            }
        }
    }
}
