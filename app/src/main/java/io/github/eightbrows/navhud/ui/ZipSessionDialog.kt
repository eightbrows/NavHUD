package io.github.eightbrows.navhud.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.eightbrows.navhud.R
import io.github.eightbrows.navhud.core.io.ZipSession
import io.github.eightbrows.navhud.core.view.HudFormat
import io.github.eightbrows.navhud.source.ZipSessions
import java.time.ZoneId

/**
 * GpsLogger の zip の中のセッションの一覧（§6.7）。1つ選んで再生する（セッションが1つだけでも出す）。
 * 1行に 開始時刻（端末の時刻帯）、長さ（最後の点 − 最初の点）と点の数、セッションの名前。読める行のないセッションは選べない。
 */
@Composable
fun ZipSessionDialog(zip: ZipSessions, zone: ZoneId, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    HudDialog(stringResource(R.string.zip_sessions_title), onDismiss, confirm = null) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(zip.displayName, style = HudText.noteLoose)
            LazyColumn(Modifier.heightIn(max = 380.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(zip.sessions, key = { it.entryName }) { s -> SessionRow(s, zone) { onPick(s.entryName) } }
            }
        }
    }
}

@Composable
private fun SessionRow(s: ZipSession, zone: ZoneId, onClick: () -> Unit) {
    val start = s.summary.startMs
    val end = s.summary.endMs
    val readable = start != null && end != null && s.summary.points > 0
    Column(
        Modifier
            .fillMaxWidth()
            .border(1.dp, HudColors.ScaleDim, RoundedCornerShape(6.dp))
            .clickable(enabled = readable, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        if (start != null && end != null && readable) {
            Text(HudFormat.dateTime(start, zone), style = HudText.mono15)
            Text(
                stringResource(R.string.zip_session_detail, HudFormat.duration(end - start), s.summary.points.toString()),
                style = HudText.mono13,
            )
        } else {
            Text(stringResource(R.string.zip_session_empty), style = HudText.mono15.copy(color = HudColors.WpReached))
        }
        if (s.name.isNotEmpty()) Text(s.name, style = HudText.noteLoose)
    }
}
