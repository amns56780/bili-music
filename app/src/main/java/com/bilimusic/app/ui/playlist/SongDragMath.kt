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
