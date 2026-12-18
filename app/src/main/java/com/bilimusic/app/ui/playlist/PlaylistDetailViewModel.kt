package com.bilimusic.app.ui.playlist

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bilimusic.app.data.player.PlaybackConnection
import com.bilimusic.app.data.remote.ApiResult
import com.bilimusic.app.data.repository.DownloadInfo
import com.bilimusic.app.data.repository.DownloadRepository
import com.bilimusic.app.data.repository.DownloadStatus
import com.bilimusic.app.data.repository.ImportRepository
import com.bilimusic.app.data.repository.PlaylistRepository
import com.bilimusic.app.domain.model.DuplicateNameChoice
import com.bilimusic.app.domain.model.Playlist
import com.bilimusic.app.domain.model.PlaylistNameConflict
import com.bilimusic.app.domain.model.PlaylistNaming
import com.bilimusic.app.domain.model.Song
import com.bilimusic.app.ui.navigation.Routes
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PlaylistDetailUiState(
    val loading: Boolean = true,
    val playlist: Playlist? = null,
    val songs: List<Song> = emptyList(),
) {
    val totalDurationMs: Long get() = songs.sumOf { it.durationMs }
}

sealed interface PlaylistDetailEvent {
    data class Message(val text: String) : PlaylistDetailEvent
    data class SongAdded(val songId: Long) : PlaylistDetailEvent
    data object PlaylistDeleted : PlaylistDetailEvent
}

/** 「粘贴 BV 号加单曲」对话框的状态 */
data class AddSongUiState(
    val dialogOpen: Boolean = false,
    val input: String = "",
    val submitting: Boolean = false,
    val inlineMessage: String? = null,
) {
    val canSubmit: Boolean get() = !submitting && input.isNotBlank()
}

/** 歌单间批量搬歌的动作 */
enum class SongBatchAction { COPY, MOVE }

/** 选择目标歌单的对话框状态 */
data class BatchTargetUiState(
    val action: SongBatchAction,
    val playlists: List<Playlist> = emptyList(),
)

/** 上一笔拖动排序的快照。撤销按曲目 id 与完整顺序恢复，不靠旧索引。 */
data class LastSongMove(
    val songId: Long,
    val fromIndex: Int,
    val toIndex: Int,
    val beforeIds: List<Long>,
    val afterIds: List<Long>,
)

