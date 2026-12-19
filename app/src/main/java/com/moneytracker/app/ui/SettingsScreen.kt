package com.moneytracker.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moneytracker.app.data.HomeLayout
import com.moneytracker.app.data.MoneyDao
import kotlinx.coroutines.launch

/** Settings: features, bank SMS, categories, and how Home looks. */
@Composable
fun SettingsScreen(onCategories: () -> Unit, onHome: () -> Unit, onFeatures: () -> Unit, onSms: () -> Unit, onTutorial: () -> Unit, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        TopBar("Settings", onBack)
        Column(Modifier.padding(horizontal = 16.dp)) {
            Card {
                SettingRow("⚙️", C.grey, "Features", "Turn parts of the app on or off, currency, voice language", onFeatures)
                HorizontalDivider(color = C.line)
                SettingRow("✉️", C.owed, "Bank SMS", "Teach the app your bank's messages", onSms)
                HorizontalDivider(color = C.line)
                SettingRow("🏷️", C.teal, "Categories", "Colours, icons and subcategories", onCategories)
                HorizontalDivider(color = C.line)
                SettingRow("🏠", C.income, "Customize Home", "Order and size of sections, order of accounts", onHome)
                HorizontalDivider(color = C.line)
                SettingRow("🎓", C.amber, "How the app works", "See the tutorial again", onTutorial)
            }
        }
    }
}

