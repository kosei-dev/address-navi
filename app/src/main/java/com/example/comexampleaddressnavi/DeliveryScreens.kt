package com.example.comexampleaddressnavi

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 複数配達で溜めていく届け先。座標は分かる場合だけ入る。 */
class Stop(
    val address: String,
    val lat: Double? = null,
    val lon: Double? = null
) {
    fun point(): DoubleArray? =
        if (lat != null && lon != null) doubleArrayOf(lat, lon) else null
}

// ---------------------------------------------------------------- メニュー

@Composable
fun MenuScreen(
    stopCount: Int,
    historyCount: Int,
    avoidHighways: Boolean,
    onAvoidHighwaysChange: (Boolean) -> Unit,
    onSingle: () -> Unit,
    onMulti: () -> Unit,
    onHistory: () -> Unit
) {
    var showAbout by remember { mutableStateOf(false) }
    if (showAbout) AboutDialog(onDismiss = { showAbout = false })

    Column(
        Modifier
            .fillMaxSize()
            .background(Ink)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text("住所ナビ", color = Paper, fontSize = 30.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Text(
            "伝票の住所を読み取って経路を開きます",
            color = Muted, fontSize = 14.sp
        )

        Spacer(Modifier.height(36.dp))

        MenuCard(
            title = "1件を配達",
            detail = "住所を読み取って、そのままルートを開く",
            accent = SignBlue,
            onClick = onSingle
        )
        Spacer(Modifier.height(12.dp))
        MenuCard(
            title = "まとめて配達",
            detail = if (stopCount > 0) "$stopCount 件を保留中 ・ 続きから" else "連続で読み取り、近いものを選んで経由地にする",
            accent = Amber,
            badge = if (stopCount > 0) "$stopCount" else null,
            onClick = onMulti
        )
        Spacer(Modifier.height(12.dp))
        MenuCard(
            title = "履歴から",
            detail = if (historyCount > 0) "$historyCount 件の届け先を記録済み" else "まだ記録がありません",
            accent = Color(0xFF6C7A87),
            enabled = historyCount > 0,
            onClick = onHistory
        )

        Spacer(Modifier.height(28.dp))
        SectionLabel("設定")
        Spacer(Modifier.height(8.dp))
        CheckRow(
            label = "高速道路・有料道路を避ける",
            detail = "50ccは自動車専用道路に入れません",
            checked = avoidHighways,
            onToggle = { onAvoidHighwaysChange(!avoidHighways) }
        )

        Spacer(Modifier.height(20.dp))
        AboutRow(onClick = { showAbout = true })
    }
}

@Composable
private fun CheckRow(
    label: String,
    detail: String,
    checked: Boolean,
    onToggle: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(22.dp)
                .background(
                    if (checked) SignBlue else Color.Transparent,
                    RoundedCornerShape(6.dp)
                )
                .border(
                    1.dp,
                    if (checked) SignBlue else Color.White.copy(alpha = 0.35f),
                    RoundedCornerShape(6.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            if (checked) Text("✓", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(label, color = Paper, fontSize = 14.sp)
            Text(detail, color = Muted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun MenuCard(
    title: String,
    detail: String,
    accent: Color,
    badge: String? = null,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Sheet, RoundedCornerShape(16.dp))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 左端の色帯で3つのモードを見分けられるようにする
        Box(
            Modifier
                .width(4.dp)
                .height(38.dp)
                .background(if (enabled) accent else accent.copy(alpha = 0.3f), RoundedCornerShape(2.dp))
        )
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                color = if (enabled) Paper else Muted,
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(3.dp))
            Text(detail, color = Muted, fontSize = 12.sp, lineHeight = 17.sp)
        }
        if (badge != null) {
            Box(
                Modifier.size(28.dp).background(accent, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(badge, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

// ---------------------------------------------------- まとめて配達の計画画面

@Composable
fun MultiPlanScreen(
    stops: List<Stop>,
    here: DoubleArray?,
    selected: Set<Int>,
    onToggle: (Int) -> Unit,
    onRemove: (Int) -> Unit,
    onAddMore: () -> Unit,
    onGo: () -> Unit,
    onBack: () -> Unit
) {
    // 現在地からの距離。座標が取れなかった届け先は末尾に回す。
    val distances = remember(stops, here) {
        stops.map { s ->
            val p = s.point()
            if (p == null || here == null) null else distanceKm(here, p)
        }
    }
    val picked = selected.sortedBy { distances.getOrNull(it) ?: Double.MAX_VALUE }
    val between = if (picked.size == 2) {
        val a = stops.getOrNull(picked[0])?.point()
        val b = stops.getOrNull(picked[1])?.point()
        if (a != null && b != null) distanceKm(a, b) else null
    } else null

    Column(
        Modifier
            .fillMaxSize()
            .background(Ink)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack) { Text("メニュー", color = Muted, fontSize = 14.sp) }
            Spacer(Modifier.weight(1f))
            Text("${stops.size} 件", color = Muted, fontSize = 13.sp)
        }

        Text(
            "同時に回る届け先を選んでください",
            color = Paper, fontSize = 17.sp,
            modifier = Modifier.padding(horizontal = 20.dp)
        )
        Spacer(Modifier.height(4.dp))
        Text(
            if (here == null) "現在地が取れないため距離は出せません"
            else "距離は現在地からの直線距離です",
            color = Muted, fontSize = 12.sp, lineHeight = 17.sp,
            modifier = Modifier.padding(horizontal = 20.dp)
        )
        Spacer(Modifier.height(14.dp))

        LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            items(stops.indices.toList()) { i ->
                StopRow(
                    stop = stops[i],
                    distance = distances.getOrNull(i),
                    order = picked.indexOf(i),
                    selected = selected.contains(i),
                    onClick = { onToggle(i) },
                    onRemove = { onRemove(i) }
                )
                Spacer(Modifier.height(8.dp))
            }
        }

        Column(Modifier.padding(16.dp)) {
            if (between != null) {
                Text(
                    "選択した2件の間隔 ${formatDistance(between)}",
                    color = Amber, fontSize = 13.sp,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }
            Button(
                onClick = onGo,
                enabled = selected.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SignBlue,
                    contentColor = Color.White,
                    disabledContainerColor = Color.White.copy(alpha = 0.08f)
                )
            ) {
                Text(
                    if (selected.size <= 1) "この届け先へ" else "${selected.size}件を近い順に回る",
                    fontSize = 16.sp, fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(Modifier.height(8.dp))
            SecondaryButton("読み取りを続ける", Modifier.fillMaxWidth(), onAddMore)
        }
    }
}

@Composable
private fun StopRow(
    stop: Stop,
    distance: Double?,
    order: Int,
    selected: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(
                if (selected) SignBlue.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.04f),
                RoundedCornerShape(12.dp)
            )
            .border(
                1.dp,
                if (selected) SignBlue else Color.White.copy(alpha = 0.08f),
                RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 選択したものには回る順番を出す。経由地はこの順でマップに渡る。
        Box(
            Modifier
                .size(26.dp)
                .background(
                    if (selected) Amber else Color.White.copy(alpha = 0.10f),
                    CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (selected && order >= 0) {
                Text("${order + 1}", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(stop.address, color = Paper, fontSize = 15.sp, lineHeight = 20.sp)
            Spacer(Modifier.height(2.dp))
            Text(
                distance?.let { "現在地から ${formatDistance(it)}" } ?: "位置不明",
                color = if (distance == null) Danger else Muted,
                fontSize = 11.sp
            )
        }
        Box(
            Modifier.clickable(onClick = onRemove).padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            Text("消す", color = Muted, fontSize = 12.sp)
        }
    }
}

// ------------------------------------------------------------ 履歴（全画面）

@Composable
fun HistoryScreen(
    entries: List<HistoryStore.Entry>,
    onPick: (String) -> Unit,
    onDelete: (String) -> Unit,
    onBack: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val shown = remember(entries, query) {
        if (query.isBlank()) entries else entries.filter { it.address.contains(query.trim()) }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Ink)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack) { Text("メニュー", color = Muted, fontSize = 14.sp) }
            Spacer(Modifier.weight(1f))
            Text("${shown.size} / ${entries.size} 件", color = Muted, fontSize = 13.sp)
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            placeholder = { Text("町名で絞り込む", color = Muted, fontSize = 14.sp) },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Paper,
                unfocusedTextColor = Paper,
                focusedBorderColor = SignBlue,
                unfocusedBorderColor = Color.White.copy(alpha = 0.18f),
                cursorColor = SignBlue
            )
        )
        Spacer(Modifier.height(12.dp))

        LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            items(shown) { e ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(Color.White.copy(alpha = 0.04f), RoundedCornerShape(12.dp))
                        .clickable { onPick(e.address) }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(e.address, color = Paper, fontSize = 15.sp, lineHeight = 20.sp)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            HistoryStore.relativeTime(e.time) +
                                if (e.count > 1) " ・ ${e.count}回" else "",
                            color = Muted, fontSize = 11.sp
                        )
                    }
                    Box(
                        Modifier.clickable { onDelete(e.address) }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Text("消す", color = Muted, fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}
