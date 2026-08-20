package com.example.comexampleaddressnavi

import java.text.Normalizer

/**
 * OCR で読み取った行の集合から、日本語の住所らしい文字列を抜き出す。
 *
 * 方針:
 *  1. NFKC 正規化で全角英数を半角に揃える（「１丁目」→「1丁目」）
 *  2. 電話番号・メール・URL など明らかに住所でない部分を行単位で切り落とす
 *  3. 住所は改行で割れることが多いので、隣接する最大3行を連結した候補も作る
 *  4. 都道府県 / 市区町村 + 番地 のパターンで抜き出し、スコア順に並べる
 *
 * 完全一致を狙うのではなく、上位3件をユーザーに選ばせて修正できるようにする前提。
 */
object AddressExtractor {

    /** あいまい補正の照合先。編集距離1までなら実在名に寄せる */
    private val PREFECTURES = listOf(
        "北海道", "青森県", "岩手県", "宮城県", "秋田県", "山形県", "福島県", "茨城県", "栃木県",
        "群馬県", "埼玉県", "千葉県", "東京都", "神奈川県", "新潟県", "富山県", "石川県", "福井県",
        "山梨県", "長野県", "岐阜県", "静岡県", "愛知県", "三重県", "滋賀県", "京都府", "大阪府",
        "兵庫県", "奈良県", "和歌山県", "鳥取県", "島根県", "岡山県", "広島県", "山口県", "徳島県",
        "香川県", "愛媛県", "高知県", "福岡県", "佐賀県", "長崎県", "熊本県", "大分県", "宮崎県",
        "鹿児島県", "沖縄県"
    )

    private const val PREF = """(?:北海道|東京都|(?:京都|大阪)府|(?:青森|岩手|宮城|秋田|山形|福島|茨城|栃木|群馬|埼玉|千葉|神奈川|新潟|富山|石川|福井|山梨|長野|岐阜|静岡|愛知|三重|滋賀|兵庫|奈良|和歌山|鳥取|島根|岡山|広島|山口|徳島|香川|愛媛|高知|福岡|佐賀|長崎|熊本|大分|宮崎|鹿児島|沖縄)県)"""

    /** 「岡崎市」「中央区」「明日香村」など。数字を含まない1〜12文字＋市区町村郡 */
    private const val CITY = """[^\s0-9]{1,12}?[市区町村郡]"""

    /** 町名から番地・建物名まで。最初の数字を必ず含む */
    private const val BODY = """[^\s]{0,40}?\d[-\d丁目番地号階の]*[^\s]{0,25}"""

    /** 優先度の高い順。先にマッチしたものを採用する */
    private val PATTERNS = listOf(
        Regex(PREF + BODY),
        Regex(PREF + CITY + BODY),
        Regex(CITY + BODY),
    )

    private val NOISE = Regex(
        """(TEL|FAX|MOBILE|携帯|電話|℡|https?|www\.|@|E-?mail|MAIL|配[達連]|予定時刻|発行日|時間|受付|伝票|品名|依頼主|お届け先|様方|:|\d{4}[/\-]\d{1,2}[/\-]\d{1,2}|\d{8,})""",
        RegexOption.IGNORE_CASE
    )

    /** 「03-1234-5678」のような数字だけの行は住所の一部ではない */
    private val DIGITS_ONLY = Regex("""[\d\-()+.]+""")

    /** 数字に挟まれた長音記号類だけをハイフンに直す（カタカナの「ー」は壊さない） */
    private val HYPHEN_BETWEEN_DIGITS = Regex("""(?<=\d)\s*[ー―‐−–—]\s*(?=\d)""")

    private val SPACES = Regex("""[ \t]+""")

    /**
     * @param ocrLines ML Kit が返した行テキスト（上から順）
     * @return 住所候補。スコアの高い順に最大3件。見つからなければ空リスト。
     */
    fun extract(ocrLines: List<String>): List<String> {
        val lines = ocrLines
            .map { cutNoise(fixDigits(fixPrefecture(normalize(it)))) }
            .filter { it.isNotBlank() && !DIGITS_ONLY.matches(it) }

        val found = mutableListOf<String>()
        for (candidate in mergeAdjacent(lines)) {
            val text = cutNoise(candidate)
            if (text.isBlank()) continue
            for (pattern in PATTERNS) {
                val match = pattern.find(text)
                if (match != null) {
                    found += match.value
                    break
                }
            }
        }

        return found.distinct().sortedByDescending { score(it) }.take(3)
    }

