package com.janreins.piso

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.janreins.piso.data.local.AppDatabase
import com.janreins.piso.data.models.Account
import com.janreins.piso.data.models.Debt
import com.janreins.piso.data.models.Goal
import com.janreins.piso.data.models.Investment
import com.janreins.piso.data.models.Transaction
import com.janreins.piso.data.models.isOneSidedTransfer
import com.janreins.piso.data.repository.BackupSafety
import com.janreins.piso.data.repository.FinanceRepository
import com.janreins.piso.ui.activity.activityBlockedChangeMessage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OneSidedTransferTest {

    @get:Rule val temporaryFolder = TemporaryFolder()

    private lateinit var database: AppDatabase
    private lateinit var repository: FinanceRepository

    private val october = LocalDate.of(2026, 10, 10).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private val november = LocalDate.of(2026, 11, 5).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private val blockedMessage = "To change this, delete it here and record it again"

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = FinanceRepository(database, BackupSafety(temporaryFolder.newFolder("backups")))
    }

    @After
    fun tearDown() {
        database.close()
    }

    private suspend fun balance(id: Long) = database.accountDao().getAccountById(id)!!.balance

    private suspend fun balances(vararg ids: Long) = ids.associateWith { balance(it) }

    @Test
    fun tappingABuyOrSaleAfterTheInvestmentIsDeletedShowsTheMessage() = runBlocking {
        val wallet = repository.insertAccount(Account(name = "Wallet", kind = "Cash", balance = 10000.0))
        repository.insertAccount(Account(name = "Bank", kind = "Bank", balance = 4000.0))
        val fundId = repository.insertInvestment(Investment(name = "Index Fund", kind = "Stocks", currentValue = 3000.0))
        repository.buyInvestment(fundId, 500.0, wallet, october)
        repository.sellInvestment(fundId, 200.0, wallet, october)

        repository.deleteInvestment(database.investmentDao().getInvestmentById(fundId)!!)

        val leftover = repository.allTransactions.first()
        assertEquals(2, leftover.size)
        leftover.forEach { tx ->
            assertNull(tx.investmentId)
            assertTrue(tx.isOneSidedTransfer)
            assertEquals(blockedMessage, activityBlockedChangeMessage(tx))
        }
    }

    @Test
    fun editingADetachedBuyLeavesEveryOtherAccountUnchanged() = runBlocking {
        val wallet = repository.insertAccount(Account(name = "Wallet", kind = "Cash", balance = 10000.0))
        val bank = repository.insertAccount(Account(name = "Bank", kind = "Bank", balance = 4000.0))
        val fundId = repository.insertInvestment(Investment(name = "Index Fund", kind = "Stocks", currentValue = 0.0))
        repository.buyInvestment(fundId, 500.0, wallet, october)
        repository.deleteInvestment(database.investmentDao().getInvestmentById(fundId)!!)
        val buy = repository.allTransactions.first().single()
        val before = balances(wallet, bank)
        assertEquals(9500.0, before.getValue(wallet), 0.0)
        assertEquals(4000.0, before.getValue(bank), 0.0)

        repository.updateTransaction(
            buy,
            buy.copy(
                amount = 800.0,
                dateMillis = november,
                note = "Edited buy",
                accountId = wallet,
                transferToId = bank
            )
        )

        val saved = repository.allTransactions.first().single()
        assertTrue(saved.isOneSidedTransfer)
        assertEquals(wallet, saved.accountId)
        assertNull(saved.transferToId)
        assertEquals(800.0, saved.amount, 0.0)
        assertEquals(november, saved.dateMillis)
        assertEquals("Edited buy", saved.note)
        assertEquals(9200.0, balance(wallet), 0.0)
        assertEquals(before.getValue(bank), balance(bank), 0.0)
    }

    @Test
    fun editingADetachedSaleLeavesEveryOtherAccountUnchanged() = runBlocking {
        val wallet = repository.insertAccount(Account(name = "Wallet", kind = "Cash", balance = 10000.0))
        val bank = repository.insertAccount(Account(name = "Bank", kind = "Bank", balance = 4000.0))
        val fundId = repository.insertInvestment(Investment(name = "Index Fund", kind = "Stocks", currentValue = 3000.0))
        repository.sellInvestment(fundId, 1000.0, wallet, october)
        repository.deleteInvestment(database.investmentDao().getInvestmentById(fundId)!!)
        val sale = repository.allTransactions.first().single()
        val before = balances(wallet, bank)
        assertEquals(11000.0, before.getValue(wallet), 0.0)
        assertEquals(4000.0, before.getValue(bank), 0.0)

        repository.updateTransaction(
            sale,
            sale.copy(
                amount = 400.0,
                dateMillis = november,
                note = "Edited sale",
                accountId = bank,
                transferToId = wallet
            )
        )

        val saved = repository.allTransactions.first().single()
        assertTrue(saved.isOneSidedTransfer)
        assertNull(saved.accountId)
        assertEquals(wallet, saved.transferToId)
        assertEquals(400.0, saved.amount, 0.0)
        assertEquals(november, saved.dateMillis)
        assertEquals("Edited sale", saved.note)
        assertEquals(10400.0, balance(wallet), 0.0)
        assertEquals(before.getValue(bank), balance(bank), 0.0)
    }

    @Test
    fun editingACardPaymentAfterTheCardIsDeletedLeavesEveryOtherAccountUnchanged() = runBlocking {
        val wallet = repository.insertAccount(Account(name = "Wallet", kind = "Cash", balance = 5000.0))
        val bank = repository.insertAccount(Account(name = "Bank", kind = "Bank", balance = 4000.0))
        val cardId = repository.insertDebt(
            Debt(name = "BPI Card", kind = "Credit Card", originalAmount = 50000.0, remainingAmount = 0.0, tracksPurchases = true)
        )
        repository.recordCardPurchase(cardId, 800.0, "Food", dateMillis = october)
        repository.recordDebtPayment(cardId, 800.0, wallet, november)
        repository.deleteDebt(database.debtDao().getDebtById(cardId)!!)
        val payment = repository.allTransactions.first().single { it.type == "TRANSFER" }
        assertTrue(payment.isOneSidedTransfer)
        assertEquals(blockedMessage, activityBlockedChangeMessage(payment))
        val before = balances(wallet, bank)
        assertEquals(4200.0, before.getValue(wallet), 0.0)
        assertEquals(4000.0, before.getValue(bank), 0.0)

        repository.updateTransaction(
            payment,
            payment.copy(
                amount = 300.0,
                dateMillis = october,
                note = "Edited payment",
                accountId = wallet,
                transferToId = bank
            )
        )

        val saved = repository.allTransactions.first().single { it.id == payment.id }
        assertTrue(saved.isOneSidedTransfer)
        assertEquals(wallet, saved.accountId)
        assertNull(saved.transferToId)
        assertEquals(300.0, saved.amount, 0.0)
        assertEquals(october, saved.dateMillis)
        assertEquals("Edited payment", saved.note)
        assertEquals(4700.0, balance(wallet), 0.0)
        assertEquals(before.getValue(bank), balance(bank), 0.0)
    }

    @Test
    fun editingANormalTransferStillMovesBothAccounts() = runBlocking {
        val bank = repository.insertAccount(Account(name = "Bank", kind = "Bank", balance = 20000.0))
        val wallet = repository.insertAccount(Account(name = "Wallet", kind = "Cash", balance = 1000.0))
        repository.addTransaction(
            Transaction(
                dateMillis = october,
                type = "TRANSFER",
                category = "Transfer",
                amount = 3000.0,
                accountId = bank,
                transferToId = wallet
            )
        )
        val transfer = repository.allTransactions.first().single()
        assertFalse(transfer.isOneSidedTransfer)
        assertNull(activityBlockedChangeMessage(transfer))
        val before = balances(bank, wallet)
        assertEquals(17000.0, before.getValue(bank), 0.0)
        assertEquals(4000.0, before.getValue(wallet), 0.0)

        repository.updateTransaction(transfer, transfer.copy(amount = 1000.0, note = "Edited transfer", dateMillis = november))

        val saved = repository.allTransactions.first().single()
        assertEquals(bank, saved.accountId)
        assertEquals(wallet, saved.transferToId)
        assertEquals(1000.0, saved.amount, 0.0)
        assertEquals("Edited transfer", saved.note)
        assertEquals(19000.0, balance(bank), 0.0)
        assertEquals(2000.0, balance(wallet), 0.0)
    }

    @Test
    fun editingAGoalMoveStillUpdatesTheGoalAndTheAccount() = runBlocking {
        val wallet = repository.insertAccount(Account(name = "Wallet", kind = "Cash", balance = 5000.0))
        val savings = repository.insertAccount(Account(name = "Savings", kind = "Bank", balance = 0.0))
        val goalId = repository.insertGoal(Goal(name = "Trip", targetAmount = 5000.0, currentAmount = 0.0, accountId = savings))
        repository.addMoneyToGoal(goalId, 800.0, wallet, october)
        val move = repository.allTransactions.first().single()
        assertNotNull(activityBlockedChangeMessage(move))
        val before = balances(wallet, savings)
        assertEquals(4200.0, before.getValue(wallet), 0.0)
        assertEquals(800.0, before.getValue(savings), 0.0)
        assertEquals(800.0, database.goalDao().getGoalById(goalId)!!.currentAmount, 0.0)

        repository.updateTransaction(move, move.copy(amount = 300.0, note = "Edited goal", dateMillis = november))

        val saved = repository.allTransactions.first().single()
        assertEquals(wallet, saved.accountId)
        assertEquals(savings, saved.transferToId)
        assertEquals(300.0, saved.amount, 0.0)
        assertEquals(goalId, saved.goalId)
        assertEquals("IN", saved.goalFlow)
        assertEquals(4700.0, balance(wallet), 0.0)
        assertEquals(300.0, balance(savings), 0.0)
        assertEquals(300.0, database.goalDao().getGoalById(goalId)!!.currentAmount, 0.0)
    }

    @Test
    fun editingADetachedCardPurchaseStillDoesNotChargeAnAccount() = runBlocking {
        val wallet = repository.insertAccount(Account(name = "Wallet", kind = "Cash", balance = 5000.0))
        val bank = repository.insertAccount(Account(name = "Bank", kind = "Bank", balance = 4000.0))
        val cardId = repository.insertDebt(
            Debt(name = "BPI Card", kind = "Credit Card", originalAmount = 50000.0, remainingAmount = 0.0, tracksPurchases = true)
        )
        repository.recordCardPurchase(cardId, 400.0, "Food", dateMillis = october)
        repository.deleteDebt(database.debtDao().getDebtById(cardId)!!)
        val detached = repository.allTransactions.first().single()
        assertEquals("To change this, delete it here and add it again", activityBlockedChangeMessage(detached))
        val before = balances(wallet, bank)
        assertEquals(5000.0, before.getValue(wallet), 0.0)
        assertEquals(4000.0, before.getValue(bank), 0.0)

        repository.updateTransaction(
            detached,
            detached.copy(accountId = wallet, type = "EXPENSE", category = "Shopping", note = "edited", amount = 250.0)
        )

        val saved = repository.allTransactions.first().single()
        assertNull(saved.accountId)
        assertNull(saved.transferToId)
        assertEquals("EXPENSE", saved.type)
        assertEquals(250.0, saved.amount, 0.0)
        assertEquals(before.getValue(wallet), balance(wallet), 0.0)
        assertEquals(before.getValue(bank), balance(bank), 0.0)
    }
}
