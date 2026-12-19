package com.moneytracker.app

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.moneytracker.app.voice.SpentWidget
import com.moneytracker.app.voice.VoiceInbox
import com.moneytracker.app.voice.VoiceParser
import android.os.Build
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.lifecycleScope
import com.moneytracker.app.sms.SmsScanner
import com.moneytracker.app.ui.ToCheckScreen
import com.moneytracker.app.ui.BudgetsTab
import com.moneytracker.app.ui.EditBudgetScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.moneytracker.app.data.AppDatabase
import com.moneytracker.app.data.MoneyDao
import com.moneytracker.app.ui.AccountsScreen
import com.moneytracker.app.ui.ActivityScreen
import com.moneytracker.app.ui.C
import com.moneytracker.app.ui.CategoriesScreen
import com.moneytracker.app.ui.ComingSoon
import com.moneytracker.app.ui.EditTxnScreen
import com.moneytracker.app.ui.HomeScreen
import com.moneytracker.app.ui.MoneyTheme

class MainActivity : ComponentActivity() {
    private val smsOn = mutableStateOf(false)
    /** Set when the widget's mic was tapped. */
    private val voiceRequest = mutableStateOf(0)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == SpentWidget.ACTION_VOICE) voiceRequest.value++
    }

    private val askPermissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        smsOn.value = SmsScanner.hasPermission(this)
        if (smsOn.value) SmsScanner.startFromNow(this)
    }

    override fun onResume() {
        super.onResume()
        smsOn.value = SmsScanner.hasPermission(this)
        // Pick up any bank SMS that arrived while the app was closed.
        lifecycleScope.launch(Dispatchers.IO) { runCatching { SmsScanner.scan(applicationContext) } }
    }

    private fun enableSms() {
        val perms = mutableListOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS)
        if (Build.VERSION.SDK_INT >= 33) perms += Manifest.permission.POST_NOTIFICATIONS
        askPermissions.launch(perms.toTypedArray())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(android.graphics.Color.WHITE, android.graphics.Color.WHITE),
        )
        val dao = AppDatabase.get(this).dao()
        com.moneytracker.app.ui.Currency.symbol = com.moneytracker.app.data.Settings.currency(this)
        if (intent?.action == SpentWidget.ACTION_VOICE) voiceRequest.value++
        SpentWidget.refresh(this)
        setContent { MoneyTheme { App(dao, smsOn.value, ::enableSms, voiceRequest.value) } }
    }
}

private val tabs = listOf("home", "activity", "budgets", "accounts")

