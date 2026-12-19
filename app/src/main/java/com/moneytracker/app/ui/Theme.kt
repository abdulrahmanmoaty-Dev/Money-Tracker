package com.moneytracker.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moneytracker.app.data.Account
import com.moneytracker.app.data.Category
import com.moneytracker.app.data.Txn
import com.moneytracker.app.data.TxnKind

/** Colours from the Claude Design screens. */
object C {
    val bg = Color(0xFFF4F5F7)
    val card = Color.White
    val dark = Color(0xFF0F172A)
    val darkBar = Color(0xFF334155)
    val mint = Color(0xFF5EEAD4)
    val teal = Color(0xFF0F766E)
    val tealSoft = Color(0xFFCCFBF1)
    val text = Color(0xFF111827)
    val grey = Color(0xFF4B5563)
    val line = Color(0xFFEEF0F3)
    val owed = Color(0xFF9A3412)
    val income = Color(0xFF1E40AF)
    val amberBg = Color(0xFFFEF3C7)
    val amberText = Color(0xFF78350F)
    val amber = Color(0xFFF59E0B)
}

@Composable
fun MoneyTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = C.teal,
            onPrimary = Color.White,
            secondaryContainer = C.tealSoft,
            onSecondaryContainer = C.text,
            background = C.bg,
            surface = Color.White,
            onSurface = C.text,
            surfaceContainerHigh = Color.White,
            surfaceContainerHighest = Color.White,
        ),
        content = content,
    )
}

@Composable
fun ScreenTitle(title: String, subtitle: String? = null) {
    Column {
        Text(title, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = C.text)
        if (subtitle != null) Text(subtitle, fontSize = 13.sp, color = C.grey)
    }
}

@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(C.card)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        content = content,
    )
}

@Composable
fun SectionTitle(text: String) {
    Text(text, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = C.text, modifier = Modifier.padding(bottom = 4.dp))
}

/** One line in a list of transactions. */
@Composable
fun TxnRow(
    t: Txn,
    accounts: Map<Long, Account>,
    categories: Map<Long, Category>,
    showDivider: Boolean,
    onClick: () -> Unit,
) {
    val title = when (t.kind) {
        TxnKind.EXPENSE -> com.moneytracker.app.data.categoryLabel(t.categoryId, categories) ?: "Spending"
        TxnKind.INCOME -> "Income"
        else -> "Transfer"
    }
    val acc = if (t.kind == TxnKind.TRANSFER) {
        (accounts[t.accountId]?.name ?: "?") + " → " + (accounts[t.toAccountId]?.name ?: "?")
    } else accounts[t.accountId]?.name ?: ""
    val sub = listOf(acc, t.merchant ?: "", t.note, timeLabel(t.time)).filter { it.isNotBlank() }.joinToString(" · ")
    val (amountText, color) = when (t.kind) {
        TxnKind.EXPENSE -> "−" + money(t.amount) to C.text
        TxnKind.INCOME -> "+" + money(t.amount) to C.income
        else -> money(t.amount) to C.grey
    }
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when (t.kind) {
                TxnKind.EXPENSE -> CategoryIcon(categories[t.categoryId])
                TxnKind.INCOME -> IconTile("💰", C.income)
                else -> IconTile("🔁", C.grey)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = C.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (t.review != null) {
                        Text("  To check", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = C.amberText)
                    }
                }
                Text(sub, fontSize = 12.sp, color = C.grey, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(12.dp))
            Text(amountText, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = color)
        }
        if (showDivider) HorizontalDivider(color = C.line)
    }
}

val gap10 = Arrangement.spacedBy(10.dp)
