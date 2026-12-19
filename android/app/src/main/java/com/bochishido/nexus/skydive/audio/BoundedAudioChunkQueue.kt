package com.bochishido.nexus.skydive.audio

import java.util.ArrayDeque

/**
 * Small FIFO buffer for completed audio work.
 *
 * It never grows beyond [capacity]. Callers retain ownership of rejected values
 * and should release or zero sensitive payloads themselves.
 */
class BoundedAudioChunkQueue<T : Any>(private val capacity: Int) {
    private val lock = Any()
    private val items = ArrayDeque<T>()

    init {
        require(capacity > 0) { "QUEUE_CAPACITY_MUST_BE_POSITIVE" }
    }

    val size: Int
        get() = synchronized(lock) { items.size }

    fun offer(item: T): Boolean = synchronized(lock) {
        if (items.size >= capacity) {
            false
        } else {
            items.addLast(item)
            true
        }
    }

    fun poll(): T? = synchronized(lock) {
        if (items.isEmpty()) null else items.removeFirst()
    }

    /** Removes and returns all pending entries in FIFO order. */
    fun drain(): List<T> = synchronized(lock) {
        buildList(items.size) {
            while (items.isNotEmpty()) add(items.removeFirst())
        }
    }
}
