package com.moneytracker.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moneytracker.app.data.BudgetMath
import com.moneytracker.app.data.Category
import com.moneytracker.app.data.MoneyDao
import com.moneytracker.app.data.PayMonth
import com.moneytracker.app.data.Settings
import com.moneytracker.app.data.Txn
import com.moneytracker.app.data.TxnKind
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Categorical colours, fixed order (validated set). Anything past 7 folds into grey "Other". */
private val SERIES = listOf(
    Color(0xFF257DE0), Color(0xFFF47230), Color(0xFF00B894), Color(0xFFF2A600),
    Color(0xFFEE7FAC), Color(0xFF008A17), Color(0xFF6A4CE2),
)
private val FOLD = Color(0xFF9CA3AF)
private val BAR = Color(0xFF257DE0)
private val FMT = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

private data class Slice(val key: Long?, val name: String, val amount: Long, val color: Color)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InsightsScreen(dao: MoneyDao) {
    val context = LocalContext.current
    val txns by remember { dao.transactions() }.collectAsState(initial = emptyList())
    val cats by remember { dao.allCategories() }.collectAsState(initial = emptyList())
    val budgets by remember { dao.budgets() }.collectAsState(initial = emptyList())
    var period by remember { mutableIntStateOf(0) } // 0 this pay month, 1 last, 2 last 3
    val payday = Settings.payday(context)

    val current = BudgetMath.payMonth(payday)
    val range: PayMonth = when (period) {
        0 -> current
        1 -> BudgetMath.payMonth(payday, current.start.minusDays(1))
        else -> PayMonth(BudgetMath.payMonth(payday, current.start.minusMonths(2)).start, current.end)
    }
    val prevRange: PayMonth = when (period) {
        2 -> PayMonth(BudgetMath.payMonth(payday, range.start.minusMonths(3)).start, range.start.minusDays(1))
        else -> BudgetMath.payMonth(payday, range.start.minusDays(1))
    }
    val catMap = cats.associateBy { it.id }
    val parents = BudgetMath.parentsOf(cats)
    // Subcategories count under their main category.
    val spend = txns.filter { it.kind == TxnKind.EXPENSE && it.amount > 0 }
        .map { t -> t.categoryId?.let { c -> parents[c]?.let { p -> t.copy(categoryId = p) } } ?: t }
    val inRange = spend.filter { range.contains(it.time) }
    val inPrev = spend.filter { prevRange.contains(it.time) }

    // Colour follows the category: ranked once on the last 3 months, so switching periods never repaints.
    val ranking = spend.filter { it.time >= current.start.minusMonths(3).let { d -> PayMonth(d, d).startMs } }
        .groupBy { it.categoryId }.mapValues { (_, l) -> l.sumOf { it.amount } }
        .entries.sortedByDescending { it.value }.map { it.key }
    fun colorOf(cid: Long?): Color = ranking.indexOf(cid).let { i ->
        if (i !in SERIES.indices) FOLD else catMap[cid]?.color?.takeIf { it != 0L }?.let { Color(it.toInt()) } ?: SERIES[i]
    }
    fun nameOf(cid: Long?): String = catMap[cid]?.name ?: "No category"

