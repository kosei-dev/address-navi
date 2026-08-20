package com.example.comexampleaddressnavi

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * 実際にルート検索した住所だけを残す履歴。
 *
 * 撮影のたびに保存すると誤読だらけになるので、記録するのは
 * ユーザーが目的地を確定して地図を開いた瞬間だけに限っている。
 * つまり「人が一度は目で見て通した住所」しか入らない。
 */
object HistoryStore {

    private const val FILE = "history"
    private const val KEY = "entries"
    // 候補への総当たり照合をやめ、完全一致の参照だけにしたので件数を増やしても速度に影響しない。
    // 1件あたり約50文字、200件でも20KB程度。SharedPreferencesには十分収まる。
    private const val MAX = 200

    class Entry(
        val address: String,
        val time: Long,
        val count: Int,
        val phone: String? = null,
        val note: String? = null
    )

    /** 照合用に空白を落とした形。表記ゆれで一致を取り逃がさないため。 */
    fun key(address: String): String = address.replace(" ", "").replace("　", "").trim()

    /** 候補が履歴にあるかを O(1) で引くための集合 */
    fun keySet(context: Context): Set<String> = list(context).map { key(it.address) }.toHashSet()

    fun list(context: Context): List<Entry> {
        val raw = prefs(context).getString(KEY, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val a = o.optString("a")
                if (a.isBlank()) null
                else Entry(
                    a, o.optLong("t"), o.optInt("n", 1),
                    o.optString("p").takeIf { it.isNotBlank() },
                    o.optString("m").takeIf { it.isNotBlank() }
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** 同じ住所が既にあれば回数を増やして先頭に持ち上げる */
    fun record(context: Context, address: String, phone: String? = null, note: String? = null) {
        val a = address.trim()
        if (a.isBlank()) return
        val old = list(context)
        val prev = old.firstOrNull { it.address == a }
        // 今回読めなかった項目は、前回覚えていたものを引き継ぐ
        val head = Entry(
            a, System.currentTimeMillis(), (prev?.count ?: 0) + 1,
            phone?.takeIf { it.isNotBlank() } ?: prev?.phone,
            note?.takeIf { it.isNotBlank() } ?: prev?.note
        )
        save(context, (listOf(head) + old.filter { it.address != a }).take(MAX))
    }

    /** 同じ住所に前回付いていた電話番号とメモを引く */
    fun lookup(context: Context, address: String): Entry? {
        val k = key(address)
        return list(context).firstOrNull { key(it.address) == k }
    }

    fun remove(context: Context, address: String) {
        save(context, list(context).filter { it.address != address })
    }

    fun clear(context: Context) = save(context, emptyList())

    private fun save(context: Context, entries: List<Entry>) {
        val arr = JSONArray()
        entries.forEach {
            arr.put(
                JSONObject()
                    .put("a", it.address).put("t", it.time).put("n", it.count)
                    .put("p", it.phone ?: "").put("m", it.note ?: "")
            )
        }
        prefs(context).edit().putString(KEY, arr.toString()).apply()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** 「3日前」程度の粗さで十分。配達では日付の正確さより新しさが分かればいい。 */
    fun relativeTime(time: Long): String {
        val diff = System.currentTimeMillis() - time
        val min = diff / 60_000
        return when {
            min < 1 -> "たった今"
            min < 60 -> "${min}分前"
            min < 60 * 24 -> "${min / 60}時間前"
            min < 60 * 24 * 30 -> "${min / (60 * 24)}日前"
            else -> "${min / (60 * 24 * 30)}か月前"
        }
    }
}
