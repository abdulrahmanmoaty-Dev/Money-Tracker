package com.moneytracker.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/** All amounts are stored in cents (1/100 of your currency). */

object AccountKind {
    const val BANK = "BANK"
    const val CARD = "CARD"   // credit card: a negative balance means you owe that much
    const val CASH = "CASH"
    const val WALLET = "WALLET"
}

object TxnKind {
    const val EXPENSE = "EXPENSE"
    const val INCOME = "INCOME"
    const val TRANSFER = "TRANSFER"
}

@Entity(tableName = "accounts")
data class Account(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val kind: String,
    val note: String,
    val openingBalance: Long,
    val sortOrder: Int,
    /** Last balance the bank reported by SMS, and when. */
    val bankBalance: Long? = null,
    val bankBalanceTime: Long? = null,
    /** Extra words you say for this account by voice, joined by commas, e.g. "visa, debit". */
    val voiceWords: String = "",
)

@Entity(tableName = "categories")
data class Category(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val sortOrder: Int,
    val archived: Boolean = false,
    /** Colour as 0xAARRGGBB (0 = pick one from the palette). */
    val color: Long = 0,
    /** An emoji shown as the category's icon. */
    val icon: String = "",
    /** Set for a subcategory: the main category it belongs to. Budgets and charts count it under that one. */
    val parentId: Long? = null,
)

@Entity(tableName = "transactions", indices = [Index("accountId"), Index("time")])
data class Txn(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: String,
    val amount: Long,
    val accountId: Long,
    val toAccountId: Long? = null,
    val categoryId: Long? = null,
    val note: String = "",
    val time: Long,
    val source: String = "MANUAL",
    val merchant: String? = null,
    /** Bank reference from the SMS, used to join the two sides of one transfer. */
    val smsRef: String? = null,
    /** The amount exactly as the SMS said it (may include a fee). */
    val smsAmount: Long? = null,
    /** Not null = waiting in the "To check" list, with the reason. */
    val review: String? = null,
    val smsText: String? = null,
    /** Counted against this budget by hand (otherwise budgets match by category). */
    val budgetId: Long? = null,
    /** Your entry that may be the same as a bank one: see Duplicates. */
    val dupOf: Long? = null,
    /** Who sent the bank SMS, so a new kind of message can be taught from To check. */
    val smsSender: String? = null,
)

/** A monthly spending goal. Resets every pay month. */
@Entity(tableName = "budgets")
data class Budget(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val amount: Long,
    /** Category ids joined by commas, e.g. "1,4". Empty = only spending you assign by hand. */
    val categoryIds: String,
    val sortOrder: Int,
) {
    fun categories(): Set<Long> = categoryIds.split(",").mapNotNull { it.trim().toLongOrNull() }.toSet()
}

/** Shop name pattern -> category. Learned from your corrections. */
@Entity(tableName = "rules")
data class Rule(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val pattern: String,
    val categoryId: Long,
)

/**
 * A bank SMS you taught the app. [sample] is the example message, [marks] says which words
 * are what, e.g. "3:A,7:M,8:M,12:B" (A = amount, M = shop/person, B = balance, X = changes each time).
 */
@Entity(tableName = "sms_templates")
data class SmsTemplate(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sender: String,
    val sample: String,
    val marks: String,
    /** TxnKind, or "BALANCE" for a message that only tells the balance. */
    val kind: String,
    val accountId: Long,
    val toAccountId: Long? = null,
    /** Used when the message names no shop (0/null = ask in To check). */
    val categoryId: Long? = null,
    val name: String = "",
)

/** Fingerprint of bank SMS already handled, so none is counted twice. Never used for OTPs. */
@Entity(tableName = "seen_sms")
data class SeenSms(@PrimaryKey val key: String)

@Dao
interface MoneyDao {
    @Query("SELECT * FROM accounts ORDER BY sortOrder")
    fun accounts(): Flow<List<Account>>

    @Query("SELECT * FROM accounts ORDER BY sortOrder")
    suspend fun accountsNow(): List<Account>

    @Update
    suspend fun updateAccount(a: Account)

    @Insert
    suspend fun insertAccount(a: Account): Long

    @Delete
    suspend fun deleteAccount(a: Account)

