package com.bilimusic.app.ui.playlist

import androidx.compose.ui.geometry.Rect
import com.bilimusic.app.domain.model.Song
import kotlin.math.abs

/**
 * 拖动期间只改显示顺序，不写数据库：把 [draggingId] 移到 [targetIndex]。
 * 返回原列表对象表示无需变化，调用方可用它避免无意义 recomposition。
 */
internal fun previewDragSongs(
    songs: List<Song>,
    draggingId: Long?,
    targetIndex: Int,
): List<Song> {
    if (draggingId == null) return songs
    val from = songs.indexOfFirst { it.id == draggingId }
    if (from < 0 || songs.size <= 1) return songs
    val to = targetIndex.coerceIn(0, songs.lastIndex)
    if (to == from) return songs
    val out = songs.toMutableList()
    val moved = out.removeAt(from)
    out.add(to, moved)
    return out
}

/** 拖完、数据库 Flow 还没回来的短窗口里，用待确认的 id 顺序继续显示，避免行跳回原位。 */
internal fun orderSongsByPendingIds(songs: List<Song>, pendingIds: List<Long>?): List<Song> {
    if (pendingIds == null || pendingIds.size != songs.size) return songs
    val byId = songs.associateBy { it.id }
    if (byId.size != songs.size) return songs
    val ordered = pendingIds.mapNotNull { byId[it] }
    return if (ordered.size == songs.size) ordered else songs
}

/**
 * 当前显示顺序（preview）下，拖动指针中心 [pointerCenterY] 指向的落点。
 *
 * 落在自己被拖行当前的槽位里就保持不动；落在别的行矩形里用那一行的索引；
 * 两行之间或列表外的空隙取最近的可见行，保证自动滚动时落点连续。
 */
internal fun dragTargetIndexFor(
    displaySongs: List<Song>,
    draggingId: Long,
    pointerCenterY: Float,
    itemBounds: Map<Long, Rect>,
    currentIndex: Int,
): Int {
    if (displaySongs.size <= 1) return currentIndex.coerceAtLeast(0)
    val own = itemBounds[draggingId]
    if (own != null && pointerCenterY >= own.top && pointerCenterY <= own.bottom) {
        return currentIndex
    }
    for ((index, song) in displaySongs.withIndex()) {
        if (song.id == draggingId) continue
        val rect = itemBounds[song.id] ?: continue
        if (pointerCenterY >= rect.top && pointerCenterY <= rect.bottom) return index
    }
    var nearestIndex = currentIndex
    var nearestDistance = Float.MAX_VALUE
    for ((index, song) in displaySongs.withIndex()) {
        if (song.id == draggingId) continue
        val rect = itemBounds[song.id] ?: continue
        val distance = abs(rect.center.y - pointerCenterY)
        if (distance < nearestDistance) {
            nearestDistance = distance
            nearestIndex = index
        }
    }
    return nearestIndex
}

/** 歌单内搜索：标题 / UP 主子串匹配，去首尾空格，英文忽略大小写；空查询返回原列表对象。 */
internal fun filterSongsByQuery(songs: List<Song>, query: String): List<Song> {
    val needle = query.trim()
    if (needle.isEmpty()) return songs
    return songs.filter { song ->
        song.title.contains(needle, ignoreCase = true) || song.upperName.contains(needle, ignoreCase = true)
    }
}

/**
 * 搜索过滤后的拖动：[visibleTargetIndex] 是松手后曲目在可见列表中的最终下标。
 * 返回 ViewModel.moveSong 需要的完整歌单下标；找不到、原位或没变化返回 null。
 * 可见列表最后一位没有后继锚点时，插到上一个可见项之后，不能跑到整张歌单末尾。
 */
internal fun fullMoveIndexForFilteredDrag(
    allSongs: List<Song>,
    visibleSongs: List<Song>,
    draggingId: Long,
    visibleTargetIndex: Int,
): Int? {
    val from = allSongs.indexOfFirst { it.id == draggingId }
    val fromVisible = visibleSongs.indexOfFirst { it.id == draggingId }
    if (from < 0 || fromVisible < 0) return null
    val target = visibleTargetIndex.coerceIn(0, visibleSongs.lastIndex)
    if (target == fromVisible) return null
    val preview = previewDragSongs(visibleSongs, draggingId, target)
    val anchorAfter = preview.getOrNull(target + 1)?.id
    val anchorBefore = preview.getOrNull(target - 1)?.id
    val without = allSongs.toMutableList().apply { removeAt(from) }
    val insertAt = when {
        anchorAfter != null -> without.indexOfFirst { it.id == anchorAfter }
        anchorBefore != null -> without.indexOfFirst { it.id == anchorBefore }.let { if (it < 0) -1 else it + 1 }
        else -> without.size
    }
    if (insertAt !in 0..without.size || insertAt == from) return null
    return insertAt
}
