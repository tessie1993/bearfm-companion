/*
 * Pattern session: a bounded undo/redo history and the phone-style pattern
 * slots behind the Groovebox. Pure Kotlin so the session logic is
 * unit-tested without a device.
 */
package com.thefirmwarehub.fm1.domain.session

/**
 * A bounded undo/redo history around one current state.
 *
 * [push] keeps the state being left behind on the undo stack, so [undo]
 * walks back through the kept states and [redo] walks forward again.
 * States older than [limit] are dropped from the undo stack.
 */
class History<T>(private val limit: Int = 32) {
    private val undoStack = ArrayDeque<T>()
    private val redoStack = ArrayDeque<T>()
    private var currentState: T? = null

    /** The state most recently pushed or reset, or null before the first one. */
    val current: T? get() = currentState

    /** Whether [undo] has a state to return to. */
    val canUndo: Boolean get() = undoStack.isNotEmpty()

    /** Whether [redo] has a state to return to. */
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    /** Clears both stacks and makes [state] the current state. */
    fun reset(state: T) {
        undoStack.clear()
        redoStack.clear()
        currentState = state
    }

    /**
     * Makes [state] current and keeps the previous state for [undo].
     * Pending redo states are discarded and the undo stack is trimmed to
     * [limit] by dropping its oldest entries.
     */
    fun push(state: T) {
        currentState?.let { undoStack.addLast(it) }
        val cap = limit.coerceAtLeast(0)
        while (undoStack.size > cap) undoStack.removeFirst()
        redoStack.clear()
        currentState = state
    }

    /** Returns the previous state, or null when there is nothing to undo. */
    fun undo(): T? {
        val previous = undoStack.removeLastOrNull() ?: return null
        currentState?.let { redoStack.addLast(it) }
        currentState = previous
        return previous
    }

    /** Returns the state undone last, or null when there is nothing to redo. */
    fun redo(): T? {
        val next = redoStack.removeLastOrNull() ?: return null
        currentState?.let { undoStack.addLast(it) }
        currentState = next
        return next
    }
}

/** One named pattern: a list of tracks, each track a list of step flags. */
data class StepPattern(val name: String, val steps: List<List<Boolean>>) {

    /** Total number of active steps across every track. */
    fun hits(): Int = steps.sumOf { track -> track.count { it } }

    companion object {
        /** A silent pattern of [tracks] tracks with [steps] steps each. */
        fun empty(name: String, tracks: Int = 8, steps: Int = 16): StepPattern =
            StepPattern(
                name,
                List(tracks.coerceAtLeast(0)) { List(steps.coerceAtLeast(0)) { false } },
            )
    }
}

/**
 * The pattern slots of a session, labelled A, B, C... Saving fills the
 * first free slot; once all slots are full the next save replaces slot A.
 */
class PatternSlots(val capacity: Int = 4) {
    init {
        require(capacity > 0) { "capacity must be positive" }
    }

    private val stored: MutableList<StepPattern?> = MutableList(capacity) { null }

    /** Immutable snapshot of the slots, A first. */
    val slots: List<StepPattern?> get() = stored.toList()

    /**
     * Stores [pattern] in the first free slot, or replaces slot A when all
     * slots are full, and returns the index that was used.
     */
    fun save(pattern: StepPattern): Int {
        val free = stored.indexOfFirst { it == null }
        val index = if (free >= 0) free else 0
        stored[index] = pattern
        return index
    }

    /** The pattern in slot [index], or null when empty or out of range. */
    fun load(index: Int): StepPattern? = stored.getOrNull(index)

    /**
     * Copies slot [from] into slot [to]. Returns false when an index is out
     * of range or [from] is empty.
     */
    fun copy(from: Int, to: Int): Boolean {
        val pattern = stored.getOrNull(from) ?: return false
        if (to !in stored.indices) return false
        stored[to] = pattern
        return true
    }

    /** Empties slot [index]; out-of-range indices are ignored. */
    fun clear(index: Int) {
        if (index in stored.indices) stored[index] = null
    }

    /** UI labels for every slot, e.g. "A Kick" or "B · empty". */
    fun names(): List<String> = stored.mapIndexed { index, pattern ->
        "${label(index)} ${pattern?.name ?: "· empty"}"
    }

    private fun label(index: Int): String =
        if (index in 0..25) ('A' + index).toString() else "#${index + 1}"
}