    @Query("SELECT COUNT(*) FROM transactions WHERE accountId = :id OR toAccountId = :id")
    suspend fun txnCountFor(id: Long): Int

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM accounts")
    suspend fun maxAccountOrder(): Int

    @Query("SELECT * FROM sms_templates ORDER BY sender, id")
    fun templates(): Flow<List<SmsTemplate>>

    @Query("SELECT * FROM sms_templates")
    suspend fun templatesNow(): List<SmsTemplate>

    @Insert
    suspend fun insertTemplate(t: SmsTemplate): Long

    @Delete
    suspend fun deleteTemplate(t: SmsTemplate)

    @Query("DELETE FROM sms_templates WHERE accountId = :id OR toAccountId = :id")
    suspend fun deleteTemplatesFor(id: Long)

    @Query("UPDATE accounts SET bankBalance = :balance, bankBalanceTime = :time WHERE id = :id")
    suspend fun setBankBalance(id: Long, balance: Long, time: Long)

    @Query("SELECT * FROM categories WHERE archived = 0 ORDER BY sortOrder, name")
    fun categories(): Flow<List<Category>>

    @Query("SELECT * FROM categories")
    fun allCategories(): Flow<List<Category>>

    @Query("SELECT * FROM categories")
    suspend fun categoriesNow(): List<Category>

    @Insert
    suspend fun insertCategory(c: Category): Long

    @Update
    suspend fun updateCategory(c: Category)

    @Query("SELECT COALESCE(MAX(sortOrder), 0) FROM categories")
    suspend fun maxCategoryOrder(): Int

    /** Removing a main category also removes its subcategories from the lists. Past spending keeps them. */
    @Query("UPDATE categories SET archived = 1 WHERE id = :id OR parentId = :id")
    suspend fun archiveCategory(id: Long)

    @Query("UPDATE categories SET color = :color WHERE parentId = :parentId")
    suspend fun setSubColors(parentId: Long, color: Long)

    @Query("SELECT * FROM transactions ORDER BY time DESC, id DESC")
    fun transactions(): Flow<List<Txn>>

    @Query("SELECT * FROM transactions")
    suspend fun transactionsNow(): List<Txn>

    @Query("SELECT COALESCE(SUM(amount), 0) FROM transactions WHERE kind = 'EXPENSE' AND time >= :from")
    fun spentSinceBlocking(from: Long): Long

    @Query("SELECT * FROM transactions WHERE review IS NOT NULL ORDER BY time DESC, id DESC")
    fun toCheck(): Flow<List<Txn>>

    @Query("SELECT * FROM transactions WHERE source = 'SMS' AND time >= :from ORDER BY time DESC")
    suspend fun smsTxnsSince(from: Long): List<Txn>

    @Query("SELECT * FROM transactions WHERE smsRef = :ref LIMIT 1")
    suspend fun txnByRef(ref: String): Txn?

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun txn(id: Long): Txn?

    @Insert
    suspend fun insertTxn(t: Txn): Long

    @Update
    suspend fun updateTxn(t: Txn)

    @Delete
    suspend fun deleteTxn(t: Txn)

    @Query("SELECT * FROM rules")
    suspend fun rulesNow(): List<Rule>

    @Query("SELECT * FROM rules WHERE pattern = :pattern LIMIT 1")
    suspend fun ruleByPattern(pattern: String): Rule?

    @Insert
    suspend fun insertRule(r: Rule): Long

    @Update
    suspend fun updateRule(r: Rule)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun markSeen(s: SeenSms): Long

    @Query("SELECT * FROM budgets ORDER BY sortOrder, id")
    fun budgets(): Flow<List<Budget>>

    @Query("SELECT * FROM budgets ORDER BY sortOrder, id")
    suspend fun budgetsNow(): List<Budget>

    @Query("SELECT * FROM budgets WHERE id = :id")
    suspend fun budget(id: Long): Budget?

    @Insert
    suspend fun insertBudget(b: Budget): Long

    @Update
    suspend fun updateBudget(b: Budget)

    @Delete
    suspend fun deleteBudget(b: Budget)

    @Query("UPDATE transactions SET budgetId = NULL WHERE budgetId = :id")
    suspend fun unlinkBudget(id: Long)
}

