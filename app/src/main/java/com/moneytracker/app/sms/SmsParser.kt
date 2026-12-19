package com.moneytracker.app.sms

import com.moneytracker.app.data.SmsTemplate

/** What a taught message says. Amounts are in cents. */
data class Reading(val template: SmsTemplate, val amount: Long?, val merchant: String?, val balance: Long?)

object SmsParser {
    /** Spaces, dashes and case ignored, so "Bank-EG" and "BANK EG" are the same sender. */
    fun normSender(s: String): String = s.uppercase().filter { it.isLetterOrDigit() }

    private val OTP = Regex(
        "(?i)(\\bOTP\\b|one[ -]?time|verification code|verify code|passcode|password|pass code|activation code|" +
            "security code|auth(entication)? code|\\bPIN\\b|رمز|كود|كلمة السر|كلمة المرور|الرقم السري|كلمه السر|التحقق)",
    )

    /** True for one-time passwords and codes. These are dropped before anything else, never stored or shown. */
    fun isOtp(body: String): Boolean = OTP.containsMatchIn(body)

    const val NUM = "([0-9][0-9,]*(?:\\.[0-9]+)?)"
    private val NUM_RE = Regex("[0-9][0-9,]*(?:\\.[0-9]+)?")

    fun money(s: String): Long {
        val bd = s.replace(",", "").toBigDecimal()
        return bd.movePointRight(2).setScale(0, java.math.RoundingMode.HALF_UP).toLong()
    }

    /** Arabic digits to 0-9, and all line breaks and double spaces to one space. */
    fun normalize(raw: String): String = buildString {
        for (c in raw) append(
            when (c) {
                in '\u0660'..'\u0669' -> '0' + (c - '\u0660')
                in '\u06F0'..'\u06F9' -> '0' + (c - '\u06F0')
                '\u066B' -> '.'
                '\u066C' -> ','
                else -> c
            },
        )
    }.replace(Regex("[\\s\\u00A0\\u200E\\u200F]+"), " ").trim()

    /** The words of a message, as shown on the teach screen. */
    fun words(body: String): List<String> = normalize(body).split(" ").filter { it.isNotEmpty() }

    /** "3:A,7:M" -> {3=A, 7=M}. */
    fun parseMarks(marks: String): Map<Int, Char> = marks.split(",").mapNotNull { p ->
        val (i, r) = p.split(":").takeIf { it.size == 2 } ?: return@mapNotNull null
        val idx = i.trim().toIntOrNull() ?: return@mapNotNull null
        val role = r.trim().firstOrNull() ?: return@mapNotNull null
        idx to role
    }.toMap()

    fun marksText(m: Map<Int, Char>): String = m.entries.sortedBy { it.key }.joinToString(",") { "${it.key}:${it.value}" }

    const val AMOUNT = 'A'
    const val MERCHANT = 'M'
    const val BALANCE = 'B'
    const val VARIES = 'X'

    /** Month and day names change every time, so they are never required to match. */
    private val CHANGING = setOf(
        "JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "SEPT", "OCT", "NOV", "DEC",
        "JANUARY", "FEBRUARY", "MARCH", "APRIL", "JUNE", "JULY", "AUGUST", "SEPTEMBER", "OCTOBER", "NOVEMBER", "DECEMBER",
        "MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN", "AM", "PM",
        "MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY", "SATURDAY", "SUNDAY",
        "يناير", "فبراير", "مارس", "ابريل", "أبريل", "مايو", "يونيو", "يوليو", "اغسطس", "أغسطس", "سبتمبر", "اكتوبر", "أكتوبر", "نوفمبر", "ديسمبر",
        "صباحا", "مساء", "مساءا", "ص", "م",
    )

    private fun changes(word: String): Boolean =
        word.any { it.isDigit() } || word.uppercase().trim('.', ',', ':', ';', '!', '-', '(', ')') in CHANGING

