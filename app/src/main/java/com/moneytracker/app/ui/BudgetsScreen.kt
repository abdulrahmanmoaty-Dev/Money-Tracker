package com.moneytracker.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moneytracker.app.data.Budget
import com.moneytracker.app.data.BudgetMath
import com.moneytracker.app.data.MoneyDao
import com.moneytracker.app.data.Settings
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Colour for a budget bar: green under 80%, amber 80–100%, red over. */
fun budgetColor(spent: Long, limit: Long): Color = when {
    limit <= 0 -> C.grey
    spent > limit -> Color(0xFFDC2626)
    spent * 100 / limit >= 80 -> C.amber
    else -> C.teal
}

@Composable
fun BudgetBar(spent: Long, limit: Long, track: Color = Color(0xFFE5E7EB), height: Int = 10) {
    val frac = if (limit <= 0) 0f else (spent.toFloat() / limit).coerceIn(0f, 1f)
    Box(Modifier.fillMaxWidth().height(height.dp).clip(RoundedCornerShape((height / 2).dp)).background(track)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(frac).clip(RoundedCornerShape((height / 2).dp)).background(budgetColor(spent, limit)))
    }
}

private val DAY_FMT = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

@Composable
fun BudgetsScreen(dao: MoneyDao, onEdit: (Long) -> Unit) {
    val context = LocalContext.current
    val budgets by remember { dao.budgets() }.collectAsState(initial = emptyList())
    val txns by remember { dao.transactions() }.collectAsState(initial = emptyList())
    val allCats by remember { dao.allCategories() }.collectAsState(initial = emptyList())
    var payday by remember { mutableIntStateOf(Settings.payday(context)) }
    var askPayday by remember { mutableStateOf(false) }
    val month = BudgetMath.payMonth(payday)
    val spent = BudgetMath.spent(budgets, txns, month, BudgetMath.parentsOf(allCats))
    val income = BudgetMath.income(txns, month)
    val planned = budgets.sumOf { it.amount }
    val left = income - planned
    val totalSpent = spent.values.sum()

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            ScreenTitle("Budgets", "${month.start.format(DAY_FMT)} – ${month.end.format(DAY_FMT)} · resets on payday")
        }
        if (payday == 0) {
            item {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.amberBg).clickable { askPayday = true }.padding(14.dp),
                ) {
                    Column {
                        Text("Set your payday", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = C.amberText)
                        Text("Your budget month starts on the day your salary arrives. Tap to set it.", fontSize = 13.sp, color = C.amberText)
                    }
                }
            }
        }
        item {
            Card {
                SumRow("Income this month", money(income), C.income)
                SumRow("Budgeted", "− " + money(planned), C.text)
                androidx.compose.material3.HorizontalDivider(color = C.line, modifier = Modifier.padding(vertical = 6.dp))
                SumRow(if (left >= 0) "Left unplanned" else "Budgets are more than income by", money(kotlin.math.abs(left)), if (left >= 0) C.teal else Color(0xFFDC2626), bold = true)
                if (planned > 0) {
                    Text("Spent ${money(totalSpent)} of ${money(planned)} budgeted", fontSize = 12.sp, color = C.grey, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
                    BudgetBar(totalSpent, planned)
                }
                Text(
                    "Payday: " + (if (payday == 0) "not set" else "day $payday") + " · change",
                    fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = C.teal,
                    modifier = Modifier.padding(top = 10.dp).clickable { askPayday = true },
                )
            }
        }
        if (budgets.isEmpty()) {
            item { Card { Text("No budgets yet. Add one for each spending goal, e.g. Groceries 4,000.", fontSize = 14.sp, color = C.grey, modifier = Modifier.padding(vertical = 8.dp)) } }
        }
        items(budgets, key = { it.id }) { b -> BudgetCard(b, spent[b.id] ?: 0L) { onEdit(b.id) } }
        item {
            Button(
                onClick = { onEdit(0L) },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = C.teal),
                modifier = Modifier.fillMaxWidth().height(54.dp),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Text("  Add budget", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }

    if (askPayday) {
        var text by remember { mutableStateOf(if (payday == 0) "" else payday.toString()) }
        AlertDialog(
            onDismissRequest = { askPayday = false },
            title = { Text("Payday") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Which day of the month does your salary usually arrive?", fontSize = 14.sp)
                    OutlinedTextField(
                        value = text, onValueChange = { v -> text = v.filter { it.isDigit() }.take(2) },
                        label = { Text("Day (1–31)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                }
            },
            confirmButton = {
                TextButton(enabled = text.toIntOrNull() in 1..31, onClick = {
                    val d = text.toInt(); Settings.setPayday(context, d); payday = d; askPayday = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { askPayday = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SumRow(label: String, value: String, color: Color, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 14.sp, color = C.text, modifier = Modifier.weight(1f), fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
        Text(value, fontSize = if (bold) 18.sp else 15.sp, fontWeight = FontWeight.Bold, color = color)
    }
}

@Composable
fun BudgetCard(b: Budget, spent: Long, onClick: () -> Unit) {
    val left = b.amount - spent
    val pct = if (b.amount > 0) spent * 100 / b.amount else 0
    Card(Modifier.clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(b.name, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = C.text, modifier = Modifier.weight(1f))
            Text("$pct%", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = budgetColor(spent, b.amount))
        }
        Text("${money(spent)} of ${money(b.amount)}", fontSize = 13.sp, color = C.grey, modifier = Modifier.padding(bottom = 6.dp))
        BudgetBar(spent, b.amount)
        Text(
            if (left >= 0) "${money(left)} left" else "Over by ${money(-left)}",
            fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = budgetColor(spent, b.amount), modifier = Modifier.padding(top = 6.dp),
        )
    }
}
