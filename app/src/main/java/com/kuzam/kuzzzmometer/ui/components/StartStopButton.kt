package com.kuzam.kuzzzmometer.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kuzam.kuzzzmometer.R
import com.kuzam.kuzzzmometer.ui.theme.NeonCyan
import com.kuzam.kuzzzmometer.ui.theme.ZoneDanger

@Composable
fun StartStopButton(
    isRecording: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val target = if (isRecording) ZoneDanger else NeonCyan
    val color by animateColorAsState(target, tween(300), label = "btnColor")
    val labelRes = if (isRecording) R.string.btn_stop else R.string.btn_start

    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.10f))
            .border(1.5.dp, color.copy(alpha = 0.92f), CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (isRecording) {
                StopGlyph(
                    color = color,
                    modifier = Modifier.size(12.dp),
                )
            } else {
                PlayGlyph(
                    color = color,
                    modifier = Modifier.size(12.dp),
                )
            }
        }
        Text(
            text = stringResource(labelRes).uppercase(),
            color = color,
            fontFamily = FontFamily.Monospace,
            fontSize = 13.sp,
            lineHeight = 14.sp,
            letterSpacing = 3.2.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
    }
}
