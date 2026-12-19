package com.moneytracker.app

import com.moneytracker.app.data.Budget
import com.moneytracker.app.data.BudgetMath
import com.moneytracker.app.data.Txn
import com.moneytracker.app.data.TxnKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class BudgetMathTest {
    @Test fun payMonthAfterPayday() {
        val m = BudgetMath.payMonth(25, LocalDate.of(2026, 12, 27))
        assertEquals(LocalDate.of(2026, 12, 25), m.start); assertEquals(LocalDate.of(2027, 1, 24), m.end)
    }
    @Test fun payMonthBeforePayday() {
        val m = BudgetMath.payMonth(25, LocalDate.of(2026, 12, 11))
        assertEquals(LocalDate.of(2026, 11, 25), m.start); assertEquals(LocalDate.of(2026, 12, 24), m.end)
    }
    @Test fun payday31InShortMonth() {
        val m = BudgetMath.payMonth(31, LocalDate.of(2027, 2, 28))
        assertEquals(LocalDate.of(2027, 2, 28), m.start)
    }
    @Test fun notSetMeansFirst() = assertEquals(LocalDate.of(2026, 12, 1), BudgetMath.payMonth(0, LocalDate.of(2026, 12, 11)).start)

    private val month = BudgetMath.payMonth(1, LocalDate.of(2026, 12, 11))
    private val t = month.startMs + 1000
    private val groceries = Budget(id = 1, name = "Groceries", amount = 100000, categoryIds = "1", sortOrder = 1)
    private val gift = Budget(id = 2, name = "Gift", amount = 50000, categoryIds = "", sortOrder = 2)

    @Test fun spentByCategoryAndByHand() {
        val txns = listOf(
            Txn(id = 1, kind = TxnKind.EXPENSE, amount = 30000, accountId = 1, categoryId = 1, time = t),
            Txn(id = 2, kind = TxnKind.EXPENSE, amount = 20000, accountId = 1, categoryId = 1, budgetId = 2, time = t),
            Txn(id = 3, kind = TxnKind.TRANSFER, amount = 99999, accountId = 1, toAccountId = 2, time = t),
        )
        val s = BudgetMath.spent(listOf(groceries, gift), txns, month)
        assertEquals(30000L, s[1]); assertEquals(20000L, s[2])
    }
    @Test fun warnsWhenGoingOver() {
        val txns = listOf(Txn(id = 1, kind = TxnKind.EXPENSE, amount = 90000, accountId = 1, categoryId = 1, time = t))
        val new = Txn(id = 0, kind = TxnKind.EXPENSE, amount = 20000, accountId = 1, categoryId = 1, time = t)
        val w = BudgetMath.warning(new, null, listOf(groceries), txns, month)
        assertNotNull(w); assertTrue(w!!.contains("over budget"))
    }
    @Test fun warnsAt80() {
        val new = Txn(id = 0, kind = TxnKind.EXPENSE, amount = 85000, accountId = 1, categoryId = 1, time = t)
        assertTrue(BudgetMath.warning(new, null, listOf(groceries), emptyList(), month)!!.contains("85%"))
    }
    @Test fun noWarningUnder80() {
        val new = Txn(id = 0, kind = TxnKind.EXPENSE, amount = 10000, accountId = 1, categoryId = 1, time = t)
        assertNull(BudgetMath.warning(new, null, listOf(groceries), emptyList(), month))
    }
    @Test fun incomeCountsOnlyIncome() {
        val txns = listOf(
            Txn(kind = TxnKind.INCOME, amount = 500000, accountId = 1, time = t),
            Txn(kind = TxnKind.TRANSFER, amount = 100000, accountId = 1, toAccountId = 2, time = t),
        )
        assertEquals(500000L, BudgetMath.income(txns, month))
    }

    @Test fun subcategoryCountsUnderParentBudget() {
        // Category 5 is a subcategory of 1 (Groceries).
        val parents = mapOf(5L to 1L)
        val txns = listOf(Txn(id = 1, kind = TxnKind.EXPENSE, amount = 40000, accountId = 1, categoryId = 5, time = t))
        assertEquals(40000L, BudgetMath.spent(listOf(groceries), txns, month, parents)[1L])
        assertNull(BudgetMath.spent(listOf(groceries), txns, month)[1L])
    }
}