    /**
     * 郵便番号+番地だけを取り出した候補。
     * 感熱紙の伝票では漢字が潰れても数字は残ることが多く、
     * Googleマップは「444-0071 1-5-3」の形式でも目的地を特定できる。
     */
    fun postalCandidate(ocrLines: List<String>): String? {
        val text = ocrLines.joinToString("") { fixDigits(normalize(it)) }
        val postal = POSTAL_CODE.find(text) ?: return null
        val code = "${postal.groupValues[1]}-${postal.groupValues[2]}"
        val banchi = BANCHI.find(text.substring(postal.range.last + 1)) ?: BANCHI.find(text)
        return if (banchi == null) code else "$code ${banchi.value}"
    }

    private val POSTAL_CODE = Regex("""〒?\s*(\d{3})\s*-\s*(\d{4})""")
    private val BANCHI = Regex("""\d+丁目\d+(?:-\d+)*|\d+(?:-\d+)+""")

    /** 都道府県の位置にある2〜4文字を、編集距離1以内なら実在名に置き換える */
    private fun fixPrefecture(s: String): String {
        for (m in Regex("""[^\s]{2,4}?[県府都道]""").findAll(s)) {
            val chunk = m.value
            if (chunk in PREFECTURES) return s
            val best = PREFECTURES.minByOrNull { levenshtein(chunk, it) } ?: continue
            if (chunk.length == best.length && levenshtein(chunk, best) == 1) {
                return s.substring(0, m.range.first) + best + s.substring(m.range.last + 1)
            }
        }
        return s
    }

    /** 数字が来るはずの位置にある英字を数字に寄せる（E丁目 → 1丁目 など） */
    private fun fixDigits(s: String): String {
        var t = Regex("""([A-Za-z|]{1,3})(丁目|番地|番|号)""").replace(s) {
            digitize(it.groupValues[1]) + it.groupValues[2]
        }
        t = Regex("""([A-Za-z|])(?=-\d)""").replace(t) { digitize(it.value) }
        t = Regex("""(?<=\d-)([A-Za-z|])""").replace(t) { digitize(it.value) }
        return t
    }

    private fun digitize(s: String) = s.map { LOOKALIKE[it] ?: it }.joinToString("")

    private val LOOKALIKE = mapOf(
        'E' to '1', 'I' to '1', 'l' to '1', '|' to '1', 'T' to '7',
        'O' to '0', 'o' to '0', 'S' to '5', 'B' to '8', 'Z' to '2', 'G' to '6',
        'q' to '9', 'g' to '9'
    )

    private fun levenshtein(a: String, b: String): Int {
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1)
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost)
            }
            prev = cur
        }
        return prev[b.length]
    }

    private fun normalize(raw: String): String {
        var s = Normalizer.normalize(raw, Normalizer.Form.NFKC)
        s = HYPHEN_BETWEEN_DIGITS.replace(s, "-")
        s = SPACES.replace(s, "")
        return s.trim()
    }

    /**
     * 住所でない部分を落とす。
     * 伝票は「注文ID/日付/住所/配達時刻」のように並ぶので、
     * ノイズが行頭にある場合は前を捨て、途中にある場合は後ろを捨てる。
     */
    private fun cutNoise(s: String): String {
        var t = s
        repeat(4) {
            val m = NOISE.find(t) ?: return t
            t = if (m.range.first == 0) t.substring(m.range.last + 1) else t.substring(0, m.range.first)
            if (t.isBlank()) return ""
        }
        return t
    }

    /** 1行・2行連結・3行連結のすべてを候補にする */
    private fun mergeAdjacent(lines: List<String>): List<String> {
        val out = mutableListOf<String>()
        for (i in lines.indices) {
            for (n in 1..3) {
                if (i + n <= lines.size) out += lines.subList(i, i + n).joinToString("")
            }
        }
        return out
    }

    /** 住所らしさの点数。長すぎる候補は減点して、余計な社名や建物名の巻き込みを抑える */
    private fun score(c: String): Int {
        var s = 0
        if (Regex(PREF).containsMatchIn(c)) s += 40
        if (Regex("""[市区町村郡]""").containsMatchIn(c)) s += 25
        if (Regex("""\d+-\d+""").containsMatchIn(c)) s += 20
        else if (Regex("""\d""").containsMatchIn(c)) s += 8
        if (Regex("""(丁目|番地|番|号)""").containsMatchIn(c)) s += 10
        s -= maxOf(0, c.length - 40) * 2
        return s
    }
}
