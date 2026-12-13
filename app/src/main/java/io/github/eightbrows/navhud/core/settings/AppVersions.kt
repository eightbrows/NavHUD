package io.github.eightbrows.navhud.core.settings

/**
 * 版の名前（yyyyMMdd-Xnn）の比べ方（20261212-D09）。日付 → 番号の順で比べ、X（D・R など）の文字は比べない。
 * 読めない名前は、どの読める名前よりも古いものとみなす（読めない名前どうしは同じ）
 */
object AppVersions {

    private val PATTERN = Regex("""^(\d{8})-[A-Za-z]+(\d+)$""")

    /** 読めた版（日付・番号）。読めなければ null */
    data class Parsed(val date: Int, val number: Int) : Comparable<Parsed> {
        override fun compareTo(other: Parsed): Int = compareValuesBy(this, other, { it.date }, { it.number })
    }

    fun parse(name: String?): Parsed? {
        val m = PATTERN.matchEntire(name?.trim() ?: return null) ?: return null
        return Parsed(m.groupValues[1].toInt(), m.groupValues[2].toInt())
    }

    /** a が b より新しければ正、古ければ負、同じなら 0 */
    fun compare(a: String?, b: String?): Int {
        val pa = parse(a)
        val pb = parse(b)
        return when {
            pa == null && pb == null -> 0
            pa == null -> -1
            pb == null -> 1
            else -> pa.compareTo(pb)
        }
    }

    /**
     * NEW の印を付けるか: 入った版 introduced が、前に使っていた版 prevUsed より新しいとき。
     * introduced が null（前からある項目）なら付けない。prevUsed が null（初めて入れた）なら付けない。
     * prevUsed が VersionMemory.NONE（前の版から上げたが、前の版がわからない）なら、入った版が書いてある項目に全部付ける
     */
    fun isNew(introduced: String?, prevUsed: String?): Boolean =
        introduced != null && prevUsed != null && compare(introduced, prevUsed) > 0
}

/**
 * 端末に覚える版（20261212-D09。設定ファイルには入れない）。
 * @param lastLaunched 最後に起動した版（null は覚えがない）
 * @param prevUsed 前に使っていた版（null は初めて入れたので NEW を付けない、VersionMemory.NONE は「なし」で全部に NEW）
 */
data class LaunchVersions(val lastLaunched: String?, val prevUsed: String?)

object VersionMemory {

    /** 「前に使っていた版」の「なし」（前の版から上げたが、前の版を覚えていなかった） */
    const val NONE = ""

    /**
     * 起動のとき: 最後に起動した版を今の版と比べ、違えば前に使っていた版にその値を入れ、最後に起動した版を今の版にする。同じなら何もしない（null）。
     * 最後に起動した版の覚えがないとき、ほかの保存（設定など）があれば前の版から上げたとみなし、前に使っていた版は「なし」（NONE）。
     * 何もなければ初めて入れたとみなし、前に使っていた版は null（NEW は付けない）
     */
    fun onLaunch(stored: LaunchVersions, hasOtherSaves: Boolean, current: String): LaunchVersions? = when {
        stored.lastLaunched == current -> null
        stored.lastLaunched != null -> LaunchVersions(current, stored.lastLaunched)
        hasOtherSaves -> LaunchVersions(current, NONE)
        else -> LaunchVersions(current, null)
    }
}