    val total = inRange.sumOf { it.amount }
    val byCat = inRange.groupBy { it.categoryId }.mapValues { (_, l) -> l.sumOf { it.amount } }
    val slices = run {
        val main = byCat.entries.filter { colorOf(it.key) != FOLD }.sortedByDescending { it.value }
            .map { Slice(it.key, nameOf(it.key), it.value, colorOf(it.key)) }
        val rest = byCat.entries.filter { colorOf(it.key) == FOLD }.sumOf { it.value }
        if (rest > 0) main + Slice(-1, "Everything else", rest, FOLD) else main
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("This pay month", "Last pay month", "Last 3 months").forEachIndexed { i, label ->
                    FilterChip(selected = period == i, onClick = { period = i }, label = { Text(label, fontSize = 13.sp) })
                }
            }
            Text("${range.start.format(FMT)} – ${range.end.format(FMT)}", fontSize = 12.sp, color = C.grey)
        }
        item {
            Card {
                Text("Spent", fontSize = 13.sp, color = C.grey)
                Text(egp(total), fontSize = 30.sp, fontWeight = FontWeight.Bold, color = C.text)
                val prevTotal = inPrev.sumOf { it.amount }
                if (prevTotal > 0) {
                    val ch = (total - prevTotal) * 100 / prevTotal
                    Text(
                        (if (ch >= 0) "▲ $ch% more" else "▼ ${-ch}% less") + " than the period before (${money(prevTotal)})",
                        fontSize = 13.sp, color = C.grey,
                    )
                }
            }
        }
        if (total == 0L) {
            item { Card { Text("No spending in this period yet.", fontSize = 14.sp, color = C.grey, modifier = Modifier.padding(vertical = 8.dp)) } }
        } else {
            item { Card { SectionTitle("By category"); Donut(slices, total) } }
            item { Card { SectionTitle("Day by day"); DailyBars(inRange, range) } }
            if (period != 2 && budgets.isNotEmpty()) {
                item {
                    Card {
                        SectionTitle("Spent vs budget")
                        val s = BudgetMath.spent(budgets, txns, range, parents)
                        budgets.forEach { b ->
                            val sp = s[b.id] ?: 0L
                            Row(Modifier.padding(top = 8.dp)) {
                                Text(b.name, fontSize = 13.sp, color = C.text, modifier = Modifier.weight(1f))
                                Text("${money(sp)} / ${money(b.amount)}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = C.text)
                            }
                            Spacer(Modifier.height(4.dp))
                            BudgetBar(sp, b.amount, height = 8)
                        }
                    }
                }
            }
            item {
                Card {
                    SectionTitle("Category stats")
                    val prevByCat = inPrev.groupBy { it.categoryId }.mapValues { (_, l) -> l.sumOf { it.amount } }
                    val rows = inRange.groupBy { it.categoryId }.entries.sortedByDescending { e -> e.value.sumOf { it.amount } }
                    rows.forEachIndexed { i, (cid, list) ->
                        val sum = list.sumOf { it.amount }
                        val prev = prevByCat[cid] ?: 0L
                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            CategoryIcon(catMap[cid], size = 32.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(nameOf(cid), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = C.text)
                                Text(
                                    "${sum * 100 / total}% · ${list.size} payment${if (list.size == 1) "" else "s"} · avg ${money(sum / list.size)}",
                                    fontSize = 12.sp, color = C.grey,
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(money(sum), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = C.text)
                                Text(
                                    when {
                                        prev == 0L -> "new"
                                        sum >= prev -> "▲ ${(sum - prev) * 100 / prev}%"
                                        else -> "▼ ${(prev - sum) * 100 / prev}%"
                                    },
                                    fontSize = 12.sp, color = C.grey,
                                )
                            }
                        }
                        if (i < rows.lastIndex) HorizontalDivider(color = C.line)
                    }
                }
            }
            item {
                Card {
                    SectionTitle("Insights")
                    insights(inRange, inPrev, txns, budgets, range, period == 0, ::nameOf, parents).forEach { line ->
                        Row(Modifier.padding(vertical = 6.dp)) {
                            Text("•  ", fontSize = 14.sp, color = C.teal, fontWeight = FontWeight.Bold)
                            Text(line, fontSize = 14.sp, color = C.text)
                        }
                    }
                }
            }
        }
    }
}

