package com.moneytracker.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moneytracker.app.data.Duplicates
import com.moneytracker.app.data.MoneyDao
import com.moneytracker.app.data.TxnKind
import kotlinx.coroutines.launch

/** Bank messages the app wasn't sure about. Tap one to fix it, or "Looks right" to accept it. */
@Composable
fun ToCheckScreen(dao: MoneyDao, onOpenTxn: (Long) -> Unit, onBack: () -> Unit) {
    val items by remember { dao.toCheck() }.collectAsState(initial = emptyList())
    val accounts by remember { dao.accounts() }.collectAsState(initial = emptyList())
    val cats by remember { dao.allCategories() }.collectAsState(initial = emptyList())
    val accMap = accounts.associateBy { it.id }
    val catMap = cats.associateBy { it.id }
    val all by remember { dao.transactions() }.collectAsState(initial = emptyList())
    val byId = all.associateBy { it.id }
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
            Text("To check", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = C.text)
        }
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (items.isEmpty()) item { Card { Text("All clear. Nothing to check.", fontSize = 14.sp, color = C.grey, modifier = Modifier.padding(vertical = 8.dp)) } }
            items(items, key = { it.id }) { t ->
                Card(Modifier.clickable { onOpenTxn(t.id) }) {
                    Text(
                        t.review ?: "",
                        fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = C.amberText,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(C.amberBg).padding(8.dp),
                    )
                    val bank = t.dupOf?.takeIf { it > 0 }?.let { byId[it] }
                    if (bank != null) {
                        Text("You added", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = C.grey)
                        TxnRow(t, accMap, catMap, showDivider = false) { onOpenTxn(t.id) }
                        Text("Bank message", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = C.grey)
                        TxnRow(bank, accMap, catMap, showDivider = false) { onOpenTxn(bank.id) }
                        Text("Merge keeps the bank's amount and time with your category and note.", fontSize = 12.sp, color = C.grey)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { scope.launch { Duplicates.keepBoth(dao, t) } }) { Text("Keep both") }
                            TextButton(onClick = { scope.launch { Duplicates.merge(dao, t) } }) { Text("Merge") }
                        }
                    } else {
                        TxnRow(t, accMap, catMap, showDivider = false) { onOpenTxn(t.id) }
                        t.smsText?.let {
                            Text(it, fontSize = 12.sp, color = C.grey, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { onOpenTxn(t.id) }) { Text("Fix") }
                            if (t.amount > 0 && (t.kind != TxnKind.EXPENSE || t.categoryId != null)) {
                                TextButton(onClick = { scope.launch { dao.updateTxn(t.copy(review = null)) } }) { Text("Looks right") }
                            }
                        }
                    }
                }
            }
        }
    }
}
