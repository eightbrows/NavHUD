package io.github.eightbrows.navhud.core.io

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * 軌跡と WP を選ぶ画面のキャッシュ（20261209-D07）: 鍵（場所・大きさ・更新日時）が変わったら作り直す・上限を超えたら使っていない古いものから消す・
 * 消されても動く。あわせて画面の覚え（PickerMemory）
 */
class PickerCacheTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private class MapStore : KeyValueStore {
        val map = HashMap<String, String>()
        override fun get(key: String) = map[key]
        override fun put(key: String, value: String) { map[key] = value }
        override fun remove(vararg keys: String) { keys.forEach { map.remove(it) } }
    }

    @Test
    fun stampChangeMeansRebuild() {
        var t = 1_000L
        val c = PickerCache(File(tmp.root, "picker"), max = 10) { t }
        val id = "thumb|content://t/a.csv|"
        assertNull(c.get(id, PickerCache.stamp(100, 5)))
        c.put(id, PickerCache.stamp(100, 5), "サムネイル\n2 行目")
        assertEquals("サムネイル\n2 行目", c.get(id, PickerCache.stamp(100, 5)))
        // 大きさか更新日時が変わった: ないのと同じ（作り直して上書き）
        assertNull(c.get(id, PickerCache.stamp(101, 5)))
        assertNull(c.get(id, PickerCache.stamp(100, 6)))
        t = 2_000
        c.put(id, PickerCache.stamp(101, 6), "新しい")
        assertEquals("新しい", c.get(id, PickerCache.stamp(101, 6)))
        assertEquals(1, c.count())
        // 分からない値は -1
        assertEquals("-1:-1", PickerCache.stamp(null, null))
    }

    @Test
    fun oldestUnusedEntriesAreDroppedOverTheLimit() {
        var t = 0L
        val c = PickerCache(File(tmp.root, "picker"), max = 3) { t }
        for (i in 1..3) { t = i * 1000L; c.put("id$i", "s", "v$i") }
        // id1 を使う（使った時刻が新しくなる）
        t = 10_000
        assertEquals("v1", c.get("id1", "s"))
        t = 11_000
        c.put("id4", "s", "v4")
        // いちばん使っていない id2 が消える
        assertEquals(3, c.count())
        assertNull(c.get("id2", "s"))
        assertEquals("v1", c.get("id1", "s"))
        assertEquals("v3", c.get("id3", "s"))
        assertEquals("v4", c.get("id4", "s"))
    }

    @Test
    fun worksWhenTheCacheFolderIsGone() {
        val dir = File(tmp.root, "picker")
        val c = PickerCache(dir, max = 5)
        c.put("a", "s", "v")
        dir.deleteRecursively()
        // 消されても: ないのと同じで、また置ける
        assertNull(c.get("a", "s"))
        assertEquals(0, c.count())
        c.put("a", "s", "v2")
        assertEquals("v2", c.get("a", "s"))
        c.remove("a")
        assertNull(c.get("a", "s"))
    }

    @Test
    fun pickerMemoryDefaultsAndFolders() {
        val kv = MapStore()
        val m = PickerMemory(kv)
        // 初めは「軌跡」のタブ、どのタブも「フォルダ」
        assertEquals(PickerTab.TRACKS, m.tab)
        assertEquals(PickerSource.FOLDER, m.source(PickerTab.TRACKS))
        m.tab = PickerTab.FAVORITES
        m.setSource(PickerTab.WPS, PickerSource.HISTORY)
        assertEquals(PickerTab.FAVORITES, PickerMemory(kv).tab)
        assertEquals(PickerSource.HISTORY, PickerMemory(kv).source(PickerTab.WPS))
        assertEquals(PickerSource.FOLDER, PickerMemory(kv).source(PickerTab.TRACKS))
        // WP のフォルダの初めは軌跡のフォルダと同じ
        assertNull(m.folder(FolderRole.WP))
        m.setFolder(FolderRole.TRACK, "tree:dl")
        assertEquals("tree:dl", m.folder(FolderRole.WP))
        assertNull(m.chosenFolder(FolderRole.WP))
        m.setFolder(FolderRole.WP, "tree:wp")
        assertEquals("tree:wp", m.folder(FolderRole.WP))
        // 前のフォルダの許可は、ほかの役目で使っていなければ返す
        m.setFolder(FolderRole.FAVORITES, "tree:doc")
        assertEquals(false, PickerMemory.shouldReleaseTree("tree:doc", "tree:new", m.trees()))
        assertEquals(true, PickerMemory.shouldReleaseTree("tree:old", "tree:new", m.trees()))
        assertEquals(false, PickerMemory.shouldReleaseTree("tree:new", "tree:new", m.trees()))
        assertEquals(false, PickerMemory.shouldReleaseTree(null, "tree:new", m.trees()))
    }
}
