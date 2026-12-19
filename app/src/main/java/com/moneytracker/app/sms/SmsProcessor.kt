package com.moneytracker.app.sms

import android.content.Context
import com.moneytracker.app.data.Account
import com.moneytracker.app.data.AppDatabase
import com.moneytracker.app.data.BudgetMath
import com.moneytracker.app.data.Duplicates
import com.moneytracker.app.data.MoneyDao
import com.moneytracker.app.data.SeenSms
import com.moneytracker.app.data.Settings
import com.moneytracker.app.data.Txn
import com.moneytracker.app.data.TxnKind
import com.moneytracker.app.data.balances
import com.moneytracker.app.data.bankExpected
import com.moneytracker.app.data.matchRule
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.security.MessageDigest

/** What happened after handling one SMS, used for the phone notification. */
data class Outcome(val toCheck: String? = null, val mismatch: String? = null, val budget: String? = null, val duplicate: String? = null)

object SmsProcessor {
    private val lock = Mutex()
    private const val MIN = 60_000L

    /** Kind of a template that only tells the balance. */
    const val BALANCE = "BALANCE"

    /** Senders you taught the app. Messages from anyone else are never looked at. */
    suspend fun senders(dao: MoneyDao): Set<String> = dao.templatesNow().map { SmsParser.normSender(it.sender) }.toSet()

    /** Entry point for every incoming SMS. */
    suspend fun process(context: Context, sender: String, body: String, time: Long, again: Boolean = false): Outcome? {
        if (!Settings.smsEnabled(context)) return null
        // 1. OTPs are dropped right here: nothing about them is stored, logged or shown.
        if (SmsParser.isOtp(body)) return null
        val dao = AppDatabase.get(context).dao()
        // 2. Only senders you taught are read.
        val ns = SmsParser.normSender(sender)
        if (ns !in senders(dao)) return null
        return lock.withLock {
            // 3. Each exact message is handled once (repeated identical SMS are ignored).
            if (dao.markSeen(SeenSms(sha256("$ns|$body"))) == -1L && !again) return@withLock null
            val before = dao.transactionsNow().map { it.id }.toSet()
            val h = Handler(dao, sender, body, time, Settings.balanceCheck(context))
            val out = try {
                h.handle(SmsParser.read(sender, body, dao.templatesNow()))
            } catch (e: Exception) {
                // Never lose a bank message silently: put it in To check so you can fix it by hand.
                h.failed()
            }
            var res = out
            if (Settings.duplicateCheck(context)) {
                Duplicates.tidy(dao)
                val dup = dao.transactionsNow()
                    .filter { it.source == "SMS" && it.kind == TxnKind.EXPENSE && it.id !in before }
                    .firstNotNullOfOrNull { Duplicates.check(dao, it) }
                if (dup != null) res = (res ?: Outcome()).copy(duplicate = dup)
            }
            if (Settings.budgetsEnabled(context)) {
                val budgets = dao.budgetsNow()
                val all = dao.transactionsNow()
                val month = BudgetMath.payMonth(Settings.payday(context))
                val warn = all.filter { it.id !in before && it.kind == TxnKind.EXPENSE && it.amount > 0 }
                    .firstNotNullOfOrNull { t -> BudgetMath.warning(t, null, budgets, all, month, BudgetMath.parentsOf(dao.categoriesNow())) }
                if (warn != null) res = (res ?: Outcome()).copy(budget = warn)
            }
            res
        }
    }

