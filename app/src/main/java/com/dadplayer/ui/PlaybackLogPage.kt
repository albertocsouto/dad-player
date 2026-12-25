package com.dadplayer.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dadplayer.R
import com.dadplayer.playback.PlaybackLog
import com.dadplayer.ui.design.Details
import com.dadplayer.ui.design.MainAction
import com.dadplayer.ui.design.Paragraph
import com.dadplayer.ui.design.SecondaryAction
import com.dadplayer.ui.design.Space
import com.dadplayer.ui.design.sideMargins

/** The [PlaybackLog], newest first. */
@Composable
fun PlaybackLogPage() {
    val lines by PlaybackLog.lines.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val newest = remember(lines) { lines.asReversed() }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Column(Modifier.sideMargins(vertical = Space.small), verticalArrangement = Arrangement.spacedBy(Space.medium)) {
                Details(stringResource(R.string.log_text))
                Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
                    MainAction(stringResource(R.string.share), enabled = lines.isNotEmpty(), icon = Icons.Rounded.Share) {
                        share(context, lines)
                    }
                    SecondaryAction(stringResource(R.string.clear), enabled = lines.isNotEmpty(), onClick = PlaybackLog::clear)
                }
                if (lines.isEmpty()) Paragraph(stringResource(R.string.log_empty))
            }
        }
        items(newest) { LogLine(it) }
    }
}

@Composable
private fun LogLine(line: String) {
    val (time, text) = line.split("  ", limit = 2).let { it[0] to it.getOrElse(1) { "" } }
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant)) { append(time) }
            append("  ")
            append(text)
        },
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.sideMargins(vertical = Space.tiny),
    )
}

private const val LINES_SHARED = 1000

private fun share(context: Context, lines: List<String>) {
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.log_subject))
        .putExtra(Intent.EXTRA_TEXT, lines.takeLast(LINES_SHARED).joinToString("\n"))
    context.startActivity(Intent.createChooser(send, context.getString(R.string.log_share)))
}