@HiltViewModel
class PlaylistDetailViewModel @Inject constructor(
    private val repository: PlaylistRepository,
    private val importRepository: ImportRepository,
    private val downloadRepository: DownloadRepository,
    private val playbackConnection: PlaybackConnection,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val playlistId: Long = savedStateHandle.get<Long>(Routes.ARG_PLAYLIST_ID) ?: -1L

    /** 当前音质档位对应的缓存 key 后缀（FR-9：key = bvid-cid-音质） */
    private val qualityIdFlow = MutableStateFlow(0)

    /** cacheKey → 下载状态，列表项显示「未下载 / 下载中 / 已下载」 */
    val downloadStates: StateFlow<Map<String, DownloadInfo>> = combine(
        downloadRepository.downloads,
        qualityIdFlow,
    ) { records, qualityId ->
        records.associate { record ->
            record.cacheKey to downloadRepository.statusOf(record.cacheKey, records)
        }.filterKeys { it.endsWith("-$qualityId") }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyMap(),
    )

    val uiState: StateFlow<PlaylistDetailUiState> = combine(
        repository.observePlaylist(playlistId),
        repository.observeSongs(playlistId),
    ) { playlist, songs ->
        PlaylistDetailUiState(loading = false, playlist = playlist, songs = songs)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = PlaylistDetailUiState(),
    )

    private val _events = Channel<PlaylistDetailEvent>(Channel.BUFFERED)
    val events: Flow<PlaylistDetailEvent> = _events.receiveAsFlow()

    /** 重名对话框的挂起 resolver（重命名用） */
    private val duplicateNameResolver = DuplicateNameResolver()

    /** 重命名碰到重名时为非 null；Screen 用它显示覆盖 / 自动重命名 / 取消 */
    val pendingConflict: StateFlow<PlaylistNameConflict?> = duplicateNameResolver.pendingConflict

    /** 对话框里点了某个选项 */
    fun resolveDuplicate(choice: DuplicateNameChoice) = duplicateNameResolver.resolve(choice)

    /** 对话框被返回键 / 点击外部关掉 */
    fun dismissDuplicateDialog() = duplicateNameResolver.dismissAsCancelled()

    private val _addSongState = MutableStateFlow(AddSongUiState())
    val addSongState: StateFlow<AddSongUiState> = _addSongState.asStateFlow()

    // ---------------- 多选 + 歌单间复制/移动 ----------------

    private val _selectionMode = MutableStateFlow(false)
    val selectionMode: StateFlow<Boolean> = _selectionMode.asStateFlow()

    private val _selectedSongIds = MutableStateFlow<Set<Long>>(emptySet())
    val selectedSongIds: StateFlow<Set<Long>> = _selectedSongIds.asStateFlow()

    private val _batchTarget = MutableStateFlow<BatchTargetUiState?>(null)
    val batchTarget: StateFlow<BatchTargetUiState?> = _batchTarget.asStateFlow()

    private val _lastMove = MutableStateFlow<LastSongMove?>(null)
    val lastMove: StateFlow<LastSongMove?> = _lastMove.asStateFlow()

    /** 长按曲目进入多选，并把这一首勾上 */
    fun enterSelection(songId: Long) {
        _selectionMode.value = true
        _selectedSongIds.value = setOf(songId)
    }

    fun toggleSelection(songId: Long) {
        val current = _selectedSongIds.value
        _selectedSongIds.value = if (songId in current) current - songId else current + songId
    }

    /** 全选当前可见结果（默认 = 完整歌单；搜索时 Screen 会传过滤后的 id）。 */
    fun selectAllSongs(visibleIds: Set<Long> = uiState.value.songs.map { it.id }.toSet()) {
        _selectedSongIds.value = visibleIds
    }

    /** 反选当前可见结果；不可见的已选 id 保持不动。 */
    fun invertSelection(visibleIds: Set<Long> = uiState.value.songs.map { it.id }.toSet()) {
        val next = _selectedSongIds.value.toMutableSet()
        for (id in visibleIds) {
            if (!next.remove(id)) next.add(id)
        }
        _selectedSongIds.value = next
    }

    fun exitSelection() {
        _selectionMode.value = false
        _selectedSongIds.value = emptySet()
    }

    /** 框选：一次性把拖框经过的曲目设为选中集合 */
    fun setSelection(ids: Collection<Long>) {
        // 框选可能一个都没框到：也允许清空（保持多选模式）
        _selectionMode.value = true
        _selectedSongIds.value = ids.toSet()
    }

    /**
     * 拖动排序：把 [songId] 移到 [toIndex]。
     * 先在内存记下完整前后顺序供「撤销刚才的移动」使用，再写库。
     */
    fun moveSong(songId: Long, toIndex: Int) {
        val songs = uiState.value.songs
        val fromIndex = songs.indexOfFirst { it.id == songId }
        if (fromIndex < 0 || toIndex !in songs.indices || fromIndex == toIndex) return
        val beforeIds = songs.map { it.id }
        val afterIds = beforeIds.toMutableList().apply {
            val moved = removeAt(fromIndex)
            add(toIndex, moved)
        }
        _lastMove.value = LastSongMove(
            songId = songId,
            fromIndex = fromIndex,
            toIndex = toIndex,
            beforeIds = beforeIds,
            afterIds = afterIds,
        )
        viewModelScope.launch { repository.reorderSongs(playlistId, afterIds) }
    }

    /** 菜单里的「上移一位 / 下移一位」。 */
    fun moveSongBy(songId: Long, delta: Int) {
        val fromIndex = uiState.value.songs.indexOfFirst { it.id == songId }
        if (fromIndex < 0) return
        moveSong(songId, fromIndex + delta)
    }

    /** 撤销上一笔拖动排序；歌单内容已经变化时拒绝并清掉旧快照。 */
    fun undoLastMove(): Boolean {
        val last = _lastMove.value ?: return false
        _lastMove.value = null
        val currentIds = uiState.value.songs.map { it.id }
        if (currentIds != last.afterIds) {
            viewModelScope.launch {
                _events.send(PlaylistDetailEvent.Message("歌单已经变化，无法撤销刚才的移动"))
            }
            return false
        }
        viewModelScope.launch { repository.reorderSongs(playlistId, last.beforeIds) }
        return true
    }

    /** 打开「选择目标歌单」对话框（排除当前歌单 —— 复制/移动到自己没意义） */
    fun openBatchTarget(action: SongBatchAction) {
        if (_selectedSongIds.value.isEmpty()) {
            viewModelScope.launch { _events.send(PlaylistDetailEvent.Message("请先选择曲目")) }
            return
        }
        viewModelScope.launch {
            val candidates = repository.observePlaylists().first().filter { it.id != playlistId }
            if (candidates.isEmpty()) {
                _events.send(PlaylistDetailEvent.Message("还没有其他歌单，先去歌单列表新建一个"))
                return@launch
            }
            _batchTarget.value = BatchTargetUiState(action = action, playlists = candidates)
        }
    }

    fun closeBatchTarget() {
        _batchTarget.value = null
    }

    /** 执行批量复制 / 移动 */
    fun applyBatchTarget(targetPlaylistId: Long, targetTitle: String) {
        val target = _batchTarget.value ?: return
        val ids = _selectedSongIds.value
        if (ids.isEmpty()) return
        _batchTarget.value = null
        _lastMove.value = null
        viewModelScope.launch {
            val result = when (target.action) {
                SongBatchAction.COPY -> repository.copySongsTo(playlistId, targetPlaylistId, ids)
                SongBatchAction.MOVE -> repository.moveSongsTo(playlistId, targetPlaylistId, ids)
            }
            val verb = if (target.action == SongBatchAction.COPY) "复制" else "移动"
            exitSelection()
            // 正常成功已经没有可读的成功提示：列表的收拢、新增和计数变化就是回执。
            // 只有「有曲目被跳过」这种需要解释的副作用还用 Snackbar。
            if (result.skippedAsDuplicate > 0) {
                _events.send(
                    PlaylistDetailEvent.Message(
                        "已$verb ${result.inserted} 首到「$targetTitle」；" +
                            "${result.skippedAsDuplicate} 首已在目标歌单，跳过重复",
                    ),
                )
            }
        }
    }

    init {
        downloadRepository.syncIfNeeded()
        viewModelScope.launch { qualityIdFlow.value = downloadRepository.currentQualityId() }
    }

    // ---------------- FR-9 离线下载 ----------------

    /** 下载单曲 */
    fun downloadSong(song: Song) {
        viewModelScope.launch {
            downloadRepository.enqueueSongs(listOf(song))
        }
    }

    /** 批量下载整个歌单 */
    fun downloadAll() {
        val songs = uiState.value.songs
        if (songs.isEmpty()) {
            viewModelScope.launch { _events.send(PlaylistDetailEvent.Message("这个歌单还没有曲目")) }
            return
        }
        viewModelScope.launch {
            downloadRepository.enqueueSongs(songs)
        }
    }

    /** 删除某首歌的离线缓存 */
    fun removeDownload(song: Song) {
        viewModelScope.launch {
            val qualityId = qualityIdFlow.value
            downloadRepository.removeDownload(downloadRepository.cacheKeyOf(song, qualityId))
        }
    }

    /** 列表项要显示的状态（未下载时返回 NOT_DOWNLOADED） */
    fun downloadStatusOf(song: Song, states: Map<String, DownloadInfo>): DownloadInfo {
        val key = downloadRepository.cacheKeyOf(song, qualityIdFlow.value)
        return states[key] ?: DownloadInfo(key, DownloadStatus.NOT_DOWNLOADED, 0f, 0L)
    }

    // ---------------- 播放（FR-4） ----------------

    /** 播放全部；shuffle = true 时按固定 seed 打乱 */
    fun playAll(shuffle: Boolean = false): Boolean {
        val playable = uiState.value.songs.filterNot { it.isInvalid }
        if (playable.isEmpty()) {
            viewModelScope.launch { _events.send(PlaylistDetailEvent.Message("这个歌单里没有可播放的曲目")) }
            return false
        }
        playbackConnection.playSongs(playable, 0, shuffle = shuffle)
        return true
    }

    /** 点某一首开始播（队列仍是整个歌单，且保持原顺序） */
    fun playAt(index: Int): Boolean {
        val songs = uiState.value.songs
        val song = songs.getOrNull(index) ?: return false
        if (song.isInvalid) {
            viewModelScope.launch {
                _events.send(PlaylistDetailEvent.Message("「${song.title}」已失效，无法播放"))
            }
            return false
        }
        val playable = songs.filterNot { it.isInvalid }
        val queueIndex = playable.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
        playbackConnection.playSongs(playable, queueIndex)
        return true
    }

    // ---------------- 粘贴 BV / AV / 链接 加单曲 ----------------

    fun openAddSongDialog() {
        _addSongState.update {
            it.copy(dialogOpen = true, input = "", submitting = false, inlineMessage = null)
        }
    }

    fun closeAddSongDialog() {
        _addSongState.update { it.copy(dialogOpen = false, submitting = false) }
    }

    fun onAddSongInputChange(value: String) {
        _addSongState.update { it.copy(input = value, inlineMessage = null) }
    }

    fun submitAddSong() {
        val raw = _addSongState.value.input.trim()
        if (raw.isEmpty()) {
            viewModelScope.launch { _events.send(PlaylistDetailEvent.Message("请先粘贴 BV 号 / AV 号 / 链接")) }
            return
        }
        if (_addSongState.value.submitting) return
        viewModelScope.launch {
            _addSongState.update { it.copy(submitting = true, inlineMessage = null) }
            val beforeIds = repository.getSongs(playlistId).map { it.id }.toSet()
            when (val result = importRepository.addSongToPlaylist(playlistId, raw)) {
                is ApiResult.Success -> {
                    if (result.data.added) {
                        _addSongState.update {
                            it.copy(submitting = false, dialogOpen = false, input = "", inlineMessage = null)
                        }
                        _lastMove.value = null
                        // 没有新 id 可拿：用提交前后的集合差找到新行，供滚动和高亮使用。
                        val added = repository.getSongs(playlistId).firstOrNull { it.id !in beforeIds }
                        if (added != null) _events.send(PlaylistDetailEvent.SongAdded(added.id))
                    } else {
                        // 重复时留在弹窗里：保留输入，让用户直接改下一段；不再弹一条会消失的 Snackbar。
                        _addSongState.update {
                            it.copy(submitting = false, inlineMessage = result.data.message)
                        }
                    }
                }

                is ApiResult.Error -> {
                    _addSongState.update { it.copy(submitting = false) }
                    _events.send(PlaylistDetailEvent.Message(result.failure.userMessage))
                }
            }
        }
    }

    /** 从歌单移除单曲（用户要求：能去掉某个特定分P/单曲） */
    fun removeSong(song: Song) {
        _lastMove.value = null
        viewModelScope.launch {
            repository.removeSong(song.id)
        }
    }

    /** 用歌单里某首歌的视频封面作为歌单封面（对齐桌面端的「从歌单视频选封面」） */
    fun setCoverFromSong(song: Song) {
        viewModelScope.launch {
            val cover = song.coverUrl
            if (cover.isNullOrBlank()) {
                _events.send(PlaylistDetailEvent.Message("这首歌没有封面，换一首试试"))
            } else {
                _lastMove.value = null
                repository.updatePlaylistCover(playlistId, cover)
            }
        }
    }

    /** 恢复默认封面 */
    fun clearCover() {
        _lastMove.value = null
        viewModelScope.launch {
            repository.updatePlaylistCover(playlistId, null)
        }
    }

    fun renamePlaylist(rawTitle: String) {
        val title = PlaylistNaming.normalize(rawTitle)
        viewModelScope.launch {
            if (title == null) {
                _events.send(PlaylistDetailEvent.Message("歌单名不能为空"))
                return@launch
            }
            val current = repository.getPlaylist(playlistId)
            if (current == null) {
                _events.send(PlaylistDetailEvent.Message("歌单不存在或已被删除"))
                return@launch
            }
            if (PlaylistNaming.normalize(current.title) == title) {
                _events.send(PlaylistDetailEvent.Message("歌单名没有变化"))
                return@launch
            }
            val resolved = duplicateNameResolver.resolveTitleForWrite(
                desiredTitle = title,
                findConflict = { repository.findNameConflict(it, exceptId = playlistId) },
                overwrite = { repository.deleteByTitle(it.existingTitle) },
            ) ?: return@launch
            _lastMove.value = null
            repository.renamePlaylist(playlistId, resolved.title)
        }
    }

    fun deletePlaylist() {
        _lastMove.value = null
        viewModelScope.launch {
            repository.deletePlaylist(playlistId)
            _events.send(PlaylistDetailEvent.PlaylistDeleted)
        }
    }
}
