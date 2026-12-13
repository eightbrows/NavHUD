package io.github.eightbrows.navhud.core.io

import io.github.eightbrows.navhud.core.Tuning
import java.io.File
import java.security.MessageDigest

/**
 * 軌跡と WP を選ぶ画面のキャッシュ: サムネイル・WP の点・フォルダのスキャンの結果を、アプリのキャッシュのフォルダ（cacheDir の下）に
 * 1 件 1 ファイルで置く。id は何のものか（ファイルの場所とセッション・フォルダ）、stamp は中身の鍵（大きさ・更新日時）。
 * 同じ id で stamp が違えば、ないのと同じ（呼んだ側が作り直して put で上書きする）。max 件を超えたら、使っていない古いもの
 * （最後に読み書きした時刻）から消す。フォルダごと消されても動く（ないのと同じ）。Android に依存しない
 */
class PickerCache(private val dir: File, private val max: Int = Tuning.PICKER_CACHE_MAX, private val now: () -> Long = System::currentTimeMillis) {

    /** id のもの（stamp が同じときだけ）。読めたら使った時刻を新しくする */
    fun get(id: String, stamp: String): String? = runCatching {
        val f = fileOf(id)
        if (!f.isFile) return null
        val text = f.readText(Charsets.UTF_8)
        val l1 = text.indexOf('\n')
        val l2 = if (l1 < 0) -1 else text.indexOf('\n', l1 + 1)
        if (l2 < 0) return null
        if (text.substring(0, l1) != clean(id) || text.substring(l1 + 1, l2) != clean(stamp)) return null
        f.setLastModified(now())
        text.substring(l2 + 1)
    }.getOrNull()

    /** 置く（同じ id のものは上書き）。置いたあと max 件を超えていれば古いものを消す。書けなくても何もしない */
    fun put(id: String, stamp: String, payload: String) {
        val _ = runCatching {
            dir.mkdirs()
            val f = fileOf(id)
            f.writeText(clean(id) + "\n" + clean(stamp) + "\n" + payload, Charsets.UTF_8)
            f.setLastModified(now())
            trim()
        }
    }

    /** id のものを消す */
    fun remove(id: String) {
        val _ = runCatching { fileOf(id).delete() }
    }

    /** 今の件数 */
    fun count(): Int = dir.listFiles { f -> f.isFile && f.name.endsWith(EXT) }?.size ?: 0

    private fun trim() {
        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(EXT) } ?: return
        if (files.size <= max) return
        files.sortedWith(compareBy<File>({ it.lastModified() }, { it.name })).take(files.size - max).forEach { it.delete() }
    }

    private fun fileOf(id: String): File = File(dir, hash(id) + EXT)

    companion object {
        private const val EXT = ".txt"

        private fun clean(s: String) = s.replace('\n', ' ').replace('\r', ' ')

        /** ファイルの名前（id の SHA-1 の 16 進） */
        fun hash(id: String): String =
            MessageDigest.getInstance("SHA-1").digest(id.toByteArray(Charsets.UTF_8)).toHex()

        /** 16 進の文字（端末の言語によらない） */
        fun ByteArray.toHex(): String {
            val d = "0123456789abcdef"
            val sb = StringBuilder(size * 2)
            for (b in this) sb.append(d[(b.toInt() shr 4) and 15]).append(d[b.toInt() and 15])
            return sb.toString()
        }

        /** 中身の鍵: 大きさと更新日時（分からなければ -1） */
        fun stamp(size: Long?, modifiedMs: Long?): String = "${size ?: -1}:${modifiedMs ?: -1}"

        /** 中身の鍵。大きさも更新日時も分からなければ null（変わったか分からないので、覚えたものを使わない） */
        fun knownStamp(size: Long?, modifiedMs: Long?): String? = if (size == null && modifiedMs == null) null else stamp(size, modifiedMs)
    }
}

/**
 * メモリの中だけの覚え（画面を開き直したときに、変わっていないものを読み直さない）: key ごとに stamp と値。
 * stamp が違えば・分からなければ（null）ないのと同じ。max 件を超えたら、使っていない古いものから忘れる
 */
class StampMemo<T : Any>(private val max: Int = Tuning.PICKER_MEMO_MAX) {
    private val map = LinkedHashMap<String, Pair<String, T>>(16, 0.75f, true)

    @Synchronized
    fun get(key: String, stamp: String?): T? = stamp?.let { s -> map[key]?.takeIf { it.first == s }?.second }

    @Synchronized
    fun put(key: String, stamp: String?, value: T) {
        if (stamp == null) return
        map[key] = stamp to value
        while (map.size > max) map.remove(map.keys.first())
    }

    @Synchronized
    fun remove(key: String) {
        map.remove(key)
    }
}

/**
 * 履歴の行を開けるか・WP の数（FILE の画面を開くたびに確かめる）。大きさ・更新日時（probe.stamp）が前に確かめたときと同じファイルは、
 * 前の結果を使う（開いてみる・読んで数えるのをしない）。stamp が分からない（消えた・許可がない・プロバイダが答えない）ときは毎回確かめる
 */
class OpenChecks(private val probe: Probe) {

    /** 端末のファイルを見る所（テストでは置き換える） */
    interface Probe {
        /** 大きさと更新日時の鍵（PickerCache.knownStamp。分からなければ null） */
        fun stamp(uri: String): String?

        fun canOpen(uri: String): Boolean

        /** WP の数（読めなければ null） */
        fun count(uri: String): Int?
    }

    /** 開けるか・WP の数（counted は数えてみたか。数えて読めなかったときは count が null） */
    data class Result(val openable: Boolean, val count: Int? = null, val counted: Boolean = false)

    private val memo = StampMemo<Result>()

    /** wantCount は WP の数も要るか（数のない前の版の WP の行）。開けないファイルは数えない */
    fun check(uri: String, wantCount: Boolean): Result {
        val stamp = probe.stamp(uri)
        memo.get(uri, stamp)?.let { r -> if (!wantCount || r.counted || !r.openable) return r }
        val ok = probe.canOpen(uri)
        val r = if (wantCount && ok) Result(true, probe.count(uri), counted = true) else Result(ok)
        memo.put(uri, stamp, r)
        return r
    }
}