@Composable
fun App(dao: MoneyDao, smsOn: Boolean, onEnableSms: () -> Unit, voiceRequest: Int = 0) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route

    fun goTab(r: String) = nav.navigate(r) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
    val openTxn: (Long) -> Unit = { nav.navigate("edit/$it") }
    val cats by remember { dao.categories() }.collectAsState(initial = emptyList())
    val accounts by remember { dao.accounts() }.collectAsState(initial = emptyList())
    val context = LocalContext.current
    val S = com.moneytracker.app.data.Settings
    // Bumped when a feature is turned on or off, so the screens follow.
    var features by remember { mutableStateOf(0) }
    val budgetsOn = remember(features) { S.budgetsEnabled(context) }
    val shownTabs = if (budgetsOn) tabs else tabs - "budgets"
    val start = remember { if (S.setupDone(context)) "home" else "setup" }

    // Voice: Google voice typing turns speech into text; everything after that happens on the phone.
    val speech = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val guesses = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS).orEmpty()
        val draft = if (res.resultCode == Activity.RESULT_OK) VoiceParser.parseBest(guesses, cats.map { it.name }, accounts) else null
        if (draft != null) {
            VoiceInbox.draft = draft
            nav.navigate("edit/0") { launchSingleTop = true }
        } else if (res.resultCode == Activity.RESULT_OK) {
            Toast.makeText(context, "Didn't catch that. Try again, or long-press the mic to type.", Toast.LENGTH_SHORT).show()
        }
    }
    val startVoice: () -> Unit = startVoice@{
        if (!S.voiceEnabled(context)) { nav.navigate("edit/0"); return@startVoice }
        val lang = S.voiceLanguage(context)
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, if (lang.startsWith("ar")) "قول المبلغ والمحل والحساب" else "Say the amount, shop and account")
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L)
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
        if (lang.isNotBlank()) i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang).putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, lang)
        if (Build.VERSION.SDK_INT >= 33) {
            // Hint your own words so they're heard correctly.
            i.putStringArrayListExtra(
                RecognizerIntent.EXTRA_BIASING_STRINGS,
                ArrayList(
                    accounts.map { it.name } +
                        accounts.flatMap { a -> a.voiceWords.split(",").map { it.trim() }.filter { it.isNotBlank() } } +
                        cats.map { it.name },
                ),
            )
        }
        try { speech.launch(i) } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, "Voice typing isn't available. Opening the form instead.", Toast.LENGTH_SHORT).show()
            nav.navigate("edit/0")
        }
    }
    LaunchedEffect(voiceRequest) { if (voiceRequest > 0) startVoice() }

    Scaffold(
        containerColor = C.bg,
        bottomBar = { if (route in shownTabs) BottomBar(route, ::goTab, onAdd = startVoice, onAddTyped = { openTxn(0L) }, budgetsOn = budgetsOn) },
    ) { pad ->
        NavHost(nav, startDestination = start, modifier = Modifier.padding(pad)) {
            composable("setup") {
                com.moneytracker.app.ui.SetupScreen(dao, tutorialOnly = false) { teach ->
                    nav.navigate("home") { popUpTo("setup") { inclusive = true } }
                    if (teach) nav.navigate("teach/0")
                }
            }
            composable("tutorial") { com.moneytracker.app.ui.SetupScreen(dao, tutorialOnly = true) { nav.popBackStack() } }
            composable("features") { com.moneytracker.app.ui.FeaturesScreen(onChanged = { features++ }) { nav.popBackStack() } }
            composable("smsrules") { com.moneytracker.app.ui.SmsRulesScreen(dao, onTeach = { nav.navigate("teach/0") }) { nav.popBackStack() } }
            composable("teach/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { e ->
                com.moneytracker.app.ui.TeachSmsScreen(dao, e.arguments?.getLong("id") ?: 0L) { nav.popBackStack() }
            }
            composable("home") {
                HomeScreen(
                    dao,
                    onOpenTxn = openTxn,
                    onSettings = { nav.navigate("settings") },
                    onAccounts = { goTab("accounts") },
                    onActivity = { goTab("activity") },
                    smsOn = smsOn,
                    onEnableSms = onEnableSms,
                    onToCheck = { nav.navigate("tocheck") },
                    onTeachSms = { nav.navigate("smsrules") },
                )
            }
            composable("activity") { ActivityScreen(dao, openTxn) }
            composable("budgets") { BudgetsTab(dao) { nav.navigate("budget/$it") } }
            composable("budget/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { e ->
                EditBudgetScreen(
                    dao, e.arguments?.getLong("id") ?: 0L,
                    onOpenTxn = openTxn,
                    onSpendAll = { nav.navigate("edit/0") },
                    onDone = { nav.popBackStack() },
                )
            }
            composable("accounts") { AccountsScreen(dao) }
            composable("tocheck") { ToCheckScreen(dao, openTxn) { nav.popBackStack() } }
            composable("settings") {
                com.moneytracker.app.ui.SettingsScreen(
                    onCategories = { nav.navigate("categories") },
                    onHome = { nav.navigate("homesettings") },
                    onFeatures = { nav.navigate("features") },
                    onSms = { nav.navigate("smsrules") },
                    onTutorial = { nav.navigate("tutorial") },
                    onBack = { nav.popBackStack() },
                )
            }
            composable("homesettings") { com.moneytracker.app.ui.HomeSettingsScreen(dao) { nav.popBackStack() } }
            composable("categories") { CategoriesScreen(dao) { nav.popBackStack() } }
            composable("edit/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { e ->
                EditTxnScreen(dao, e.arguments?.getLong("id") ?: 0L, onTeach = { tid -> nav.navigate("teach/$tid") }) { nav.popBackStack() }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BottomBar(route: String?, go: (String) -> Unit, onAdd: () -> Unit, onAddTyped: () -> Unit, budgetsOn: Boolean = true) {
    Surface(color = Color.White) {
        Column {
            HorizontalDivider(color = Color(0xFFE5E7EB))
            Row(
                Modifier.fillMaxWidth().navigationBarsPadding().height(72.dp).padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NavItem("Home", R.drawable.ic_home, route == "home") { go("home") }
                NavItem("Activity", R.drawable.ic_list, route == "activity") { go("activity") }
                Box(
                    Modifier.size(56.dp).clip(CircleShape).background(C.teal)
                        .combinedClickable(onClick = onAdd, onLongClick = onAddTyped, onClickLabel = "Add by voice", onLongClickLabel = "Add by typing"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(R.drawable.ic_mic), contentDescription = "Add spending by voice. Long-press to type.", tint = Color.White, modifier = Modifier.size(28.dp))
                }
                if (budgetsOn) NavItem("Budgets", R.drawable.ic_pie, route == "budgets") { go("budgets") }
                NavItem("Accounts", R.drawable.ic_wallet, route == "accounts") { go("accounts") }
            }
        }
    }
}

@Composable
private fun NavItem(label: String, icon: Int, selected: Boolean, onClick: () -> Unit) {
    val color = if (selected) C.teal else C.grey
    Column(
        Modifier.widthIn(min = 60.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = color)
    }
}
