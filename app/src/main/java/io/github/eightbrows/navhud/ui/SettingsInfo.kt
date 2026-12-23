package io.github.eightbrows.navhud.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.eightbrows.navhud.R
import io.github.eightbrows.navhud.core.settings.SettingKey
import io.github.eightbrows.navhud.source.AppPermission

/** 権限・情報・データの出典（見るだけ） */
@Composable
internal fun ItemScope.InfoItems() {
    when (key) {
        SettingKey.PERMISSIONS -> {
            SubHeading(stringResource(R.string.sec_permissions), first = true)
            Text(stringResource(R.string.permissions_note), style = HudText.noteSmall)
            for (p in env.permissions) {
                val (label, note) = when (p.permission) {
                    AppPermission.FINE_LOCATION -> R.string.perm_fine to R.string.perm_fine_note
                    AppPermission.COARSE_LOCATION -> R.string.perm_coarse to R.string.perm_coarse_note
                    AppPermission.NOTIFICATIONS -> R.string.perm_notifications to R.string.perm_notifications_note
                }
                PermissionRow(stringResource(label), stringResource(note), p.granted, env.onOpenAppSettings)
            }
        }
        SettingKey.ABOUT -> {
            SubHeading(stringResource(R.string.sec_about))
            InfoRow(stringResource(R.string.about_app), stringResource(R.string.about_app_value))
            InfoRow(stringResource(R.string.about_version), env.versionName)
            InfoRow(stringResource(R.string.about_license), "Apache License 2.0", "$REPO_URL/blob/main/LICENSE")
            InfoRow(stringResource(R.string.about_website), "eightbrows.github.io", WEBSITE_URL)
            // WP エディタ: WP設定の画面の「WP エディタ」と同じページ。アドレスが長いので、項目名の下にアドレス
            InfoLinkBlock(stringResource(R.string.about_wp_editor), WP_EDITOR_URL)
            InfoRow(stringResource(R.string.about_cheatsheet), "docs/cheatsheet.pdf", "$REPO_URL/blob/main/docs/cheatsheet.pdf")
            InfoRow(stringResource(R.string.about_formats), "docs/formats.pdf", "$REPO_URL/blob/main/docs/formats.pdf")
            Text(stringResource(R.string.about_links_note), style = HudText.noteSmall)
        }
        // データの出典: データごとに、タイトル・組織名・URL・ライセンス・使用箇所・「〜をもとに作成」の文。
        // OurAirports はパブリックドメインなので、「〜をもとに作成」の文はない
        SettingKey.SOURCES -> {
            SubHeading(stringResource(R.string.sec_sources))
            Text(stringResource(R.string.sources_note), style = HudText.noteSmall)
            SourceBlock(
                stringResource(R.string.src_title_basemap), stringResource(R.string.src_org_basemap), BASEMAP_SOURCE_URL,
                stringResource(R.string.src_license_basemap), stringResource(R.string.src_use_basemap),
                stringResource(R.string.about_basemap_source, BASEMAP_SOURCE_URL),
            )
            SourceBlock(
                stringResource(R.string.src_title_peak), stringResource(R.string.src_org_peak), PEAK_SOURCE_URL,
                stringResource(R.string.src_license_peak), stringResource(R.string.src_use_peak),
                stringResource(R.string.about_peak_source),
            )
            SourceBlock(
                stringResource(R.string.src_title_airport), stringResource(R.string.src_org_airport), AIRPORT_SOURCE_URL,
                stringResource(R.string.src_license_airport), stringResource(R.string.src_use_airport),
                stringResource(R.string.about_airport_source, AIRPORT_SOURCE_URL),
            )
            // 地上高の最高標高（国土数値情報「標高・傾斜度5次メッシュ（G04-d）」）
            SourceBlock(
                stringResource(R.string.src_title_elevation), stringResource(R.string.src_org_elevation), ELEVATION_SOURCE_URL,
                stringResource(R.string.src_license_elevation), stringResource(R.string.src_use_elevation),
                stringResource(R.string.about_elevation_source),
            )
            SourceBlock(
                stringResource(R.string.src_title_ourairports), stringResource(R.string.src_org_ourairports), OURAIRPORTS_URL,
                stringResource(R.string.src_license_ourairports), stringResource(R.string.src_use_ourairports), null,
            )
            // WP の音の声（音声モデルで作った WAV）
            SourceBlock(
                stringResource(R.string.src_title_voice), stringResource(R.string.src_org_voice), VOICE_MODEL_URL,
                "Apache License 2.0", stringResource(R.string.src_use_voice), stringResource(R.string.about_voice_source),
            )
        }
        else -> Unit
    }
}

