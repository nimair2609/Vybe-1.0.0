package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.VybeViewModel

@Composable
fun ReelsViewerScreen(viewModel: VybeViewModel) {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color.Black)
      .testTag("reels_viewer_screen"),
    contentAlignment = Alignment.Center
  ) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Text(
        text = "VYBES",
        color = Color.White,
        fontSize = 22.sp,
        fontWeight = FontWeight.Bold
      )
      Spacer(modifier = Modifier.height(8.dp))
      Text(
        text = "Immersive full-screen feed",
        color = Color.Gray,
        fontSize = 14.sp
      )
    }
  }
}
