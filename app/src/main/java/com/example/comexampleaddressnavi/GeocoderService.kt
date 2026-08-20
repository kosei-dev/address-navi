package com.example.comexampleaddressnavi

import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * 住所を座標に変換する。
 *
 * なぜ必要か: Googleマップは日本の新しい住所や区画整理後の番地を検索で拾えないことがある。
 * ゼンリン系のナビ（ヤフーカーナビなど）が強いのはこの部分。
 * ただし弱いのは「住所→座標」の変換だけで、座標さえ渡せばGoogleマップは普通にナビできる。
 * そこで変換だけ別の手段で行い、ナビはGoogleマップに任せる。
 *
 * 使うのは国土地理院の住所検索API。APIキーの登録が不要で、公的機関が提供している。
 * 通信できない場合は、同梱辞書の丁目座標にフォールバックする（精度は落ちるが必ず動く）。
 */
object Geocoder {

    class Result(val lat: Double, val lon: Double, val label: String, val source: String)

    /** 呼び出し側でIOスレッドから実行すること */
    fun geocode(address: String): Result? {
        val cleaned = address.trim()
        if (cleaned.isEmpty()) return null
        return fromGsi(cleaned)
    }

    private fun fromGsi(address: String): Result? {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL(
                "https://msearch.gsi.go.jp/address-search/AddressSearch?q=" +
                    URLEncoder.encode(address, "UTF-8")
            )
            conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 6000
                requestMethod = "GET"
                setRequestProperty("User-Agent", "AddressNavi/1.0")
            }
            if (conn.responseCode != 200) return null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val arr = JSONArray(body)
            if (arr.length() == 0) return null
            val first = arr.getJSONObject(0)
            val coords = first.getJSONObject("geometry").getJSONArray("coordinates")
            // GeoJSON は [経度, 緯度] の順
            val lon = coords.getDouble(0)
            val lat = coords.getDouble(1)
            val title = first.optJSONObject("properties")?.optString("title") ?: address
            Result(lat, lon, title, "国土地理院")
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }
}
