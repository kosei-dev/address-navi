package com.example.comexampleaddressnavi

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast

enum class TravelMode(val label: String, val navCode: String, val dirCode: String) {
    DRIVING("車", "d", "driving"),
    WALKING("徒歩", "w", "walking"),
    TRANSIT("公共交通", "l", "transit"),
    BICYCLING("自転車", "b", "bicycling"),
}

object MapsLauncher {

    /** 経路の全体を地図で表示する。出発前に距離や所要時間を確かめたいとき向け。 */
    fun showRoute(context: Context, address: String, mode: TravelMode) {
        val uri = Uri.parse(
            "https://www.google.com/maps/dir/?api=1" +
                "&destination=${Uri.encode(address)}" +
                "&travelmode=${mode.dirCode}" + avoidParam(context, mode)
        )
        start(context, Intent(Intent.ACTION_VIEW, uri).setPackage(MAPS_PKG), fallback = uri)
    }

    /** 音声ターンバイターンのナビをすぐ開始する。 */
    fun startNavigation(context: Context, address: String, mode: TravelMode) {
        val nav = Uri.parse("google.navigation:q=${Uri.encode(address)}&mode=${mode.navCode}")
        val geo = Uri.parse("geo:0,0?q=${Uri.encode(address)}")
        start(context, Intent(Intent.ACTION_VIEW, nav).setPackage(MAPS_PKG), fallback = geo)
    }

    /**
     * 座標を直接渡してGoogleマップを開く。
     * 住所文字列だと検索に失敗する新住所でも、座標なら確実に目的地が立つ。
     */
    fun showRouteToPoint(context: Context, lat: Double, lon: Double, label: String, mode: TravelMode) {
        val uri = Uri.parse(
            "https://www.google.com/maps/dir/?api=1" +
                "&destination=$lat,$lon" +
                "&travelmode=${mode.dirCode}" + avoidParam(context, mode)
        )
        start(context, Intent(Intent.ACTION_VIEW, uri).setPackage(MAPS_PKG), fallback = uri)
    }

    fun navigateToPoint(context: Context, lat: Double, lon: Double, mode: TravelMode) {
        val nav = Uri.parse("google.navigation:q=$lat,$lon&mode=${mode.navCode}")
        val geo = Uri.parse("geo:$lat,$lon?q=$lat,$lon")
        start(context, Intent(Intent.ACTION_VIEW, nav).setPackage(MAPS_PKG), fallback = geo)
    }

    /**
     * 経由地つきで開く。渡した順に回るので、並べ替えは呼び出し側の責任。
     * Googleマップは経由地の順序を自動では最適化しない。
     * 座標が分かる届け先は座標で、分からないものは住所文字列で渡す。
     */
    fun showRouteWithWaypoints(
        context: Context,
        stops: List<String>,
        mode: TravelMode
    ) {
        if (stops.isEmpty()) return
        if (stops.size == 1) { showRoute(context, stops[0], mode); return }
        val destination = stops.last()
        val waypoints = stops.dropLast(1).joinToString("|")
        val uri = Uri.parse(
            "https://www.google.com/maps/dir/?api=1" +
                "&destination=${Uri.encode(destination)}" +
                "&waypoints=${Uri.encode(waypoints)}" +
                "&travelmode=${mode.dirCode}" + avoidParam(context, mode)
        )
        start(context, Intent(Intent.ACTION_VIEW, uri).setPackage(MAPS_PKG), fallback = uri)
    }

    /**
     * 高速・有料道路の回避。設定がオンで、かつ車の経路のときだけ効かせる。
     * 50ccは自動車専用道路に入れないため、原付で使うなら既定でオン。
     * 徒歩や自転車には意味がないので付けない。
     */
    private fun avoidParam(context: Context, mode: TravelMode): String =
        if (mode == TravelMode.DRIVING && Settings.avoidHighways(context))
            "&avoid=" + Uri.encode("tolls|highways")
        else ""

    private fun start(context: Context, primary: Intent, fallback: Uri) {
        try {
            context.startActivity(primary)
        } catch (e: ActivityNotFoundException) {
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, fallback))
            } catch (e2: ActivityNotFoundException) {
                Toast.makeText(context, "地図アプリが見つかりません", Toast.LENGTH_LONG).show()
            }
        }
    }

    private const val MAPS_PKG = "com.google.android.apps.maps"
}
