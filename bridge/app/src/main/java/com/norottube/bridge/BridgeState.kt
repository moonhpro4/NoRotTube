package com.norottube.bridge

import android.os.SystemClock

/** Live information shared between the accessibility service and the Setup screen (same process). */
object BridgeState {
    data class Key(val code: Int, val scan: Int)
    data class Win(val pkg: String, val cls: String)

    private val lock = Any()
    private val keys = ArrayList<Key>()
    private val wins = ArrayList<Win>()

    @Volatile var serviceConnected = false
    @Volatile var learnUntil = 0L
    @Volatile var learnedText = ""
    @Volatile var version = 0

    fun isLearning() = SystemClock.elapsedRealtime() < learnUntil
    fun startLearning(ms: Long) { learnedText = ""; learnUntil = SystemClock.elapsedRealtime() + ms; version++ }
    fun learnLeftMs() = maxOf(0L, learnUntil - SystemClock.elapsedRealtime())

    fun addKey(k: Key) = synchronized(lock) {
        keys.remove(k); keys.add(0, k)
        while (keys.size > 8) keys.removeAt(keys.size - 1)
        version++
    }

    fun addWin(w: Win) = synchronized(lock) {
        wins.removeAll { it.pkg == w.pkg }; wins.add(0, w)
        while (wins.size > 8) wins.removeAt(wins.size - 1)
        version++
    }

    fun recentKeys(): List<Key> = synchronized(lock) { ArrayList(keys) }
    fun recentWins(): List<Win> = synchronized(lock) { ArrayList(wins) }
}
