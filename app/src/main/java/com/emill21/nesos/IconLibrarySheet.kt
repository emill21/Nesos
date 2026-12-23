package com.emill21.nesos

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Every icon in one place: search, pick a group, and choose plain, ringed or on a disc. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IconLibrarySheet(current: String, onClose: () -> Unit, onPick: (String) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    var query by remember { mutableStateOf("") }
    var group by remember { mutableStateOf("All") }
    var frameKind by remember {
        mutableStateOf(current.substringBefore(':', "glyph").takeIf { it == "ring" || it == "disc" } ?: "glyph")
    }
    var all by remember { mutableStateOf<List<IconLibrary.Entry>>(emptyList()) }
    var groups by remember { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { IconLibrary.entries to IconLibrary.categories }.let {
            all = it.first
            groups = it.second
        }
    }
    val shown = remember(all, query, group) {
        val words = query.trim().lowercase().split(' ').filter { it.isNotEmpty() }
        // Searching looks everywhere, whichever group is open.
        all.filter { e -> if (words.isEmpty()) group == "All" || e.category == group else words.all { it in e.search } }
    }
    val grid = rememberLazyGridState()
    LaunchedEffect(query, group) { grid.scrollToItem(0) }

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = scheme.surfaceContainerLow,
        contentColor = scheme.onSurface,
    ) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.94f)) {
            Text("Icons", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 24.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                shape = CircleShape,
                placeholder = { Text("Search icons") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = if (query.isEmpty()) null else ({
                    IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, contentDescription = "Clear search") }
                }),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            )
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                (listOf("All") + groups).forEach { g -> Pill(g, g == group && query.isBlank()) { group = g; query = "" } }
            }
            Row(
                Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    if (all.isEmpty()) "Loading…" else "${java.text.NumberFormat.getIntegerInstance().format(shown.size)} icons",
                    style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, modifier = Modifier.weight(1f),
                )
                listOf("glyph" to "Plain", "ring" to "Ring", "disc" to "Disc").forEach { (k, name) -> Pill(name, k == frameKind) { frameKind = k } }
            }
            if (all.isNotEmpty() && shown.isEmpty()) {
                Text("No icons match “$query”. Try a simpler word.", color = scheme.onSurfaceVariant, modifier = Modifier.padding(24.dp))
            }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(76.dp),
                state = grid,
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 40.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().weight(1f),
            ) {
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
