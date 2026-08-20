package com.example.comexampleaddressnavi

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * 同梱している住所辞書は Geolonia 住所データ（CC BY 4.0）を加工したもの。
 * CC BY 4.0 は「出典・作者・ライセンスの表示」と「改変した旨の明示」を義務づけている。
 * README に書くだけでは配布物であるアプリ側の要件を満たさないので、この画面を置いている。
 *
 * 【削除・改変しないこと】文面を削るとライセンス違反になる。
 */

/** メニューから開く出典表示。単独で完結しているので、他の画面に手を入れる必要はない。 */
@Composable
fun AboutDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    // BuildConfig は buildFeatures で有効化していないので PackageManager から読む
    val version = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
        }.getOrDefault("")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Sheet,
        title = {
            Text("このアプリについて", color = Paper, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {

                Text("住所ナビ${if (version.isNotEmpty()) "  $version" else ""}", color = Muted, fontSize = 12.sp)

                Spacer(Modifier.height(20.dp))
                SectionLabel("住所データの出典")
                Spacer(Modifier.height(10.dp))

                Text(
                    "Geolonia 住所データ",
                    color = Paper, fontSize = 14.sp, fontWeight = FontWeight.Medium
                )
                LinkText("https://github.com/geolonia/japanese-addresses")

                Spacer(Modifier.height(12.dp))

                Text(
                    "Geolonia 住所データ v2",
                    color = Paper, fontSize = 14.sp, fontWeight = FontWeight.Medium
                )
                LinkText("https://github.com/geolonia/japanese-addresses-v2")
                Text(
                    "デジタル庁「アドレス・ベース・レジストリ」が元データ",
                    color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp)
                )

                Spacer(Modifier.height(16.dp))

                Text("ライセンス: CC BY 4.0", color = Paper, fontSize = 14.sp)
                LinkText("https://creativecommons.org/licenses/by/4.0/deed.ja")

                Spacer(Modifier.height(14.dp))
                Text(
                    "本アプリでは上記データから町名・小字と代表点座標を抽出し、" +
                        "端末内で照合できる形式に再構成しています（改変あり）。",
                    color = Muted, fontSize = 12.sp, lineHeight = 18.sp
                )

                Spacer(Modifier.height(24.dp))
                SectionLabel("使用しているライブラリ")
                Spacer(Modifier.height(10.dp))
                Text(
                    "ML Kit Text Recognition / CameraX / Jetpack Compose\n" +
                        "Apache License 2.0",
                    color = Muted, fontSize = 12.sp, lineHeight = 18.sp
                )

                Spacer(Modifier.height(24.dp))
                SectionLabel("プライバシー")
                Spacer(Modifier.height(10.dp))
                Text(
                    "文字認識は端末内で完結します。撮影した画像と読み取った文字を" +
                        "外部に送信することはありません。履歴も端末内にのみ保存されます。\n" +
                        "座標での検索を使ったときだけ、住所の文字列が国土地理院のAPIに送られます。",
                    color = Muted, fontSize = 12.sp, lineHeight = 18.sp
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("閉じる", color = Paper)
            }
        }
    )
}

/** タップでブラウザを開くURL。開けない端末でも文字としては読めるので出典表示は成立する。 */
@Composable
private fun LinkText(url: String) {
    val context = LocalContext.current
    Text(
        url,
        color = Color(0xFF7FB2E5),
        fontSize = 12.sp,
        textDecoration = TextDecoration.Underline,
        modifier = Modifier
            .padding(top = 3.dp)
            .clickable {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                }
            }
    )
}

/** メニューに置く1行。ダイアログの開閉は呼び出し側が持つ。 */
@Composable
fun AboutRow(onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Color.White.copy(alpha = 0.04f), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("このアプリについて / 住所データの出典", color = Muted, fontSize = 13.sp)
    }
}
