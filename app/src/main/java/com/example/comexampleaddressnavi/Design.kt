package com.example.comexampleaddressnavi

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.height
import kotlin.math.hypot

// 道路案内標識の配色を借りる。屋外・片手・急いでいる状況で読めることを最優先にした。
internal val SignBlue = Color(0xFF0B5FA5)
internal val Ink = Color(0xFF0E1114)
internal val Paper = Color(0xFFF7F8F9)
internal val Muted = Color(0xFF8B95A0)
internal val Sheet = Color(0xFF15191E)
internal val Danger = Color(0xFFFF7A7A)
internal val Amber = Color(0xFFFFC94D)   // アイコンのピンと同じ色
/** カメラ映像の上に置く操作チップ。押せることが形で分かるようにする。 */
@Composable
internal fun OverlayChip(
    text: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier
            .background(
                if (active) SignBlue else Color(0xCC13171B),
                RoundedCornerShape(50)
            )
            .border(
                1.dp,
                Color.White.copy(alpha = if (active) 0.7f else 0.3f),
                RoundedCornerShape(50)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp)
    ) {
        Text(text, color = Color.White, fontSize = 13.sp)
    }
}

/** セクションの見出し。小さく、字間を空けて、内容より前に出ないようにする。 */
@Composable
internal fun SectionLabel(text: String) {
    Text(
        text,
        color = Muted,
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 1.2.sp
    )
}

@Composable
internal fun SecondaryButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .height(46.dp)
            .background(Color.White.copy(alpha = 0.07f), RoundedCornerShape(12.dp))
            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = Paper, fontSize = 14.sp)
    }
}

@Composable
internal fun ModeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .background(
                if (selected) Paper else Color.Transparent,
                RoundedCornerShape(50)
            )
            .border(1.dp, if (selected) Paper else Muted, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp)
    ) {
        Text(label, color = if (selected) Ink else Muted, fontSize = 13.sp)
    }
}


/** 2地点の距離をkmで返す。日本国内の比較用なので簡易式で足りる。 */
internal fun distanceKm(a: DoubleArray, b: DoubleArray): Double =
    hypot((a[0] - b[0]) * 111.0, (a[1] - b[1]) * 91.0)

/** 距離の表示。1km未満はm単位のほうが配達では判断しやすい。 */
internal fun formatDistance(km: Double): String =
    if (km < 1.0) "${(km * 1000).toInt()}m" else "%.1fkm".format(km)
