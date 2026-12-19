package com.moneytracker.app.voice

import com.moneytracker.app.data.Account
import com.moneytracker.app.data.AccountKind

/** What was understood from one spoken sentence, e.g. "250 Spinneys cash". */
data class VoiceDraft(
    val amount: Long?,          // piasters
    val merchant: String,       // "Spinneys"
    val accountId: Long?,       // null = not said: the first account is used
    val categoryName: String?,  // when a category was said out loud, e.g. "fuel"
    val heard: String,
)

object VoiceParser {
    private val NUMBER = Regex("(\\d[\\d,]*(?:\\.\\d+)?)")

    private val FILLER = setOf(
        "egp", "le", "l.e", "pound", "pounds", "gineh", "guineh", "for", "at", "from", "on", "in", "paid", "pay",
        "spent", "with", "by", "the", "my", "a", "an", "using", "via", "to", "and", "of", "bought", "buy", "account",
    )

    /** Words that point to an account of a kind, when no account name was said. */
    private val KIND_WORDS = mapOf(
        AccountKind.CASH to "cash|كاش|نقدي|نقدا|كاش",
        AccountKind.CARD to "credit card|credit|كريدي?ت ?كارد|كريدي?ت|بطاقه ائتمان|ائتمان",
        AccountKind.WALLET to "wallet|محفظه",
    )

    private val GENERIC = setOf("bank", "account", "card", "my", "the", "حساب", "بنك", "كارت")

    private fun phrase(p: String): Regex =
        Regex("(?<![\\p{L}\\p{N}])(?:و)?(?:بال|لل|ال|ب|ل)?" + Regex.escape(p) + "(?![\\p{L}\\p{N}])")

    /** Every way you may say each account: its name, its words and its main words, longest first. */
    fun accountPhrases(accounts: List<Account>): List<Pair<Regex, Long>> {
        val out = mutableListOf<Pair<String, Long>>()
        for (a in accounts) {
            val name = ArabicVoice.normalize(a.name.lowercase()).trim()
            out += name to a.id
            a.voiceWords.split(",").map { ArabicVoice.normalize(it.lowercase()).trim() }.filter { it.isNotBlank() }.forEach { out += it to a.id }
            name.split(Regex("\\s+")).filter { it.length >= 3 && it !in GENERIC }.forEach { out += it to a.id }
        }
        val phrases = out.distinctBy { it.first }.sortedByDescending { it.first.length }.map { phrase(it.first) to it.second }
        val kinds = KIND_WORDS.mapNotNull { (kind, words) ->
            val only = accounts.filter { it.kind == kind }
            if (only.size == 1) Regex("(?<![\\p{L}])(?:و)?(?:بال|لل|ال|ب|ل)?(?:$words)(?![\\p{L}])") to only.first().id else null
        }
        return phrases + kinds
    }

    private val SMALL = mapOf(
        "zero" to 0, "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7,
        "eight" to 8, "nine" to 9, "ten" to 10, "eleven" to 11, "twelve" to 12, "thirteen" to 13, "fourteen" to 14,
        "fifteen" to 15, "sixteen" to 16, "seventeen" to 17, "eighteen" to 18, "nineteen" to 19, "twenty" to 20,
        "thirty" to 30, "forty" to 40, "fifty" to 50, "sixty" to 60, "seventy" to 70, "eighty" to 80, "ninety" to 90,
    )

    /** "two hundred fifty" -> "250" (voice typing usually gives digits already). */
    private fun wordsToDigits(text: String): String {
        val out = mutableListOf<String>()
        var total = 0L; var current = 0L; var inNumber = false
        fun flush() { if (inNumber) out += (total + current).toString(); total = 0; current = 0; inNumber = false }
        val words = text.split(" ")
        for ((i, w) in words.withIndex()) {
            val lw = w.lowercase().trim('-', ',', '.')
            val next = words.getOrNull(i + 1)?.lowercase()?.trim('-', ',', '.')
            when {
                // "a hundred" = 100
                (lw == "a" || lw == "an") && (next == "hundred" || next == "thousand") -> { current += 1; inNumber = true }
                // "one thirty" = 130, "two fifty" = 250 (how prices are often said)
                SMALL.containsKey(lw) && SMALL.getValue(lw) in 1..9 && current == 0L && next != null &&
                    SMALL[next]?.let { it in 10..90 } == true -> { current += SMALL.getValue(lw) * 100; inNumber = true }
                SMALL.containsKey(lw) -> { current += SMALL.getValue(lw); inNumber = true }
                lw == "hundred" && inNumber -> current = if (current % 100 == 0L && current >= 100) current else current * 100
                lw == "thousand" && inNumber -> { total += current * 1000; current = 0 }
                lw == "and" && inNumber -> {}
                else -> { flush(); out += w }
            }
        }
        flush()
        return out.joinToString(" ")
    }

