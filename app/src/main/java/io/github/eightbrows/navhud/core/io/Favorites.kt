package io.github.eightbrows.navhud.core.io

import io.github.eightbrows.navhud.core.Tuning
import java.time.Instant

/**
 * お気に入りの 1 組（20261209-D07。軌跡と WP を選ぶ画面）: お気に入りのフォルダにコピーした軌跡のファイルの名前・セッション
 * （zip の中の track.csv の名前。zip でなければ null）・WP のファイルの名前（WPなしは null）・登録日時 [epoch ms]
 */
data class Favorite(val track: String, val session: String?, val wp: String?, val addedMs: Long) {
    /** 同じ組か（登録日時は見ない） */
    val key: FavoriteKey get() = FavoriteKey(track, session, wp)

    /** 使っているファイルの名前 */
    val files: List<String> get() = listOfNotNull(track, wp)
}

/** お気に入りの組の見分け（ファイルの名前・セッション・WP） */
data class FavoriteKey(val track: String, val session: String?, val wp: String?)

/**
 * お気に入りの決まり（20261209-D07）。一覧は新しく登録したものが上。max 組まで。Android に依存しない
 */
object Favorites {

    sealed interface AddResult {
        data class Added(val list: List<Favorite>) : AddResult
        /** もう登録してある（何もしない） */
        data object Exists : AddResult
        /** いっぱい（max 組） */
        data object Full : AddResult
    }

    fun add(list: List<Favorite>, fav: Favorite, max: Int = Tuning.FAVORITES_MAX): AddResult = when {
        list.any { it.key == fav.key } -> AddResult.Exists
        list.size >= max -> AddResult.Full
        else -> AddResult.Added(listOf(fav) + list)
    }

    fun remove(list: List<Favorite>, key: FavoriteKey): List<Favorite> = list.filter { it.key != key }

    /**
     * 組を消したときにコピーしたファイルをどうするか: 消してよいもの（ほかの組が使っていない）と、残すもの（ほかの組が使っている）
     */
    fun filesOnRemove(removed: Favorite, remaining: List<Favorite>): Pair<List<String>, List<String>> {
        val used = remaining.flatMap { it.files }.toSet()
        val (keep, delete) = removed.files.distinct().partition { it in used }
        return delete to keep
    }

    /** コピーするときの名前の決め方の結果: 同じ中身のファイルがある（使い回す）か、この名前でコピーするか */
    sealed interface CopyPlan {
        val name: String
        data class Reuse(override val name: String) : CopyPlan
        data class Copy(override val name: String) : CopyPlan
    }

    /**
     * お気に入りのフォルダにコピーするときの名前: 同じ名前・同じ大きさ・同じ中身のファイルがあれば使い回す。
     * 名前が同じで中身が違えば「名前 (2).拡張子」「名前 (3).拡張子」…を順に見る（同じ中身があれば使い回し、空いていればその名前でコピー）
     * @param sizeOf フォルダにあるファイルの大きさ（なければ null）
     * @param sameContent フォルダのそのファイルが、コピーするファイルと同じ中身か（大きさが同じときだけ呼ぶ）
     */
    fun planCopy(name: String, size: Long, sizeOf: (String) -> Long?, sameContent: (String) -> Boolean): CopyPlan {
        var n = 1
        while (true) {
            val candidate = numbered(name, n)
            val s = sizeOf(candidate) ?: return CopyPlan.Copy(candidate)
            if (s == size && sameContent(candidate)) return CopyPlan.Reuse(candidate)
            n++
        }
    }

    /** n 番目の名前（1 はそのまま。2 から「名前 (n).拡張子」） */
    fun numbered(name: String, n: Int): String {
        if (n <= 1) return name
        val dot = name.lastIndexOf('.')
        return if (dot > 0) "${name.substring(0, dot)} ($n)${name.substring(dot)}" else "$name ($n)"
    }
}

/** favorites.json を読めなかった理由 */
enum class FavoritesError { NOT_JSON, NOT_FAVORITES, NEWER_FORMAT }

sealed interface FavoritesRead {
    data class Ok(val list: List<Favorite>) : FavoritesRead
    data class Error(val error: FavoritesError) : FavoritesRead
}

/**
 * favorites.json（20261209-D07）: お気に入りのフォルダに置く組の一覧。アプリを入れ直したとき・機種を替えたときは、
 * フォルダを選び直せばこれを読んで戻す。
 * ```
 * { "kind": "NavHUD-favorites", "format": 1,
 *   "favorites": [ { "track": "walk.zip", "session": "session_20261122_121430/track.csv", "wp": "route.csv", "addedAt": "2026-12-09T01:23:45Z" } ] }
 * ```
 * session は zip でなければ null、wp は WPなしなら null。並びは新しく登録したものが上。読めない組（track がない）は飛ばす
 */
object FavoritesJson {
    const val KIND = "NavHUD-favorites"
    const val FORMAT = 1L
    const val FILE_NAME = "favorites.json"

