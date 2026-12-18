package com.readingspace.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.readingspace.app.data.LocalStorage
import com.readingspace.app.data.Series
import com.readingspace.app.data.SourceSeries
import com.readingspace.app.sources.SourceClient
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val storage = LocalStorage(this)
        setContent {
            var isDark by remember { mutableStateOf(true) }
            val colors = if (isDark) {
                darkColorScheme(
                    background = Color(0xFF0C0D10),
                    surface = Color(0xFF14161B),
                    primary = Color(0xFFE5484D)
                )
            } else {
                lightColorScheme(
                    background = Color(0xFFF7F8FA),
                    surface = Color(0xFFFFFFFF),
                    primary = Color(0xFFE5484D)
                )
            }

            MaterialTheme(colorScheme = colors) {
                ReadingSpaceApp(storage = storage, isDark = isDark, onToggleTheme = { isDark = !isDark })
            }
        }
    }
}

@Composable
fun ReadingSpaceApp(storage: LocalStorage, isDark: Boolean, onToggleTheme: () -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    var library by remember { mutableStateOf(storage.loadLibrary()) }
    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<SourceSeries>>(emptyList()) }
    val scope = rememberCoroutineScope()

    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(selected = tab == 0, onClick = { tab = 0 }, icon = { Icon(Icons.Default.Book, null) }, label = { Text("Library") })
                NavigationBarItem(selected = tab == 1, onClick = { tab = 1 }, icon = { Icon(Icons.Default.Explore, null) }, label = { Text("Browse") })
                NavigationBarItem(selected = tab == 2, onClick = { tab = 2 }, icon = { Icon(Icons.Default.Settings, null) }, label = { Text("Sync & Settings") })
            }
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding).background(MaterialTheme.colorScheme.background)) {
            when (tab) {
                0 -> {
                    if (library.series.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("Your library is empty. Tap Browse to add series.", color = MaterialTheme.colorScheme.onBackground)
                        }
                    } else {
                        LazyVerticalGrid(columns = GridCells.Fixed(3), contentPadding = PaddingValues(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(library.series) { item ->
                                Column(modifier = Modifier.clickable { }) {
                                    AsyncImage(
                                        model = item.coverUrl,
                                        contentDescription = item.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxWidth().aspectRatio(2f / 3f)
                                    )
                                    Text(item.title, maxLines = 2, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
                1 -> {
                    Column(Modifier.fillMaxSize().padding(12.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("Search MangaDex...") },
                                modifier = Modifier.weight(1f),
                                singleLine = true
                            )
                            Button(onClick = {
                                scope.launch {
                                    searchResults = SourceClient.search("mangadex", searchQuery)
                                }
                            }) {
                                Text("Search")
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(searchResults) { res ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        val updated = library.copy(
                                            series = library.series + Series(
                                                id = "${res.sourceId}:${res.externalId}",
                                                sourceId = res.sourceId,
                                                externalId = res.externalId,
                                                title = res.title,
                                                author = res.author,
                                                coverUrl = res.coverUrl,
                                                mediaType = res.mediaType
                                            )
                                        )
                                        library = updated
                                        storage.saveLibrary(updated)
                                    }.padding(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AsyncImage(model = res.coverUrl, contentDescription = null, modifier = Modifier.size(48.dp, 72.dp), contentScale = ContentScale.Crop)
                                    Spacer(Modifier.width(12.dp))
                                    Text(res.title, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }
                2 -> {
                    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Theme Switcher", style = MaterialTheme.typography.titleMedium)
                        Button(onClick = onToggleTheme) {
                            Text(if (isDark) "Switch to Studio Daylight" else "Switch to Archival Obsidian")
                        }
                        HorizontalDivider()
                        Text("LAN / Wi-Fi Sync", style = MaterialTheme.typography.titleMedium)
                        Text("Ready to sync local JSON library with ReadingSpace Desktop.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
