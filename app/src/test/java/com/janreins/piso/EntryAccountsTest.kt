package com.janreins.piso

import com.janreins.piso.data.models.Account
import com.janreins.piso.data.models.Transaction
import com.janreins.piso.ui.activity.EntryAccounts
import com.janreins.piso.ui.activity.otherAccount
import com.janreins.piso.ui.activity.startingAccounts
import org.junit.Assert.assertEquals
import org.junit.Test

class EntryAccountsTest {

    private val wallet = Account(id = 1, name = "Wallet", kind = "Cash", balance = 0.0)
    private val bank = Account(id = 2, name = "Bank", kind = "Bank", balance = 0.0)
    private val gcash = Account(id = 3, name = "GCash", kind = "E-wallet", balance = 0.0)
    private val all = listOf(wallet, bank, gcash)

    private fun tx(id: Long, type: String, from: Long?, to: Long? = null) =
        Transaction(id = id, type = type, amount = 10.0, accountId = from, transferToId = to)

    @Test
    fun withNoHistoryTheFirstAccountsAreUsed() {
        assertEquals(EntryAccounts(1, 2), startingAccounts("EXPENSE", emptyList(), all))
        assertEquals(EntryAccounts(1, 1), startingAccounts("EXPENSE", emptyList(), listOf(wallet)))
        assertEquals(EntryAccounts(null, null), startingAccounts("EXPENSE", emptyList(), emptyList()))
    }

    @Test
    fun eachTypeRemembersTheAccountOfItsOwnNewestEntry() {
        // Id 9 was typed last even though it's dated earlier than the others
        val txs = listOf(
            tx(5, "INCOME", 2),
            tx(9, "EXPENSE", 3).copy(dateMillis = 1_000L),
            tx(7, "EXPENSE", 1),
            tx(8, "TRANSFER", 2, 3)
        )
        assertEquals(3L, startingAccounts("EXPENSE", txs, all).fromId)
        assertEquals(2L, startingAccounts("INCOME", txs, all).fromId)
        assertEquals(EntryAccounts(2, 3), startingAccounts("TRANSFER", txs, all))
    }

    @Test
    fun entriesFromOtherPagesAndArchivedAccountsDontCount() {
        val txs = listOf(
            tx(1, "EXPENSE", 2),
            tx(2, "EXPENSE", 3).copy(recurringId = 1),
            tx(3, "EXPENSE", 3).copy(debtId = 1),
            tx(4, "EXPENSE", 99),
            tx(5, "TRANSFER", 3, 1).copy(goalId = 1, goalFlow = "IN"),
            tx(6, "TRANSFER", 3).copy(investmentId = 1),
            tx(7, "TRANSFER", 3, 99)
        )
        assertEquals(2L, startingAccounts("EXPENSE", txs, all).fromId)
        assertEquals(EntryAccounts(1, 2), startingAccounts("TRANSFER", txs, all))
    }

    @Test
    fun aTransferNeverStartsWithTheSameAccountTwice() {
        assertEquals(2L, otherAccount(1, all))
        assertEquals(1L, otherAccount(2, all))
    }
}
