package com.reis.neon

import android.content.Context

object Prefs {
    private fun sp(c: Context) = c.getSharedPreferences("neon", Context.MODE_PRIVATE)

    fun accent(c: Context) = sp(c).getInt("accent", Neon.ACCENTS[0])
    fun setAccent(c: Context, v: Int) = sp(c).edit().putInt("accent", v).apply()

    fun dock(c: Context): MutableList<String> =
        (sp(c).getString("dock", "") ?: "").split("|").filter { it.isNotBlank() }.toMutableList()
    fun setDock(c: Context, l: List<String>) = sp(c).edit().putString("dock", l.joinToString("|")).apply()

    fun edgeEnabled(c: Context) = sp(c).getBoolean("edge", false)
    fun setEdgeEnabled(c: Context, v: Boolean) = sp(c).edit().putBoolean("edge", v).apply()

    fun handleY(c: Context) = sp(c).getInt("handleY", 0)
    fun setHandleY(c: Context, v: Int) = sp(c).edit().putInt("handleY", v).apply()
}
