package com.kuzma.metr.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kuzma.metr.R
import com.kuzma.metr.domain.NoiseZone
import com.kuzma.metr.ui.theme.TextSecondary
import com.kuzma.metr.ui.theme.ZoneDanger
import com.kuzma.metr.ui.theme.ZoneLoud
import com.kuzma.metr.ui.theme.ZoneModerate
import com.kuzma.metr.ui.theme.ZoneSafe

@Composable
fun StatRow(
    min: Float,
    avg: Float,
    max: Float,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        StatCell(label = stringResource(R.string.stat_min), value = min)
        StatCell(label = stringResource(R.string.stat_avg), value = avg)
        StatCell(label = stringResource(R.string.stat_max), value = max)
    }
}

@Composable
private fun StatCell(label: String, value: Float) {
    val color = colorForStat(value)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label.uppercase(),
            color = TextSecondary,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            letterSpacing = 3.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = "%.0f".format(value),
            color = color,
            fontFamily = FontFamily.SansSerif,
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun colorForStat(value: Float): Color = when (NoiseZone.fromDb(value)) {
    NoiseZone.SAFE -> ZoneSafe
    NoiseZone.MODERATE -> ZoneModerate
    NoiseZone.LOUD -> ZoneLoud
    NoiseZone.DANGER -> ZoneDanger
}
