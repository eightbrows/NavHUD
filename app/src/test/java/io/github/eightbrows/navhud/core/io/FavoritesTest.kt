package io.github.eightbrows.navhud.core.io

import io.github.eightbrows.navhud.core.Tuning
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * お気に入り（20261209-D07）: 登録・外す・100 組・同じ中身のファイルの使い回し・同じ名前の番号・削除で使われているファイルを消さない・
 * favorites.json の読み書きと入れ直したときの戻し方・元のファイルの組の覚え
 */
class FavoritesTest {

    private class MapStore : KeyValueStore {
        val map = HashMap<String, String>()
        override fun get(key: String) = map[key]
        override fun put(key: String, value: String) { map[key] = value }
        override fun remove(vararg keys: String) { keys.forEach { map.remove(it) } }
    }

    private val a = Favorite("walk.zip", "session_20261122_121430/track.csv", "峠.csv", 1_000)
    private val b = Favorite("walk.zip", "session_20261122_132237/track.csv", null, 2_000)
    private val c = Favorite("car.csv", null, "峠.csv", 3_000)

    @Test
    fun addPutsNewestFirstAndRefusesDuplicatesAndOverflow() {
        var list = emptyList<Favorite>()
        for (f in listOf(a, b, c)) list = (Favorites.add(list, f) as Favorites.AddResult.Added).list
        assertEquals(listOf(c, b, a), list)
        // 同じ組（登録日時は違っても）はもう入っている
        assertEquals(Favorites.AddResult.Exists, Favorites.add(list, a.copy(addedMs = 9)))
        // 100 組でいっぱい
        val full = (1..Tuning.FAVORITES_MAX).map { Favorite("t$it.csv", null, null, it.toLong()) }
        assertEquals(Favorites.AddResult.Full, Favorites.add(full, a))
        assertTrue(Favorites.add(full.drop(1), a) is Favorites.AddResult.Added)
        // 外す
        assertEquals(listOf(c, a), Favorites.remove(list, b.key))
    }

    @Test
    fun removingKeepsFilesUsedByOtherFavorites() {
        val rest = listOf(b, c)
        // a の walk.zip は b が、峠.csv は c が使っている: どちらも消さない
        assertEquals(emptyList<String>() to listOf("walk.zip", "峠.csv"), Favorites.filesOnRemove(a, rest))
        // c を消す: car.csv は誰も使っていない。峠.csv は a が使っている
        assertEquals(listOf("car.csv") to listOf("峠.csv"), Favorites.filesOnRemove(c, listOf(a, b)))
        // 最後の 1 つなら全部消してよい
        assertEquals(listOf("walk.zip", "峠.csv") to emptyList<String>(), Favorites.filesOnRemove(a, emptyList()))
    }

    @Test
    fun copyReusesSameContentAndNumbersDifferentContent() {
        // フォルダにあるもの: 名前 → (大きさ, 中身)
        val folder = mapOf("walk.zip" to (100L to "A"), "walk (2).zip" to (100L to "B"), "route.csv" to (50L to "R"))
        fun plan(name: String, size: Long, content: String) =
            Favorites.planCopy(name, size, { folder[it]?.first }, { folder[it]?.second == content })
        // 名前・大きさ・中身が同じ: 使い回す（コピーしない）
        assertEquals(Favorites.CopyPlan.Reuse("walk.zip"), plan("walk.zip", 100, "A"))
        // 名前は同じで中身が違う: 番号のものを見る（同じ中身があれば使い回す）
        assertEquals(Favorites.CopyPlan.Reuse("walk (2).zip"), plan("walk.zip", 100, "B"))
        assertEquals(Favorites.CopyPlan.Copy("walk (3).zip"), plan("walk.zip", 100, "C"))
        // 大きさが違えば中身は比べない
        assertEquals(Favorites.CopyPlan.Copy("route (2).csv"), Favorites.planCopy("route.csv", 51, { folder[it]?.first }, { error("比べない") }))
        // ないファイルはそのままの名前
        assertEquals(Favorites.CopyPlan.Copy("新しい.gpx"), plan("新しい.gpx", 1, "N"))
        assertEquals("notes (2)", Favorites.numbered("notes", 2))
    }

    @Test
    fun jsonRoundTripAndRestoreAfterReinstall() {
        val list = listOf(c, b, a.copy(wp = "名前 \"引用\" \\ と\tタブ.csv"))
        val text = FavoritesJson.write(list)
        // 入れ直したあと、フォルダを選び直して読む: 同じ一覧に戻る（登録日時は秒より細かい所もそのまま）
        assertEquals(FavoritesRead.Ok(list), FavoritesJson.read(text))
        assertTrue(text.contains("\"format\": 1"))
        assertTrue(text.contains("\"session\": null"))
        assertTrue(text.contains("\"wp\": null"))
        assertEquals(FavoritesRead.Ok(emptyList()), FavoritesJson.read(FavoritesJson.write(emptyList())))
        // 読めないもの
        assertEquals(FavoritesRead.Error(FavoritesError.NOT_JSON), FavoritesJson.read("{"))
        assertEquals(FavoritesRead.Error(FavoritesError.NOT_FAVORITES), FavoritesJson.read("""{"kind":"NavHUD-settings","format":1,"favorites":[]}"""))
        assertEquals(FavoritesRead.Error(FavoritesError.NEWER_FORMAT), FavoritesJson.read("""{"kind":"NavHUD-favorites","format":2,"favorites":[]}"""))
        // 軌跡のない組・同じ組は飛ばす。BOM は読み飛ばす
        val odd = "\uFEFF" + """{"kind":"NavHUD-favorites","format":1,"favorites":[{"track":"","wp":null},{"track":"t.csv"},{"track":"t.csv","addedAt":"x"}]}"""
        assertEquals(FavoritesRead.Ok(listOf(Favorite("t.csv", null, null, 0))), FavoritesJson.read(odd))
    }

    @Test
    fun sourcesRememberWhichOriginalFilesArePaired() {
        val kv = MapStore()
        val s = FavoriteSources(kv, "src")
        val src = FavoriteSources.Source("content://dl/walk.zip", "session_20261122_121430/track.csv", "content://dl/峠.csv")
        val none = FavoriteSources.Source("content://dl/car.csv", null, null)
        s.set(src, a.key)
        s.set(none, b.key)
        assertEquals(a.key, s.get(src))
        assertEquals(b.key, FavoriteSources(kv, "src").get(none))
        assertNull(s.get(src.copy(wpUri = null)))
        // 一覧にない組を指すものは忘れる
        s.prune(listOf(b.key))
        assertNull(s.get(src))
        assertEquals(b.key, s.get(none))
        s.prune(emptyList())
        assertTrue(kv.map.isEmpty())
    }
}
