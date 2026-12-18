package com.bilimusic.app.ui.playlist

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.DownloadForOffline
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.PlaylistPlay
import androidx.compose.material.icons.outlined.PlaylistRemove
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.zIndex
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import com.bilimusic.app.util.PlaylistShareCodec
import kotlinx.coroutines.launch
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.bilimusic.app.data.repository.DownloadInfo
import com.bilimusic.app.data.repository.DownloadStatus
import com.bilimusic.app.domain.model.Song
import com.bilimusic.app.domain.model.formatDuration
import com.bilimusic.app.ui.components.ConfirmDialog
import com.bilimusic.app.ui.components.DuplicateNameDialog
import com.bilimusic.app.ui.components.EmptyState
import com.bilimusic.app.ui.components.LoadingState
import com.bilimusic.app.ui.components.TextInputDialog
import com.bilimusic.app.ui.local.LocalBadge
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import com.bilimusic.app.ui.components.EdgeAutoScrollEffect
import kotlinx.coroutines.delay

/**
 * 多选模式的底部操作栏：显示已选数量 + 「复制到歌单」「移动到歌单」。
 * 没选任何曲目时两个按钮置灰（不允许点了没反应）。
 */
@Composable
private fun BatchActionBar(
    selectedCount: Int,
    onCopy: () -> Unit,
    onMove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceVariant,
        tonalElevation = 3.dp,
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(
                text = if (selectedCount > 0) "已选 $selectedCount 首" else "未选择曲目",
                style = MaterialTheme.typography.titleSmall,
                color = if (selectedCount > 0) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            if (selectedCount == 0) {
                Text(
                    text = "点选歌曲，或用顶部的「全选」",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = onCopy,
                    enabled = selectedCount > 0,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        Icons.Outlined.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.size(6.dp))
                    Text("复制到歌单")
                }
                OutlinedButton(
                    onClick = onMove,
                    enabled = selectedCount > 0,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        Icons.Outlined.DriveFileMove,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.size(6.dp))
                    Text("移动到歌单")
                }
            }
        }
    }
}

