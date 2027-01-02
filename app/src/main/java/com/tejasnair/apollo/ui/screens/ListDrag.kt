package com.tejasnair.apollo.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Dragging rows of a list into a new order. The list shows [draft] while there is one. Rows are taken to be
 * the same size as the one being dragged, unless [spaceOf] says how much space each takes up. It returns
 * null for one that isn't on the screen.
 */
internal class ListDrag<T>(
    private val spaceOf: ((key: Any) -> Float?)? = null,
    private val keyOf: (T) -> Any
) : RowMover {

    var draft by mutableStateOf<List<T>?>(null)
        private set

    private var draggedKey: Any? = null
    private var original: List<T> = emptyList()

    fun start(items: List<T>, item: T) {
        original = items
        draft = items
        draggedKey = keyOf(item)
    }

    /** Shows a new order without a drag, until it is saved. */
    fun show(items: List<T>) {
        if (draggedKey == null) draft = items
    }

    override fun canMove(isDown: Boolean): Boolean {
        val items = draft ?: return false
        val index = items.indexOfFirst { keyOf(it) == draggedKey }
        return if (isDown) index in 0 until items.lastIndex else index > 0
    }

    override fun moveOver(offset: Float, rowHeight: Int): Boolean {
        val items = draft ?: return false
        val index = items.indexOfFirst { keyOf(it) == draggedKey }
        if (index == -1) return false
        val place = if (spaceOf == null) dragStep(index, offset, rowHeight.toFloat(), items.lastIndex).first
        else placeOver(index, offset, items.lastIndex) { spaceOf(keyOf(items[it])) }
        if (place == index) return false
        draft = items.toMutableList().apply { add(place, removeAt(index)) }
        return true
    }

    /**
     * Lets go of the row. Returns the new order to save, or null if nothing moved. The draft stays
     * until [clear], so the row doesn't jump back while the new order is being saved.
     */
    fun end(): List<T>? {
        draggedKey = null
        if (draft?.map(keyOf) == original.map(keyOf)) draft = null
        return draft
    }

    fun clear() {
        if (draggedKey == null) draft = null
    }
}

/**
 * The place of a dragged row that is [offset] from the place at [index], when rows take up different amounts
 * of space. It passes a neighbour once it is more than halfway over that one, so it doesn't pass straight
 * back again when it is much smaller. It stops at a neighbour that isn't on the screen.
 */
internal fun placeOver(index: Int, offset: Float, lastIndex: Int, spaceAt: (Int) -> Float?): Int {
    var place = index
    var remaining = offset
    while (remaining > 0 && place < lastIndex) {
        val next = spaceAt(place + 1) ?: break
        if (remaining <= next / 2) break
        remaining -= next
        place++
    }
    if (place > index) return place
    while (remaining < 0 && place > 0) {
        val next = spaceAt(place - 1) ?: break
        if (-remaining <= next / 2) break
        remaining += next
        place--
    }
    return place
}

/**
 * Moves a dragged row past its neighbours once it is more than halfway over them.
 * Returns the row's new place in the list, and how far it still sits from that place.
 */
internal fun dragStep(index: Int, offset: Float, rowHeight: Float, lastIndex: Int): Pair<Int, Float> {
    if (rowHeight <= 0f) return index to offset
    var place = index
    var remaining = offset
    while (remaining > rowHeight / 2 && place < lastIndex) {
        place++
        remaining -= rowHeight
    }
    while (remaining < -rowHeight / 2 && place > 0) {
        place--
        remaining += rowHeight
    }
    return place to remaining
}
