package com.moneytracker.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moneytracker.app.data.Budget
import com.moneytracker.app.data.BudgetMath
import com.moneytracker.app.data.MoneyDao
import com.moneytracker.app.data.Settings
import com.moneytracker.app.voice.VoiceDraft
import com.moneytracker.app.voice.VoiceInbox
import kotlinx.coroutines.launch

/** Add or change a budget. Also shows this month's spending counted in it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditBudgetScreen(dao: MoneyDao, id: Long, onOpenTxn: (Long) -> Unit, onSpendAll: () -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    val cats by remember { dao.categories() }.collectAsState(initial = emptyList())
    val allCats by remember { dao.allCategories() }.collectAsState(initial = emptyList())
    val accounts by remember { dao.accounts() }.collectAsState(initial = emptyList())
    val budgets by remember { dao.budgets() }.collectAsState(initial = emptyList())
    val txns by remember { dao.transactions() }.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var existing by remember { mutableStateOf<Budget?>(null) }
    var name by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf(setOf<Long>()) }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(id) {
        if (id != 0L) dao.budget(id)?.let { b ->
            existing = b; name = b.name; amount = amountInput(b.amount); picked = b.categories()
        }
    }
    val parsed = parseAmount(amount)
    val canSave = name.isNotBlank() && parsed != null
    val month = BudgetMath.payMonth(Settings.payday(context))
    val counted = existing?.let { b -> txns.filter { month.contains(it.time) && BudgetMath.budgetFor(it, budgets, BudgetMath.parentsOf(allCats))?.id == b.id } }.orEmpty()
    val spent = counted.sumOf { it.amount }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onDone) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
            Text(if (id == 0L) "New budget" else "Budget", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = C.text, modifier = Modifier.weight(1f))
            if (id != 0L) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, contentDescription = "Delete budget", tint = C.owed) }
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name, e.g. Groceries or Gift for Mama") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                value = amount, onValueChange = { v -> amount = v.filter { it.isDigit() || it == '.' } },
                label = { Text("Monthly limit (${Currency.symbol})") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth(),
            )
            Text("Count these categories automatically (optional)", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = C.grey)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                cats.filter { it.parentId == null }.forEach { c ->
                    FilterChip(selected = c.id in picked, onClick = { picked = if (c.id in picked) picked - c.id else picked + c.id }, label = { Text(c.name) })
                }
            }
            Text("You can also count any spending against this budget from Activity: open it and pick this budget.", fontSize = 12.sp, color = C.grey)

            existing?.let { b ->
                Card {
                    SectionTitle("This month")
                    Text("${money(spent)} of ${money(b.amount)}", fontSize = 13.sp, color = C.grey, modifier = Modifier.padding(bottom = 6.dp))
                    BudgetBar(spent, b.amount)
                    if (b.amount - spent > 0) {
                        OutlinedButton(
                            onClick = {
                                VoiceInbox.draft = VoiceDraft(b.amount - spent, b.name, null, null, "")
                                VoiceInbox.budgetId = b.id
                                onSpendAll()
                            },
                            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                        ) { Text("Spend the rest at once (${money(b.amount - spent)})") }
                    }
                    val accMap = accounts.associateBy { it.id }
                    val catMap = allCats.associateBy { it.id }
                    counted.forEachIndexed { i, t -> TxnRow(t, accMap, catMap, showDivider = i < counted.lastIndex) { onOpenTxn(t.id) } }
                }
            }
        }
        Button(
            onClick = {
                val amt = parsed ?: return@Button
                scope.launch {
                    val ids = picked.sorted().joinToString(",")
                    val old = existing
                    if (old == null) dao.insertBudget(Budget(name = name.trim(), amount = amt, categoryIds = ids, sortOrder = (dao.budgetsNow().maxOfOrNull { it.sortOrder } ?: 0) + 1))
                    else dao.updateBudget(old.copy(name = name.trim(), amount = amt, categoryIds = ids))
                    onDone()
                }
            },
            enabled = canSave,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = C.teal),
            modifier = Modifier.fillMaxWidth().padding(16.dp).height(54.dp),
        ) { Text(if (canSave) "Save" else "Enter a name and limit", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this budget?") },
            text = { Text("Your spending stays. It just won't be counted against this budget.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    existing?.let { b -> scope.launch { dao.unlinkBudget(b.id); dao.deleteBudget(b); onDone() } }
                }) { Text("Delete", color = C.owed) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}
