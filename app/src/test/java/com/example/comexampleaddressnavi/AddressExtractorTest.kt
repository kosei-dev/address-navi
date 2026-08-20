package com.example.comexampleaddressnavi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * OCR の実際の出力に近い「行のリスト」を渡して、第1候補が正しいかを見る。
 * 正規表現を触ったら必ずここを走らせること（Android Studio で ./gradlew test）。
 */
class AddressExtractorTest {

    private fun top(vararg lines: String) = AddressExtractor.extract(lines.toList()).firstOrNull()

    @Test
    fun `名刺 - 社名と電話番号に挟まれた住所`() {
        assertEquals(
            "愛知県岡崎市康生通西4丁目71番地",
            top(
                "株式会社サンプル商事",
                "営業部 部長 山田 太郎",
                "〒444-0059",
                "愛知県岡崎市康生通西4丁目71番地",
                "TEL 0564-12-3456"
            )
        )
    }

    @Test
    fun `看板 - ハイフン区切りの番地`() {
        assertEquals("東京都渋谷区神南1-19-11", top("ABCカフェ", "東京都渋谷区神南1-19-11", "03-1234-5678"))
    }

    @Test
    fun `郵便番号と住所が同じ行`() {
        assertEquals(
            "北海道札幌市中央区大通西5丁目1-1",
            top("〒060-0042 北海道札幌市中央区大通西5丁目1-1", "info@example.com")
        )
    }

    @Test
    fun `都道府県が省略されている`() {
        assertEquals("岡崎市明大寺町字伝馬1-1", top("岡崎市明大寺町字伝馬1-1"))
    }

    @Test
    fun `全角数字はハーフ幅に正規化される`() {
        assertEquals(
            "愛知県名古屋市中村区名駅1丁目1-4",
            top("ラーメン一番", "愛知県名古屋市中村区名駅１丁目１−４", "JRセントラルタワーズ 12F")
        )
    }

    @Test
    fun `カタカナの長音記号は壊さない`() {
        val results = AddressExtractor.extract(
            listOf("東京都渋谷区神南1-19-11", "パークウェイビル 3F")
        )
        assertTrue(results.any { it.contains("パークウェイ") })
    }

    @Test
    fun `住所がなければ空を返す`() {
        assertTrue(AddressExtractor.extract(listOf("本日のランチ", "唐揚げ定食 850円")).isEmpty())
    }
}
