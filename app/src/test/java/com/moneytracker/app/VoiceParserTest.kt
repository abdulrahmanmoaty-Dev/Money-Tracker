package com.moneytracker.app

import com.moneytracker.app.data.Account
import com.moneytracker.app.data.AccountKind
import com.moneytracker.app.voice.VoiceParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoiceParserTest {
    private val cats = listOf("Groceries", "Eating out", "Transport", "Fuel", "Home & bills", "Family", "Phone lines", "Other")
    private val accounts = listOf(
        Account(id = 1, name = "Main Bank", kind = AccountKind.BANK, note = "", openingBalance = 0, sortOrder = 0, voiceWords = "debit, visa, فيزا"),
        Account(id = 2, name = "Gold Card", kind = AccountKind.CARD, note = "", openingBalance = 0, sortOrder = 1),
        Account(id = 3, name = "Cash", kind = AccountKind.CASH, note = "", openingBalance = 0, sortOrder = 2),
    )
    private fun p(s: String) = VoiceParser.parse(s, cats, accounts)

    @Test fun accountName() {
        val d = p("250 Spinneys gold card")
        assertEquals(25000L, d.amount); assertEquals("Spinneys", d.merchant); assertEquals(2L, d.accountId)
    }
    @Test fun mainWordOfName() = assertEquals(1L, p("300 carrefour main").accountId)
    @Test fun voiceWords() = assertEquals(1L, p("300 carrefour visa").accountId)
    @Test fun creditMeansTheOnlyCard() = assertEquals(2L, p("120 uber credit card").accountId)
    @Test fun cash() {
        val d = p("50 pounds koshary cash")
        assertEquals(5000L, d.amount); assertEquals(3L, d.accountId); assertEquals("Koshary", d.merchant)
    }
    @Test fun noAccountSaid() = assertNull(p("75 bakery").accountId)
    @Test fun words() = assertEquals(25000L, p("two hundred fifty spinneys").amount)
    @Test fun spokenCategory() {
        val d = p("400 fuel cash")
        assertEquals("Fuel", d.categoryName); assertEquals(40000L, d.amount)
    }
    @Test fun commaAmount() = assertEquals(120000L, p("1,200 IKEA visa").amount)
    @Test fun oneThirty() = assertEquals(13000L, p("one thirty hair shave from cash").amount)
    @Test fun arabicDigits() = assertEquals(13000L, p("١٣٠ hair cash").amount)
    @Test fun sixK() = assertEquals(600000L, p("6k mama cash").amount)

    // Arabic
    @Test fun arabicCash() {
        val d = p("130 حلاقة كاش")
        assertEquals(13000L, d.amount); assertEquals(3L, d.accountId); assertEquals("حلاقه", d.merchant)
    }
    @Test fun arabicThousands() {
        val d = p("ستة آلاف لماما فيزا")
        assertEquals(600000L, d.amount); assertEquals(1L, d.accountId); assertEquals("Family", d.categoryName)
    }
    @Test fun arabicHundredThirty() = assertEquals(13000L, p("مية وتلاتين حلاقة بالكاش").amount)
    @Test fun arabicFuel() = assertEquals("Fuel", p("300 بنزين").categoryName)
}
