package io.github.eightbrows.navhud.core.io

/**
 * 見出しのある CSV の読み方（track.csv・steps.csv）。区切りはカンマで、引用符は使わない。列は名前で引くので、
 * 列の順の違い・知らない列・末尾の欠けに強い。先頭の BOM と、欄の端の空白・CR は取り、空行は飛ばす
 */
internal class CsvTable private constructor(private val columns: Map<String, Int>, private val lines: Iterator<String>) {

    /** 見出しの名前の列の番号（ないなら null） */
    fun column(name: String): Int? = columns[name]

    /** 見出しのあとの行（空行を除く） */
    fun rows(): Sequence<Row> = lines.asSequence().filter { it.isNotBlank() }.map { Row(it.split(',')) }

    /** 1 行。欄は列の番号で引き、列がない・空・読めないなら null */
    class Row(private val fields: List<String>) {
        fun str(i: Int?): String? = i?.let { fields.getOrNull(it) }?.trim()?.takeIf { it.isNotEmpty() }
        fun double(i: Int?): Double? = str(i)?.toDoubleOrNull()?.takeIf { it.isFinite() }
        fun float(i: Int?): Float? = str(i)?.toFloatOrNull()?.takeIf { it.isFinite() }
        fun long(i: Int?): Long? = str(i)?.toLongOrNull()
    }

    companion object {
        /** 1 行もなければ null */
        fun of(lines: Sequence<String>): CsvTable? {
            val iter = lines.iterator()
            if (!iter.hasNext()) return null
            val header = iter.next().removePrefix("\uFEFF").split(',').map { it.trim() }
            return CsvTable(header.withIndex().associate { (i, name) -> name to i }, iter)
        }
    }
}
