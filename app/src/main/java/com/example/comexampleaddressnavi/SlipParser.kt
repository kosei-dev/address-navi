package com.example.comexampleaddressnavi

/**
 * 伝票から住所以外の情報を拾う。
 *
 * メモは手で書くものだと思っていたが、実際の伝票には
 * 「置き配」「チャイムを鳴らす」「場所:玄関ドア」といった指示が印字されている。
 * 手入力させるより、撮った時点で拾うほうが速い。
 */
object SlipParser {

    /**
     * 電話番号。伝票には注文IDのような長い数字列も並ぶので、
     * 前後に数字が続くものは弾いて、日本の電話番号の桁数に収まるものだけを拾う。
     */
    private val PHONE = Regex(
        """(?<!\d)(0\d{1,4}-\d{1,4}-\d{3,4}|0[789]0\d{8}|0\d{9})(?!\d)"""
    )

    /**
     * 配達指示に出てくる語。OCRが崩すことを前提に、崩れにくい短い断片を並べている。
     * 実測では「置き配」が「管き配」、「玄関」が「女関」、「チャイム」が「チャイ」になった。
     */
    private val INSTRUCTION = Regex(
        """(置き?配|き配|チャイ|インター|玄関|女関|宅配ボ|宅配B|手渡|不在|呼び?出|対面|鳴らす|ドア|ポスト|置き場|指定場所|備考|要望)"""
    )

    /** 指示ではないと分かっている行。住所や日時を拾わないようにする。 */
    private val NOT_INSTRUCTION = Regex(
        """(配達予定|予定時刻|発行日|注文ID|\d{4}[/\-]\d{1,2}[/\-]\d{1,2})"""
    )

    class Slip(val phone: String?, val note: String?)

    fun parse(lines: List<String>): Slip {
        val joined = lines.joinToString(" ")
        val phone = PHONE.find(joined)?.value

        val note = lines
            .map { cleanup(it) }
            .filter { it.isNotBlank() }
            .filter { INSTRUCTION.containsMatchIn(it) && !NOT_INSTRUCTION.containsMatchIn(it) }
            .distinct()
            .take(3)
            .joinToString(" / ")
            .takeIf { it.isNotBlank() }

        return Slip(phone, note)
    }

    /** 記号くずれを直す。読めれば十分なので、直せる範囲だけ直す。 */
    private fun cleanup(s: String): String =
        s.replace("女関", "玄関")
            .replace("管き配", "置き配")
            .replace("チャイを", "チャイムを")
            .replace("·", ":")
            .replace("】", "")
            .replace("【", "")
            .trim()
            .trimStart('r', '「', '|')
            .trim()
}
