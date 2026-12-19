package com.moneytracker.app

import com.moneytracker.app.data.SmsTemplate
import com.moneytracker.app.data.TxnKind
import com.moneytracker.app.sms.SmsParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsTemplateTest {
    private val sample = "Your card **1234 was charged EGP250.00 at SPINNEYS MAADI on 12/03/2026 14:22. Balance: 4,120.50"

    /** Marks the words of [sample] the way you would on the teach screen. */
    private fun teach(sample: String, vararg marks: Pair<String, Char>): SmsTemplate {
        val words = SmsParser.words(sample)
        val m = mutableMapOf<Int, Char>()
        for ((w, r) in marks) m[words.indexOf(w)] = r
        return SmsTemplate(sender = "MyBank", sample = sample, marks = SmsParser.marksText(m), kind = TxnKind.EXPENSE, accountId = 1)
    }

    private val card = teach(sample, "EGP250.00" to 'A', "SPINNEYS" to 'M', "MAADI" to 'M', "4,120.50" to 'B')

    @Test fun readsItsOwnExample() {
        val r = SmsParser.readWith(card, sample)!!
        assertEquals(25000L, r.amount); assertEquals("SPINNEYS MAADI", r.merchant); assertEquals(412050L, r.balance)
    }

    @Test fun readsALaterMessage() {
        val r = SmsParser.read("my-bank", "Your card **1234 was charged EGP1,005.5 at CARREFOUR CITY STARS on 01/04/2026 09:01. Balance: 300.00", listOf(card))!!
        assertEquals(100550L, r.amount); assertEquals("CARREFOUR CITY STARS", r.merchant); assertEquals(30000L, r.balance)
    }

    @Test fun lineBreaksDontMatter() = assertNotNull(SmsParser.readWith(card, sample.replace(" at ", "\nat  ")))

    @Test fun otherSenderOrOtherTextIsNotRead() {
        assertNull(SmsParser.read("OtherBank", sample, listOf(card)))
        assertNull(SmsParser.read("MyBank", "Your card **1234 was declined at SPINNEYS", listOf(card)))
    }

    @Test fun arabic() {
        val s = "تم خصم 150.00 جنيه من حسابك في كارفور يوم 2026-12-01 رصيدك الحالي 900.00"
        val t = teach(s, "150.00" to 'A', "كارفور" to 'M', "900.00" to 'B')
        val r = SmsParser.readWith(t, "تم خصم ٧٥.٥٠ جنيه من حسابك في سعودي ماركت يوم 2026-12-05 رصيدك الحالي 824.50")!!
        assertEquals(7550L, r.amount); assertEquals("سعودي ماركت", r.merchant); assertEquals(82450L, r.balance)
    }

    @Test fun shopAtTheEnd() {
        val t = teach("Purchase of USD 12.99 at NETFLIX.COM", "12.99" to 'A', "NETFLIX.COM" to 'M')
        assertEquals("AMAZON PRIME VIDEO", SmsParser.readWith(t, "Purchase of USD 5.00 at AMAZON PRIME VIDEO")!!.merchant)
    }

    @Test fun monthNamesChange() {
        val t = teach("Credited 500.00 on 05 Dec to your account", "500.00" to 'A')
        assertNotNull(SmsParser.readWith(t, "Credited 70.00 on 11 Jan to your account"))
    }

    @Test fun moreExactTemplateWins() {
        val general = teach("charged 10.00", "10.00" to 'A').copy(name = "general")
        val r = SmsParser.read("MyBank", sample, listOf(general, card))!!
        assertEquals(card.marks, r.template.marks)
    }

    @Test fun otp() {
        assertTrue(SmsParser.isOtp("Your OTP is 123456"))
        assertTrue(SmsParser.isOtp("رمز التحقق 5566"))
        assertTrue(!SmsParser.isOtp(sample))
    }
}
