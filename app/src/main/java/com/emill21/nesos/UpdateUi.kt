package com.emill21.nesos

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** On Home, only while there's a newer build to get. */
@Composable
fun UpdateBanner(resumeTick: Int) {
    val ctx = LocalContext.current
    var found by remember(resumeTick) { mutableStateOf(Updater.waiting(ctx)) }
    LaunchedEffect(resumeTick) {
        if (Updater.due(ctx)) {
            withContext(Dispatchers.IO) { Updater.check(ctx) }
            found = Updater.waiting(ctx)
        }
    }
    val f = found ?: return
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(start = 18.dp, end = 14.dp, top = 14.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.SystemUpdate, contentDescription = null)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("Update ready", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    f.notes.lineSequence().firstOrNull { it.isNotBlank() } ?: "Build ${f.build}",
                    style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(10.dp))
            Button(onClick = { Updater.download(ctx, f) }) { Text("Download") }
        }
    }
}

/** On the About page. */
@Composable
fun UpdateSection() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var found by remember { mutableStateOf(Updater.waiting(ctx)) }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    Section("Updates") {
        PrefSwitch("Tell me about updates", "Looks on GitHub twice a day and shows a pill when there's a new build", Prefs.UPDATE_AUTO)
        RowDivider()
        PrefSwitch("Include test builds", "New things sooner, but less tried out", Prefs.UPDATE_BETA)
        RowDivider()
        val f = found
        if (f != null) {
            ActionRow("Build ${f.build} is ready", "You have build ${Updater.current(ctx)}. When it has downloaded, open it to install.", "Download") {
                Updater.download(ctx, f)
            }
        } else {
            ActionRow("Check now", status.ifEmpty { "You have build ${Updater.current(ctx)}" }, if (busy) "Checking" else "Check") {
                if (!busy) {
                    busy = true
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) { Updater.check(ctx) }
                        found = Updater.waiting(ctx)
                        status = if (!ok) "Couldn't reach GitHub. Try again in a bit." else "You have the newest build"
                        busy = false
                    }
                }
            }
        }
    }
}
