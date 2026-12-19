package com.moneytracker.app.data

import android.content.Context
import java.time.LocalDate
import java.time.ZoneId

/** Your pay month: from payday to the day before the next payday. */
data class PayMonth(val start: LocalDate, val end: LocalDate) {
    val startMs: Long get() = start.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val endMs: Long get() = end.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    fun contains(ms: Long) = ms in startMs until endMs
}

object Settings {
    private fun prefs(c: Context) = c.getSharedPreferences("settings", Context.MODE_PRIVATE)
    /** Day of the month your salary usually arrives (0 = not set yet). */
    fun payday(c: Context): Int = prefs(c).getInt("payday", 0)
    fun setPayday(c: Context, day: Int) = prefs(c).edit().putInt("payday", day.coerceIn(1, 31)).apply()

    private fun bool(c: Context, key: String, def: Boolean) = prefs(c).getBoolean(key, def)
    private fun setBool(c: Context, key: String, v: Boolean) = prefs(c).edit().putBoolean(key, v).apply()

    /** First-run setup finished (accounts and categories chosen). */
    fun setupDone(c: Context) = bool(c, "setupDone", false)
    fun setSetupDone(c: Context, v: Boolean) = setBool(c, "setupDone", v)

    /** Currency shown next to amounts, e.g. "EGP", "USD", "€". */
    fun currency(c: Context): String = prefs(c).getString("currency", "EGP") ?: "EGP"
    fun setCurrency(c: Context, v: String) {
        prefs(c).edit().putString("currency", v.trim().ifBlank { "EGP" }).apply()
        com.moneytracker.app.ui.Currency.symbol = currency(c)
    }

    /** Voice typing language: "ar-EG", "en-US", or "" for the phone's own language. */
    fun voiceLanguage(c: Context): String = prefs(c).getString("voiceLang", "") ?: ""
    fun setVoiceLanguage(c: Context, v: String) = prefs(c).edit().putString("voiceLang", v).apply()

    fun smsEnabled(c: Context) = bool(c, "smsOn", true)
    fun setSmsEnabled(c: Context, v: Boolean) = setBool(c, "smsOn", v)

    fun voiceEnabled(c: Context) = bool(c, "voiceOn", true)
    fun setVoiceEnabled(c: Context, v: Boolean) = setBool(c, "voiceOn", v)

    fun budgetsEnabled(c: Context) = bool(c, "budgetsOn", true)
    fun setBudgetsEnabled(c: Context, v: Boolean) = setBool(c, "budgetsOn", v)

    /** Warn when an account's balance differs from the bank's last SMS. */
    fun balanceCheck(c: Context) = bool(c, "balanceCheck", true)
    fun setBalanceCheck(c: Context, v: Boolean) = setBool(c, "balanceCheck", v)

    /** Ask before saving when two entries look like the same purchase. */
    fun duplicateCheck(c: Context) = bool(c, "dupCheck", true)
    fun setDuplicateCheck(c: Context, v: Boolean) = setBool(c, "dupCheck", v)
}

object BudgetMath {
    private fun dayIn(y: Int, m: Int, day: Int): LocalDate {
        val first = LocalDate.of(y, m, 1)
        return first.withDayOfMonth(day.coerceAtMost(first.lengthOfMonth()))
    }

    fun payMonth(payday: Int, today: LocalDate = LocalDate.now()): PayMonth {
        val d = if (payday in 1..31) payday else 1
        val thisMonth = dayIn(today.year, today.monthValue, d)
        val start = if (!today.isBefore(thisMonth)) thisMonth else {
            val prev = today.minusMonths(1); dayIn(prev.year, prev.monthValue, d)
        }
        val next = start.plusMonths(1).let { dayIn(it.year, it.monthValue, d) }
        return PayMonth(start, next.minusDays(1))
    }

    /**
     * Which budget a spending counts against: the one you picked, else the first budget with its category.
     * [parents] maps a subcategory id to its main category, so a subcategory counts under its parent's budget.
     */
    fun budgetFor(t: Txn, budgets: List<Budget>, parents: Map<Long, Long> = emptyMap()): Budget? {
        if (t.kind != TxnKind.EXPENSE) return null
        t.budgetId?.let { id -> return budgets.firstOrNull { it.id == id } }
        val c = t.categoryId ?: return null
        return budgets.firstOrNull { c in it.categories() }
            ?: parents[c]?.let { p -> budgets.firstOrNull { p in it.categories() } }
    }

    /** Subcategory id -> main category id. */
    fun parentsOf(cats: List<Category>): Map<Long, Long> =
        cats.mapNotNull { c -> c.parentId?.let { c.id to it } }.toMap()

    /** Spent per budget id in this pay month. */
    fun spent(budgets: List<Budget>, txns: List<Txn>, month: PayMonth, parents: Map<Long, Long> = emptyMap()): Map<Long, Long> {
        val m = mutableMapOf<Long, Long>()
        for (t in txns) {
            if (!month.contains(t.time)) continue
            val b = budgetFor(t, budgets, parents) ?: continue
            m[b.id] = (m[b.id] ?: 0) + t.amount
        }
        return m
    }

    fun income(txns: List<Txn>, month: PayMonth): Long =
        txns.filter { it.kind == TxnKind.INCOME && month.contains(it.time) }.sumOf { it.amount }

    /** Warning text if adding this spending crosses 80% or 100% of its budget, else null. */
    fun warning(newTxn: Txn, oldTxn: Txn?, budgets: List<Budget>, txns: List<Txn>, month: PayMonth, parents: Map<Long, Long> = emptyMap()): String? {
        val b = budgetFor(newTxn, budgets, parents) ?: return null
        if (!month.contains(newTxn.time) || b.amount <= 0) return null
        val others = txns.filter { it.id != newTxn.id && (oldTxn == null || it.id != oldTxn.id) }
        val before = spent(listOf(b), others, month, parents)[b.id] ?: 0L
        val after = before + newTxn.amount
        val pct = after * 100 / b.amount
        return when {
            after > b.amount -> "${b.name} goes over budget by ${com.moneytracker.app.ui.egp(after - b.amount)} (${pct}%)."
            pct >= 80 && before * 100 / b.amount < 80 -> "${b.name} reaches ${pct}% of its budget."
            else -> null
        }
    }
}
