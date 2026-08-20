package com.example.comexampleaddressnavi

import android.content.Context
import java.io.BufferedInputStream
import java.io.InputStream
import java.util.zip.GZIPInputStream

/**
 * 実在する住所の辞書。OCRの誤読を直すのと、住所から座標を引くのに使う。
 *
 * 補正は「先頭から都道府県→市区町村→町名と辿る」方式をやめた。
 * 途中で1箇所でも噛み合わないと以降が全部崩れるため、
 * エリアを固定したうえで、テキスト全体から町名を総当たりで探す方式にしている。
 *
 * 重要: 補正結果は元の候補を置き換えず、別候補として並べる。
 * 誤読が激しいと「電大入町 → 大代町」のように自信を持って間違えることがあり、
 * 黙って書き換えると気づけないため。
 *
 * データ: Geolonia 住所データ (CC BY 4.0)
 * https://github.com/geolonia/japanese-addresses
 */
object AddressDictionary {

    /** 都道府県名 -> 市区町村名のリスト */
    private var citiesByPref: LinkedHashMap<String, List<String>> = LinkedHashMap()

    /** 都道府県名+市区町村名 -> "町名|緯度|経度,町名|緯度|経度,..." */
    private var townsRaw: HashMap<String, String> = HashMap()

    /**
     * 「県市町名」-> その町の小字一覧。
     * 岡崎市だけで町名302件に対し小字は5666件あり、全部を照合対象にすると
     * 20倍重くなるうえ誤マッチも増える。町名を先に確定させてから引く。
     */
    private var koazaRaw: HashMap<String, String> = HashMap()

    /** 都道府県名+市区町村名 -> 代表座標 */
    private var centroids: HashMap<String, DoubleArray> = HashMap()

    /** 展開済みの町名リスト。使われた市だけキャッシュする。 */
    private val townCache = HashMap<String, List<Town>>()

    class Town(val name: String, val lat: Double, val lon: Double)

    /** 補正の結果。座標つきなので、住所が検索で出ない場合の逃げ道になる。 */
    class Match(
        val address: String,
        val town: String,
        val original: String,
        val lat: Double,
        val lon: Double
    )

    @Volatile
    var isReady: Boolean = false
        private set

    /** 読み込みに失敗した理由。assetsに何が入っているかも含めて記録する。 */
    @Volatile
    var loadError: String = "未実行"
        private set

    val cityCount: Int get() = townsRaw.size

    fun load(context: Context) {
        if (isReady) return
        val cities = LinkedHashMap<String, List<String>>(64)
        val towns = HashMap<String, String>(2048)
        val coords = HashMap<String, DoubleArray>(2048)
        val koaza = HashMap<String, String>(4096)
        try {
            openDictionary(context).bufferedReader().useLines { lines ->
                for (line in lines) {
                    val p = line.split('\t')
                    when {
                        // 新形式: P \t 県 \t カナ \t 市リスト / 旧形式: P \t 県 \t 市リスト
                        p.size >= 4 && p[0] == "P" -> cities[p[1]] = p[3].split(',')
                        p.size == 3 && p[0] == "P" -> cities[p[1]] = p[2].split(',')
                        // K行: 小字。町名が決まってから使うので別に持つ
                        p.size >= 4 && p[0] == "K" -> koaza[p[1] + p[2]] = p[3]
                        p.size >= 5 && p[0] == "T" -> {
                            towns[p[1]] = p[4]
                            val la = p[2].toDoubleOrNull()
                            val lo = p[3].toDoubleOrNull()
                            if (la != null && lo != null) coords[p[1]] = doubleArrayOf(la, lo)
                        }
                    }
                }
            }
            citiesByPref = cities
            koazaRaw = koaza
            townsRaw = towns
            centroids = coords
            isReady = towns.isNotEmpty()
            loadError = if (isReady) "OK" else "ファイルは開けたが中身が0件（形式違いの可能性）"
        } catch (e: Exception) {
            isReady = false
            val found = try {
                context.assets.list("")?.joinToString(",")?.take(120) ?: "(取得不可)"
            } catch (_: Exception) {
                "(一覧取得も失敗)"
            }
            loadError = "${e.javaClass.simpleName}: ${e.message} / assets内=[$found]"
        }
    }

    /**
     * Androidのビルドツールは assets 内の .gz を特別扱いし、
     * パッケージ時に拡張子を落としたり、中身を展開したりする。
     * どちらに転んでも読めるよう、名前と圧縮の有無を実際に確かめてから開く。
     */
    private fun openDictionary(context: Context): InputStream {
        var last: Exception? = null
        for (name in arrayOf("jp_addresses.tsv.gz", "jp_addresses.tsv")) {
            try {
                val stream = BufferedInputStream(context.assets.open(name), 1 shl 16)
                stream.mark(4)
                val b1 = stream.read()
                val b2 = stream.read()
                stream.reset()
                // gzipのマジックナンバー 0x1f 0x8b があるときだけ展開する
                return if (b1 == 0x1f && b2 == 0x8b) GZIPInputStream(stream) else stream
            } catch (e: Exception) {
                last = e
            }
        }
        throw (last ?: IllegalStateException("辞書ファイルが見つかりません"))
    }

