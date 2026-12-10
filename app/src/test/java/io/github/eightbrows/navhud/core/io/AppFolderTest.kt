package io.github.eightbrows.navhud.core.io

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 20261210-D01: アプリの保存フォルダ Documents/NavHUD（許可は NavHUD だけ・Favorites は中・Documents から移す・前の中身を使える）
 */
class AppFolderTest {

    private class MapStore : KeyValueStore {
        val map = HashMap<String, String>()
        override fun get(key: String) = map[key]
        override fun put(key: String, value: String) { map[key] = value }
        override fun remove(vararg keys: String) { keys.forEach { map.remove(it) } }
    }

    private val base = "content://com.android.externalstorage.documents"
    private val documents = "$base/tree/primary%3ADocuments"
    private val navhud = "$base/tree/primary%3ADocuments%2FNavHUD"
    private val download = "$base/tree/primary%3ADownload%2FGpsLogger"

    @Test
    fun appFolderNameAndPlace() {
        assertEquals("NavHUD", AppFolder.NAME)
        assertEquals("Favorites", AppFolder.FAVORITES)
        assertEquals("Documents/NavHUD/", AppFolder.RELATIVE_PATH)
        assertTrue(AppFolder.isAppFolderName("NavHUD"))
        // 違う名前・大文字小文字が違う・Documents・Favorites は保存フォルダではない（許可を NavHUD だけにする）
        assertFalse(AppFolder.isAppFolderName("navhud"))
        assertFalse(AppFolder.isAppFolderName("Documents"))
        assertFalse(AppFolder.isAppFolderName("Favorites"))
        assertFalse(AppFolder.isAppFolderName(null))
        assertEquals("primary:Documents/NavHUD", AppFolder.treeDocId(navhud))
        assertEquals("primary:Documents", AppFolder.treeDocId(documents))
        assertEquals("NavHUD", AppFolder.lastName("primary:Documents/NavHUD"))
        assertEquals("Documents", AppFolder.lastName("primary:Documents"))
        assertNull(AppFolder.treeDocId("content://x/document/abc"))
    }

    @Test
    fun documentsTreeNeedsMoveToNavHud() {
        // 20261209-D07 の Documents: 選び直してもらう
        assertTrue(AppFolder.needsMove(documents, null))
        // NavHUD を選んである（D07 でも NavHUD を選んだ端末は、そのまま）
        assertFalse(AppFolder.needsMove(navhud, null))
        assertFalse(AppFolder.needsMove(navhud, navhud))
        // 保存フォルダとして選んだツリー（名前で分からないプロバイダでも）
        assertFalse(AppFolder.needsMove("content://other/tree/opaque123", "content://other/tree/opaque123"))
        // お気に入りのフォルダがまだない
        assertFalse(AppFolder.needsMove(null, null))
        // PickerMemory: お気に入りのフォルダが Documents なら移す。NavHUD を選んだら移さない
        val m = PickerMemory(MapStore())
        m.setFolder(FolderRole.FAVORITES, documents)
        assertTrue(m.favoritesNeedMove())
        m.setFolder(FolderRole.FAVORITES, navhud)
        m.appTree = navhud
        assertFalse(m.favoritesNeedMove())
    }

    @Test
    fun documentsPermissionIsReleasedUnlessStillUsed() {
        // NavHUD の許可が取れたら、Documents の許可は手放す（ほかの役目で使っていなければ）
        val m = PickerMemory(MapStore())
        m.setFolder(FolderRole.TRACK, download)
        m.setFolder(FolderRole.FAVORITES, navhud)
        assertTrue(PickerMemory.shouldReleaseTree(documents, navhud, m.trees()))
        // 軌跡のフォルダにも Documents を選んでいれば残す
        m.setFolder(FolderRole.TRACK, documents)
        assertFalse(PickerMemory.shouldReleaseTree(documents, navhud, m.trees()))
    }

    @Test
    fun storedUrisOfFavoriteCopiesMoveToTheNavHudTree() {
        // 前のファイル・履歴に、Documents のツリーを通したお気に入りのコピーがある
        val copy = "$documents/document/primary%3ADocuments%2FNavHUD%2FFavorites%2Fcar_track.csv"
        val other = "$documents/document/primary%3ADocuments%2Fmemo.csv"
        val elsewhere = "$download/document/primary%3ADownload%2FGpsLogger%2Ftrack.csv"
        val text = "$copy\t-\t1\n$other\t-\t2\n$elsewhere\t-\t3"
        val out = AppFolder.rewrite(text, documents, navhud)
        // NavHUD の中のファイルは NavHUD のツリーを通す形になる（文書の id は同じ = 同じファイル）
        assertEquals("$navhud/document/primary%3ADocuments%2FNavHUD%2FFavorites%2Fcar_track.csv\t-\t1\n$other\t-\t2\n$elsewhere\t-\t3", out)
        // 同じツリーなら変えない・書き換える所がなければそのまま
        assertEquals(text, AppFolder.rewrite(text, navhud, navhud))
        assertEquals(other, AppFolder.rewrite(other, documents, navhud))
        // D07 で Favorites のフォルダそのものを選んでいた形からも
        val favTree = "$base/tree/primary%3ADocuments%2FNavHUD%2FFavorites"
        val favCopy = "$favTree/document/primary%3ADocuments%2FNavHUD%2FFavorites%2Fwp.csv"
        assertEquals("$navhud/document/primary%3ADocuments%2FNavHUD%2FFavorites%2Fwp.csv", AppFolder.rewrite(favCopy, favTree, navhud))
    }

    @Test
    fun previousFavoritesStayUsable() {
        // Favorites の中身と favorites.json はそのまま（同じファイルを NavHUD のツリーから読む）。前に読んだ一覧は覚えのまま
        val m = PickerMemory(MapStore())
        val json = FavoritesJson.write(listOf(Favorite("car_track.csv", null, "峠.csv", 1_800_000_000_000L)))
        m.setFolder(FolderRole.FAVORITES, documents)
        m.favoritesDocId = "primary:Documents/NavHUD/Favorites"
        m.lastFavorites = json
        // 移すまでは前に読んだ一覧（薄く出す）
        assertTrue(m.favoritesNeedMove())
        val rows = (FavoritesJson.read(m.lastFavorites!!) as FavoritesRead.Ok).list
        assertEquals(listOf("car_track.csv"), rows.map { it.track })
        // NavHUD を選んだあと: Favorites の文書の id は同じ（NavHUD の中の Favorites）、一覧もそのまま読める
        m.setFolder(FolderRole.FAVORITES, navhud)
        m.appTree = navhud
        m.favoritesDocId = "primary:Documents/NavHUD/Favorites"
        assertFalse(m.favoritesNeedMove())
        assertEquals(rows, (FavoritesJson.read(json) as FavoritesRead.Ok).list)
        assertTrue(m.favoritesDocId!!.startsWith(AppFolder.treeDocId(navhud)!! + "/"))
    }
}
