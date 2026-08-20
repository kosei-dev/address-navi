package com.example.comexampleaddressnavi

import android.content.Context

/** 起動メニューから変えられる設定。項目は最小限に留める。 */
object Settings {

    private const val FILE = "settings"

    /**
     * 高速道路と有料道路を避ける。
     * 50ccは自動車専用道路に入れないので、原付で使うなら既定でオン。
     */
    fun avoidHighways(context: Context): Boolean =
        prefs(context).getBoolean("avoid_highways", true)

    fun setAvoidHighways(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean("avoid_highways", value).apply()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
}
