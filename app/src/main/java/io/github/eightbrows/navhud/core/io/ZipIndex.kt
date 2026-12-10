package io.github.eightbrows.navhud.core.io

import java.io.IOException
import java.util.zip.Inflater

/** 好きな位置から読めるファイル（20261209-D07。zip の目次だけを読むのに使う）。size はファイルの長さ */
interface RandomAccessBytes {
    val size: Long

    /** pos から len バイト（ファイルの終わりで短くなる） */
    fun read(pos: Long, len: Int): ByteArray
}

/** バイト列をそのまま（テスト・小さいファイル） */
class ByteArrayAccess(private val bytes: ByteArray) : RandomAccessBytes {
    override val size: Long get() = bytes.size.toLong()
    override fun read(pos: Long, len: Int): ByteArray {
        if (pos >= bytes.size) return ByteArray(0)
        return bytes.copyOfRange(pos.toInt(), minOf(bytes.size.toLong(), pos + len).toInt())
    }
}

/** zip の目次の 1 項目（名前・圧縮の方法・大きさ・中身の場所） */
data class ZipIndexEntry(val name: String, val method: Int, val compressedSize: Long, val size: Long, val localHeaderOffset: Long) {
    val isDirectory: Boolean get() = name.endsWith("/")
}

/**
 * zip の目次（ファイルの終わりにある中央ディレクトリ）を読む（20261209-D07。軌跡と WP を選ぶ画面のフォルダの一覧）。
 * 中身は全部は読まず、目次と、要る項目（meta.json）だけを読む。zip64・暗号・分割の zip は読まない（IOException。呼んだ側は流し読みに戻る）。
 * Android に依存しない
 */
object ZipIndex {
    private const val EOCD_SIG = 0x06054b50L
    private const val CEN_SIG = 0x02014b50L
    private const val LOC_SIG = 0x04034b50L
    private const val EOCD_MIN = 22
    private const val MAX_COMMENT = 0xFFFF

    /** 読む項目の大きさの上限（meta.json は 1 KB ほど） */
    const val MAX_ENTRY_BYTES = 1L shl 20

    /** 目次の項目（zip の中の順） */
    fun entries(src: RandomAccessBytes): List<ZipIndexEntry> {
        val size = src.size
        if (size < EOCD_MIN) throw IOException("zip が短い")
        val tailLen = minOf(size, (EOCD_MIN + MAX_COMMENT).toLong()).toInt()
        val tail = src.read(size - tailLen, tailLen)
        var at = -1
        for (i in tail.size - EOCD_MIN downTo 0) {
            if (u32(tail, i) == EOCD_SIG) { at = i; break }
        }
        if (at < 0) throw IOException("zip の目次がない")
        val count = u16(tail, at + 10)
        val cenSize = u32(tail, at + 12)
        val cenOffset = u32(tail, at + 16)
        if (count == 0xFFFF || cenSize == 0xFFFFFFFFL || cenOffset == 0xFFFFFFFFL) throw IOException("zip64 は読まない")
        if (cenOffset + cenSize > size || cenSize > Int.MAX_VALUE) throw IOException("zip の目次が壊れている")
        val cen = src.read(cenOffset, cenSize.toInt())
        if (cen.size.toLong() != cenSize) throw IOException("zip の目次が途中で切れている")
        val out = ArrayList<ZipIndexEntry>(count)
        var p = 0
        repeat(count) {
            if (p + 46 > cen.size || u32(cen, p) != CEN_SIG) throw IOException("zip の目次が壊れている")
            val flags = u16(cen, p + 8)
            val method = u16(cen, p + 10)
            val csize = u32(cen, p + 20)
            val usize = u32(cen, p + 24)
            val nameLen = u16(cen, p + 28)
            val extraLen = u16(cen, p + 30)
            val commentLen = u16(cen, p + 32)
            val local = u32(cen, p + 42)
            if (p + 46 + nameLen > cen.size) throw IOException("zip の目次が壊れている")
            // 名前は UTF-8 で読む（GpsLogger の zip は英数字だけ）
            val name = String(cen, p + 46, nameLen, Charsets.UTF_8).replace('\\', '/')
            if (flags and 1 == 0) out += ZipIndexEntry(name, method, csize, usize, local)
            p += 46 + nameLen + extraLen + commentLen
        }
        return out
    }

    /** 項目の中身（しまっただけ（0）と deflate（8）だけ）。大きすぎる項目は読まない */
    fun read(src: RandomAccessBytes, e: ZipIndexEntry): ByteArray {
        if (e.size > MAX_ENTRY_BYTES || e.compressedSize > MAX_ENTRY_BYTES) throw IOException("項目が大きすぎる")
        val head = src.read(e.localHeaderOffset, 30)
        if (head.size < 30 || u32(head, 0) != LOC_SIG) throw IOException("zip の項目が壊れている")
        val dataAt = e.localHeaderOffset + 30 + u16(head, 26) + u16(head, 28)
        val data = src.read(dataAt, e.compressedSize.toInt())
        if (data.size.toLong() != e.compressedSize) throw IOException("zip の項目が途中で切れている")
        return when (e.method) {
            0 -> data
            8 -> {
                val inf = Inflater(true)
                try {
                    inf.setInput(data)
                    val out = ByteArray(e.size.toInt())
                    var n = 0
                    while (n < out.size) {
                        val r = inf.inflate(out, n, out.size - n)
                        if (r == 0 && (inf.finished() || inf.needsInput() || inf.needsDictionary())) break
                        n += r
                    }
                    if (n != out.size) throw IOException("zip の項目が壊れている")
                    out
                } catch (x: java.util.zip.DataFormatException) {
                    throw IOException("zip の項目が壊れている", x)
                } finally {
                    inf.end()
                }
            }
            else -> throw IOException("読めない圧縮の方法 ${e.method}")
        }
    }

    private fun u16(b: ByteArray, i: Int): Int = (b[i].toInt() and 0xFF) or ((b[i + 1].toInt() and 0xFF) shl 8)
    private fun u32(b: ByteArray, i: Int): Long = (u16(b, i).toLong()) or (u16(b, i + 2).toLong() shl 16)
}