/** 选择目标歌单（复制/移动的落点） */
@Composable
private fun BatchTargetDialog(
    state: BatchTargetUiState,
    onPick: (Long, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val verb = if (state.action == SongBatchAction.COPY) "复制" else "移动"
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("把选中的曲目${verb}到哪个歌单？") },
        text = {
            Column {
                Text(
                    text = if (state.action == SongBatchAction.MOVE) {
                        "「移动」会把曲目从当前歌单移除；目标歌单里已存在的会跳过重复。"
                    } else {
                        "「复制」不动当前歌单；目标歌单里已存在的会跳过重复。"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                LazyColumn(modifier = Modifier.height(260.dp)) {
                    items(state.playlists, key = { it.id }) { playlist ->
                        ListItem(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPick(playlist.id, playlist.title) },
                            headlineContent = {
                                Text(
                                    text = playlist.title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            supportingContent = { Text("${playlist.songCount} 首") },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

/**
 * FR-9 下载状态指示：未下载（灰下载图标，点了就下载）/ 下载中（进度环）/ 已下载（对勾） / 失败（红图标）
 */
@Composable
private fun DownloadStatusIndicator(
    info: DownloadInfo,
    onDownload: () -> Unit,
) {
    when (info.status) {
        DownloadStatus.DOWNLOADING -> {
            Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    progress = { info.progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .size(20.dp)
                        .semantics {
                            contentDescription = "正在下载 ${(info.progress.coerceIn(0f, 1f) * 100).toInt()}%"
                        },
                    strokeWidth = 2.dp,
                )
            }
        }

        DownloadStatus.QUEUED -> {
            Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .size(18.dp)
                        .semantics { contentDescription = "排队下载中" },
                    strokeWidth = 2.dp,
                )
            }
        }

        DownloadStatus.COMPLETED -> {
            Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Outlined.DownloadDone,
                    contentDescription = "已下载",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        else -> {
            IconButton(onClick = onDownload) {
                Icon(
                    imageVector = Icons.Outlined.DownloadForOffline,
                    contentDescription = if (info.status == DownloadStatus.FAILED) "重新下载" else "下载",
                    tint = if (info.status == DownloadStatus.FAILED) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/**
 * FR-7 页面 4：歌单详情页。
 * Phase 1 提供：封面首图 + 曲目数 + 总时长 + 真实曲目列表 + 单曲移除 + 歌单重命名/删除。
 * Phase 4 会在此页顶部补上「播放全部 / 随机播放」，Phase 6 补「选集」入口，Phase 9 补「全部下载」。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun PlaylistDetailScreen(
    onBack: () -> Unit,
    onOpenPlayer: () -> Unit,
    onOpenCollection: (String) -> Unit,
    viewModel: PlaylistDetailViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val pendingConflict by viewModel.pendingConflict.collectAsStateWithLifecycle()
    val downloadStates by viewModel.downloadStates.collectAsStateWithLifecycle()
    val selectionMode by viewModel.selectionMode.collectAsStateWithLifecycle()
    val selectedSongIds by viewModel.selectedSongIds.collectAsStateWithLifecycle()
    val batchTarget by viewModel.batchTarget.collectAsStateWithLifecycle()
    val lastMove by viewModel.lastMove.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val clipboardManager = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var removeTarget by remember { mutableStateOf<Song?>(null) }
    // 下载前先确认：单曲 / 整单各一个
    var downloadTarget by remember { mutableStateOf<Song?>(null) }
    var confirmDownloadAll by remember { mutableStateOf(false) }
    var showCoverPicker by remember { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    // ---- 曲目拖动排序 / 框选 ----
    val listState = rememberLazyListState()
    val itemBounds = remember { mutableStateMapOf<Long, Rect>() }
    val listBounds = remember { mutableStateOf(Rect(0f, 0f, 0f, 0f)) }
    var draggingSongId by remember { mutableStateOf<Long?>(null) }
    var dragPointerY by remember { mutableFloatStateOf(0f) }
    var dragTargetIndex by remember { mutableIntStateOf(-1) }
    var pendingOrderIds by remember { mutableStateOf<List<Long>?>(null) }
    var highlightSongId by remember { mutableStateOf<Long?>(null) }
    var pendingFocusSongId by remember { mutableStateOf<Long?>(null) }
    var pendingSnackbar by remember { mutableStateOf("") }
    var boxSelecting by remember { mutableStateOf(false) }
    var bandActive by remember { mutableStateOf(false) }
    var bandStart by remember { mutableStateOf(Offset.Zero) }
    var bandCurrent by remember { mutableStateOf(Offset.Zero) }
    val overlayBounds = remember { mutableStateOf(Rect(0f, 0f, 0f, 0f)) }
    val latestSongs by rememberUpdatedState(uiState.songs)
    // 搜索只在 UI 层过滤；playAt / moveSong 仍用 uiState.songs 的完整索引。
    val visibleSongs = remember(uiState.songs, searchQuery) {
        filterSongsByQuery(uiState.songs, searchQuery)
    }
    val searching = searchQuery.isNotBlank()
    val latestVisibleSongs by rememberUpdatedState(visibleSongs)
    val visibleIds = remember(visibleSongs) { visibleSongs.map { it.id }.toSet() }
    val leadingItemCount = if (uiState.songs.isNotEmpty()) 2 else 1
    val view = LocalView.current

    val previewSongs = remember(visibleSongs, draggingSongId, dragTargetIndex) {
        previewDragSongs(visibleSongs, draggingSongId, dragTargetIndex)
    }
    val pendingSongs = remember(uiState.songs, pendingOrderIds) {
        orderSongsByPendingIds(uiState.songs, pendingOrderIds)
    }
    val visiblePendingSongs = remember(pendingSongs, searchQuery) {
        filterSongsByQuery(pendingSongs, searchQuery)
    }
    val displaySongs = if (draggingSongId != null) previewSongs
        else if (searching) visiblePendingSongs
        else pendingSongs

    fun refreshDragTarget() {
        val id = draggingSongId ?: return
        val preview = previewDragSongs(latestVisibleSongs, id, dragTargetIndex)
        val target = dragTargetIndexFor(preview, id, dragPointerY, itemBounds, dragTargetIndex)
        if (target in preview.indices && target != dragTargetIndex) {
            dragTargetIndex = target
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    // 退出多选时同时退出框选
    LaunchedEffect(selectionMode) {
        if (!selectionMode) boxSelecting = false
    }

    // 系统返回键先退出框选，再退出多选；都没有时才走导航返回。
    BackHandler(enabled = selectionMode || boxSelecting) {
        if (boxSelecting) boxSelecting = false else viewModel.exitSelection()
    }

    // 新加的曲目：等 uiState 出现后滚到可见，并短暂高亮。
    LaunchedEffect(pendingFocusSongId, displaySongs) {
        val id = pendingFocusSongId ?: return@LaunchedEffect
        val index = displaySongs.indexOfFirst { it.id == id }
        if (index < 0) return@LaunchedEffect
        pendingFocusSongId = null
        listState.animateScrollToItem(index + leadingItemCount)
        highlightSongId = id
    }
    LaunchedEffect(highlightSongId) {
        val id = highlightSongId ?: return@LaunchedEffect
        delay(600)
        if (highlightSongId == id) highlightSongId = null
    }

    // 数据库 Flow 回来以后丢掉乐观顺序，避免长时间盖住后续变更。
    LaunchedEffect(uiState.songs, pendingOrderIds) {
        val pending = pendingOrderIds ?: return@LaunchedEffect
        if (uiState.songs.map { it.id } == pending) pendingOrderIds = null
    }

    // 拖动到列表上下边缘时自动滚动：56dp 热区，越靠边越快，消耗多少才补多少。
    EdgeAutoScrollEffect(
        active = draggingSongId != null,
        pointerY = { dragPointerY },
        viewport = { listBounds.value },
        scroll = { delta -> listState.scrollBy(delta) },
        onScrollConsumed = { refreshDragTarget() },
    )

    // 框选拖到边缘时复用同一套滚动规则，并重新计算矩形范围内的曲目。
    EdgeAutoScrollEffect(
        active = bandActive,
        pointerY = { overlayBounds.value.top + bandCurrent.y },
        viewport = { listBounds.value },
        scroll = { delta -> listState.scrollBy(delta) },
        onScrollConsumed = {
            viewModel.setSelection(
                bandSelectedIds(bandStart, bandCurrent, overlayBounds.value.topLeft, latestVisibleSongs, itemBounds),
            )
        },
    )

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is PlaylistDetailEvent.Message -> pendingSnackbar = event.text
                is PlaylistDetailEvent.SongAdded -> pendingFocusSongId = event.songId
                PlaylistDetailEvent.PlaylistDeleted -> onBack()
            }
        }
    }

    // 新提示替换旧提示（不排队），并先关掉还在显示的旧条。
    LaunchedEffect(pendingSnackbar) {
        val text = pendingSnackbar
        if (text.isEmpty()) return@LaunchedEffect
        snackbarHostState.currentSnackbarData?.dismiss()
        snackbarHostState.showSnackbar(text)
        if (pendingSnackbar == text) pendingSnackbar = ""
    }

    Scaffold(
        topBar = {
            if (selectionMode) {
                // 多选模式：顶部变成「已选 n 首」+ 全选/反选
                TopAppBar(
                    title = { Text("已选 ${selectedSongIds.size} 首") },
                    navigationIcon = {
                        IconButton(onClick = viewModel::exitSelection) {
                            Icon(Icons.Filled.Close, contentDescription = "退出多选")
                        }
                    },
                    actions = {
                        TextButton(onClick = { viewModel.selectAllSongs(visibleIds) }) { Text("全选") }
                        TextButton(onClick = { viewModel.invertSelection(visibleIds) }) { Text("反选") }
                        TextButton(onClick = { boxSelecting = !boxSelecting }) {
                            Text(if (boxSelecting) "完成框选" else "框选")
                        }
                    },
                )
            } else {
                TopAppBar(
                title = {
                    Text(
                        text = uiState.playlist?.title ?: "歌单",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    // FR-9：整单离线下载
                    IconButton(
                        onClick = { confirmDownloadAll = true },
                        enabled = uiState.songs.isNotEmpty(),
                    ) {
                        Icon(Icons.Outlined.DownloadForOffline, contentDescription = "全部下载")
                    }
                    IconButton(
                        onClick = viewModel::openAddSongDialog,
                        enabled = uiState.playlist != null,
                    ) {
                        Icon(Icons.Outlined.PlaylistAdd, contentDescription = "添加单曲")
                    }
                    Box {
                        IconButton(
                            onClick = { showMoreMenu = true },
                            enabled = uiState.playlist != null,
                        ) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "更多操作")
                        }
                        DropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false },
                        ) {
                            if (lastMove != null) {
                                DropdownMenuItem(
                                    text = { Text("撤销刚才的移动") },
                                    onClick = {
                                        showMoreMenu = false
                                        val before = lastMove?.beforeIds
                                        if (viewModel.undoLastMove() && before != null) {
                                            pendingOrderIds = before
                                            view.announceForAccessibility("已撤销刚才的移动")
                                        }
                                    },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("重命名歌单") },
                                onClick = {
                                    showMoreMenu = false
                                    showRenameDialog = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("设置封面") },
                                onClick = {
                                    showMoreMenu = false
                                    showCoverPicker = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("分享歌单") },
                                onClick = {
                                    showMoreMenu = false
                                    val pl = uiState.playlist
                                    if (pl != null) {
                                        val link = PlaylistShareCodec.encode(
                                            pl.title,
                                            uiState.songs.map { it.bvid },
                                        )
                                        clipboardManager.setText(AnnotatedString(link))
                                        scope.launch {
                                            snackbarHostState.showSnackbar(
                                                "歌单链接已复制，发给另一台设备粘贴导入（共 " +
                                                    uiState.songs.size + " 首）",
                                            )
                                        }
                                    }
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("删除歌单") },
                                onClick = {
                                    showMoreMenu = false
                                    showDeleteDialog = true
                                },
                            )
                        }
                    }
                },
            )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            val playlist = uiState.playlist
            when {
                uiState.loading -> LoadingState()

                playlist == null -> EmptyState(
                    icon = Icons.Outlined.MusicNote,
                    title = "歌单不存在",
                    description = "这个歌单可能已经被删除了。",
                    actionLabel = "返回歌单列表",
                    onAction = onBack,
                )

                else -> LazyColumn(
                    state = listState,
                    // 平板/横屏下别把每一行拉成一整屏宽，居中限宽更好读
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 760.dp)
                        .onGloballyPositioned { listBounds.value = it.boundsInRoot() },
                    // 多选时底部有操作栏，留出空间免得最后几首被挡住
                    contentPadding = PaddingValues(bottom = if (selectionMode) 148.dp else 24.dp),
                ) {
                    item {
                        PlaylistHeader(
                            playlist = playlist,
                            songCount = uiState.songs.size,
                            totalDurationMs = uiState.totalDurationMs,
                            onPlayAll = {
                                if (viewModel.playAll(shuffle = false)) onOpenPlayer()
                            },
                            onShufflePlay = {
                                if (viewModel.playAll(shuffle = true)) onOpenPlayer()
                            },
                        )
                    }

                    if (uiState.songs.isNotEmpty()) {
                        item(key = "playlist_search") {
                            PlaylistSearchField(
                                query = searchQuery,
                                matched = visibleSongs.size,
                                total = uiState.songs.size,
                                onQueryChange = { searchQuery = it },
                            )
                        }
                    }

                    if (displaySongs.isEmpty()) {
                        item {
                            if (searching && uiState.songs.isNotEmpty()) {
                                EmptyState(
                                    icon = Icons.Outlined.Search,
                                    title = "没有找到匹配的单曲",
                                    description = "换个关键词，或点搜索框右侧的 × 清空搜索。",
                                )
                            } else {
                                EmptyState(
                                    icon = Icons.Outlined.MusicNote,
                                    title = "这个歌单还没有歌",
                                    description = "点右上角「添加单曲」，粘贴 BV 号、AV 号或分享链接；也可以回到歌单列表用「导入」导入 B 站收藏夹。",
                                )
                            }
                        }
                    } else {
                        itemsIndexed(
                            items = displaySongs,
                            key = { _, song -> song.id },
                        ) { index, song ->
                            val isDragging = draggingSongId == song.id
                            val isNewlyAdded = highlightSongId == song.id
                            val isSelected = song.id in selectedSongIds
                            DisposableEffect(song.id) {
                                onDispose { itemBounds.remove(song.id) }
                            }
                            val rowShape = RoundedCornerShape(12.dp)
                            val placeholderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
                            val placeholderStroke = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                            SongRow(
                                modifier = Modifier
                                    .onGloballyPositioned { itemBounds[song.id] = it.boundsInRoot() }
                                    .zIndex(if (isDragging) 1f else 0f)
                                    .then(
                                        if (isDragging) {
                                            Modifier
                                        } else {
                                            Modifier.animateItem(
                                                fadeInSpec = tween(180),
                                                placementSpec = tween(180, easing = FastOutSlowInEasing),
                                                fadeOutSpec = tween(120),
                                            )
                                        },
                                    )
                                    .drawBehind {
                                        if (isDragging) {
                                            val corner = CornerRadius(12.dp.toPx())
                                            drawRoundRect(color = placeholderColor, cornerRadius = corner)
                                            drawRoundRect(
                                                color = placeholderStroke,
                                                cornerRadius = corner,
                                                style = Stroke(width = 1.dp.toPx()),
                                            )
                                        }
                                    }
                                    .graphicsLayer {
                                        // graphicsLayer 的属性会沿用到下一次执行，这里每次都显式赋值；
                                        // 否则松手后 translation/scale/shadow 可能残留。
                                        val slotCenter = itemBounds[song.id]?.center?.y ?: dragPointerY
                                        translationY = if (isDragging) dragPointerY - slotCenter else 0f
                                        scaleX = if (isDragging) 1.03f else 1f
                                        scaleY = if (isDragging) 1.03f else 1f
                                        shadowElevation = if (isDragging) 6.dp.toPx() else 0f
                                        shape = rowShape
                                        clip = isDragging
                                    }
                                    .background(
                                        when {
                                            isDragging -> MaterialTheme.colorScheme.surfaceContainerHigh
                                            isNewlyAdded -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                            selectionMode && isSelected ->
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
                                            else -> Color.Transparent
                                        },
                                        shape = rowShape,
                                    ),
                                dragHandleModifier = Modifier.pointerInput(song.id) {
                                    // 长按把手才进入拖动；拖动期间只改显示顺序（preview），松手才写库。
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = {
                                            dragTargetIndex = latestVisibleSongs.indexOfFirst { it.id == song.id }
                                                .coerceAtLeast(0)
                                            draggingSongId = song.id
                                            dragPointerY = itemBounds[song.id]?.center?.y ?: 0f
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        },
                                        onDrag = { change, amount ->
                                            change.consume()
                                            dragPointerY += amount.y
                                            refreshDragTarget()
                                        },
                                        onDragEnd = {
                                            val targetIndex = dragTargetIndex
                                            val allSongs = latestSongs
                                            val visibleNow = latestVisibleSongs
                                            val fromVisibleIndex = visibleNow.indexOfFirst { it.id == song.id }
                                            if (targetIndex >= 0 && fromVisibleIndex >= 0 && targetIndex != fromVisibleIndex) {
                                                // 过滤列表的下标要映射回完整歌单，再写库并做乐观顺序。
                                                val fullTarget = fullMoveIndexForFilteredDrag(
                                                    allSongs, visibleNow, song.id, targetIndex,
                                                )
                                                if (fullTarget != null) {
                                                    pendingOrderIds = previewDragSongs(allSongs, song.id, fullTarget)
                                                        .map { it.id }
                                                    viewModel.moveSong(song.id, fullTarget)
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    view.announceForAccessibility(
                                                        "已移动到第 ${targetIndex + 1} 首，共 ${visibleNow.size} 首",
                                                    )
                                                }
                                            }
                                            draggingSongId = null
                                            dragTargetIndex = -1
                                            dragPointerY = 0f
                                        },
                                        onDragCancel = {
                                            draggingSongId = null
                                            dragTargetIndex = -1
                                            dragPointerY = 0f
                                        },
                                    )
                                },
                                index = index + 1,
                                totalCount = displaySongs.size,
                                song = song,
                                downloadInfo = viewModel.downloadStatusOf(song, downloadStates),
                                selectionMode = selectionMode,
                                selected = isSelected,
                                onClick = {
                                    if (selectionMode) {
                                        viewModel.toggleSelection(song.id)
                                    } else if (viewModel.playAt(uiState.songs.indexOfFirst { it.id == song.id })) {
                                        onOpenPlayer()
                                    }
                                },
                                onLongClick = {
                                    // 长按手柄进入拖动时，不要再触发进入多选
                                    if (draggingSongId == null) viewModel.enterSelection(song.id)
                                },
                                onOpenCollection = {
                                    song.collectionKey?.let(onOpenCollection)
                                },
                                onDownload = { downloadTarget = song },
                                onRemoveDownload = { viewModel.removeDownload(song) },
                                onRemove = { removeTarget = song },
                                canMoveUp = index > 0,
                                canMoveDown = index < displaySongs.lastIndex,
                                onMoveUp = {
                                    val targetVisible = index - 1
                                    val fullTarget = fullMoveIndexForFilteredDrag(
                                        latestSongs, latestVisibleSongs, song.id, targetVisible,
                                    )
                                    if (fullTarget != null) {
                                        pendingOrderIds = previewDragSongs(latestSongs, song.id, fullTarget)
                                            .map { it.id }
                                        viewModel.moveSong(song.id, fullTarget)
                                        view.announceForAccessibility("已上移到第 ${targetVisible + 1} 首")
                                    }
                                },
                                onMoveDown = {
                                    val targetVisible = index + 1
                                    val fullTarget = fullMoveIndexForFilteredDrag(
                                        latestSongs, latestVisibleSongs, song.id, targetVisible,
                                    )
                                    if (fullTarget != null) {
                                        pendingOrderIds = previewDragSongs(latestSongs, song.id, fullTarget)
                                            .map { it.id }
                                        viewModel.moveSong(song.id, fullTarget)
                                        view.announceForAccessibility("已下移到第 ${targetVisible + 1} 首")
                                    }
                                },
                                onUndoMove = if (lastMove?.songId == song.id) {
                                    {
                                        val before = lastMove?.beforeIds
                                        if (viewModel.undoLastMove() && before != null) {
                                            pendingOrderIds = before
                                            view.announceForAccessibility("已撤销刚才的移动")
                                        }
                                    }
                                } else {
                                    null
                                },
                            )
                            if (index != displaySongs.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = 56.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                )
                            }
                        }
                    }
                }
            }

            // 框选：选择模式下点「框选」后，在列表上拖出矩形，选中与矩形相交的曲目
            if (selectionMode && boxSelecting) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .onGloballyPositioned { overlayBounds.value = it.boundsInRoot() }
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { start ->
                                    bandStart = start
                                    bandCurrent = start
                                    bandActive = true
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    bandCurrent = change.position
                                    viewModel.setSelection(
                                        bandSelectedIds(
                                            bandStart,
                                            bandCurrent,
                                            overlayBounds.value.topLeft,
                                            latestVisibleSongs,
                                            itemBounds,
                                        ),
                                    )
                                },
                                onDragEnd = { bandActive = false },
                                onDragCancel = { bandActive = false },
                            )
                        },
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        if (bandActive) {
                            val left = minOf(bandStart.x, bandCurrent.x)
                            val top = minOf(bandStart.y, bandCurrent.y)
                            val right = maxOf(bandStart.x, bandCurrent.x)
                            val bottom = maxOf(bandStart.y, bandCurrent.y)
                            val rectSize = Size(right - left, bottom - top)
                            drawRect(
                                color = Color(0x33EC4141),
                                topLeft = Offset(left, top),
                                size = rectSize,
                            )
                            drawRect(
                                color = Color(0xCCEC4141),
                                topLeft = Offset(left, top),
                                size = rectSize,
                                style = Stroke(width = 2f),
                            )
                        }
                    }
                }
            }

            // 多选模式的底部操作栏：批量复制 / 移动到其他歌单
            if (selectionMode) {
                BatchActionBar(
                    selectedCount = selectedSongIds.size,
                    onCopy = { viewModel.openBatchTarget(SongBatchAction.COPY) },
                    onMove = { viewModel.openBatchTarget(SongBatchAction.MOVE) },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
    }

    // 歌单间批量复制 / 移动：选择目标歌单
    batchTarget?.let { target ->
        BatchTargetDialog(
            state = target,
            onPick = { id, title -> viewModel.applyBatchTarget(id, title) },
            onDismiss = viewModel::closeBatchTarget,
        )
    }

    if (showCoverPicker) {
        AlertDialog(
            onDismissRequest = { showCoverPicker = false },
            title = { Text("设置歌单封面") },
            text = {
                Column {
                    Text(
                        text = "从歌单里的曲目选一张视频封面当歌单封面",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.clearCover()
                                        showCoverPicker = false
                                    }
                                    .padding(vertical = 10.dp),
                                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Outlined.MusicNote,
                                    contentDescription = null,
                                    modifier = Modifier.size(40.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.width(12.dp))
                                Text("恢复默认封面")
                            }
                        }
                        items(
                            uiState.songs.filter { !it.coverUrl.isNullOrBlank() },
                            key = { it.id },
                        ) { song ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.setCoverFromSong(song)
                                        showCoverPicker = false
                                    }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                            ) {
                                AsyncImage(
                                    model = song.coverUrl,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(6.dp)),
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = song.title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCoverPicker = false }) { Text("关闭") }
            },
        )
    }

    if (showRenameDialog) {
        TextInputDialog(
            title = "重命名歌单",
            label = "歌单名称",
            initialValue = uiState.playlist?.title.orEmpty(),
            confirmLabel = "保存",
            onConfirm = { title ->
                showRenameDialog = false
                viewModel.renamePlaylist(title)
            },
            onDismiss = { showRenameDialog = false },
        )
    }

    if (showDeleteDialog) {
        ConfirmDialog(
            title = "删除歌单",
            message = "确定删除这个歌单吗？${uiState.songs.size} 首曲目与选集勾选记录会一并删除，且无法恢复。",
            confirmLabel = "删除",
            onConfirm = {
                showDeleteDialog = false
                viewModel.deletePlaylist()
            },
            onDismiss = { showDeleteDialog = false },
        )
    }

    downloadTarget?.let { song ->
        ConfirmDialog(
            title = "下载到本地",
            message = "确定下载「" + song.title + "」吗？会占用手机存储空间，下载后可离线播放。",
            confirmLabel = "下载",
            onConfirm = {
                downloadTarget = null
                viewModel.downloadSong(song)
            },
            onDismiss = { downloadTarget = null },
        )
    }

    if (confirmDownloadAll) {
        ConfirmDialog(
            title = "下载整个歌单",
            message = "确定下载当前歌单的全部 " + uiState.songs.size + " 首吗？会占用较多存储空间。",
            confirmLabel = "全部下载",
            onConfirm = {
                confirmDownloadAll = false
                viewModel.downloadAll()
            },
            onDismiss = { confirmDownloadAll = false },
        )
    }

    removeTarget?.let { song ->
        ConfirmDialog(
            title = "从歌单移除",
            message = "确定移除「${song.title}」吗？只影响这个歌单，不会删除原视频，也不会影响其他歌单里的同一首歌。",
            confirmLabel = "移除",
            onConfirm = {
                removeTarget = null
                viewModel.removeSong(song)
            },
            onDismiss = { removeTarget = null },
        )
    }

    val addSongState by viewModel.addSongState.collectAsStateWithLifecycle()
    if (addSongState.dialogOpen) {
        AddSongDialog(
            state = addSongState,
            onValueChange = viewModel::onAddSongInputChange,
            onConfirm = viewModel::submitAddSong,
            onDismiss = viewModel::closeAddSongDialog,
        )
    }

    // 重命名碰到重名：覆盖 / 自动重命名 / 取消
    pendingConflict?.let { conflict ->
        DuplicateNameDialog(
            conflict = conflict,
            onChoose = viewModel::resolveDuplicate,
            onDismiss = viewModel::dismissDuplicateDialog,
        )
    }
}

/** 粘贴 BV / AV / 分享链接 往当前歌单加单曲（FR-2 第 5 条） */
@Composable
private fun AddSongDialog(
    state: AddSongUiState,
    onValueChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("添加单曲") },
        text = {
            Column {
                Text(
                    text = "粘贴 BV 号、AV 号、b23.tv 短链，或整段分享文案都行。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = state.input,
                    onValueChange = onValueChange,
                    label = { Text("BV 号 / AV 号 / 链接") },
                    placeholder = { Text("BV1xx411c7mD 或 https://b23.tv/xxxxxx") },
                    minLines = 2,
                    maxLines = 4,
                    enabled = !state.submitting,
                    isError = state.inlineMessage != null,
                    modifier = Modifier.fillMaxWidth(),
                )
                state.inlineMessage?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                if (state.submitting) {
                    Text(
                        text = "正在读取视频信息…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = state.canSubmit) {
                Text(if (state.submitting) "添加中…" else "添加")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

@Composable
private fun PlaylistSearchField(
    query: String,
    matched: Int,
    total: Int,
    onQueryChange: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            placeholder = { Text("搜索歌单内歌曲 / UP 主") },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            trailingIcon = if (query.isNotEmpty()) {
                {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Filled.Close, contentDescription = "清空搜索")
                    }
                }
            } else {
                null
            },
        )
        if (query.isNotBlank()) {
            Text(
                text = if (matched > 0) "匹配 $matched / $total 首" else "没有找到匹配的单曲",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, top = 4.dp),
            )
        }
    }
}

@Composable
private fun PlaylistHeader(
    playlist: com.bilimusic.app.domain.model.Playlist,
    songCount: Int,
    totalDurationMs: Long,
    onPlayAll: () -> Unit,
    onShufflePlay: () -> Unit,
) {
    Column {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            val cover = playlist.coverUrl
            if (cover.isNullOrBlank()) {
                Icon(
                    imageVector = Icons.Outlined.MusicNote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(48.dp),
                )
            } else {
                AsyncImage(
                    model = cover,
                    contentDescription = playlist.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(
                text = playlist.title,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "$songCount 首 · 总时长 ${formatDuration(totalDurationMs)} · 来源：${playlist.sourceType.displayName}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            Row(
                modifier = Modifier.padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Button(
                    onClick = onPlayAll,
                    enabled = songCount > 0,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("播放全部")
                }
                OutlinedButton(
                    onClick = onShufflePlay,
                    enabled = songCount > 0,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Outlined.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("随机播放")
                }
            }
        }
    }
}

/** 框选矩形（overlay 局部坐标）覆盖到的曲目 id；自动滚动后用同一计算刷新。 */
private fun bandSelectedIds(
    start: Offset,
    current: Offset,
    origin: Offset,
    songs: List<Song>,
    bounds: Map<Long, Rect>,
): List<Long> {
    val left = minOf(start.x, current.x) + origin.x
    val top = minOf(start.y, current.y) + origin.y
    val right = maxOf(start.x, current.x) + origin.x
    val bottom = maxOf(start.y, current.y) + origin.y
    return songs.filter { song ->
        val rect = bounds[song.id] ?: return@filter false
        rect.right >= left && rect.left <= right &&
            rect.bottom >= top && rect.top <= bottom
    }.map { it.id }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SongRow(
    modifier: Modifier = Modifier,
    dragHandleModifier: Modifier = Modifier,
    index: Int,
    totalCount: Int,
    song: Song,
    downloadInfo: DownloadInfo,
    selectionMode: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onOpenCollection: () -> Unit,
    onDownload: () -> Unit,
    onRemoveDownload: () -> Unit,
    onRemove: () -> Unit,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onUndoMove: (() -> Unit)?,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val rowSemantics = Modifier.semantics {
        stateDescription = "第 $index 首，共 $totalCount 首"
        customActions = listOfNotNull(
            if (canMoveUp) CustomAccessibilityAction("上移一位") { onMoveUp(); true } else null,
            if (canMoveDown) CustomAccessibilityAction("下移一位") { onMoveDown(); true } else null,
            onUndoMove?.let { undo ->
                CustomAccessibilityAction("撤销刚才的移动") { undo(); true }
            },
        )
    }

    ListItem(
        modifier = modifier.then(rowSemantics).combinedClickable(
            onClick = onClick,
            onLongClick = onLongClick,
        ),
        headlineContent = {
            Text(
                text = song.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.basicMarquee(),
            )
        },
        supportingContent = {
            // UP 主一行；合集信息单独一行并强制单行省略。
            // 之前两者挤在同一行，合集文字被压到几乎没宽度，中文就会一个字符一行地竖排。
            Column {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = song.upperName.ifBlank { "未知UP主" },
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (song.isLocal) {
                        LocalBadge()
                    }
                    if (song.isInvalid) {
                        Text(
                            text = "已失效",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 1,
                        )
                    }
                }
                if (song.episodeCount > 1) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "合集 · 第 ${song.pageIndex} 集 / 共 ${song.episodeCount} 集",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        leadingContent = {
            if (selectionMode) {
                Checkbox(
                    checked = selected,
                    onCheckedChange = { onClick() },
                    modifier = Modifier.size(32.dp),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .background(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = MaterialTheme.shapes.small,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = index.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                DownloadStatusIndicator(
                    info = downloadInfo,
                    onDownload = onDownload,
                )
                if (!selectionMode) {
                    Box(
                        modifier = dragHandleModifier.size(48.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.DragHandle,
                            contentDescription = "拖动排序，第 $index 首",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Text(
                    text = song.durationText,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "曲目操作")
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        if (onUndoMove != null) {
                            DropdownMenuItem(
                                text = { Text("撤销刚才的移动") },
                                onClick = {
                                    menuExpanded = false
                                    onUndoMove()
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("上移一位") },
                            enabled = canMoveUp,
                            onClick = {
                                menuExpanded = false
                                onMoveUp()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("下移一位") },
                            enabled = canMoveDown,
                            onClick = {
                                menuExpanded = false
                                onMoveDown()
                            },
                        )
                        if (downloadInfo.status == DownloadStatus.COMPLETED) {
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(Icons.Filled.Delete, contentDescription = null)
                                },
                                text = { Text("删除离线缓存") },
                                onClick = {
                                    menuExpanded = false
                                    onRemoveDownload()
                                },
                            )
                        } else {
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(Icons.Outlined.DownloadForOffline, contentDescription = null)
                                },
                                text = {
                                    Text(
                                        when (downloadInfo.status) {
                                            DownloadStatus.QUEUED -> "已在下载队列中"
                                            DownloadStatus.DOWNLOADING -> "正在下载…"
                                            DownloadStatus.FAILED -> "重新下载"
                                            else -> "下载（离线播放）"
                                        },
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onDownload()
                                },
                            )
                        }
                        if (song.collectionKey != null && song.episodeCount > 1) {
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(Icons.Outlined.PlaylistPlay, contentDescription = null)
                                },
                                text = { Text("选集（共 ${song.episodeCount} 集）") },
                                onClick = {
                                    menuExpanded = false
                                    onOpenCollection()
                                },
                            )
                        }
                        DropdownMenuItem(
                            leadingIcon = {
                                Icon(Icons.Outlined.PlaylistRemove, contentDescription = null)
                            },
                            text = { Text("从歌单移除") },
                            onClick = {
                                menuExpanded = false
                                onRemove()
                            },
                        )
                    }
                }
            }
        },
    )
}
