package com.moneytracker.app.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moneytracker.app.data.MoneyDao
import com.moneytracker.app.data.Rule
import com.moneytracker.app.data.merchantKey
import com.moneytracker.app.data.matchRule
import com.moneytracker.app.voice.VoiceInbox
import com.moneytracker.app.data.BudgetMath
import com.moneytracker.app.data.Settings
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import com.moneytracker.app.data.Txn
import com.moneytracker.app.data.TxnKind
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/** Add a new spending (id = 0) or change / delete an existing one. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun EditTxnScreen(dao: MoneyDao, id: Long, onTeach: (Long) -> Unit = {}, onDone: () -> Unit) {
    val accounts by remember { dao.accounts() }.collectAsState(initial = emptyList())
    val cats by remember { dao.categories() }.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()

    var existing by remember { mutableStateOf<Txn?>(null) }
    var amount by remember { mutableStateOf("") }
    var accountId by remember { mutableLongStateOf(0L) }
    var categoryId by remember { mutableLongStateOf(0L) }
    var kind by remember { mutableStateOf(TxnKind.EXPENSE) }
    var toAccountId by remember { mutableLongStateOf(0L) }
    var note by remember { mutableStateOf("") }
    var time by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showDate by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    // A sentence from the mic, if this screen was opened by voice.
    val voice = remember { if (id == 0L) VoiceInbox.draft.also { VoiceInbox.draft = null } else null }
    val context = LocalContext.current
    val budgets by remember { dao.budgets() }.collectAsState(initial = emptyList())
    val allTxns by remember { dao.transactions() }.collectAsState(initial = emptyList())
    /** 0 = count automatically by category. */
    var budgetId by remember { mutableLongStateOf(if (id == 0L) (VoiceInbox.budgetId ?: 0L).also { VoiceInbox.budgetId = null } else 0L) }
    var overWarning by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(id) {
        if (id != 0L) {
            dao.txn(id)?.let { t ->
                existing = t
                amount = amountInput(t.amount)
                accountId = t.accountId
                categoryId = t.categoryId ?: 0L
                kind = t.kind
                toAccountId = t.toAccountId ?: 0L
                budgetId = t.budgetId ?: 0L
                note = t.note
                time = t.time
            }
        } else if (voice != null) {
            voice.amount?.let { amount = amountInput(it) }
            note = voice.merchant
            val accs = dao.accountsNow()
            voice.accountId?.let { vid -> accs.firstOrNull { it.id == vid }?.let { accountId = it.id } }
            val catsNow = dao.categoriesNow().filter { !it.archived }
            val byName = voice.categoryName?.let { n -> catsNow.firstOrNull { it.name == n } }
            val byRule = if (voice.merchant.isNotBlank()) matchRule(voice.merchant, dao.rulesNow()) else null
            (byName?.id ?: byRule?.categoryId?.takeIf { cid -> catsNow.any { it.id == cid } })?.let { categoryId = it }
            if (voice.amount == null) runCatching { focus.requestFocus() }
        } else {
            runCatching { focus.requestFocus() }
        }
    }
    // New spending starts on your first account (change the order in Settings > Customize Home).
    LaunchedEffect(accounts) {
        if (id == 0L && accountId == 0L && accounts.isNotEmpty()) {
            accountId = accounts.first().id
        }
    }

    val parsed = parseAmount(amount)
    val isTransfer = kind == TxnKind.TRANSFER
    val isIncome = kind == TxnKind.INCOME
    val canSave = parsed != null && accountId != 0L && when (kind) {
        TxnKind.TRANSFER -> toAccountId != 0L && toAccountId != accountId
        TxnKind.INCOME -> true
        else -> categoryId != 0L
    }

    val save: (Boolean) -> Unit = save@{ force ->
                val amt = parsed ?: return@save
                scope.launch {
                    val t = Txn(
                        id = existing?.id ?: 0L,
                        kind = kind,
                        amount = amt,
                        accountId = accountId,
                        toAccountId = if (kind == TxnKind.TRANSFER) toAccountId else null,
                        categoryId = if (kind == TxnKind.EXPENSE) categoryId else null,
                        note = note.trim(),
                        time = time,
                        source = existing?.source ?: if (voice != null) "VOICE" else "MANUAL",
                        merchant = if (voice != null && kind == TxnKind.EXPENSE) note.trim().ifBlank { null } else null,
                        budgetId = if (kind == TxnKind.EXPENSE && budgetId != 0L) budgetId else null,
                    )
                    // Warn before going over a budget (asked once; "Save anyway" skips this).
                    if (!force && com.moneytracker.app.data.Settings.budgetsEnabled(context)) {
                        val month = BudgetMath.payMonth(Settings.payday(context))
                        val w = BudgetMath.warning(t, existing, budgets, allTxns, month, BudgetMath.parentsOf(cats))
                        if (w != null && w.contains("over budget")) { overWarning = w; return@launch }
                    }
                    val old = existing
                    if (old == null) {
                        val newId = dao.insertTxn(t)
                        t.merchant?.let { learn(dao, it, categoryId) }
                        // Same purchase already came in by bank SMS? Ask in To check.
                        if (com.moneytracker.app.data.Settings.duplicateCheck(context)) com.moneytracker.app.data.Duplicates.check(dao, t.copy(id = newId))?.let {
                            com.moneytracker.app.sms.SmsNotify.show(context, listOf(com.moneytracker.app.sms.Outcome(duplicate = it)))
                        }
                    } else {
                        // Saving a checked item clears it from "To check".
                        dao.updateTxn(t.copy(merchant = old.merchant, smsRef = old.smsRef, smsAmount = old.smsAmount, smsText = old.smsText, review = null, dupOf = old.dupOf?.let { -kotlin.math.abs(it) }))
                        // Remember the shop's category for next time.
                        val m = old.merchant
                        if (m != null && kind == TxnKind.EXPENSE) learn(dao, m, categoryId)
                    }
                    onDone()
                }
            }

    Column(Modifier.fillMaxSize().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onDone) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
            Text(
                when {
                    id == 0L -> "Add"
                    existing?.review != null -> "Check"
                    isTransfer -> "Change transfer"
                    isIncome -> "Change income"
                    else -> "Change spending"
                },
                fontSize = 20.sp, fontWeight = FontWeight.Bold, color = C.text, modifier = Modifier.weight(1f),
            )
            if (id != 0L) {
                IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = C.owed) }
            }
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            existing?.review?.let { reason ->
                Text(
                    reason, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = C.amberText,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(C.amberBg).padding(10.dp),
                )
            }
            existing?.smsText?.let { Text(it, fontSize = 12.sp, color = C.grey) }
            existing?.takeIf { it.smsText != null && it.review != null }?.let { t ->
                androidx.compose.material3.OutlinedButton(onClick = { onTeach(t.id) }) { Text("Teach this message") }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = kind == TxnKind.EXPENSE, onClick = { kind = TxnKind.EXPENSE }, label = { Text("Spending") })
                FilterChip(selected = isTransfer, onClick = {
                    // Money that came IN becomes the "To" side of a transfer.
                    if (kind == TxnKind.INCOME) { toAccountId = accountId; accountId = 0L }
                    kind = TxnKind.TRANSFER
                }, label = { Text("Transfer between my accounts") })
                if (existing != null) FilterChip(selected = isIncome, onClick = { kind = TxnKind.INCOME }, label = { Text("Income") })
            }
            OutlinedTextField(
                value = amount,
                onValueChange = { v -> amount = v.filter { it.isDigit() || it == '.' } },
                label = { Text("Amount (${Currency.symbol})") },
                singleLine = true,
                textStyle = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )

            voice?.takeIf { it.heard.isNotBlank() }?.let { Text("Heard: \"${it.heard}\"", fontSize = 12.sp, color = C.grey) }
            Label(if (isTransfer) "From" else if (isIncome) "Received into" else "Paid from")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                accounts.forEach { a ->
                    FilterChip(selected = accountId == a.id, onClick = { accountId = a.id; if (toAccountId == a.id) toAccountId = 0L }, label = { Text(a.name) })
                }
            }

            if (isTransfer) {
                Label("To")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    accounts.filter { it.id != accountId }.forEach { a ->
                        FilterChip(selected = toAccountId == a.id, onClick = { toAccountId = a.id }, label = { Text(a.name) })
                    }
                }
                Text("A transfer moves your own money. It is never counted as spending.", fontSize = 12.sp, color = C.grey)
            } else if (!isIncome) {
                Label("Category")
                CategoryPicker(cats, categoryId) { categoryId = it }
                if (budgets.isNotEmpty() && com.moneytracker.app.data.Settings.budgetsEnabled(context)) {
                    Label("Count against budget")
                    val auto = budgets.firstOrNull { categoryId != 0L && categoryId in it.categories() }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = budgetId == 0L, onClick = { budgetId = 0L },
                            label = { Text(if (auto != null) "Auto (${auto.name})" else "Auto (none)") },
                        )
                        budgets.forEach { b ->
                            FilterChip(selected = budgetId == b.id, onClick = { budgetId = b.id }, label = { Text(b.name) })
                        }
                    }
                }
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text(if (isTransfer) "Note (optional), e.g. ATM" else "Shop or note (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                Modifier.fillMaxWidth().clickable { showDate = true }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Date", fontSize = 14.sp, color = C.grey, modifier = Modifier.weight(1f))
                Text(dayLabel(localDate(time)), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = C.teal)
            }
        }
        Button(
            onClick = { save(false) },
            enabled = canSave,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = C.teal),
            modifier = Modifier.fillMaxWidth().padding(16.dp).height(54.dp),
        ) {
            Text(
                when {
                    canSave -> "Save"
                    isTransfer -> "Enter amount and pick both accounts"
                    isIncome -> "Enter amount"
                    else -> "Enter amount and pick a category"
                }, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
    }

    if (showDate) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = localDate(time).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { ms ->
                        val d = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                        time = if (d == LocalDate.now()) System.currentTimeMillis()
                        else d.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                    }
                    showDate = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showDate = false }) { Text("Cancel") } },
        ) { DatePicker(state = state) }
    }

    overWarning?.let { w ->
        AlertDialog(
            onDismissRequest = { overWarning = null },
            title = { Text("Over budget") },
            text = { Text(w) },
            confirmButton = { TextButton(onClick = { overWarning = null; save(true) }) { Text("Save anyway") } },
            dismissButton = { TextButton(onClick = { overWarning = null }) { Text("Cancel") } },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this entry?") },
            text = { Text("It will be removed and balances will update.") },
            confirmButton = {
                TextButton(onClick = {
                    val t = existing
                    confirmDelete = false
                    if (t != null) scope.launch { dao.deleteTxn(t); onDone() }
                }) { Text("Delete", color = C.owed) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Label(text: String) {
    Text(text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = C.grey)
}

private suspend fun learn(dao: MoneyDao, merchant: String, categoryId: Long) = com.moneytracker.app.data.learnShop(dao, merchant, categoryId)

/** Main categories as a grid of 3 icon cards; tapping one shows its subcategories underneath. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryPicker(cats: List<com.moneytracker.app.data.Category>, selected: Long, onPick: (Long) -> Unit) {
    val byId = cats.associateBy { it.id }
    val mains = cats.filter { it.parentId == null }
    val selMain = byId[selected]?.let { it.parentId ?: it.id } ?: 0L
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        mains.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { c ->
                    val sel = c.id == selMain
                    val col = catColor(c)
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                            .background(if (sel) col.copy(alpha = 0.22f) else androidx.compose.ui.graphics.Color.White)
                            .border(if (sel) 2.dp else 1.dp, if (sel) col else C.line, RoundedCornerShape(14.dp))
                            .clickable { onPick(c.id) }
                            .padding(vertical = 10.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CategoryIcon(c, size = 40.dp)
                        Text(
                            c.name, fontSize = 12.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium, color = C.text,
                            maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
                repeat(3 - row.size) { androidx.compose.foundation.layout.Spacer(Modifier.weight(1f)) }
            }
        }
        val subs = cats.filter { it.parentId == selMain && selMain != 0L }
        if (subs.isNotEmpty()) {
            val main = byId[selMain]
            Text("${main?.name ?: ""}: pick one (optional)", fontSize = 12.sp, color = C.grey)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = selected == selMain, onClick = { onPick(selMain) }, label = { Text("All ${main?.name ?: ""}") })
                subs.forEach { sc ->
                    FilterChip(
                        selected = selected == sc.id, onClick = { onPick(sc.id) },
                        label = { Text("${sc.icon} ${sc.name}") },
                    )
                }
            }
        }
    }
}
