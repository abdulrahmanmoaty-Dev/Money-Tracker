package com.moneytracker.app

import androidx.test.core.app.ApplicationProvider
import com.moneytracker.app.data.Account
import com.moneytracker.app.data.AccountKind
import com.moneytracker.app.data.AppDatabase
import com.moneytracker.app.data.SmsTemplate
import com.moneytracker.app.sms.SmsParser
import com.moneytracker.app.data.matchRule
import com.moneytracker.app.sms.SmsProcessor
import com.moneytracker.app.data.TxnKind
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DatabaseTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    /** A brand-new install gets starting categories with icons and subcategories. */
    @Test fun freshInstallHasSubcategories() = runBlocking {
        val db = AppDatabase.build(ctx, "fresh.db")
        val cats = db.dao().categoriesNow()
        val eating = cats.first { it.name == "Eating out" }
        assertNull(eating.parentId)
        assertTrue(cats.any { it.name == "Coffee" && it.parentId == eating.id })
        assertTrue(cats.all { it.icon.isNotBlank() && it.color != 0L })
        // Shop rules point at main categories.
        assertEquals(cats.first { it.name == "Groceries" && it.parentId == null }.id, matchRule("SPINNEYS", db.dao().rulesNow())?.categoryId)
        db.dao().archiveCategory(eating.id)
        assertTrue(db.dao().categoriesNow().filter { it.parentId == eating.id }.all { it.archived })
        db.close()
    }

    /** Taught messages: purchases, money in, transfers and OTPs. */
    @Test fun taughtMessages() = runBlocking {
        val dao = AppDatabase.get(ctx).dao()
        val bank = dao.insertAccount(Account(name = "My Bank", kind = AccountKind.BANK, note = "", openingBalance = 100000, sortOrder = 0))
        val cash = dao.insertAccount(Account(name = "Cash", kind = AccountKind.CASH, note = "", openingBalance = 0, sortOrder = 1))
        fun tpl(sample: String, kind: String, vararg marks: Pair<String, Char>, to: Long? = null): SmsTemplate {
            val w = SmsParser.words(sample)
            return SmsTemplate(sender = "MYBANK", sample = sample, marks = SmsParser.marksText(marks.associate { w.indexOf(it.first) to it.second }), kind = kind, accountId = bank, toAccountId = to)
        }
        dao.insertTemplate(tpl("Card purchase EGP 100.00 at SPINNEYS ZAYED. Bal 900.00", TxnKind.EXPENSE, "100.00" to 'A', "SPINNEYS" to 'M', "ZAYED." to 'M', "900.00" to 'B'))
        dao.insertTemplate(tpl("Salary 5000.00 credited", TxnKind.INCOME, "5000.00" to 'A'))
        dao.insertTemplate(tpl("ATM withdrawal 200.00 done", TxnKind.TRANSFER, "200.00" to 'A', to = cash))
        val t0 = 1_000_000_000_000L
        SmsProcessor.process(ctx, "MyBank", "Card purchase EGP 250.00 at SPINNEYS MAADI. Bal 750.00", t0)
        SmsProcessor.process(ctx, "MyBank", "Card purchase EGP 50.00 at NEW SHOP. Bal 700.00", t0 + 1000)
        SmsProcessor.process(ctx, "MyBank", "Salary 5000.00 credited", t0 + 2000)
        SmsProcessor.process(ctx, "MyBank", "ATM withdrawal 200.00 done", t0 + 3000)
        SmsProcessor.process(ctx, "MyBank", "Your OTP for EGP 100 is 445566", t0 + 4000)
        SmsProcessor.process(ctx, "MyBank", "Loan of EGP 3000.00 approved", t0 + 5000)
        SmsProcessor.process(ctx, "Stranger", "Card purchase EGP 99.00 at X. Bal 1.00", t0 + 6000)
        val all = dao.transactionsNow().filter { it.time in t0 until t0 + 1_000_000L }
        val groceries = dao.categoriesNow().first { it.name == "Groceries" && it.parentId == null }.id
        val spin = all.first { it.amount == 25000L }
        assertEquals(groceries, spin.categoryId); assertNull(spin.review); assertEquals("SPINNEYS MAADI", spin.merchant)
        assertNotNull(all.first { it.amount == 5000L }.review) // new shop: asked once
        assertEquals(TxnKind.INCOME, all.first { it.amount == 500000L }.kind)
        val atm = all.first { it.amount == 20000L }
        assertEquals(TxnKind.TRANSFER, atm.kind); assertEquals(cash, atm.toAccountId)
        // Unknown kind of message from your bank goes to To check, with its sender so you can teach it.
        val unknown = all.first { it.smsText?.startsWith("Loan") == true }
        assertNotNull(unknown.review); assertEquals("MyBank", unknown.smsSender)
        assertTrue(all.none { (it.smsText ?: "").contains("OTP") })
        assertEquals(5, all.size)
        assertEquals(70000L, dao.accountsNow().first { it.id == bank }.bankBalance)
    }
}
