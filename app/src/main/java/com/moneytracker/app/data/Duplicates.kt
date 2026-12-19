package com.moneytracker.app.data

import kotlin.math.abs

/**
 * The same purchase can arrive twice: once said or typed by you, once by bank SMS.
 * When they look the same (same account, same amount, within 2 days) your entry goes to
 * "To check" and you choose: Merge (keep one) or Keep both. Until then both count.
 *
 * Txn.dupOf on your entry: > 0 = the bank entry it may duplicate (waiting for you),
 * < 0 = you chose "Keep both" for that bank entry (never asked again), null = nothing.
 */
object Duplicates {
    const val WINDOW = 2 * 24 * 60 * 60 * 1000L
    const val REASON = "Possible duplicate: a bank message shows the same spending. Merge them?"

    private fun isFee(t: Txn) = t.smsRef?.endsWith("#fee") == true

    /** Your entry and a bank entry that look like the same purchase. */
    fun matches(user: Txn, sms: Txn): Boolean =
        user.kind == TxnKind.EXPENSE && sms.kind == TxnKind.EXPENSE &&
            user.source != "SMS" && sms.source == "SMS" && !isFee(sms) &&
            user.accountId == sms.accountId && sms.amount > 0 &&
            (user.amount == sms.amount || user.amount == sms.smsAmount) &&
            abs(user.time - sms.time) <= WINDOW &&
            user.dupOf != -sms.id

    /** Look for a match for a new or changed entry. Returns a short line for the notification, or null. */
    suspend fun check(dao: MoneyDao, t: Txn): String? {
        val all = dao.transactionsNow()
        val now = all.firstOrNull { it.id == t.id } ?: return null
        val pending = all.mapNotNull { it.dupOf?.takeIf { d -> d > 0 } }.toSet()
        if (now.source == "SMS") {
            if (now.id in pending) return null
            val user = all.filter { it.dupOf == null || it.dupOf < 0 }
                .filter { it.review == null && matches(it, now) }
                .minByOrNull { abs(it.time - now.time) } ?: return null
            dao.updateTxn(user.copy(dupOf = now.id, review = REASON))
            return line(user)
        }
        if (now.dupOf != null && now.dupOf > 0) return null
        val sms = all.filter { it.id !in pending && matches(now, it) }.minByOrNull { abs(it.time - now.time) } ?: return null
        dao.updateTxn(now.copy(dupOf = sms.id, review = REASON))
        return line(now)
    }

    /** Waiting pairs whose bank entry was removed or changed no longer need you. */
    suspend fun tidy(dao: MoneyDao) {
        val all = dao.transactionsNow()
        val byId = all.associateBy { it.id }
        all.filter { (it.dupOf ?: 0) > 0 }.forEach { u ->
            val sms = byId[u.dupOf]
            if (sms == null || !matches(u, sms)) dao.updateTxn(u.copy(dupOf = null, review = if (u.review == REASON) null else u.review))
        }
    }

    /** Keep the bank's amount, account and time, with your category and note. Your copy is removed. */
    suspend fun merge(dao: MoneyDao, user: Txn) {
        val sms = user.dupOf?.takeIf { it > 0 }?.let { dao.txn(it) }
        if (sms == null) { keepBoth(dao, user); return }
        val note = listOf(sms.note, user.note).map { it.trim() }.filter { it.isNotBlank() }.distinct().joinToString(" · ")
        dao.updateTxn(
            sms.copy(
                categoryId = user.categoryId ?: sms.categoryId,
                note = note,
                budgetId = user.budgetId ?: sms.budgetId,
                review = null,
            ),
        )
        // The bank's shop name now has a category: remember it for next time.
        val cat = user.categoryId
        if (sms.merchant != null && cat != null) learnShop(dao, sms.merchant, cat)
        dao.deleteTxn(user)
    }

    /** Two different purchases: keep both and don't ask again about this pair. */
    suspend fun keepBoth(dao: MoneyDao, user: Txn) {
        dao.updateTxn(user.copy(dupOf = user.dupOf?.let { -abs(it) }, review = null))
    }

    private fun line(t: Txn) = "Possible duplicate " + com.moneytracker.app.ui.egp(t.amount)
}

/** Remember which category a shop belongs to, for next time. */
suspend fun learnShop(dao: MoneyDao, merchant: String, categoryId: Long) {
    if (categoryId == 0L) return
    val key = merchantKey(merchant)
    if (key.isBlank()) return
    val rule = dao.ruleByPattern(key)
    if (rule == null) dao.insertRule(Rule(pattern = key, categoryId = categoryId))
    else if (rule.categoryId != categoryId) dao.updateRule(rule.copy(categoryId = categoryId))
}
