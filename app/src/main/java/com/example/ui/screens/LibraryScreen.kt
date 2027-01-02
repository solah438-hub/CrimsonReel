@file:kotlin.OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.example.ui.screens

import com.example.ui.theme.pageBackground

import com.example.data.repo.isManagedDownload
import androidx.compose.foundation.selection.toggleable
import com.example.ui.components.origin
import com.example.ui.components.LocalPlayerMotion
import com.example.ui.components.rememberOrigin
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.db.PlaylistSummary
import com.example.data.db.VideoItem
import com.example.ui.components.AnimatedIconButton
import com.example.ui.components.SectionHeader
import com.example.ui.components.TapAnimStyle
import com.example.ui.components.VideoLibraryCard
import com.example.ui.components.VideoThumbnail
import com.example.util.FormatUtils
import com.example.util.VideoExportUtils
import com.example.viewmodel.LibraryFilter
import com.example.viewmodel.LibrarySort
import com.example.viewmodel.LibraryUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    uiState: LibraryUiState,
    onPickVideos: (List<Uri>) -> Unit,
    onOpenPlayer: (queue: List<VideoItem>, startIndex: Int, title: String?) -> Unit,
    onNavigateToImport: () -> Unit,
    onFilterSelected: (LibraryFilter) -> Unit,
    onSortSelected: (LibrarySort) -> Unit,
    onSearchChanged: (String) -> Unit,
    onToggleSelect: (Long) -> Unit,
    onClearSelection: () -> Unit,
    onSelectAll: () -> Unit,
    onBatch: (List<Long>, String) -> Unit,
    onAddToPlaylist: (playlistId: Long, videoIds: List<Long>) -> Unit,
    onCreatePlaylistAndAdd: (name: String, videoIds: List<Long>) -> Unit,
    onDeleteVideos: (List<VideoItem>, Boolean) -> Unit,
    onRenameVideo: (VideoItem, String) -> Unit,
    onResetPosition: (Long) -> Unit,
    onShareVideo: (VideoItem) -> Unit,
    onSaveToGallery: (VideoItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 50)
    ) { uris ->
        if (uris.isNotEmpty()) onPickVideos(uris)
    }

    val safDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) onPickVideos(uris)
    }

    var showSortMenu by remember { mutableStateOf(false) }
    var activeMenuVideo by remember { mutableStateOf<VideoItem?>(null) }
    var renameTarget by remember { mutableStateOf<VideoItem?>(null) }
    var playlistPickerTargetIds by remember { mutableStateOf<List<Long>?>(null) }
    var pendingDeleteVideos by remember { mutableStateOf<List<VideoItem>?>(null) }
    var showSearchBar by rememberSaveable { mutableStateOf(uiState.searchQuery.isNotBlank()) }
    val searchFocus = remember { FocusRequester() }
    fun closeSearch() {
        showSearchBar = false
        onSearchChanged("")
    }

    val options = com.example.reelApp().options
    var bulkMenu by remember { mutableStateOf(false) }
    var confirmPositions by remember { mutableStateOf(false) }
    if (confirmPositions) {
        AlertDialog(onDismissRequest = { confirmPositions = false },
            title = { Text("Reset selected watch positions?") },
            confirmButton = { TextButton(onClick = {
                onBatch(uiState.selectedVideoIds.toList(), "reset")
                confirmPositions = false
            }) { Text("Reset") } },
            dismissButton = { TextButton(onClick = { confirmPositions = false }) { Text("Cancel") } })
    }
    val selectionMode = uiState.selectedVideoIds.isNotEmpty()

    BackHandler(enabled = selectionMode || showSearchBar) {
        if (selectionMode) onClearSelection() else closeSearch()
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .pageBackground()
    ) {
        // Header or Selection Contextual Bar
        AnimatedContent(
            targetState = selectionMode,
            transitionSpec = { fadeIn(tween(135, 55)) togetherWith fadeOut(tween(85)) },
            label = "Library header"
        ) { selecting ->
            if (selecting) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AnimatedIconButton(
                            onClick = onClearSelection,
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Clear selection",
                            animStyle = TapAnimStyle.TILT,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "${uiState.selectedVideoIds.size} selected",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        Box {
                            androidx.compose.material3.IconButton(onClick = { bulkMenu = true }) {
                                Icon(Icons.Rounded.MoreVert, "Bulk actions")
                            }
                            DropdownMenu(expanded = bulkMenu, onDismissRequest = { bulkMenu = false }) {
                                DropdownMenuItem(text = { Text("Select all visible results") }, onClick = {
                                    bulkMenu = false
                                    onSelectAll()
                                })
                                listOf("favorite" to "Add to Favorites", "unfavorite" to "Remove from Favorites",
                                    "later" to "Add to Watch Later", "unlater" to "Remove from Watch Later",
                                    "reset" to "Reset watch positions").forEach { (key, label) ->
                                    DropdownMenuItem(text = { Text(label) }, onClick = {
                                        bulkMenu = false
                                        if (key == "reset") confirmPositions = true
                                        else onBatch(uiState.selectedVideoIds.toList(), key)
                                    })
                                }
                            }
                        }
                        AnimatedIconButton(
                            onClick = { playlistPickerTargetIds = uiState.selectedVideoIds.toList() },
                            imageVector = Icons.AutoMirrored.Outlined.PlaylistAdd,
                            contentDescription = "Add selected to playlist",
                            animStyle = TapAnimStyle.BOUNCE,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.testTag("batch_add_playlist_button")
                        )
                        AnimatedIconButton(
                            onClick = {
                                pendingDeleteVideos = uiState.videos.filter { it.id in uiState.selectedVideoIds }
                            },
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Remove selected",
                            animStyle = TapAnimStyle.TILT,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.testTag("batch_delete_button")
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.library_title),
                            style = MaterialTheme.typography.displaySmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    AnimatedIconButton(
                        onClick = { if (showSearchBar) closeSearch() else showSearchBar = true },
                        imageVector = if (showSearchBar) Icons.Outlined.Close else Icons.Outlined.Search,
                        contentDescription = if (showSearchBar) "Close search" else "Search library",
                        animStyle = TapAnimStyle.PULSE,
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.testTag("library_search_toggle")
                    )
                    Box {
                        AnimatedIconButton(
                            onClick = { showSortMenu = true },
                            imageVector = Icons.Outlined.Sort,
                            contentDescription = "Sort videos",
                            animStyle = TapAnimStyle.TILT,
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.testTag("library_sort_button")
                        )
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false },
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            LibrarySort.entries.forEach { sort ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = sort.label,
                                            color = if (sort == uiState.selectedSort) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onBackground
                                            }
                                        )
                                    },
                                    onClick = {
                                        onSortSelected(sort)
                                        showSortMenu = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

        }
        AnimatedVisibility(
            visible = showSearchBar && !selectionMode,
            enter = if (options.reduced == 1) fadeIn(tween(80)) else expandVertically(tween(205), expandFrom = Alignment.Top) + fadeIn(tween(145)),
            exit = if (options.reduced == 1) fadeOut(tween(80)) else shrinkVertically(tween(165), shrinkTowards = Alignment.Top) + fadeOut(tween(90))
        ) {
            LaunchedEffect(Unit) { searchFocus.requestFocus() }
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = onSearchChanged,
                placeholder = { Text(stringResource(R.string.library_search_hint)) },
                singleLine = true,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                trailingIcon = {
                    if (uiState.searchQuery.isNotEmpty()) {
                        AnimatedIconButton(
                            onClick = { onSearchChanged("") },
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Clear search",
                            animStyle = TapAnimStyle.TILT,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .focusRequester(searchFocus)
                    .testTag("library_search_input")
            )
        }

        AnimatedVisibility(visible = uiState.isImporting) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Indexing selected videos & generating thumbnails…",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        val navBarBottom = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
        BoxWithConstraints(modifier = Modifier.weight(1f)) {
            val columns = options.columns.takeIf { it in 1..4 } ?: if (maxWidth >= 600.dp) 3 else 2
            val useMotion = options.reduced == 0 && uiState.videos.size < 250

            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp + navBarBottom),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                // Quick Add Actions Row
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                )
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pick_gallery_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.action_add_gallery),
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        OutlinedButton(
                            onClick = { safDocumentLauncher.launch(arrayOf("video/*")) },
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                            modifier = Modifier.testTag("browse_files_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.FolderOpen,
                                contentDescription = "Browse video files",
                                tint = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        OutlinedButton(
                            onClick = onNavigateToImport,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                            modifier = Modifier.testTag("quick_import_link_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Link,
                                contentDescription = "Import link",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // Continue Watching Hero Card
                val resume = uiState.continueWatching
                if (resume.isNotEmpty() && uiState.searchQuery.isEmpty() && uiState.selectedFilter == LibraryFilter.ALL && !selectionMode) {
                    item(key = "resume", span = { GridItemSpan(maxLineSpan) }) {
                        val pager = rememberPagerState { resume.size }
                        Column {
                            HorizontalPager(state = pager, pageSpacing = 10.dp, key = { resume[it].id }) { page ->
                                val video = resume[page]
                                ContinueWatchingHero(video = video, onResume = {
                                    onOpenPlayer(uiState.videos, uiState.videos.indexOfFirst { it.id == video.id }.coerceAtLeast(0), "Library Queue")
                                })
                            }
                            if (resume.size > 1) Text("Swipe to continue   ·   " + (pager.currentPage + 1) + " / " + resume.size,
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 6.dp).align(Alignment.CenterHorizontally))
                        }
                    }
                }

                // Filter Chips
                item(span = { GridItemSpan(maxLineSpan) }) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(LibraryFilter.entries) { filter ->
                            val selected = filter == uiState.selectedFilter
                            FilterChip(
                                selected = selected,
                                onClick = { onFilterSelected(filter) },
                                label = {
                                    Text(
                                        text = filter.label,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = MaterialTheme.colorScheme.outline,
                                    selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                                ),
                                modifier = Modifier.testTag("filter_chip_${filter.name.lowercase()}")
                            )
                        }
                    }
                }

                if (uiState.videos.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        EmptyLibraryCard(
                            isFiltered = uiState.selectedFilter != LibraryFilter.ALL || uiState.searchQuery.isNotEmpty(),
                            onPickGallery = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                )
                            },
                            onImportLink = onNavigateToImport,
                            onResetFilters = {
                                onFilterSelected(LibraryFilter.ALL)
                                onSearchChanged("")
                            }
                        )
                    }
                } else {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        SectionHeader(
                            title = if (uiState.selectedFilter == LibraryFilter.ALL) {
                                "All Videos (${uiState.videos.size})"
                            } else {
                                "${uiState.selectedFilter.label} (${uiState.videos.size})"
                            },
                            actionLabel = if (uiState.videos.size > 1) "Play All" else null,
                            onActionClick = {
                                onOpenPlayer(uiState.videos, 0, "Library Queue")
                            }
                        )
                    }

                    itemsIndexed(
                        items = uiState.videos,
                        key = { _, video -> video.id }, contentType = { _, _ -> columns }
                    ) { index, video ->
                        val isSelected = video.id in uiState.selectedVideoIds
                        VideoLibraryCard(
                            listMode = columns == 1,
                            compact = columns >= 3,
                            modifier = if (useMotion) Modifier.animateItem(
                                fadeInSpec = tween(150), placementSpec = tween(230), fadeOutSpec = tween(100)
                            ) else Modifier,
                            video = video,
                            isSelected = isSelected,
                            selectionMode = selectionMode,
                            onClick = {
                                if (selectionMode) {
                                    onToggleSelect(video.id)
                                } else {
                                    onOpenPlayer(uiState.videos, index, "Library Queue")
                                }
                            },
                            onLongClick = { onToggleSelect(video.id) },
                            onMenuClick = { activeMenuVideo = video }
                        )
                    }
                }
            }
        }
    }

    // Per-video Action Sheet
    activeMenuVideo?.let { video ->
        ModalBottomSheet(
            onDismissRequest = { activeMenuVideo = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
                SheetActionRow(
                    icon = Icons.Rounded.PlayArrow,
                    label = if (video.hasResumePoint) {
                        "Resume from ${FormatUtils.formatDuration(video.lastPositionMs)}"
                    } else "Play now",
                    onClick = {
                        activeMenuVideo = null
                        val idx = uiState.videos.indexOfFirst { it.id == video.id }.coerceAtLeast(0)
                        onOpenPlayer(uiState.videos, idx, "Library Queue")
                    }
                )
                SheetActionRow(Icons.Rounded.Favorite, if (video.favorite) "Remove from Favorites" else "Add to Favorites") {
                    onBatch(listOf(video.id), if (video.favorite) "unfavorite" else "favorite")
                    activeMenuVideo = null
                }
                SheetActionRow(Icons.Rounded.Schedule, if (video.later) "Remove from Watch Later" else "Add to Watch Later") {
                    onBatch(listOf(video.id), if (video.later) "unlater" else "later")
                    activeMenuVideo = null
                }
                SheetActionRow(
                    icon = Icons.AutoMirrored.Outlined.PlaylistAdd,
                    label = "Add to playlist",
                    onClick = {
                        playlistPickerTargetIds = listOf(video.id)
                        activeMenuVideo = null
                    }
                )
                SheetActionRow(
                    icon = Icons.Outlined.Share,
                    label = if (VideoExportUtils.isShareableAsFile(video)) "Share video" else "Share link",
                    onClick = {
                        onShareVideo(video)
                        activeMenuVideo = null
                    }
                )
                if (VideoExportUtils.isLocalFileVideo(video)) {
                    SheetActionRow(
                        icon = Icons.Outlined.SaveAlt,
                        label = "Save to gallery",
                        onClick = {
                            onSaveToGallery(video)
                            activeMenuVideo = null
                        }
                    )
                }
                if (video.lastPositionMs > 0L || video.isCompleted) {
                    SheetActionRow(
                        icon = Icons.Rounded.RestartAlt,
                        label = "Reset resume position",
                        onClick = {
                            onResetPosition(video.id)
                            activeMenuVideo = null
                        }
                    )
                }
                SheetActionRow(
                    icon = Icons.Rounded.Edit,
                    label = "Rename title",
                    onClick = {
                        renameTarget = video
                        activeMenuVideo = null
                    }
                )
                SheetActionRow(
                    icon = Icons.Outlined.DeleteOutline,
                    label = "Remove from library",
                    isDestructive = true,
                    onClick = {
                        pendingDeleteVideos = listOf(video)
                        activeMenuVideo = null
                    }
                )
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    // Rename Dialog
    renameTarget?.let { video ->
        var text by remember(video.id) { mutableStateOf(video.title) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text("Rename video") },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    label = { Text("Title") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onRenameVideo(video, text)
                    renameTarget = null
                }) { Text("Save", color = MaterialTheme.colorScheme.primary) }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }

    // Add to Playlist Picker Sheet
    playlistPickerTargetIds?.let { targetIds ->
        AddToPlaylistSheet(
            playlists = uiState.playlists,
            onDismiss = { playlistPickerTargetIds = null },
            onSelectPlaylist = { pid ->
                onAddToPlaylist(pid, targetIds)
                playlistPickerTargetIds = null
            },
            onCreateAndAdd = { name ->
                onCreatePlaylistAndAdd(name, targetIds)
                playlistPickerTargetIds = null
            }
        )
    }

    // Confirm Remove from Library Dialog
    pendingDeleteVideos?.let { targets ->
        val count = targets.size
        val titleText = if (count == 1) "Remove from library?" else "Remove $count videos?"
        val eligible = targets.filter { it.isManagedDownload() }
        var erase by remember(targets) { mutableStateOf(false) }
        val bodyText = if (count == 1) {
            targets.first().title + " will be removed from your library and playlists."
        } else {
            "$count videos will be removed from your library and playlists."
        }
        AlertDialog(
            onDismissRequest = { pendingDeleteVideos = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text(titleText) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(bodyText)
                    if (eligible.isNotEmpty()) {
                        val size = eligible.sumOf { it.fileSizeBytes }
                        val label = if (eligible.size == 1) "Also delete the downloaded file from this device"
                            else "Also delete " + eligible.size + " downloaded files from this device"
                        Row(Modifier.fillMaxWidth().toggleable(value = erase,
                            role = androidx.compose.ui.semantics.Role.Checkbox, onValueChange = { erase = it })
                            .padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.material3.Checkbox(checked = erase, onCheckedChange = null)
                            Text(label + if (size > 0) " (" + FormatUtils.formatBytes(size) + ")" else "",
                                modifier = Modifier.padding(start = 12.dp))
                        }
                    }
                    Text(if (erase) "Permanent deletion from the download folder. Separate gallery copies and imported videos are kept."
                        else "Files on your device will be kept.",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (erase) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteVideos(targets, erase)
                        pendingDeleteVideos = null
                    },
                    modifier = Modifier.testTag("confirm_remove_button")
                ) {
                    Text(if (erase) "Remove and delete" else "Remove", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteVideos = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun ContinueWatchingHero(
    video: VideoItem,
    onResume: () -> Unit
) {
    val anchor = rememberOrigin(video)
    val motion = LocalPlayerMotion.current
    fun resume() {
        motion.pending = anchor
        onResume()
        motion.pending = null
    }
    Surface(
        onClick = ::resume,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("continue_watching_hero")
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            VideoThumbnail(
                model = video.thumbnailPath ?: video.uriString,
                contentDescription = video.title,
                modifier = Modifier.origin(anchor)
                    .fillMaxWidth()
                    .height(148.dp)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                MaterialTheme.colorScheme.background.copy(alpha = 0.94f),
                                MaterialTheme.colorScheme.background.copy(alpha = 0.65f),
                                MaterialTheme.colorScheme.background.copy(alpha = 0.30f)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
                    .padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.library_continue_watching).uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                Column {
                    Text(
                        text = video.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "${FormatUtils.formatDuration(video.lastPositionMs)} / ${FormatUtils.formatDuration(video.durationMs)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(2.dp))
                                Text(
                                    text = stringResource(R.string.library_resume),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { video.progressFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.2f)
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyLibraryCard(
    isFiltered: Boolean,
    onPickGallery: () -> Unit,
    onImportLink: () -> Unit,
    onResetFilters: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (!isFiltered) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_empty_library_1797660780811),
                        contentDescription = "Dark cinema illustration",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(72.dp)
                            .align(Alignment.BottomCenter)
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        androidx.compose.ui.graphics.Color.Transparent,
                                        MaterialTheme.colorScheme.surfaceContainerLow
                                    )
                                )
                            )
                    )
                }
            }

            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (isFiltered) {
                    Icon(
                        imageVector = Icons.Rounded.VideoLibrary,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(40.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                }
                Text(
                    text = if (isFiltered) "No matching videos" else stringResource(R.string.library_empty_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (isFiltered) {
                        "Try clearing your search or switching back to All videos."
                    } else {
                        stringResource(R.string.library_empty_body)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(18.dp))
                if (isFiltered) {
                    OutlinedButton(onClick = onResetFilters) {
                        Text("Show All Videos")
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onPickGallery,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Text(stringResource(R.string.action_add_gallery))
                        }
                        OutlinedButton(onClick = onImportLink) {
                            Text(stringResource(R.string.action_import_link))
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SheetActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    isDestructive: Boolean = false,
    onClick: () -> Unit
) {
    val tint = if (isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onBackground
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(14.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = tint
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AddToPlaylistSheet(
    playlists: List<PlaylistSummary>,
    onDismiss: () -> Unit,
    onSelectPlaylist: (Long) -> Unit,
    onCreateAndAdd: (String) -> Unit
) {
    var newName by remember { mutableStateOf("") }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text(
                text = "Add to playlist",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    placeholder = { Text("Create new playlist…") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        if (newName.isNotBlank()) {
                            onCreateAndAdd(newName)
                            newName = ""
                        }
                    },
                    enabled = newName.isNotBlank()
                ) {
                    Text("Add")
                }
            }
            Spacer(Modifier.height(12.dp))
            playlists.forEach { summary ->
                Surface(
                    onClick = { onSelectPlaylist(summary.playlist.id) },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.PlaylistAdd,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = summary.playlist.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "${summary.itemCount} videos",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