    private fun sha256(s: String): String =
        MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    private class Handler(val dao: MoneyDao, val sender: String, val body: String, val time: Long, val balanceCheck: Boolean) {
        suspend fun cat(name: String): Long? = dao.categoriesNow().filter { it.name == name && !it.archived }.minByOrNull { if (it.parentId == null) 0 else 1 }?.id
            ?: dao.categoriesNow().firstOrNull { !it.archived && it.parentId == null && it.name == "Other" }?.id
            ?: dao.categoriesNow().firstOrNull { !it.archived }?.id

        suspend fun accountFor(id: Long?): Account? = dao.accountsNow().firstOrNull { it.id == id }

        fun sms(kind: String, amount: Long, account: Account, review: String? = null) = Txn(
            kind = kind, amount = amount, accountId = account.id, time = time, source = "SMS",
            smsAmount = amount, review = review, smsText = body, smsSender = sender,
        )

        suspend fun insert(t: Txn): Txn = t.copy(id = dao.insertTxn(t))

        suspend fun recent(window: Long) = dao.smsTxnsSince(time - window).filter { it.time <= time + window }

        suspend fun checkBalance(a: Account, bank: Long?): String? {
            if (bank == null) return null
            dao.setBankBalance(a.id, bank, time)
            if (!balanceCheck) return null
            val txns = dao.transactionsNow()
            val app = balances(dao.accountsNow(), txns)[a.id] ?: 0L
            // Count anything recorded after this message (e.g. read late) on top of the bank's number.
            val expected = bankExpected(a.copy(bankBalance = bank, bankBalanceTime = time), txns) ?: bank
            return if (app != expected) "${a.name}: bank says ${fmt(expected)}, app says ${fmt(app)}" else null
        }

        suspend fun handle(r: Reading?): Outcome? {
            if (r == null) {
                // From a bank you taught, but a kind of message it hasn't seen: ask you, so you can teach it.
                if (!SmsParser.looksLikeMoney(body)) return null
                val a = dao.templatesNow().firstOrNull { SmsParser.normSender(it.sender) == SmsParser.normSender(sender) }
                    ?.let { accountFor(it.accountId) } ?: dao.accountsNow().firstOrNull() ?: return null
                insert(sms(TxnKind.EXPENSE, 0, a, "New kind of message from $sender. Fix it here, or tap \"Teach this message\".").copy(categoryId = cat("Other")))
                return Outcome(toCheck = "New message from $sender")
            }
            val t = r.template
            val account = accountFor(t.accountId) ?: return null
            val amount = r.amount
            if (t.kind == BALANCE || amount == null || amount <= 0) {
                return Outcome(mismatch = checkBalance(account, r.balance))
            }
            val out = when (t.kind) {
                TxnKind.INCOME -> {
                    insert(sms(TxnKind.INCOME, amount, account).copy(note = r.merchant ?: t.name, merchant = r.merchant))
                    Outcome()
                }
                TxnKind.TRANSFER -> {
                    val to = accountFor(t.toAccountId)
                    if (to == null) {
                        insert(sms(TxnKind.EXPENSE, amount, account, "Money left ${account.name}: what was it?").copy(categoryId = cat("Other")))
                        Outcome(toCheck = "${account.name} ${fmt(amount)}")
                    } else {
                        // The other account's bank may have already told about the same move.
                        val same = recent(30 * MIN).any { it.kind == TxnKind.TRANSFER && it.amount == amount && it.accountId == account.id && it.toAccountId == to.id }
                        if (!same) insert(sms(TxnKind.TRANSFER, amount, account).copy(toAccountId = to.id, note = t.name))
                        Outcome()
                    }
                }
                else -> {
                    val merchant = r.merchant
                    when {
                        merchant != null -> purchase(account, amount, merchant)
                        t.categoryId != null && dao.categoriesNow().any { it.id == t.categoryId && !it.archived } -> {
                            insert(sms(TxnKind.EXPENSE, amount, account).copy(categoryId = t.categoryId, note = t.name))
                            Outcome()
                        }
                        else -> {
                            insert(sms(TxnKind.EXPENSE, amount, account, "Money left ${account.name}: what was it?").copy(categoryId = cat("Other")))
                            Outcome(toCheck = "${account.name} ${fmt(amount)}")
                        }
                    }
                }
            }
            return out.copy(mismatch = checkBalance(account, r.balance))
        }

        suspend fun failed(): Outcome? {
            val a = dao.accountsNow().firstOrNull() ?: return null
            dao.insertTxn(
                Txn(kind = TxnKind.EXPENSE, amount = 0, accountId = a.id, time = time, source = "SMS", review = "I couldn't read this bank message: please check it and type the amount.", smsText = body, smsSender = sender, categoryId = cat("Other")),
            )
            return Outcome(toCheck = "Bank message I couldn't read")
        }

        suspend fun purchase(from: Account, amount: Long, merchant: String): Outcome {
            val rule = matchRule(merchant, dao.rulesNow())
            val known = rule != null && dao.categoriesNow().any { it.id == rule.categoryId && !it.archived }
            insert(
                sms(TxnKind.EXPENSE, amount, from, if (known) null else "New shop: pick its category once and I'll remember it.")
                    .copy(categoryId = if (known) rule!!.categoryId else cat("Other"), merchant = merchant),
            )
            return if (known) Outcome() else Outcome(toCheck = "$merchant ${fmt(amount)}")
        }
    }

    fun fmt(p: Long): String = com.moneytracker.app.ui.egp(p)
}
