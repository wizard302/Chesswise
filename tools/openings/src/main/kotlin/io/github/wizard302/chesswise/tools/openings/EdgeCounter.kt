package io.github.wizard302.chesswise.tools.openings

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File

/**
 * Counts games per (position, move) in bounded memory with lossy counting (Manku and Motwani,
 * "Approximate frequency counts over data streams", 2002): every [bucketWidth] additions, edges
 * seen too rarely to matter are dropped. An edge's count is then low by at most the number of
 * buckets so far, which is far below the thresholds the assets use.
 */
class EdgeCounter(capacityBits: Int = 26, private val bucketWidth: Long = 20_000_000) {
    private var capacity = 1 shl capacityBits
    private var keys = LongArray(capacity)
    private var results = IntArray(capacity * 3)
    private var deltas = IntArray(capacity)
    private var used = 0
    private var added = 0L
    private var bucket = 1

    val size: Int get() = used

    /** Upper bound of how much any count may be missing. */
    val maxUndercount: Int get() = bucket - 1

    /** Records one game that played the edge [key]; [result] is 0 white wins, 1 draw, 2 black wins. */
    fun add(key: Long, result: Int) {
        val k = if (key == 0L) 1L else key
        var slot = slotOf(k)
        while (true) {
            val existing = keys[slot]
            if (existing == k) {
                results[slot * 3 + result]++
                break
            }
            if (existing == 0L) {
                keys[slot] = k
                results[slot * 3 + result] = 1
                deltas[slot] = bucket - 1
                used++
                break
            }
            slot = (slot + 1) and (capacity - 1)
        }
        added++
        if (added % bucketWidth == 0L) {
            prune()
            bucket++
        } else if (used > capacity / 10 * 7) {
            // Out of room before the bucket ended: close it early. Still a valid bound, as
            // the bound only depends on how many buckets have been closed.
            prune()
            bucket++
        }
    }

    /** Games of [key] as white wins, draws, black wins; null if not kept. */
    fun get(key: Long): IntArray? {
        val k = if (key == 0L) 1L else key
        var slot = slotOf(k)
        while (true) {
            val existing = keys[slot]
            if (existing == k) return intArrayOf(results[slot * 3], results[slot * 3 + 1], results[slot * 3 + 2])
            if (existing == 0L) return null
            slot = (slot + 1) and (capacity - 1)
        }
    }

    private fun prune() {
        val oldKeys = keys
        val oldResults = results
        val oldDeltas = deltas
        keys = LongArray(capacity)
        results = IntArray(capacity * 3)
        deltas = IntArray(capacity)
        used = 0
        for (slot in oldKeys.indices) {
            val k = oldKeys[slot]
            if (k == 0L) continue
            val total = oldResults[slot * 3] + oldResults[slot * 3 + 1] + oldResults[slot * 3 + 2]
            if (total + oldDeltas[slot] <= bucket) continue
            insert(k, oldResults[slot * 3], oldResults[slot * 3 + 1], oldResults[slot * 3 + 2], oldDeltas[slot])
        }
        System.err.println("  pruned to ${"%,d".format(used)} edges after ${"%,d".format(added)} moves")
    }

    private fun insert(k: Long, white: Int, draws: Int, black: Int, delta: Int) {
        var slot = slotOf(k)
        while (keys[slot] != 0L) slot = (slot + 1) and (capacity - 1)
        keys[slot] = k
        results[slot * 3] = white
        results[slot * 3 + 1] = draws
        results[slot * 3 + 2] = black
        deltas[slot] = delta
        used++
    }

    private fun slotOf(k: Long): Int = (mix(k) ushr (64 - Integer.numberOfTrailingZeros(capacity))).toInt()

    /** Saves edges with at least [minGames] games, to choose thresholds later without reading the games again. */
    fun save(file: File, minGames: Int, games: Long) {
        DataOutputStream(file.outputStream().buffered(1 shl 20)).use { out ->
            out.writeLong(games)
            var kept = 0
            for (slot in keys.indices) {
                if (keys[slot] != 0L && results[slot * 3] + results[slot * 3 + 1] + results[slot * 3 + 2] >= minGames) kept++
            }
            out.writeInt(kept)
            for (slot in keys.indices) {
                val k = keys[slot]
                if (k == 0L || results[slot * 3] + results[slot * 3 + 1] + results[slot * 3 + 2] < minGames) continue
                out.writeLong(k)
                out.writeInt(results[slot * 3])
                out.writeInt(results[slot * 3 + 1])
                out.writeInt(results[slot * 3 + 2])
            }
        }
    }

    companion object {
        fun edgeKey(positionHash: Long, moveCode: Int): Long = mix(positionHash xor (moveCode.toLong() * -0x61c8864680b583ebL))

        /** Loads what [save] wrote, into a plain map. Returns the games counted and the edges. */
        fun load(file: File): Pair<Long, HashMap<Long, IntArray>> {
            DataInputStream(file.inputStream().buffered(1 shl 20)).use { input ->
                val games = input.readLong()
                val count = input.readInt()
                val map = HashMap<Long, IntArray>(count * 2)
                repeat(count) {
                    map[input.readLong()] = intArrayOf(input.readInt(), input.readInt(), input.readInt())
                }
                return games to map
            }
        }

        /** MurmurHash3's 64-bit finaliser. */
        private fun mix(value: Long): Long {
            var h = value
            h = h xor (h ushr 33)
            h *= -0xae502812aa7333L
            h = h xor (h ushr 33)
            h *= -0x3b314601e57a13adL
            h = h xor (h ushr 33)
            return h
        }
    }
}
