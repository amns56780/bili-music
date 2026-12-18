package com.bilimusic.app.ui.playlist

import androidx.compose.ui.geometry.Rect
import com.bilimusic.app.domain.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SongDragMathTest {
    private fun song(id: Long) = Song(
        id = id, bvid = "bv$id", cid = id, title = "歌 $id", upperName = "UP",
        coverUrl = null, durationMs = 1000L, playlistId = 1L, audioQualityId = null,
        isInvalid = false, addedAt = 0L, sortOrder = id.toInt(),
    )
    private val songs = listOf(song(1), song(2), song(3), song(4))
    private fun ids(list: List<Song>) = list.map { it.id }

    @Test fun 拖动预览把目标移到新位置且不改原列表() {
        assertEquals(listOf(1L, 4L, 2L, 3L), ids(previewDragSongs(songs, draggingId = 4L, targetIndex = 1)))
        assertEquals(listOf(1L, 2L, 3L, 4L), ids(songs))
    }

    @Test fun 同位置或找不到歌返回原列表对象() {
        assertSame(songs, previewDragSongs(songs, draggingId = null, targetIndex = 1))
        assertSame(songs, previewDragSongs(songs, draggingId = 2L, targetIndex = 1))
        assertSame(songs, previewDragSongs(songs, draggingId = 99L, targetIndex = 0))
    }

    @Test fun 越界目标被夹到首尾() {
        assertEquals(listOf(2L, 3L, 4L, 1L), ids(previewDragSongs(songs, draggingId = 1L, targetIndex = 99)))
        assertEquals(listOf(4L, 1L, 2L, 3L), ids(previewDragSongs(songs, draggingId = 4L, targetIndex = -5)))
    }

    @Test fun 等待数据库确认时按待定顺序显示() {
        assertEquals(listOf(3L, 1L, 4L, 2L), ids(orderSongsByPendingIds(songs, listOf(3L, 1L, 4L, 2L))))
        assertSame(songs, orderSongsByPendingIds(songs, null))
        assertSame(songs, orderSongsByPendingIds(songs, listOf(1L, 2L)))
        assertSame(songs, orderSongsByPendingIds(songs, listOf(1L, 2L, 3L, 99L)))
    }

    @Test fun 指针落在别的行就落到那一行() {
        val bounds = mapOf(
            1L to Rect(0f, 0f, 100f, 100f),
            2L to Rect(0f, 100f, 100f, 200f),
            3L to Rect(0f, 200f, 100f, 300f),
            4L to Rect(0f, 300f, 100f, 400f),
        )
        assertEquals(0, dragTargetIndexFor(songs, 2L, 50f, bounds, currentIndex = 1))
        assertEquals(2, dragTargetIndexFor(songs, 2L, 250f, bounds, currentIndex = 1))
        // 还在自己的槽位里，不动
        assertEquals(1, dragTargetIndexFor(songs, 2L, 150f, bounds, currentIndex = 1))
    }

    @Test fun 列表外空隙取最近可见行() {
        val bounds = mapOf(
            1L to Rect(0f, 0f, 100f, 100f),
            2L to Rect(0f, 100f, 100f, 200f),
            3L to Rect(0f, 200f, 100f, 300f),
            4L to Rect(0f, 300f, 100f, 400f),
        )
        assertEquals(3, dragTargetIndexFor(songs, 1L, 1000f, bounds, currentIndex = 0))
        assertEquals(0, dragTargetIndexFor(songs, 4L, -50f, bounds, currentIndex = 3))
    }

    @Test fun 只有一首不能拖() {
        val one = listOf(song(1))
        assertEquals(0, dragTargetIndexFor(one, 1L, 50f, emptyMap(), currentIndex = 0))
        assertSame(one, previewDragSongs(one, 1L, 0))
        assertTrue(ids(one) == listOf(1L))
    }

    @Test fun 歌单内搜索匹配标题或UP主且忽略英文大小写() {
        val list = listOf(
            song(1).copy(title = "Hello World", upperName = "Alice"),
            song(2).copy(title = "稻香", upperName = "周杰伦"),
            song(3).copy(title = "夜曲", upperName = "周杰伦"),
        )
        assertEquals(listOf(1L), ids(filterSongsByQuery(list, "hello")))
        assertEquals(listOf(2L, 3L), ids(filterSongsByQuery(list, "周杰伦")))
        assertEquals(listOf(1L), ids(filterSongsByQuery(list, " ALICE ")))
        assertSame(list, filterSongsByQuery(list, "   "))
        assertTrue(filterSongsByQuery(list, "不存在").isEmpty())
    }

    @Test fun 过滤后拖动映射回完整歌单的目标位置() {
        val all = listOf(song(1), song(2), song(3), song(4))
        val visible = listOf(all[0], all[2])  // 1、3
        val to2 = fullMoveIndexForFilteredDrag(all, visible, 1L, 1)
        assertEquals(2, to2)
        assertEquals(listOf(2L, 3L, 1L, 4L), ids(previewDragSongs(all, 1L, to2!!)))
        val to0 = fullMoveIndexForFilteredDrag(all, visible, 3L, 0)
        assertEquals(0, to0)
        assertEquals(listOf(3L, 1L, 2L, 4L), ids(previewDragSongs(all, 3L, to0!!)))
        // 拖到过滤结果末尾：落到上一个可见项之后，不能越过隐藏的 4 到全表最末
        val visible23 = listOf(all[1], all[2])
        val toEnd = fullMoveIndexForFilteredDrag(all, visible23, 2L, 1)
        assertEquals(2, toEnd)
        assertEquals(listOf(1L, 3L, 2L, 4L), ids(previewDragSongs(all, 2L, toEnd!!)))
        // 原位/原位之后 = 无变化
        assertEquals(null, fullMoveIndexForFilteredDrag(all, visible, 1L, 0))
    }
}
