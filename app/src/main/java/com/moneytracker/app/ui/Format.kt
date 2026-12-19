package com.moneytracker.app.ui

import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/** 123456 piasters -> "1,234.56"; whole pounds show no decimals. */
fun money(p: Long): String {
    val a = abs(p)
    val s = String.format(Locale.US, "%,d", a / 100) +
        if (a % 100 != 0L) String.format(Locale.US, ".%02d", a % 100) else ""
    return if (p < 0) "−$s" else s
}

/** Your currency, from Settings (set when the app starts). */
object Currency { @Volatile var symbol: String = "EGP" }

fun egp(p: Long) = Currency.symbol + " " + money(p)

/** "250" or "250.5" -> piasters; null if not a valid positive number. */
fun parseAmount(text: String): Long? {
    val bd = text.replace(",", "").trim().toBigDecimalOrNull() ?: return null
    if (bd.signum() <= 0) return null
    return bd.movePointRight(2).setScale(0, RoundingMode.HALF_UP).toLong()
}

/** Piasters -> text for an input box, e.g. 25000 -> "250". */
fun amountInput(p: Long): String {
    val a = abs(p)
    return if (a % 100 == 0L) (a / 100).toString() else String.format(Locale.US, "%d.%02d", a / 100, a % 100)
}

private val zone: ZoneId get() = ZoneId.systemDefault()

fun localDate(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
fun startOfToday(): Long = LocalDate.now().atStartOfDay(zone).toInstant().toEpochMilli()
fun startOfMonth(): Long = LocalDate.now().withDayOfMonth(1).atStartOfDay(zone).toInstant().toEpochMilli()

fun dayLabel(d: LocalDate): String {
    val today = LocalDate.now()
    return when (d) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> d.format(DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH))
    }
}

fun timeLabel(ms: Long): String =
    Instant.ofEpochMilli(ms).atZone(zone).format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH))

fun todayHeader(): String =
    LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH))