/** Donut chart with a legend that names every slice (amount and share). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Donut(slices: List<Slice>, total: Long) {
    var picked by remember { mutableStateOf<Long?>(null) }
    val focus = slices.firstOrNull { it.key == picked }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(150.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(150.dp).semantics { contentDescription = "Pie chart of spending by category" }) {
                val stroke = size.minDimension * 0.18f
                val r = size.minDimension / 2 - stroke / 2
                var start = -90f
                val gap = if (slices.size > 1) 1.2f else 0f
                slices.forEach { s ->
                    val sweep = 360f * s.amount / total
                    drawArc(
                        color = if (picked == null || picked == s.key) s.color else s.color.copy(alpha = 0.3f),
                        startAngle = start + gap / 2, sweepAngle = (sweep - gap).coerceAtLeast(0.5f), useCenter = false,
                        topLeft = Offset(center.x - r, center.y - r), size = Size(r * 2, r * 2), style = Stroke(stroke),
                    )
                    start += sweep
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(focus?.let { "${it.amount * 100 / total}%" } ?: "Total", fontSize = 12.sp, color = C.grey)
                Text(money(focus?.amount ?: total), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = C.text)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            slices.forEach { s ->
                Row(
                    Modifier.fillMaxWidth().clickable { picked = if (picked == s.key) null else s.key }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(s.color))
                    Spacer(Modifier.width(8.dp))
                    Text(s.name, fontSize = 13.sp, color = C.text, modifier = Modifier.weight(1f), maxLines = 1)
                    Text("${s.amount * 100 / total}%", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = C.text)
                }
            }
        }
    }
    Text("Tap a category to highlight it.", fontSize = 11.sp, color = C.grey, modifier = Modifier.padding(top = 6.dp))
}

/** One bar per day, with a dashed line at the daily average. Tap a bar to see its amount. */
@Composable
private fun DailyBars(txns: List<Txn>, range: PayMonth) {
    val today = LocalDate.now()
    val last = if (range.end.isAfter(today)) today else range.end
    val days = (ChronoUnit.DAYS.between(range.start, last).toInt() + 1).coerceAtLeast(1)
    val perDay = LongArray(days)
    txns.forEach { t ->
        val i = ChronoUnit.DAYS.between(range.start, localDate(t.time)).toInt()
        if (i in 0 until days) perDay[i] += t.amount
    }
    val max = (perDay.maxOrNull() ?: 0L).coerceAtLeast(1L)
    val avg = perDay.sum() / days
    var sel by remember(range.start, days) { mutableIntStateOf(-1) }
    val label = if (sel in 0 until days) "${range.start.plusDays(sel.toLong()).format(FMT)}: ${egp(perDay[sel])}" else "Daily average ${egp(avg)}"
    Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = C.text, modifier = Modifier.padding(bottom = 6.dp))
    Row {
        Canvas(
            Modifier.weight(1f).height(120.dp)
                .semantics { contentDescription = "Daily spending bars" }
                .pointerInput(days) {
                    detectTapGestures { p -> val i = (p.x / (size.width.toFloat() / days)).toInt(); sel = if (sel == i) -1 else i }
                },
        ) {
            val slot = size.width / days
            val w = (slot - 2.dp.toPx()).coerceIn(1f, 18.dp.toPx())
            for (i in 0 until days) {
                val h = size.height * perDay[i] / max
                if (h <= 0f) continue
                val x = i * slot + (slot - w) / 2
                drawRoundRect(
                    color = if (sel == -1 || sel == i) BAR else BAR.copy(alpha = 0.35f),
                    topLeft = Offset(x, size.height - h), size = Size(w, h),
                    cornerRadius = CornerRadius(minOf(4.dp.toPx(), w / 2)),
                )
            }
            val y = size.height - size.height * avg / max
            drawLine(Color(0xFF6B7280), Offset(0f, y), Offset(size.width, y), strokeWidth = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)))
            drawLine(Color(0xFFE5E7EB), Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1.dp.toPx())
        }
        Column(Modifier.height(120.dp).padding(start = 6.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Text(money(max), fontSize = 10.sp, color = C.grey)
            Text("0", fontSize = 10.sp, color = C.grey)
        }
    }
    Row(Modifier.fillMaxWidth()) {
        Text(range.start.format(FMT), fontSize = 10.sp, color = C.grey, modifier = Modifier.weight(1f))
        Text(last.format(FMT), fontSize = 10.sp, color = C.grey)
    }
}

