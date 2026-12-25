package com.dadplayer.ui

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Where a row of a list is on screen. */
data class VisibleRow(val id: Long, val top: Int, val height: Int)

/**
 * The order of a list while the user drags one of its rows.
 *
 * @param visibleRows the rows on screen now.
 * @param onSettled receives the new order when the drag ends.
 */
@Stable
class ReorderState(initial: List<Long>, private val visibleRows: () -> List<VisibleRow>, private val onSettled: (List<Long>) -> Unit) {
    private val order = mutableStateListOf<Long>().apply { addAll(initial) }
    val ids: List<Long> get() = order

    var dragged by mutableStateOf<Long?>(null)
        private set

    /** How far the dragged row is from its place in the list. */
    var offset by mutableFloatStateOf(0f)
        private set

    fun start(id: Long) {
        dragged = id
        offset = 0f
    }

    /** Moves the dragged row, and swaps places when its middle is over another one. */
    fun moveBy(amount: Float) {
        offset += amount
        val rows = visibleRows()
        val row = rows.firstOrNull { it.id == dragged } ?: return
        val middle = row.top + offset + row.height / 2f
        val target = rows.firstOrNull { it.id != row.id && middle >= it.top && middle < it.top + it.height } ?: return
        order.add(order.indexOf(target.id), order.removeAt(order.indexOf(row.id)))
        offset += row.top - target.top
    }

    fun settle() {
        dragged = null
        offset = 0f
        onSettled(order.toList())
    }
}
