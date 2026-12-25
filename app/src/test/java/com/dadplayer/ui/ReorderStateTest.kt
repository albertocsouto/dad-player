package com.dadplayer.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReorderStateTest {
    private var saved: List<Long>? = null
    private val order: ReorderState = ReorderState(listOf(1, 2, 3), ::rows) { saved = it }

    private fun rows(): List<VisibleRow> = order.ids.mapIndexed { position, id -> VisibleRow(id, top = position * HEIGHT, HEIGHT) }

    @Test fun swapsWhenTheMiddleOfTheRowIsOverAnother() {
        order.start(1)
        order.moveBy(49f)
        assertEquals(listOf(1L, 2L, 3L), order.ids)
        order.moveBy(2f)
        assertEquals(listOf(2L, 1L, 3L), order.ids)
        assertEquals("stays under the finger", 51f - HEIGHT, order.offset, 0f)
    }

    @Test fun movesSeveralPlacesInBothDirections() {
        order.start(1)
        order.moveBy(100f)
        order.moveBy(100f)
        assertEquals(listOf(2L, 3L, 1L), order.ids)
        order.moveBy(-200f)
        assertEquals(listOf(1L, 2L, 3L), order.ids)
    }

    @Test fun savesTheOrderWhenTheDragEnds() {
        order.start(3)
        order.moveBy(-60f)
        assertNull(saved)
        order.settle()
        assertEquals(listOf(1L, 3L, 2L), saved)
        assertNull(order.dragged)
    }

    private companion object {
        const val HEIGHT = 100
    }
}