// IMPORTANT for future steps: when changing tables, raise the version AND add a Migration,
// never a destructive fallback, so the user's data survives updates.
@Database(
    entities = [Account::class, Category::class, Txn::class, Rule::class, SeenSms::class, Budget::class, SmsTemplate::class],
    version = 1,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): MoneyDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: build(context, "money.db").also { instance = it }
        }

        fun build(context: Context, name: String): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, name)
                .addCallback(Seed)
                // Add migrations here when tables change, e.g. .addMigrations(MIGRATION_1_2)
                .build()
                .also { db ->
                    db.invalidationTracker.addObserver(object : androidx.room.InvalidationTracker.Observer("transactions") {
                        override fun onInvalidated(tables: Set<String>) = com.moneytracker.app.voice.SpentWidget.refresh(context)
                    })
                }
    }
}

/** Starting colours and icons for the starting categories; your own categories get one from the palette. */
private fun seedLooks(db: SupportSQLiteDatabase) {
    CategoryLook.STARTER.forEach { (name, look) ->
        db.execSQL("UPDATE categories SET color = ?, icon = ? WHERE name = ? AND parentId IS NULL", arrayOf<Any>(look.second, look.first, name))
    }
    // Any other category: a palette colour and a plain icon.
    val c = db.query("SELECT id FROM categories WHERE color = 0 ORDER BY sortOrder, id")
    val ids = mutableListOf<Long>()
    while (c.moveToNext()) ids += c.getLong(0)
    c.close()
    ids.forEachIndexed { i, id ->
        db.execSQL("UPDATE categories SET color = ?, icon = ? WHERE id = ?", arrayOf<Any>(CategoryLook.PALETTE[i % CategoryLook.PALETTE.size], "🏷️", id))
    }
}

/** Starter subcategories, added under their main category when it exists. You can rename or remove them. */
private fun seedSubcategories(db: SupportSQLiteDatabase) {
    CategoryLook.STARTER_SUBS.forEach { (parent, subs) ->
        subs.forEachIndexed { i, (name, icon) ->
            db.execSQL(
                "INSERT INTO categories (name, sortOrder, archived, color, icon, parentId) " +
                    "SELECT ?, ?, 0, color, ?, id FROM categories WHERE name = ? AND parentId IS NULL AND archived = 0 LIMIT 1",
                arrayOf<Any>(name, i, icon, parent),
            )
        }
    }
}

private object Seed : RoomDatabase.Callback() {
    override fun onCreate(db: SupportSQLiteDatabase) {
        val categories = listOf(
            "Groceries", "Eating out", "Transport", "Fuel", "Home & bills", "Installments",
            "Phone lines", "Bank fees", "Family", "Other",
        )
        categories.forEachIndexed { i, name ->
            db.execSQL("INSERT INTO categories (name, sortOrder, archived, color, icon) VALUES (?, ?, 0, 0, '')", arrayOf<Any>(name, i))
        }
        seedLooks(db)
        seedRules(db)
        seedSubcategories(db)
    }
}

/** Starting shop -> category rules. Your own corrections are added on top. */
val STARTER_RULES: List<Pair<String, String>> = listOf(
    "WE-" to "Home & bills", "TE DATA" to "Home & bills", "ELECTRICITY" to "Home & bills",
    "WATANYA" to "Fuel", "WATANIA" to "Fuel", "WATANIYA" to "Fuel", "MISR PETROLEUM" to "Fuel",
    "TOTAL" to "Fuel", "SHELL" to "Fuel", "CHILLOUT" to "Fuel", "CHILL OUT" to "Fuel",
    "EMARAT MISR" to "Fuel", "GASTEC" to "Fuel", "TAQA" to "Fuel", "COOP" to "Fuel", "CO-OP" to "Fuel",
    "TAAWON" to "Fuel", "OLA ENERGY" to "Fuel", "OILIBYA" to "Fuel", "ADNOC" to "Fuel", "MASTER GAS" to "Fuel",
    "EXXON" to "Fuel", "PETROLEUM" to "Fuel",
    "SPINNEYS" to "Groceries", "CARREFOUR" to "Groceries", "HYPERONE" to "Groceries", "HYPER ONE" to "Groceries",
    "SEOUDI" to "Groceries", "METRO MARKET" to "Groceries", "KAZYON" to "Groceries", "OSCAR" to "Groceries",
    "GOURMET" to "Groceries", "KHEIR ZAMAN" to "Groceries", "BREADFAST" to "Groceries", "LULU" to "Groceries",
    "MCDONALD" to "Eating out", "KFC" to "Eating out", "TALABAT" to "Eating out", "STARBUCKS" to "Eating out",
    "COSTA" to "Eating out", "HARDEE" to "Eating out", "PIZZA HUT" to "Eating out", "DOMINO" to "Eating out",
    "BUFFALO" to "Eating out", "CILANTRO" to "Eating out", "ELMENUS" to "Eating out",
    "UBER" to "Transport", "CAREEM" to "Transport", "INDRIVE" to "Transport", "DIDI" to "Transport", "SWVL" to "Transport",
    "VODAFONE" to "Phone lines", "ORANGE" to "Phone lines", "ETISALAT" to "Phone lines",
)

