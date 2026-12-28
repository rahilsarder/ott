package com.ott.tv.ui.pairing

import com.ott.tv.ui.theme.BrassHot
import com.ott.tv.ui.theme.Ash
import com.ott.tv.ui.components.StateMessage
import com.ott.tv.ui.components.glass
import com.ott.tv.ui.components.CardShape
import com.ott.tv.R
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.Text
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.Brass
import com.ott.tv.ui.theme.Night

@Composable
fun PairingScreen(viewModel: PairingViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsState()

    Box(modifier = Modifier.fillMaxSize().background(Night), contentAlignment = Alignment.Center) {
        when (val current = state) {
            is PairingUiState.Waiting -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(36.dp),
                modifier = Modifier.glass().padding(36.dp),
            ) {
                Image(
                    bitmap = current.qrBitmap.asImageBitmap(),
                    contentDescription = "Scan to sign in",
                    modifier = Modifier.size(230.dp).clip(CardShape).background(Bone).padding(10.dp),
                )
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.width(380.dp)) {
                    Image(
                        painter = painterResource(R.drawable.ihub_logo),
                        contentDescription = "iHub",
                        modifier = Modifier.height(32.dp),
                    )
                    Text(text = "Sign in on your phone", color = Bone, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
                    Text(text = "Scan the code, or visit", color = Ash, fontSize = 14.sp)
                    Text(text = current.url.substringAfter("://"), color = Bone, fontSize = 15.sp)
                    Text(text = "and enter", color = Ash, fontSize = 14.sp)
                    Text(text = current.userCode, color = BrassHot, fontSize = 38.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                    Text(text = "Waiting for approval…", color = Ash, fontSize = 12.sp)
                }
            }

            is PairingUiState.Loading -> Text("Preparing your code…", color = Bone)
            is PairingUiState.Denied -> StateMessage(title = "Sign-in was denied", action = "Try again", onAction = viewModel::start)
            is PairingUiState.Expired -> StateMessage(title = "This code expired", action = "Get a new code", onAction = viewModel::start)
            is PairingUiState.Error -> StateMessage(
                title = "Couldn't get a sign-in code",
                detail = "Check the box's internet connection.",
                action = "Try again",
                onAction = viewModel::start,
            )
            is PairingUiState.Approved -> Text("Signed in…", color = Bone)
        }
    }
}