    fun prefectures(): List<String> = citiesByPref.keys.toList()

    fun cities(prefecture: String): List<String> = citiesByPref[prefecture] ?: emptyList()

    private fun towns(cityKey: String): List<Town> {
        if (!isReady) return emptyList()          // 読込前は絶対にキャッシュしない
        townCache[cityKey]?.let { return it }
        val raw = townsRaw[cityKey] ?: return emptyList()
        val parsed = raw.split(',').mapNotNull {
            val f = it.split('|')
            val la = f.getOrNull(1)?.toDoubleOrNull()
            val lo = f.getOrNull(2)?.toDoubleOrNull()
            if (f.size < 3 || la == null || lo == null) null else Town(f[0], la, lo)
        }
        townCache[cityKey] = parsed
        return parsed
    }

    /** 直近の照合で何が起きたかを残す。原因切り分け用。 */
    @Volatile
    var lastTrace: String = "未実行"
        private set

    private val BANCHI = Regex("""\d+丁目\d+(?:-\d+)*|\d+(?:-\d+)+|\d+番地?\d*""")

    /**
     * 固定したエリアの中から、テキストのどこかにある町名を探す。
     * 先頭から順に辿らないので、都道府県や市区町村が読めていなくても効く。
     */
    /**
     * 固定したエリアの中から、テキストのどこかにある町名を探して上位n件返す。
     * 先頭から順に辿らないので、都道府県や市区町村が読めていなくても効く。
     */
    /** OCRが崩しやすい表記を先に整える。「丁日」「丁自」は「丁目」の誤読。 */
    private fun normalizeForMatch(t: String): String =
        t.replace("丁日", "丁目").replace("丁自", "丁目").replace("了目", "丁目")

    /**
     * 固定したエリアの中から、テキストのどこかにある町名を探して上位n件返す。
     *
     * 設計上の要点:
     *  - 窓幅は候補名の長さ±2。感熱紙では文字が丸ごと脱落するので±1では届かない。
     *  - 順位は「誤差÷町名の長さ」で決める。単純な誤差順だと、2文字の町名が
     *    1文字だけ引っかかって長い正解を押しのけてしまう。
     *  - 2文字の町名は完全一致のみ許可。誤マッチの温床になるため。
     */
    fun findInArea(rawText: String, cityKey: String, limitCount: Int = 3): List<Match> {
        if (!isReady) { lastTrace = "辞書未読込"; return emptyList() }
        val list = towns(cityKey)
        if (list.isEmpty()) { lastTrace = "「$cityKey」の町名が0件"; return emptyList() }
        val text = normalizeForMatch(rawText)

        class Hit(val ratio: Double, val town: Town, val range: IntRange)
        val hits = ArrayList<Hit>()

        for (t in list) {
            val name = t.name
            val len = name.length
            if (len < 2) continue
            val limit = when {
                len <= 2 -> 0
                len == 3 -> 1
                else -> (len * 0.4).toInt()
            }
            var bestD = Int.MAX_VALUE
            var bestR: IntRange? = null
            for (n in maxOf(2, len - 2)..(len + 2)) {
                if (n > text.length) break
                for (start in 0..(text.length - n)) {
                    val d = levenshtein(text.substring(start, start + n), name)
                    if (d <= limit && d < bestD) { bestD = d; bestR = start until (start + n) }
                }
            }
            val r = bestR ?: continue
            hits.add(Hit(bestD.toDouble() / len, t, r))
        }
        if (hits.isEmpty()) {
            lastTrace = "${cityKey}の${list.size}件と照合したが一致なし"
            return emptyList()
        }
        hits.sortWith(compareBy({ it.ratio }, { -it.town.name.length }, { it.range.first }))

        // 誤差の閾値は固定値では決められない。
        // 実測では正解が0.400のときもあれば、誤りが0.333のときもあった。
        // そこで1位からの相対で切る。1位が完全一致なら完全一致のみ残る。
        val bestRatio = hits[0].ratio
        val cutoff = bestRatio * 1.5 + 1e-9
        val kept = hits.filter { it.ratio <= cutoff }

        val out = kept.take(limitCount).map { h ->
            var after = text.substring(h.range.last + 1)
            // 「明大寺町字伝馬」のように町名の直後に小字が来る。
            // 候補はその町の数十件だけなので、ここで拾っても負荷にならない。
            val koaza = matchKoaza(cityKey + h.town.name, after)
            var label = h.town.name
            if (koaza != null) {
                label += "字" + koaza.first
                after = after.substring(koaza.second)
            }
            val banchi = (BANCHI.find(after) ?: BANCHI.find(text))?.value ?: ""
            Match(cityKey + label + banchi, label,
                text.substring(h.range.first, h.range.last + 1), h.town.lat, h.town.lon)
        }
        lastTrace = "${cityKey}(${list.size}件) 「${out[0].original}」→「${out[0].town}」"
        return out
    }

