package io.github.eightbrows.navhud.core.settings

/**
 * 設定を変えた回数（20261212-D07）。Android に依存しない。
 *
 * 項目（設定画面の SettingKey の名前）ごとの数を、設定ファイルごと（自端末の設定も）に持つ。
 * 設定画面を閉じるとき、その画面で項目の操作をして、開いたときと値が変わっている項目にそれぞれ 1 を足す（1 回の画面で何度変えても 1）。
 * プリセットの切り替え・設定ファイルの切り替え・「初期値に戻す」など、項目の操作でない変わり方は数えない。
 * プリセットごとの値も項目ごとに 1 つの数（どのプリセットで変えたかは分けない）
 */
object ChangeCounts {
    /** items のそれぞれに 1 を足す */
    fun add(counts: Map<String, Int>, items: Collection<String>): Map<String, Int> {
        if (items.isEmpty()) return counts
        val out = LinkedHashMap(counts)
        for (k in items) out[k] = (out[k] ?: 0) + 1
        return out
    }

    /** 保存の文字（「NAME:3,NAME2:1」。名前の順。0 は書かない） */
    fun encode(counts: Map<String, Int>): String =
        counts.filterValues { it > 0 }.toSortedMap().entries.joinToString(",") { "${it.key}:${it.value}" }

    /** 保存の文字から読む（読めない所・0 以下は読み飛ばす） */
    fun decode(s: String?): Map<String, Int> {
        val out = LinkedHashMap<String, Int>()
        for (e in s.orEmpty().split(',')) {
            val p = e.split(':')
            if (p.size != 2) continue
            val name = p[0].trim()
            val n = p[1].trim().toIntOrNull() ?: continue
            if (name.isNotEmpty() && n > 0) out[name] = n
        }
        return out
    }

    /** 0 以下を落とす（JSON から読んだときなど） */
    fun clean(counts: Map<String, Int>): Map<String, Int> = counts.filter { (k, v) -> k.isNotBlank() && v > 0 }

    /** 項目の名前の横に出す文字（「×3」。0 は出さない） */
    fun label(n: Int): String? = if (n > 0) "×$n" else null
}

/**
 * 設定画面を開いている間の数え方（20261212-D07）。開いたときの値を覚え、項目の操作ごとに変わった値の名前（SettingsCodec.fullValues の名前）を
 * その項目に結びつける。閉じるとき（finish）、結びつけた名前のどれかが開いたときと違う項目を返す（それぞれ 1 を足す）。
 * 項目の操作でない変わり方（プリセットの切り替え・初期値に戻す・設定ファイルの切り替え）は record しないので数えない
 */
class SettingsSession(open: NavSettings) {
    private val openValues = SettingsCodec.fullValues(open)
    private val touched = LinkedHashMap<String, MutableSet<String>>()

    /** 項目 item の操作で before から after に変えた（値が変わらなければ何もしない） */
    fun record(item: String, before: NavSettings, after: NavSettings) {
        val a = SettingsCodec.fullValues(before)
        val b = SettingsCodec.fullValues(after)
        val changed = (a.keys + b.keys).filter { a[it] != b[it] }
        if (changed.isNotEmpty()) touched.getOrPut(item) { LinkedHashSet() } += changed
    }

    /** 閉じるとき: 1 を足す項目（操作した項目のうち、開いたときと値が違うもの） */
    fun finish(close: NavSettings): Set<String> {
        val c = SettingsCodec.fullValues(close)
        return touched.filterValues { names -> names.any { openValues[it] != c[it] } }.keys
    }
}
