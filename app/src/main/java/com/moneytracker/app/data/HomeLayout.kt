package com.moneytracker.app.data

import android.content.Context

/** Order and size of the sections on Home. Saved on the phone. */
object HomeLayout {
    const val SPENT = "spent"
    const val BALANCES = "balances"
    const val CATEGORIES = "categories"
    const val RECENT = "recent"

    const val LARGE = "L"
    const val SMALL = "S"
    const val HIDDEN = "H"

    val NAMES = mapOf(
        SPENT to "Spent today",
        BALANCES to "Balances",
        CATEGORIES to "Top categories",
        RECENT to "Recent",
    )

    data class Section(val key: String, val size: String)

    private val DEFAULT = listOf(Section(SPENT, LARGE), Section(BALANCES, LARGE), Section(CATEGORIES, LARGE), Section(RECENT, LARGE))

    fun get(c: Context): List<Section> = decode(c.getSharedPreferences("settings", Context.MODE_PRIVATE).getString("home_layout", null))

    fun set(c: Context, sections: List<Section>) =
        c.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().putString("home_layout", encode(sections)).apply()

    fun encode(sections: List<Section>) = sections.joinToString(",") { "${it.key}:${it.size}" }

    /** Unknown keys are dropped; sections missing from the saved text are added at the end. */
    fun decode(text: String?): List<Section> {
        val saved = text.orEmpty().split(",").mapNotNull { part ->
            val bits = part.split(":")
            val key = bits.getOrNull(0)?.trim().orEmpty()
            val size = bits.getOrNull(1)?.trim().takeIf { it in setOf(LARGE, SMALL, HIDDEN) } ?: LARGE
            if (key in NAMES) Section(key, size) else null
        }.distinctBy { it.key }
        return saved + DEFAULT.filter { d -> saved.none { it.key == d.key } }
    }
}