private fun seedRules(db: SupportSQLiteDatabase) {
    STARTER_RULES.forEach { (pattern, cat) ->
        db.execSQL(
            "INSERT INTO rules (pattern, categoryId) SELECT ?, id FROM categories WHERE name = ? AND archived = 0 LIMIT 1",
            arrayOf<Any>(pattern, cat),
        )
    }
}

/** Current balance of every account: starting balance plus everything recorded since. */
fun balances(accounts: List<Account>, txns: List<Txn>): Map<Long, Long> {
    val m = accounts.associate { it.id to it.openingBalance }.toMutableMap()
    for (t in txns) {
        when (t.kind) {
            TxnKind.EXPENSE -> m[t.accountId] = (m[t.accountId] ?: 0) - t.amount
            TxnKind.INCOME -> m[t.accountId] = (m[t.accountId] ?: 0) + t.amount
            TxnKind.TRANSFER -> {
                m[t.accountId] = (m[t.accountId] ?: 0) - t.amount
                t.toAccountId?.let { m[it] = (m[it] ?: 0) + t.amount }
            }
        }
    }
    return m
}

/**
 * What the bank's last balance SMS means for today: the bank balance, moved by everything
 * recorded after that SMS (e.g. a message that carries no balance).
 * Null when there is no bank balance yet.
 */
fun bankExpected(a: Account, txns: List<Txn>): Long? {
    val bank = a.bankBalance ?: return null
    val since = a.bankBalanceTime ?: return bank
    var d = 0L
    for (t in txns) {
        if (t.time <= since) continue
        when (t.kind) {
            TxnKind.EXPENSE -> if (t.accountId == a.id) d -= t.amount
            TxnKind.INCOME -> if (t.accountId == a.id) d += t.amount
            TxnKind.TRANSFER -> {
                if (t.accountId == a.id) d -= t.amount
                if (t.toAccountId == a.id) d += t.amount
            }
        }
    }
    return bank + d
}

/** Find the category for a shop name using the rules (longest matching pattern wins). */
fun matchRule(merchant: String, rules: List<Rule>): Rule? {
    val m = merchant.uppercase()
    return rules.filter { r ->
        // The pattern must start at the beginning of a word ("TOTAL" matches "TOTAL MAADI", not "SUBTOTAL").
        r.pattern.isNotBlank() && Regex("(?<![A-Z0-9])" + Regex.escape(r.pattern.uppercase())).containsMatchIn(m)
    }.maxByOrNull { it.pattern.length }
}

/** The part of a shop name used to remember your choice, e.g. "WATANYA ZAHRAA NASR CI" -> "WATANYA ZAHRAA". */
fun merchantKey(merchant: String): String =
    merchant.uppercase().substringBefore(",").replace(Regex("[0-9]"), " ")
        .split(Regex("\\s+")).filter { it.isNotBlank() }.take(2).joinToString(" ")

/** The main category a spending counts under: a subcategory counts under its parent. */
fun mainCategoryId(id: Long?, cats: Map<Long, Category>): Long? = id?.let { cats[it]?.parentId ?: it }

/** "Eating out › Coffee" for a subcategory, just the name for a main one. */
fun categoryLabel(id: Long?, cats: Map<Long, Category>): String? {
    val c = cats[id ?: return null] ?: return null
    val p = c.parentId?.let { cats[it] } ?: return c.name
    return "${p.name} › ${c.name}"
}
