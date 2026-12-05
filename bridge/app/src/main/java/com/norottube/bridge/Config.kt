package com.norottube.bridge

import android.content.Context

/** What the parent chose in Bridge Setup. */
class Config(ctx: Context) {
    private val p = ctx.applicationContext.getSharedPreferences("bridge", Context.MODE_PRIVATE)

    private fun read(key: String): MutableSet<String> = HashSet(p.getStringSet(key, emptySet()) ?: emptySet())
    private fun write(key: String, v: Set<String>) = p.edit().putStringSet(key, v).apply()

    fun redirects(): Set<String> = read("redirects")
    fun keys(): Set<String> = read("keys")
    fun addRedirect(pkg: String) = write("redirects", read("redirects").also { it.add(pkg) })
    fun removeRedirect(pkg: String) = write("redirects", read("redirects").also { it.remove(pkg) })
    fun addKey(id: String) = write("keys", read("keys").also { it.add(id) })
    fun removeKey(id: String) = write("keys", read("keys").also { it.remove(id) })
}
