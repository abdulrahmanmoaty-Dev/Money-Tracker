package com.moneytracker.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moneytracker.app.data.MoneyDao
import com.moneytracker.app.data.TxnKind

@Composable
fun ActivityScreen(dao: MoneyDao, onOpenTxn: (Long) -> Unit) {
    val accounts by remember { dao.accounts() }.collectAsState(initial = emptyList())
    val txns by remember { dao.transactions() }.collectAsState(initial = emptyList())
    val cats by remember { dao.allCategories() }.collectAsState(initial = emptyList())
    val accMap = accounts.associateBy { it.id }
    val catMap = cats.associateBy { it.id }
    val byDay = txns.groupBy { localDate(it.time) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { ScreenTitle("Activity", "Tap any line to change or delete it") }
        if (txns.isEmpty()) {
            item { Card { Text("Nothing recorded yet.", fontSize = 14.sp, color = C.grey, modifier = Modifier.padding(vertical = 8.dp)) } }
        }
        byDay.forEach { (day, list) ->
            item(key = day.toString()) {
                val spent = list.filter { it.kind == TxnKind.EXPENSE }.sumOf { it.amount }
                Card {
                    androidx.compose.foundation.layout.Row {
                        Text(dayLabel(day), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = C.text, modifier = Modifier.weight(1f))
                        if (spent > 0) Text("Spent " + money(spent), fontSize = 13.sp, color = C.grey)
                    }
                    list.forEachIndexed { i, t ->
                        TxnRow(t, accMap, catMap, showDivider = i < list.lastIndex) { onOpenTxn(t.id) }
                    }
                }
            }
        }
    }
}

@Composable
fun ComingSoon(title: String, text: String) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { ScreenTitle(title) }
        item { Card { Text(text, fontSize = 14.sp, color = C.grey, modifier = Modifier.padding(vertical = 8.dp)) } }
    }
}