    /** One marked number word: keep the letters around the number, e.g. "EGP250.00," -> EGP(number),. */
    private fun numberPiece(word: String): String {
        val m = NUM_RE.find(word) ?: return Regex.escape(word)
        val before = word.substring(0, m.range.first)
        val after = word.substring(m.range.last + 1)
        return lit(before) + NUM + lit(after)
    }

    private fun lit(s: String) = if (s.isEmpty()) "" else if (s.any { it.isDigit() }) "\\S*" else Regex.escape(s)

    /** Turns a taught example into a pattern that also reads future messages of the same kind. */
    fun compile(t: SmsTemplate): Regex? {
        val words = words(t.sample)
        val marks = parseMarks(t.marks)
        if (words.isEmpty() || marks.values.none { it == AMOUNT || it == BALANCE }) return null
        val parts = mutableListOf<String>()
        var i = 0
        while (i < words.size) {
            val w = words[i]
            when (marks[i]) {
                AMOUNT, BALANCE -> parts += numberPiece(w)
                MERCHANT -> {
                    while (i + 1 < words.size && marks[i + 1] == MERCHANT) i++
                    // A shop at the very end takes the rest of the message.
                    parts += if (i == words.lastIndex) "(.+)" else "(.+?)"
                }
                VARIES -> parts += "\\S+"
                else -> parts += if (changes(w)) "\\S+" else Regex.escape(w)
            }
            i++
        }
        return runCatching { Regex(parts.joinToString("\\s+"), setOf(RegexOption.IGNORE_CASE)) }.getOrNull()
    }

    /** How many fixed words a template has: the more, the more exact a match. */
    private fun fixedWords(t: SmsTemplate): Int {
        val marks = parseMarks(t.marks)
        return words(t.sample).withIndex().count { (i, w) -> marks[i] == null && !changes(w) }
    }

    /** Read a message with the templates taught for its sender. Null when none fits. */
    fun read(sender: String, rawBody: String, templates: List<SmsTemplate>): Reading? {
        val ns = normSender(sender)
        val body = normalize(rawBody)
        return templates.filter { normSender(it.sender) == ns }
            .sortedByDescending { fixedWords(it) }
            .firstNotNullOfOrNull { t -> readWith(t, body) }
    }

    fun readWith(t: SmsTemplate, rawBody: String): Reading? {
        val re = compile(t) ?: return null
        val m = re.find(normalize(rawBody)) ?: return null
        val roles = mutableListOf<Char>()
        val marks = parseMarks(t.marks)
        var i = 0
        val words = words(t.sample)
        while (i < words.size) {
            when (marks[i]) {
                AMOUNT -> roles += AMOUNT
                BALANCE -> roles += BALANCE
                MERCHANT -> { while (i + 1 < words.size && marks[i + 1] == MERCHANT) i++; roles += MERCHANT }
            }
            i++
        }
        var amount: Long? = null; var merchant: String? = null; var balance: Long? = null
        roles.forEachIndexed { g, r ->
            val v = m.groupValues.getOrNull(g + 1) ?: return@forEachIndexed
            when (r) {
                AMOUNT -> if (amount == null) amount = runCatching { money(v) }.getOrNull()
                BALANCE -> balance = runCatching { money(v) }.getOrNull()
                MERCHANT -> merchant = cleanMerchant(v)
            }
        }
        return Reading(t, amount, merchant?.ifBlank { null }, balance)
    }

    private val MONEY_WORD = Regex("(?i)(\\d[\\d,]*\\.\\d{2}\\b|EGP|USD|EUR|SAR|AED|KWD|QAR|GBP|L\\.E|\\bLE\\b|\\$|€|£|جنيه|جنية|ريال|درهم|دينار)")

    /** A message that talks about money but that no template reads yet. */
    fun looksLikeMoney(body: String): Boolean = MONEY_WORD.containsMatchIn(normalize(body))

    /** "Google YouTubePremium, UNITED STATES" -> "Google YouTubePremium". */
    fun cleanMerchant(m: String): String = m.substringBefore(",").trim().trimEnd('.').replace(Regex("\\s+"), " ")
}
