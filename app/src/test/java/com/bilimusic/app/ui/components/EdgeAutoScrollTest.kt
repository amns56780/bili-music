package com.bilimusic.app.ui.components

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EdgeAutoScrollTest {
    private val viewport = Rect(left = 0f, top = 100f, right = 400f, bottom = 1100f)

    @Test fun 不在热区不滚动() {
        assertEquals(0f, edgeAutoScrollVelocity(500f, viewport, 120f, 700f), 0.0001f)
    }

    @Test fun 下方热区速度为正且随距离递减() {
        val atEdge = edgeAutoScrollVelocity(1100f, viewport, 120f, 700f)
        val atMiddle = edgeAutoScrollVelocity(1040f, viewport, 120f, 700f)
        val atEntry = edgeAutoScrollVelocity(981f, viewport, 120f, 700f)
        assertTrue(atEdge > 0f)
        assertEquals(700f, atEdge, 0.0001f)
        assertEquals(175f, atMiddle, 0.0001f)
        assertTrue(atEntry > 0f && atEntry < atMiddle)
    }

    @Test fun 上方热区速度为负() {
        val v = edgeAutoScrollVelocity(160f, viewport, 120f, 700f)
        assertEquals(-175f, v, 0.0001f)
        assertEquals(-700f, edgeAutoScrollVelocity(100f, viewport, 120f, 700f), 0.0001f)
    }

    @Test fun 离开视口就停() {
        assertEquals(0f, edgeAutoScrollVelocity(80f, viewport, 120f, 700f), 0.0001f)
        assertEquals(0f, edgeAutoScrollVelocity(1200f, viewport, 120f, 700f), 0.0001f)
        assertEquals(0f, edgeAutoScrollVelocity(500f, Rect.Zero, 120f, 700f), 0.0001f)
    }

    @Test fun 距离越近速度越大() {
        val nearEdge = edgeAutoScrollSpeedPxPerSec(10f, 120f, 700f)
        val farther = edgeAutoScrollSpeedPxPerSec(60f, 120f, 700f)
        assertTrue(nearEdge > farther)
        assertEquals(0f, edgeAutoScrollSpeedPxPerSec(120f, 120f, 700f), 0.0001f)
    }
}
