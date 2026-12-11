package io.github.eightbrows.navhud.core.view

/**
 * 軌跡と WP を選ぶ画面の「今選んでいる」の 2 行の文字（20261211-D02）: ファイル名だけ（日付は出さない）を、省かずに全部出す。
 * 長い名前は折り返す。区切りの文字（_ - / かっこ。スペースのない名前によくある）のあとに折り返してよい所（幅のない空白 U+200B）を入れて、
 * 名前の途中の数字などで切れにくくする（見た目の文字は同じ。幅のない空白を除けば元の文字）。「.」のあとには入れない（拡張子だけが次の行に行かないように）
 */
object SelectionText {

    /** 折り返してよい所（幅のない空白） */
    const val BREAK = '\u200B'

    /** このあとで折り返してよい文字 */
    private val AFTER = setOf('_', '-', '/', '(', ')', '（', '）')

    /** 区切りの文字のあとに折り返してよい所を入れる（行の終わりには入れない） */
    fun breakable(s: String): String = buildString(s.length + 8) {
        s.forEachIndexed { i, c ->
            append(c)
            if (c in AFTER && i < s.length - 1) append(BREAK)
        }
    }

    /** 軌跡の行（「軌跡：名前」。日付は付けない） */
    fun track(line: String): String = breakable(line)

    /** WP の行（「WP：名前」） */
    fun wp(line: String): String = breakable(line)
}