    /**
     * 都道府県だけ分かっている状態で、市区町村をテキストから特定する。
     *
     * 候補が1894市から県内の数十市に絞られるので、市名が多少崩れても当たる。
     * ただし探す位置は限定する。市区町村は都道府県の直後に来るのに、
     * 全体を走査すると住所本体の「大入町」が「大治町」に化けてしまうため。
     */
    fun findCityInPrefecture(text: String, prefecture: String): String? {
        if (!isReady) return null
        val cities = citiesByPref[prefecture] ?: return null

        val at = text.indexOf(prefecture)
        val lo = if (at >= 0) at + prefecture.length else 0
        val hi = if (at >= 0) lo + 3 else 12

        var bestKey: Triple<Double, Int, Int>? = null
        var best: String? = null

        for (city in cities) {
            // 「愛知郡東郷町」は伝票に「東郷町」とだけ書かれることがある
            val forms = if (city.contains("郡")) listOf(city, city.substringAfter("郡")) else listOf(city)
            for (name in forms) {
                val len = name.length
                if (len < 2) continue
                val limit = if (len <= 3) 1 else (len * 0.34).toInt()
                for (n in maxOf(2, len - 1)..(len + 1)) {
                    var start = lo
                    while (start <= hi && start + n <= text.length) {
                        if (start >= 0) {
                            val d = levenshtein(text.substring(start, start + n), name)
                            if (d <= limit) {
                                val key = Triple(d.toDouble() / len, -len, start)
                                if (bestKey == null || compareKey(key, bestKey!!) < 0) {
                                    bestKey = key; best = city
                                }
                            }
                        }
                        start++
                    }
                }
            }
        }
        return best
    }

    /**
     * 町名に続く文字列から小字を探す。返り値は (小字, 消費した文字数)。
     * 「字」は付いていたり省かれていたりするので両方を許す。
     */
    private fun matchKoaza(townKey: String, tail: String): Pair<String, Int>? {
        if (tail.isEmpty()) return null
        val list = koazaRaw[townKey]?.split(',') ?: return null
        val body = if (tail.startsWith("字")) tail.substring(1) else tail
        val offset = if (tail.startsWith("字")) 1 else 0

        var best: Pair<String, Int>? = null
        for (k in list) {
            if (k.isEmpty()) continue
            val limit = if (k.length <= 2) 0 else 1
            for (n in maxOf(1, k.length - 1)..(k.length + 1)) {
                if (n > body.length) break
                if (levenshtein(body.substring(0, n), k) <= limit) {
                    // 長い小字を優先する。「上池」と「上池田」なら後者。
                    if (best == null || k.length > best!!.first.length) best = k to (n + offset)
                }
            }
        }
        return best
    }

    private fun compareKey(a: Triple<Double, Int, Int>, b: Triple<Double, Int, Int>): Int {
        if (a.first != b.first) return a.first.compareTo(b.first)
        if (a.second != b.second) return a.second - b.second
        return a.third - b.third
    }

    /** 固定エリアの指定がない場合に、テキスト自身から市区町村を推測する */
    fun guessCityKey(text: String): String? {
        if (!isReady) return null
        for ((pref, cities) in citiesByPref) {
            if (!text.contains(pref)) continue
            val hit = cities.filter { text.contains(it) }.maxByOrNull { it.length }
            if (hit != null) return pref + hit
        }
        return null
    }

    /** テキストから市区町村を読み取れなかったときに、現在地から最も近い市を選ぶ */
    fun nearestCityKey(here: DoubleArray, prefecture: String? = null): String? {
        if (!isReady) return null
        return centroids.entries
            .filter { prefecture == null || it.key.startsWith(prefecture) }
            .minByOrNull { (_, c) ->
            val dy = (here[0] - c[0]) * 111.0
            val dx = (here[1] - c[1]) * 91.0
            dy * dy + dx * dx
        }?.key
    }

    private fun compare(a: Triple<Int, Int, Int>, b: Triple<Int, Int, Int>): Int {
        if (a.first != b.first) return a.first - b.first
        if (a.second != b.second) return a.second - b.second
        return a.third - b.third
    }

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
}