    /** Voice typing gives up to 5 guesses: use the first one that has an amount. */
    fun parseBest(guesses: List<String>, categoryNames: List<String>, accounts: List<Account> = emptyList()): VoiceDraft? {
        val drafts = guesses.filter { it.isNotBlank() }.map { parse(it, categoryNames, accounts) }
        return drafts.firstOrNull { it.amount != null } ?: drafts.firstOrNull()
    }

    /** Arabic-Indic digits (١٣٠) -> 130. */
    private fun westernDigits(s: String): String = buildString {
        for (c in s) append(
            when (c) {
                in '\u0660'..'\u0669' -> '0' + (c - '\u0660')
                in '\u06F0'..'\u06F9' -> '0' + (c - '\u06F0')
                else -> c
            },
        )
    }

    /** Words voice typing often mishears for "thousand" / "debit" (learned from real tries). */
    private val THOUSAND_ALIKES = "thousand|thousands|southern|southand|sousand|tousand|thousend|tausend|towsand|k"
    private val DEBIT_ALIKES = Regex("\\b(debt|depth|deb it|the bit|depit|davit|debbie)\\b")

    private fun fixMishearing(t: String): String {
        var s = t
        // "6 southern" / "6k" -> "6000"
        s = Regex("(\\d[\\d,]*(?:\\.\\d+)?)\\s*(?:$THOUSAND_ALIKES)\\b").replace(s) { m ->
            val n = m.groupValues[1].replace(",", "").toBigDecimalOrNull()
            if (n == null) m.value else n.multiply(java.math.BigDecimal(1000)).stripTrailingZeros().toPlainString()
        }
        s = DEBIT_ALIKES.replace(s, "debit")
        return s
    }

    fun parse(heard: String, categoryNames: List<String>, accounts: List<Account> = emptyList()): VoiceDraft {
        val arabic = ArabicVoice.numbersToDigits(ArabicVoice.normalize(westernDigits(heard.trim())))
        var text = " " + fixMishearing(wordsToDigits(arabic).lowercase()) + " "
        // "6 الاف" -> 6000
        text = Regex("(\\d[\\d,]*)\\s+(?:الاف|تلاف|الف)(?![\\p{L}])").replace(text) { m ->
            ((m.groupValues[1].replace(",", "").toLongOrNull() ?: 0L) * 1000).toString()
        }
        // Amount
        val num = NUMBER.find(text)
        val amount = num?.groupValues?.get(1)?.replace(",", "")?.toBigDecimalOrNull()
            ?.movePointRight(2)?.setScale(0, java.math.RoundingMode.HALF_UP)?.toLong()?.takeIf { it > 0 }
        if (num != null) text = text.removeRange(num.range)
        // Account
        var account: Long? = null
        for ((re, id) in accountPhrases(accounts)) {
            val m = re.find(text) ?: continue
            account = id
            text = text.removeRange(m.range)
            break
        }
        // Category said out loud
        var cat = categoryNames.sortedByDescending { it.length }.firstOrNull { c -> phrase(ArabicVoice.normalize(c.lowercase())).containsMatchIn(text) }
        if (cat != null) text = phrase(ArabicVoice.normalize(cat.lowercase())).replace(text, " ")
        if (cat == null) cat = ArabicVoice.CATEGORY_WORDS.firstOrNull { (re, c) -> c in categoryNames && re.containsMatchIn(text) }?.second
        // What's left is the shop
        val words = text.split(Regex("\\s+")).map { ArabicVoice.cleanToken(it) }
            .filter { it.isNotBlank() && it !in FILLER && it !in ArabicVoice.FILLER }
        val merchant = words.joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
        return VoiceDraft(amount, merchant, account, cat, heard)
    }
}

/** Hands a spoken draft from the mic to the check screen. */
object VoiceInbox {
    @Volatile var draft: VoiceDraft? = null
    /** Budget to count the next new spending against (from "Spend the rest at once"). */
    @Volatile var budgetId: Long? = null
}