/** 権限の1行: 名前と補足文、右に今の状態（未許可は警告の色）。押すと、端末のこのアプリの設定画面が開く。 */
@Composable
private fun PermissionRow(label: String, note: String, granted: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.weight(1f)) { Label(label, note) }
        Text(
            stringResource(if (granted) R.string.perm_status_granted else R.string.perm_status_denied),
            style = HudText.mono14.copy(color = if (granted) HudColors.Scale else HudColors.Warning),
            textAlign = TextAlign.End,
        )
    }
}

/** 情報の1行: 左に項目名、右に値。url があればリンク（下線と ↗ を付け、押すとブラウザで開く）。 */
@Composable
private fun InfoRow(label: String, value: String, url: String? = null) {
    val uriHandler = LocalUriHandler.current
    Row(
        Modifier
            .fillMaxWidth()
            // 開けるアプリ（ブラウザ）がない端末では何もしない
            .then(if (url == null) Modifier else Modifier.clickable { val _ = runCatching { uriHandler.openUri(url) } }),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.weight(1f)) { Label(label) }
        if (url == null) {
            Text(value, style = HudText.mono14, textAlign = TextAlign.End)
        } else {
            Text(value, style = HudText.mono14.copy(textDecoration = TextDecoration.Underline), textAlign = TextAlign.End)
            Text("↗", style = HudText.mono14)
        }
    }
}

/** 情報の、アドレスの長いリンク: 項目名の下に URL（下線と ↗。押すとブラウザで開く。データの出典の URL と同じ） */
@Composable
private fun InfoLinkBlock(label: String, url: String) {
    val uriHandler = LocalUriHandler.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Label(label)
        Text(
            "$url ↗",
            style = HudText.label.copy(fontSize = 13.sp, textDecoration = TextDecoration.Underline),
            modifier = Modifier.clickable { val _ = runCatching { uriHandler.openUri(url) } },
        )
    }
}

/**
 * データの出典の 1 つ分: タイトル（データの名前。太字）・組織名・URL（下線。押すとブラウザで開く）・
 * ライセンス（規約の名前と、最新の規約を参照してほしい一文）・使用箇所（このアプリで使っている所）・「〜をもとに作成」の文 attribution（なければ書かない）
 */
@Composable
private fun SourceBlock(title: String, org: String, url: String, license: String, use: String, attribution: String?) {
    val uriHandler = LocalUriHandler.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = HudText.label.copy(fontWeight = FontWeight.Bold))
        Text(org, style = HudText.label.copy(fontSize = 13.sp))
        Text(
            "$url ↗",
            style = HudText.label.copy(fontSize = 13.sp, textDecoration = TextDecoration.Underline),
            modifier = Modifier.clickable { val _ = runCatching { uriHandler.openUri(url) } },
        )
        Text(stringResource(R.string.src_license_fmt, license), style = HudText.noteSmall)
        Text(stringResource(R.string.src_use_fmt, use), style = HudText.noteSmall)
        attribution?.let { Text(it, style = HudText.noteSmall) }
    }
}

/** GitHub のリポジトリ（「情報」の欄のライセンス・チートシート・ファイル形式の説明のリンク先）。ファイルは main ブランチのものを開く */
private const val REPO_URL = "https://github.com/eightbrows/NavHUD"

/** 公式サイト（GpsLogger の「情報」の欄と同じ） */
private const val WEBSITE_URL = "https://eightbrows.github.io/"

/** 背景地図の出典（国土地理院「地球地図日本」のページ） */
private const val BASEMAP_SOURCE_URL = "https://www.gsi.go.jp/kankyochiri/gm_jpn.html"

/** 山頂の出典（国土地理院「日本の主な山岳標高（1003山）」のページ。CSV はこのページから取る） */
private const val PEAK_SOURCE_URL = "https://www.gsi.go.jp/kihonjohochousa/kihonjohochousa41139.html"

/** 空港の出典（国土数値情報「空港データ」のページ。2020 年版もこのページから取る） */
private const val AIRPORT_SOURCE_URL = "https://nlftp.mlit.go.jp/ksj/gml/datalist/KsjTmplt-C28-2021.html"

/** 地上高の最高標高の出典（国土数値情報「標高・傾斜度5次メッシュ（G04-d）」のページ。2011 年度版） */
private const val ELEVATION_SOURCE_URL = "https://nlftp.mlit.go.jp/ksj/gml/datalist/KsjTmplt-G04-d.html"

/** WP の音の声を作った音声モデル Kokoro-82M のページ */
private const val VOICE_MODEL_URL = "https://huggingface.co/hexgrad/Kokoro-82M"

/** 空港の略号と自衛隊・米軍の飛行場の出典（OurAirports のデータのページ。パブリックドメイン） */
private const val OURAIRPORTS_URL = "https://ourairports.com/data/"