/** Plain-language findings for the period. */
private fun insights(
    spend: List<Txn>, prev: List<Txn>, all: List<Txn>, budgets: List<com.moneytracker.app.data.Budget>,
    range: PayMonth, isCurrent: Boolean, nameOf: (Long?) -> String, parents: Map<Long, Long>,
): List<String> {
    val out = mutableListOf<String>()
    val total = spend.sumOf { it.amount }
    if (total == 0L) return out
    val today = LocalDate.now()

    if (isCurrent) {
        val daysSoFar = (ChronoUnit.DAYS.between(range.start, today).toInt() + 1).coerceAtLeast(1)
        val daysTotal = ChronoUnit.DAYS.between(range.start, range.end).toInt() + 1
        val projected = total / daysSoFar * daysTotal
        val budgeted = budgets.sumOf { it.amount }
        out += "At this pace you'll spend about ${egp(projected)} by payday" +
            (if (budgeted > 0) " (budgets: ${money(budgeted)})." else ".")
        val left = daysTotal - daysSoFar
        val spentPer = BudgetMath.spent(budgets, all, range, parents)
        budgets.filter { it.amount > 0 && (spentPer[it.id] ?: 0) * 100 / it.amount >= 80 }.forEach { b ->
            out += "${b.name} is ${(spentPer[b.id] ?: 0) * 100 / b.amount}% used with $left day${if (left == 1) "" else "s"} left."
        }
    }
    val income = BudgetMath.income(all, range)
    if (income > 0) out += "You've spent ${total * 100 / income}% of this period's income (${money(income)})."

    spend.groupBy { it.categoryId }.maxByOrNull { e -> e.value.sumOf { it.amount } }?.let { (cid, l) ->
        out += "Most went to ${nameOf(cid)}: ${money(l.sumOf { it.amount })} (${l.sumOf { it.amount } * 100 / total}%)."
    }
    spend.filter { !(it.merchant ?: it.note).isNullOrBlank() }
        .groupBy { (it.merchant ?: it.note).trim().uppercase() }
        .maxByOrNull { e -> e.value.sumOf { it.amount } }
        ?.let { (_, l) ->
            val n = (l.first().merchant ?: l.first().note).trim()
            out += "Top shop: $n, ${l.size} time${if (l.size == 1) "" else "s"}, ${money(l.sumOf { it.amount })} in total."
        }
    spend.maxByOrNull { it.amount }?.let { t ->
        val what = listOfNotNull(t.merchant, t.note.ifBlank { null }).firstOrNull() ?: nameOf(t.categoryId)
        out += "Biggest single spending: ${egp(t.amount)} on $what (${localDate(t.time).format(FMT)})."
    }
    val fees = spend.filter { nameOf(it.categoryId) == "Bank fees" }.sumOf { it.amount }
    if (fees > 0) out += "Bank fees: ${egp(fees)}."
    spend.groupBy { localDate(it.time).dayOfWeek }.maxByOrNull { e -> e.value.sumOf { it.amount } }?.let { (d, _) ->
        out += "You spend most on ${d.getDisplayName(TextStyle.FULL, Locale.ENGLISH)}s."
    }
    val prevTotal = prev.sumOf { it.amount }
    if (prevTotal > 0) {
        val prevCat = prev.groupBy { it.categoryId }.mapValues { (_, l) -> l.sumOf { it.amount } }
        spend.groupBy { it.categoryId }.mapValues { (_, l) -> l.sumOf { it.amount } }
            .map { (cid, s) -> cid to (s - (prevCat[cid] ?: 0L)) }
            .maxByOrNull { it.second }?.takeIf { it.second > 0 }
            ?.let { (cid, d) -> out += "Biggest increase: ${nameOf(cid)}, up ${money(d)} from the period before." }
    }
    return out
}