/** Every feature can be turned on or off. Changes apply right away. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun FeaturesScreen(onChanged: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val S = com.moneytracker.app.data.Settings
    var currency by remember { mutableStateOf(S.currency(context)) }
    var payday by remember { mutableStateOf(S.payday(context).takeIf { it > 0 }?.toString() ?: "") }
    var lang by remember { mutableStateOf(S.voiceLanguage(context)) }
    var sms by remember { mutableStateOf(S.smsEnabled(context)) }
    var voice by remember { mutableStateOf(S.voiceEnabled(context)) }
    var budgets by remember { mutableStateOf(S.budgetsEnabled(context)) }
    var balance by remember { mutableStateOf(S.balanceCheck(context)) }
    var dups by remember { mutableStateOf(S.duplicateCheck(context)) }

    Column(Modifier.fillMaxSize()) {
        TopBar("Features", onBack)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Card {
                SectionTitle("Money")
                androidx.compose.material3.OutlinedTextField(
                    currency, { currency = it.take(6); S.setCurrency(context, currency); onChanged() },
                    label = { Text("Currency, e.g. EGP, USD, €") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                androidx.compose.material3.OutlinedTextField(
                    payday, { v ->
                        payday = v.filter { it.isDigit() }.take(2)
                        payday.toIntOrNull()?.takeIf { it in 1..31 }?.let { S.setPayday(context, it) }
                    },
                    label = { Text("Payday (day of the month, 1 to 31)") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                )
                Text("Budgets and the monthly numbers start on your payday.", fontSize = 12.sp, color = C.grey)
            }
            Card {
                SectionTitle("Voice")
                Toggle("Add spending by voice", "Tap the mic and say e.g. \"250 groceries cash\". Off = the mic opens the typing form.", voice) { voice = it; S.setVoiceEnabled(context, it); onChanged() }
                Text("Voice language", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = C.grey, modifier = Modifier.padding(top = 6.dp))
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("" to "Phone's language", "en-US" to "English", "ar-EG" to "Arabic (Egypt)", "ar-SA" to "Arabic (Gulf)").forEach { (code, label) ->
                        FilterChip(selected = lang == code, onClick = { lang = code; S.setVoiceLanguage(context, code) }, label = { Text(label) })
                    }
                }
            }
            Card {
                SectionTitle("Bank SMS and checks")
                Toggle("Read bank SMS", "Only the senders you taught. Codes (OTP) are always ignored.", sms) { sms = it; S.setSmsEnabled(context, it); onChanged() }
                HorizontalDivider(color = C.line)
                Toggle("Balance warnings", "Warn when an account differs from the bank's last SMS balance.", balance) { balance = it; S.setBalanceCheck(context, it); onChanged() }
                HorizontalDivider(color = C.line)
                Toggle("Duplicate check", "Ask when a purchase you added also came by SMS.", dups) { dups = it; S.setDuplicateCheck(context, it); onChanged() }
            }
            Card {
                SectionTitle("Budgets")
                Toggle("Budgets and Insights tab", "Monthly limits per category, charts and tips.", budgets) { budgets = it; S.setBudgetsEnabled(context, it); onChanged() }
            }
        }
    }
}

@Composable
private fun Toggle(title: String, sub: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { onChange(!on) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = C.text)
            Text(sub, fontSize = 12.sp, color = C.grey)
        }
        androidx.compose.material3.Switch(checked = on, onCheckedChange = onChange)
    }
}

@Composable
private fun SettingRow(icon: String, color: androidx.compose.ui.graphics.Color, title: String, sub: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        IconTile(icon, color, size = 40.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = C.text)
            Text(sub, fontSize = 12.sp, color = C.grey)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = C.grey)
    }
}

@Composable
private fun TopBar(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
        Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = C.text)
    }
}

/** Move Home sections up or down, make them big, small or hidden, and put accounts in your order. */
@Composable
fun HomeSettingsScreen(dao: MoneyDao, onBack: () -> Unit) {
    val context = LocalContext.current
    var layout by remember { mutableStateOf(HomeLayout.get(context)) }
    val accounts by remember { dao.accounts() }.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    fun save(l: List<HomeLayout.Section>) { layout = l; HomeLayout.set(context, l) }

    Column(Modifier.fillMaxSize()) {
        TopBar("Customize Home", onBack)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Card {
                SectionTitle("Sections")
                Text("Use the arrows to move a section. Pick its size, or hide it.", fontSize = 12.sp, color = C.grey)
                layout.forEachIndexed { i, sec ->
                    HorizontalDivider(color = C.line, modifier = Modifier.padding(top = 6.dp))
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(HomeLayout.NAMES[sec.key] ?: sec.key, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = C.text, modifier = Modifier.weight(1f))
                        UpDown(
                            canUp = i > 0, canDown = i < layout.lastIndex,
                            onUp = { save(layout.swap(i, i - 1)) }, onDown = { save(layout.swap(i, i + 1)) },
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(HomeLayout.LARGE to "Big", HomeLayout.SMALL to "Small", HomeLayout.HIDDEN to "Hidden").forEach { (size, label) ->
                            FilterChip(
                                selected = sec.size == size,
                                onClick = { save(layout.map { if (it.key == sec.key) it.copy(size = size) else it }) },
                                label = { Text(label) },
                            )
                        }
                    }
                }
            }
            Card {
                SectionTitle("Accounts order")
                Text("The order used on Home, Accounts and when adding spending.", fontSize = 12.sp, color = C.grey)
                accounts.forEachIndexed { i, a ->
                    HorizontalDivider(color = C.line, modifier = Modifier.padding(top = 6.dp))
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconTile(accountIcon(a.kind), accountColor(a.kind), size = 34.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(a.name, fontSize = 15.sp, color = C.text, modifier = Modifier.weight(1f))
                        UpDown(
                            canUp = i > 0, canDown = i < accounts.lastIndex,
                            onUp = {
                                val l = accounts.swap(i, i - 1)
                                scope.launch { l.forEachIndexed { n, acc -> if (acc.sortOrder != n) dao.updateAccount(acc.copy(sortOrder = n)) } }
                            },
                            onDown = {
                                val l = accounts.swap(i, i + 1)
                                scope.launch { l.forEachIndexed { n, acc -> if (acc.sortOrder != n) dao.updateAccount(acc.copy(sortOrder = n)) } }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UpDown(canUp: Boolean, canDown: Boolean, onUp: () -> Unit, onDown: () -> Unit) {
    IconButton(onClick = onUp, enabled = canUp) { Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Move up") }
    IconButton(onClick = onDown, enabled = canDown) { Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Move down") }
}

private fun <T> List<T>.swap(a: Int, b: Int): List<T> = toMutableList().also { val t = it[a]; it[a] = it[b]; it[b] = t }
