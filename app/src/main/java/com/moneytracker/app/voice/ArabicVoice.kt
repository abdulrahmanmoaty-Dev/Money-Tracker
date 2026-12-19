package com.moneytracker.app.voice

/** Egyptian Arabic voice words: numbers and categories. */
object ArabicVoice {
    /** Make spelling consistent: أ/إ/آ -> ا, ة -> ه, ى -> ي, no diacritics. */
    fun normalize(s: String): String = s
        .replace(Regex("[\\u064B-\\u0652\\u0640]"), "")
        .replace(Regex("[أإآ]"), "ا")
        .replace('ة', 'ه')
        .replace('ى', 'ي')

    private val UNITS = mapOf(
        "واحد" to 1, "واحده" to 1, "اتنين" to 2, "اثنين" to 2, "تلاته" to 3, "ثلاثه" to 3, "تلات" to 3, "ثلاث" to 3,
        "اربعه" to 4, "اربع" to 4, "خمسه" to 5, "خمس" to 5, "سته" to 6, "ست" to 6, "سبعه" to 7, "سبع" to 7,
        "تمانيه" to 8, "ثمانيه" to 8, "تماني" to 8, "تمن" to 8, "تسعه" to 9, "تسع" to 9, "عشره" to 10, "عشر" to 10,
        "حداشر" to 11, "احداشر" to 11, "اتناشر" to 12, "تلتاشر" to 13, "اربعتاشر" to 14, "خمستاشر" to 15,
        "ستاشر" to 16, "سبعتاشر" to 17, "تمنتاشر" to 18, "تسعتاشر" to 19,
        "عشرين" to 20, "تلاتين" to 30, "ثلاثين" to 30, "اربعين" to 40, "خمسين" to 50, "ستين" to 60,
        "سبعين" to 70, "تمانين" to 80, "ثمانين" to 80, "تسعين" to 90,
    )
    private val HUNDREDS = mapOf(
        "ميه" to 100, "مايه" to 100, "مائه" to 100, "ميتين" to 200, "مئتين" to 200, "مائتين" to 200,
        "تلتميه" to 300, "تلاتميه" to 300, "ثلاثمائه" to 300, "ربعميه" to 400, "اربعميه" to 400, "اربعمائه" to 400,
        "خمسميه" to 500, "خمسمائه" to 500, "ستميه" to 600, "ستمائه" to 600, "سبعميه" to 700, "سبعمائه" to 700,
        "تمنميه" to 800, "ثمانمائه" to 800, "تسعميه" to 900, "تسعمائه" to 900,
    )
    private val THOUSAND_MULT = setOf("الاف", "تلاف", "الف")

    private fun numberWord(tok: String): String? {
        if (tok in UNITS || tok in HUNDREDS || tok in THOUSAND_MULT || tok == "الفين" || tok == "ونص" || tok.matches(Regex("\\d[\\d,]*(\\.\\d+)?"))) return tok
        if (tok.length > 1 && tok.startsWith("و")) {
            val rest = tok.substring(1)
            if (rest in UNITS || rest in HUNDREDS || rest == "الف" || rest == "الفين" || rest.matches(Regex("\\d[\\d,]*"))) return rest
        }
        return null
    }

    /** "ستة آلاف" -> "6000", "مية وتلاتين" -> "130", "ميتين ونص" -> "250". */
    fun numbersToDigits(text: String): String {
        val out = mutableListOf<String>()
        var total = 0.0; var current = 0.0; var inNumber = false
        fun flush() {
            if (inNumber) {
                val v = total + current
                out += if (v == Math.floor(v)) v.toLong().toString() else v.toString()
            }
            total = 0.0; current = 0.0; inNumber = false
        }
        for (raw in text.split(Regex("\\s+")).filter { it.isNotBlank() }) {
            val tok = numberWord(raw)
            if (tok == null || (tok == "ونص" && !inNumber) || (tok in THOUSAND_MULT && !inNumber && tok != "الف")) {
                flush(); out += raw; continue
            }
            when {
                tok.first().isDigit() -> { current += tok.replace(",", "").toDouble(); inNumber = true }
                tok in UNITS -> { current += UNITS.getValue(tok); inNumber = true }
                tok in HUNDREDS -> {
                    val h = HUNDREDS.getValue(tok)
                    current = if (h == 100 && current in 1.0..9.0) current * 100 else current + h
                    inNumber = true
                }
                tok == "الفين" -> { total += 2000; inNumber = true }
                tok in THOUSAND_MULT -> { total += (if (current == 0.0) 1.0 else current) * 1000; current = 0.0; inNumber = true }
                tok == "ونص" -> when {
                    current == 0.0 && total > 0 -> total += 500
                    current >= 100 -> current += 50
                    else -> current += 0.5
                }
            }
        }
        flush()
        return out.joinToString(" ")
    }

    private const val L = "(?<![\\p{L}])"
    private const val R = "(?![\\p{L}])"
    private const val P = "(?:و)?(?:بال|لل|ال|ب|ل)?"
    fun w(words: String) = Regex("$L$P(?:$words)$R")

    /** Spoken Arabic words that point to one of your categories. */
    val CATEGORY_WORDS: List<Pair<Regex, String>> = listOf(
        w("بنزين|سولار") to "Fuel",
        w("بقاله|سوبر ?ماركت|خضار|فاكهه") to "Groceries",
        w("اكل|مطعم|غدا|عشا|فطار|قهوه|كافيه") to "Eating out",
        w("مواصلات|اوبر|تاكسي|ميكروباص") to "Transport",
        w("فاتوره|فواتير|كهربا|كهرباء|انترنت|نت|ايجار") to "Home & bills",
        w("قسط|اقساط") to "Installments",
        w("شحن|رصيد") to "Phone lines",
        w("رسوم|مصاريف بنك") to "Bank fees",
        w("ماما|بابا|اخويا|اختي|العيله|امي|ابويا") to "Family",
    )

    val FILLER = setOf(
        "جنيه", "جنيها", "جنيهات", "ج", "في", "من", "على", "علي", "ل", "الى", "الي", "دفعت", "اشتريت", "حساب",
        "ب", "و", "بتاع", "عن", "مع", "ده", "دي", "يا", "بال", "عشان", "حق",
    )

    private val PREFIX_FAMILY = Regex("^(?:و)?(?:لل|ل|ب)(ماما|بابا|اخويا|اختي|امي|ابويا)$")

    /** "لماما" -> "ماما" for the shop/person name. */
    fun cleanToken(t: String): String = PREFIX_FAMILY.find(t)?.groupValues?.get(1) ?: t
}
