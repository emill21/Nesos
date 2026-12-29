package com.emill21.nesos

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * A set of icons to search, shown plain, ringed or on a disc. [icons] is null while they load.
 * [lead] goes above the icons until you search. [typing] saves room while the keyboard is up.
 */
@Composable
fun IconBrowser(icons: List<IconLibrary.Entry>?, current: String, modifier: Modifier, typing: Boolean = false, lead: @Composable () -> Unit = {}, onPick: (String) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    var query by remember { mutableStateOf("") }
    var frameKind by remember {
        mutableStateOf(current.substringBefore(':', "glyph").takeIf { it == "ring" || it == "disc" } ?: "glyph")
    }
    val all = icons.orEmpty()
    val shown = remember(icons, query) {
        val words = query.trim().lowercase().split(' ').filter { it.isNotEmpty() }
        all.filter { e -> words.all { it in e.search } }
    }
    val grid = rememberLazyGridState()
    LaunchedEffect(query) { grid.scrollToItem(0) }

    Column(modifier) {
        // A handful of icons needs no search.
        if (all.size > 12) OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            shape = CircleShape,
            placeholder = { Text("Search these icons") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = if (query.isEmpty()) null else ({
                IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, contentDescription = "Clear search") }
            }),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        )
        if (!typing) Row(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                if (icons == null) "Loading…" else "${java.text.NumberFormat.getIntegerInstance().format(shown.size)} more to pick from",
                style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, modifier = Modifier.weight(1f),
            )
            listOf("glyph" to "Plain", "ring" to "Ring", "disc" to "Disc").forEach { (k, name) -> Pill(name, k == frameKind) { frameKind = k } }
        }
        if (all.isNotEmpty() && shown.isEmpty()) {
            Text("None of these icons match “$query”. Try a simpler word.", color = scheme.onSurfaceVariant, modifier = Modifier.padding(24.dp))
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(76.dp),
            state = grid,
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 40.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().weight(1f),
        ) {
            if (query.isBlank()) item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) { lead() }
            items(shown, key = { it.key }) { e ->
                val on = current.substringAfter(':') == e.key
                val ink = (if (on) scheme.onPrimary else scheme.onSurface).toArgb()
                Column(
                    Modifier
                        .clip(RoundedCornerShape(22.dp))
                        .background(if (on) scheme.primary else scheme.surfaceContainerHigh)
                        .clickable { onPick("$frameKind:${e.key}") }
                        .semantics { contentDescription = e.label }
                        .height(86.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Canvas(Modifier.size(30.dp)) {
                        drawIntoCanvas { Glyphs.draw(it.nativeCanvas, e.key, 0f, size.height / 2, size.width, ink) }
                    }
                    Text(
                        e.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (on) scheme.onPrimary else scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun Pill(text: String, on: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (on) scheme.primary else scheme.surfaceContainerHigh,
        contentColor = if (on) scheme.onPrimary else scheme.onSurface,
    ) {
        Box(Modifier.height(40.dp).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
            Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}