    fun write(list: List<Favorite>): String {
        val sb = StringBuilder()
        sb.append("{\n  \"kind\": ").append(q(KIND)).append(",\n  \"format\": ").append(FORMAT).append(",\n  \"favorites\": [")
        list.forEachIndexed { i, f ->
            sb.append(if (i == 0) "\n" else ",\n")
            sb.append("    { \"track\": ").append(q(f.track))
                .append(", \"session\": ").append(f.session?.let(::q) ?: "null")
                .append(", \"wp\": ").append(f.wp?.let(::q) ?: "null")
                .append(", \"addedAt\": ").append(q(Instant.ofEpochMilli(f.addedMs).toString()))
                .append(" }")
        }
        sb.append(if (list.isEmpty()) "]\n}\n" else "\n  ]\n}\n")
        return sb.toString()
    }

    fun read(text: String): FavoritesRead {
        val root = runCatching { MiniJson.parse(text.removePrefix("\uFEFF")) }.getOrNull() as? Map<*, *>
            ?: return FavoritesRead.Error(FavoritesError.NOT_JSON)
        if (root["kind"] != KIND) return FavoritesRead.Error(FavoritesError.NOT_FAVORITES)
        val format = (root["format"] as? Number)?.toLong() ?: return FavoritesRead.Error(FavoritesError.NOT_FAVORITES)
        if (format > FORMAT) return FavoritesRead.Error(FavoritesError.NEWER_FORMAT)
        val arr = root["favorites"] as? List<*> ?: return FavoritesRead.Error(FavoritesError.NOT_FAVORITES)
        val list = arr.mapNotNull { e ->
            val m = e as? Map<*, *> ?: return@mapNotNull null
            val track = (m["track"] as? String)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val at = (m["addedAt"] as? String)?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() } ?: 0L
            Favorite(track, (m["session"] as? String)?.ifEmpty { null }, (m["wp"] as? String)?.ifEmpty { null }, at)
        }.distinctBy { it.key }
        return FavoritesRead.Ok(list)
    }

    private fun q(s: String): String {
        val sb = StringBuilder("\"")
        for (c in s) {
            when {
                c == '"' -> sb.append("\\\"")
                c == '\\' -> sb.append("\\\\")
                c == '\n' -> sb.append("\\n")
                c == '\r' -> sb.append("\\r")
                c == '\t' -> sb.append("\\t")
                c < ' ' -> sb.append("\\u").append(Integer.toHexString(c.code).padStart(4, '0'))
                else -> sb.append(c)
            }
        }
        return sb.append('"').toString()
    }
}

/**
 * どの組がお気に入りに入っているかの覚え（20261209-D07。この端末だけ）: 選んだ元のファイル（軌跡の場所・セッション・WP の場所か WPなし）から、
 * 登録した組への対応。フォルダや履歴から選んだ組にも ★ を出すのに使う。1 行に 1 つ「軌跡 TAB セッション TAB WP（なしは -） TAB 組の軌跡 TAB 組のセッション TAB 組の WP（なしは -）」
 */
class FavoriteSources(private val kv: KeyValueStore, private val key: String) {
    data class Source(val trackUri: String, val entry: String?, val wpUri: String?)

    fun all(): Map<Source, FavoriteKey> = decode(kv.get(key))

    fun get(s: Source): FavoriteKey? = all()[s]

    fun set(s: Source, fav: FavoriteKey) = save(all() + (s to fav))

    /** 一覧にない組を指すものを忘れる */
    fun prune(keys: Collection<FavoriteKey>) {
        val now = all()
        val kept = now.filterValues { it in keys }
        if (kept.size != now.size) save(kept)
    }

    private fun save(m: Map<Source, FavoriteKey>) {
        if (m.isEmpty()) kv.remove(key) else kv.put(key, encode(m))
    }

    companion object {
        private const val NONE = "-"
        private val CONTROL = Regex("[\\t\\r\\n]+")
        private fun c(s: String) = s.replace(CONTROL, " ")

        fun encode(m: Map<Source, FavoriteKey>): String = m.entries.joinToString("\n") { (s, f) ->
            listOf(s.trackUri, s.entry.orEmpty(), s.wpUri ?: NONE, c(f.track), f.session.orEmpty(), f.wp?.let(::c) ?: NONE).joinToString("\t")
        }

        fun decode(text: String?): Map<Source, FavoriteKey> {
            if (text.isNullOrEmpty()) return emptyMap()
            return text.split('\n').mapNotNull { l ->
                val p = l.split('\t')
                if (p.size != 6 || p[0].isEmpty() || p[3].isEmpty()) return@mapNotNull null
                Source(p[0], p[1].ifEmpty { null }, p[2].takeIf { it != NONE }) to FavoriteKey(p[3], p[4].ifEmpty { null }, p[5].takeIf { it != NONE })
            }.toMap()
        }
    }
}
