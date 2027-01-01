package com.janreins.piso

import com.janreins.piso.data.models.DEBT_FLOW_CHARGE
import com.janreins.piso.data.models.Transaction
import com.janreins.piso.ui.activity.entryTitle
import org.junit.Assert.assertEquals
import org.junit.Test

class EntryTitleTest {

    private fun transfer(from: Long? = 1, to: Long? = 2) =
        Transaction(type = "TRANSFER", category = "Transfer", amount = 10.0, accountId = from, transferToId = to)

    private fun title(tx: Transaction) = entryTitle(
        tx,
        accountName = "Wallet".takeIf { tx.accountId == 1L },
        toAccountName = mapOf(1L to "Wallet", 2L to "Bank")[tx.transferToId]
    )

    @Test
    fun plainEntriesUseTheirCategory() {
        assertEquals("Food", title(Transaction(type = "EXPENSE", category = "Food", amount = 10.0, accountId = 1)))
        assertEquals("INCOME", title(Transaction(type = "INCOME", amount = 10.0, accountId = 1)))
        assertEquals("Balance adjustment", title(Transaction(type = "ADJUSTMENT", amount = 10.0, accountId = 1)))
        val purchase = Transaction(type = "EXPENSE", category = "Shopping", amount = 10.0, debtId = 4, debtFlow = DEBT_FLOW_CHARGE)
        assertEquals("Shopping", title(purchase))
    }

    @Test
    fun transfersNameBothAccountsWhenTheyAreKnown() {
        assertEquals("Wallet → Bank", title(transfer()))
        assertEquals("Transfer", title(transfer(to = 99)))
    }

    @Test
    fun goalMovesSayWhichWayTheMoneyWent() {
        assertEquals("Savings: Wallet → Bank", title(transfer().copy(goalId = 3, goalFlow = "IN")))
        assertEquals("Savings", title(transfer(to = 1).copy(goalId = 3, goalFlow = "IN")))
        assertEquals("From savings", title(transfer(to = 1).copy(goalId = 3, goalFlow = "OUT")))
        // The goal itself was deleted
        assertEquals("From savings", title(transfer(from = null, to = null).copy(goalFlow = "OUT")))
    }

    @Test
    fun cardPaymentsAndInvestmentsAreNamed() {
        assertEquals("Card payment", title(transfer(to = null).copy(category = "Card payment", debtId = 4)))
        assertEquals("Card payment", title(transfer(to = null).copy(category = "", debtId = 4)))
        assertEquals("Investment bought", title(transfer(to = null).copy(investmentId = 5)))
        assertEquals("Investment sold", title(transfer(from = null, to = 1).copy(investmentId = 5)))
    }

    @Test
    fun leftoverMovesKeepTheirNamesAfterTheInvestmentOrCardIsDeleted() {
        assertEquals(
            "Investment bought",
            title(transfer(to = null).copy(investmentId = null, category = "Investment"))
        )
        assertEquals(
            "Investment sold",
            title(transfer(from = null, to = 1).copy(investmentId = null, category = "Investment"))
        )
        assertEquals(
            "Card payment",
            title(transfer(to = null).copy(debtId = null, category = "Card payment"))
        )
    }
}
