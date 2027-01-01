package com.janreins.piso

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.janreins.piso.data.local.AppDatabase
import com.janreins.piso.data.models.Account
import com.janreins.piso.data.models.BackupData
import com.janreins.piso.data.models.Debt
import com.janreins.piso.data.models.Goal
import com.janreins.piso.data.models.Investment
import com.janreins.piso.data.models.RecurringRule
import com.janreins.piso.data.models.Transaction
import com.janreins.piso.data.models.amountOwed
import com.janreins.piso.data.repository.BackupSafety
import com.janreins.piso.data.repository.FinanceRepository
import com.janreins.piso.data.repository.RecurringCatchUp
import com.janreins.piso.ui.activity.deleteTransactionConfirmMessage
import com.janreins.piso.ui.goals.goalAddMoneyMessage
import com.janreins.piso.ui.settings.clearAllDataMessage
import com.janreins.piso.ui.settings.parseBackupText
import com.janreins.piso.util.RecurringSchedule
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PackCSafetyTest {

    @get:Rule val temporaryFolder = TemporaryFolder()

    private lateinit var database: AppDatabase
    private lateinit var repository: FinanceRepository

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

    private suspend fun snapshot() = BackupData.fromJsonString(repository.exportBackupJson())!!

    @Test
    fun badDateOrTypeIsRefusedAndCurrentDataIsKept() = runBlocking {
        repository.insertAccount(Account(name = "Wallet", kind = "Cash", balance = 900.0))
        val before = snapshot()
        val unknownType = JSONObject(before.toJsonString()).put(
            "transactions",
            org.json.JSONArray("""[{"type":"BONUS","amount":10.0,"dateMillis":1700000000000}]""")
        ).toString()
        val badDate = JSONObject(before.toJsonString()).put(
            "recurringRules",
            org.json.JSONArray(
                """[{"type":"EXPENSE","category":"Fare","amount":50.0,"frequency":"DAILY","startDay":${Long.MIN_VALUE},"nextDueDay":${Long.MIN_VALUE}}]"""
            )
        ).toString()

        val typePreview = parseBackupText(unknownType)
        assertNull(typePreview.data)
        assertTrue(typePreview.error!!.contains("type Piso doesn't know"))
        val datePreview = parseBackupText(badDate)
        assertNull(datePreview.data)
        assertTrue(datePreview.error!!.contains("date Piso can't use"))

        assertFalse(repository.importBackupJson(unknownType))
        assertFalse(repository.importBackupJson(badDate))
        assertEquals(before.copy(exportedAt = null), snapshot().copy(exportedAt = null))
        assertEquals("Wallet", snapshot().accounts.single().name)
    }

    @Test
    fun olderPisoBackupsStillRestore() = runBlocking {
        val v1 = """
            {
              "appName": "Piso",
              "version": 1,
              "accounts": [{"id": 1, "name": "Wallet", "kind": "Cash", "balance": 250.0}],
              "transactions": [{"id": 1, "dateMillis": 1700000000000, "type": "EXPENSE", "category": "Food", "amount": 40.0, "accountId": 1}],
              "budgets": [], "goals": [], "debts": [], "investments": []
            }
        """.trimIndent()
        assertTrue(repository.importBackupJson(v1))
        assertEquals("Wallet", snapshot().accounts.single().name)
        assertEquals(40.0, snapshot().transactions.single().amount, 0.0)

        val exported = repository.exportBackupJson()
        repository.clearAllData(keepUndo = false)
        assertTrue(repository.importBackupJson(exported))
        assertEquals("Food", snapshot().transactions.single().category)
    }

    @Test
    fun aScheduleFarInThePastDoesNotCreateYearsOfEntries() = runBlocking {
        val wallet = repository.insertAccount(Account(name = "Wallet", kind = "Cash", balance = 100_000.0))
        val start = LocalDate.of(2010, 1, 1).toEpochDay()
        val today = LocalDate.of(2026, 1, 1).toEpochDay()
        repository.insertRecurringRule(
            RecurringRule(
                type = "EXPENSE",
                category = "Transport",
                amount = 1.0,
                accountId = wallet,
                frequency = RecurringRule.DAILY,
                anchorDay = 1,
                startDay = start,
                nextDueDay = start
            )
        )

        val started = System.nanoTime()
        val catchUp = repository.postDueRecurring(today = today)
        val elapsedMs = (System.nanoTime() - started) / 1_000_000
        assertEquals(RecurringSchedule.MAX_CATCH_UP, catchUp.made)
        assertTrue(catchUp.skipped > 1)
        assertEquals(
            "Added 400 entries for Transport; ${catchUp.skipped} older dates were skipped",
            catchUp.message()
        )
        assertEquals(RecurringSchedule.MAX_CATCH_UP, repository.allTransactions.first().size)
        assertTrue("catch-up took ${elapsedMs}ms", elapsedMs < 15_000)
        assertEquals(0, repository.postDueRecurring(today = today).made)
        assertEquals(
            today + 1,
            database.recurringDao().getAllRules().first().single().nextDueDay
        )
    }

    @Test
    fun catchUpMessageDoesNotCreditEveryEntryToTheOneCappedSchedule() = runBlocking {
        val wallet = repository.insertAccount(Account(name = "Wallet", kind = "Cash", balance = 100_000.0))
        val today = LocalDate.of(2026, 1, 1)
        val farStart = LocalDate.of(2010, 1, 1).toEpochDay()
        repository.insertRecurringRule(
            RecurringRule(
                type = "EXPENSE",
                category = "Transport",
                amount = 1.0,
                accountId = wallet,
                frequency = RecurringRule.DAILY,
                anchorDay = 1,
                startDay = farStart,
                nextDueDay = farStart
            )
        )
        repository.insertRecurringRule(
            RecurringRule(
                type = "EXPENSE",
                category = "Rent",
                amount = 50.0,
                accountId = wallet,
                frequency = RecurringRule.MONTHLY,
                anchorDay = 1,
                startDay = today.toEpochDay(),
                nextDueDay = today.toEpochDay()
            )
        )

        val catchUp = repository.postDueRecurring(today = today.toEpochDay())
        assertEquals(RecurringSchedule.MAX_CATCH_UP + 1, catchUp.made)
        assertEquals(2, catchUp.postedScheduleCount)
        assertEquals(listOf("Transport"), catchUp.skippedScheduleNames)
        assertTrue(catchUp.skipped > 1)
        val message = catchUp.message()!!
        assertEquals(
            "Added ${catchUp.made} entries; ${catchUp.skipped} older dates were skipped",
            message
        )
        assertFalse(message.contains("for Transport"))
    }

    @Test
    fun catchUpMessageUsesSingularWhenOneOlderDateWasSkipped() {
        assertEquals(
            "Added 1 entry for Rent; 1 older date was skipped",
            RecurringCatchUp(
                made = 1,
                skipped = 1,
                skippedScheduleNames = listOf("Rent"),
                postedScheduleCount = 1
            ).message()
        )
    }

    @Test
    fun undoRestoresAnExpenseATransferAndACardPurchase() = runBlocking {
        val wallet = repository.insertAccount(Account(name = "Wallet", kind = "Cash", balance = 5000.0))
        val bank = repository.insertAccount(Account(name = "Bank", kind = "Bank", balance = 2000.0))
        val cardId = repository.insertDebt(
            Debt(name = "BPI Card", kind = "Credit Card", originalAmount = 50000.0, remainingAmount = 0.0, tracksPurchases = true)
        )

        repository.addTransaction(
            Transaction(type = "EXPENSE", category = "Food", amount = 150.0, accountId = wallet)
        )
        val expense = repository.allTransactions.first().single()
        val afterExpense = balances(wallet, bank) to owed(cardId)
        val deletedExpense = repository.deleteTransaction(expense)!!
        assertEquals(5000.0, balance(wallet), 0.0)
        assertTrue(repository.restoreDeletedTransaction(deletedExpense))
        assertEquals(afterExpense.first, balances(wallet, bank))
        assertEquals(afterExpense.second, owed(cardId), 0.0)
        assertEquals(expense.id, repository.allTransactions.first().single { it.id == expense.id }.id)

        repository.addTransaction(
            Transaction(type = "TRANSFER", category = "Transfer", amount = 300.0, accountId = wallet, transferToId = bank)
        )
        val transfer = repository.allTransactions.first().single { it.type == "TRANSFER" }
        val afterTransfer = balances(wallet, bank)
        val deletedTransfer = repository.deleteTransaction(transfer)!!
        assertEquals(4850.0, balance(wallet), 0.0)
        assertEquals(2000.0, balance(bank), 0.0)
        assertTrue(repository.restoreDeletedTransaction(deletedTransfer))
        assertEquals(afterTransfer, balances(wallet, bank))

        repository.recordCardPurchase(cardId, 800.0, "Food")
        val purchase = repository.allTransactions.first().single { it.debtId == cardId }
        val afterPurchase = balances(wallet, bank) to owed(cardId)
        val deletedPurchase = repository.deleteTransaction(purchase)!!
        assertEquals(0.0, owed(cardId), 0.0)
        assertTrue(repository.restoreDeletedTransaction(deletedPurchase))
        assertEquals(afterPurchase.first, balances(wallet, bank))
        assertEquals(afterPurchase.second, owed(cardId), 0.0)
        assertEquals(800.0, owed(cardId), 0.0)
    }

    @Test
    fun undoIsRefusedAfterTheLinkedAccountIsDeletedAndLeavesBalancesAlone() = runBlocking {
        val wallet = repository.insertAccount(Account(name = "Wallet", kind = "Cash", balance = 1000.0))
        val spare = repository.insertAccount(Account(name = "Spare", kind = "Cash", balance = 200.0))
        repository.addTransaction(
            Transaction(type = "EXPENSE", category = "Food", amount = 50.0, accountId = spare)
        )
        val expense = repository.allTransactions.first().single()
        val deleted = repository.deleteTransaction(expense)!!
        assertEquals(200.0, balance(spare), 0.0)
        assertTrue(repository.deleteAccount(database.accountDao().getAccountById(spare)!!))

        assertFalse(repository.restoreDeletedTransaction(deleted))
        assertTrue(repository.allTransactions.first().isEmpty())
        assertEquals(1000.0, balance(wallet), 0.0)
        assertNull(database.accountDao().getAccountById(spare))
    }

    @Test
    fun undoRestoresAnInvestmentBuyACardPaymentAndAGoalMove() = runBlocking {
        val wallet = repository.insertAccount(Account(name = "Wallet", kind = "Cash", balance = 10000.0))
        val fundId = repository.insertInvestment(
            Investment(name = "Index Fund", kind = "Stocks", currentValue = 0.0)
        )
        repository.buyInvestment(fundId, 500.0, wallet)
        val buy = repository.allTransactions.first().single()
        val afterBuyWallet = balance(wallet)
        val afterBuyValue = database.investmentDao().getInvestmentById(fundId)!!.currentValue
        val deletedBuy = repository.deleteTransaction(buy)!!
        assertEquals(10000.0, balance(wallet), 0.0)
        assertTrue(repository.restoreDeletedTransaction(deletedBuy))
        assertEquals(afterBuyWallet, balance(wallet), 0.0)
        assertEquals(afterBuyValue, database.investmentDao().getInvestmentById(fundId)!!.currentValue, 0.0)

        val cardId = repository.insertDebt(
            Debt(name = "BPI Card", kind = "Credit Card", originalAmount = 50000.0, remainingAmount = 0.0, tracksPurchases = true)
        )
        repository.recordCardPurchase(cardId, 800.0, "Food")
        repository.recordDebtPayment(cardId, 300.0, wallet)
        val payment = repository.allTransactions.first().single { it.debtId == cardId && it.type == "TRANSFER" }
        val afterPayWallet = balance(wallet)
        val afterPayOwed = owed(cardId)
        val deletedPayment = repository.deleteTransaction(payment)!!
        assertTrue(repository.restoreDeletedTransaction(deletedPayment))
        assertEquals(afterPayWallet, balance(wallet), 0.0)
        assertEquals(afterPayOwed, owed(cardId), 0.0)

        val goalId = repository.insertGoal(Goal(name = "Phone", targetAmount = 2000.0))
        repository.addMoneyToGoal(goalId, 400.0, wallet)
        val move = repository.allTransactions.first().single { it.goalId == goalId }
        val afterGoalWallet = balance(wallet)
        val afterGoalSaved = database.goalDao().getGoalById(goalId)!!.currentAmount
        val deletedMove = repository.deleteTransaction(move)!!
        assertTrue(repository.restoreDeletedTransaction(deletedMove))
        assertEquals(afterGoalWallet, balance(wallet), 0.0)
        assertEquals(afterGoalSaved, database.goalDao().getGoalById(goalId)!!.currentAmount, 0.0)
    }

    @Test
    fun undoIsRefusedWhenTheTransferDestinationIsGone() = runBlocking {
        val wallet = repository.insertAccount(Account(name = "Wallet", kind = "Cash", balance = 1000.0))
        val bank = repository.insertAccount(Account(name = "Bank", kind = "Bank", balance = 200.0))
        repository.addTransaction(
            Transaction(type = "TRANSFER", category = "Transfer", amount = 150.0, accountId = wallet, transferToId = bank)
        )
        val transfer = repository.allTransactions.first().single()
        val deleted = repository.deleteTransaction(transfer)!!
        assertEquals(1000.0, balance(wallet), 0.0)
        assertEquals(200.0, balance(bank), 0.0)
        assertTrue(repository.deleteAccount(database.accountDao().getAccountById(bank)!!))

        assertFalse(repository.restoreDeletedTransaction(deleted))
        assertTrue(repository.allTransactions.first().isEmpty())
        assertEquals(1000.0, balance(wallet), 0.0)
        assertNull(database.accountDao().getAccountById(bank))
    }

    @Test
    fun undoIsRefusedWhenTheLinkedGoalIsGone() = runBlocking {
        val wallet = repository.insertAccount(Account(name = "Wallet", kind = "Cash", balance = 1000.0))
        val goalId = repository.insertGoal(Goal(name = "Phone", targetAmount = 2000.0))
        repository.addMoneyToGoal(goalId, 400.0, wallet)
        val move = repository.allTransactions.first().single()
        val deleted = repository.deleteTransaction(move)!!
        assertEquals(1000.0, balance(wallet), 0.0)
        repository.deleteGoal(database.goalDao().getGoalById(goalId)!!)

        assertFalse(repository.restoreDeletedTransaction(deleted))
        assertTrue(repository.allTransactions.first().isEmpty())
        assertEquals(1000.0, balance(wallet), 0.0)
        assertNull(database.goalDao().getGoalById(goalId))
    }

    @Test
    fun undoIsRefusedWhenTheLinkedCardIsGone() = runBlocking {
        val wallet = repository.insertAccount(Account(name = "Wallet", kind = "Cash", balance = 1000.0))
        val cardId = repository.insertDebt(
            Debt(name = "BPI Card", kind = "Credit Card", originalAmount = 50000.0, remainingAmount = 0.0, tracksPurchases = true)
        )
        repository.recordCardPurchase(cardId, 800.0, "Food")
        repository.recordDebtPayment(cardId, 300.0, wallet)
        val payment = repository.allTransactions.first().single { it.debtId == cardId && it.type == "TRANSFER" }
        val deleted = repository.deleteTransaction(payment)!!
        val walletAfterDelete = balance(wallet)
        val owedAfterDelete = owed(cardId)
        repository.deleteDebt(database.debtDao().getDebtById(cardId)!!)

        assertFalse(repository.restoreDeletedTransaction(deleted))
        assertEquals(walletAfterDelete, balance(wallet), 0.0)
        assertNull(database.debtDao().getDebtById(cardId))
        assertEquals(1, repository.allTransactions.first().size)
        assertEquals(owedAfterDelete, 800.0, 0.0)
    }

    @Test
    fun undoIsRefusedWhenTheLinkedInvestmentIsGone() = runBlocking {
        val wallet = repository.insertAccount(Account(name = "Wallet", kind = "Cash", balance = 10000.0))
        val fundId = repository.insertInvestment(
            Investment(name = "Index Fund", kind = "Stocks", currentValue = 0.0)
        )
        repository.buyInvestment(fundId, 500.0, wallet)
        val buy = repository.allTransactions.first().single()
        val deleted = repository.deleteTransaction(buy)!!
        assertEquals(10000.0, balance(wallet), 0.0)
        repository.deleteInvestment(database.investmentDao().getInvestmentById(fundId)!!)

        assertFalse(repository.restoreDeletedTransaction(deleted))
        assertTrue(repository.allTransactions.first().isEmpty())
        assertEquals(10000.0, balance(wallet), 0.0)
        assertNull(database.investmentDao().getInvestmentById(fundId))
    }

    @Test
    fun undoClearsARecurringIdWhoseScheduleWasDeleted() = runBlocking {
        val wallet = repository.insertAccount(Account(name = "Wallet", kind = "Cash", balance = 1000.0))
        val today = LocalDate.of(2026, 1, 1).toEpochDay()
        val ruleId = repository.insertRecurringRule(
            RecurringRule(
                type = "EXPENSE",
                category = "Transport",
                amount = 40.0,
                accountId = wallet,
                frequency = RecurringRule.DAILY,
                anchorDay = 1,
                startDay = today,
                nextDueDay = today
            )
        )
        assertEquals(1, repository.postDueRecurring(today = today).made)
        val entry = repository.allTransactions.first().single()
        assertEquals(ruleId, entry.recurringId)
        val deleted = repository.deleteTransaction(entry)!!
        assertEquals(1000.0, balance(wallet), 0.0)
        repository.deleteRecurringRule(database.recurringDao().getRuleById(ruleId)!!)

        assertTrue(repository.restoreDeletedTransaction(deleted))
        val restored = repository.allTransactions.first().single()
        assertEquals(deleted.id, restored.id)
        assertNull(restored.recurringId)
        assertEquals(960.0, balance(wallet), 0.0)
    }

    @Test
    fun addingToAFinishedGoalDoesNotSayGoalReachedAgain() = runBlocking {
        val goalId = repository.insertGoal(Goal(name = "Phone", targetAmount = 1000.0))
        assertTrue(repository.addMoneyToGoal(goalId, 1000.0, null))
        assertFalse(repository.addMoneyToGoal(goalId, 50.0, null))
    }

    @Test
    fun fixedMessagesShowTheNewText() {
        val purchase = Transaction(
            type = "EXPENSE",
            category = "Food",
            amount = 80.0,
            debtId = 4,
            debtFlow = "CHARGE"
        )
        val purchaseText = deleteTransactionConfirmMessage(purchase)
        assertTrue(purchaseText.contains("card purchase"))
        assertTrue(purchaseText.contains("What's owed on the card will be updated."))
        assertFalse(purchaseText.contains("this expense"))

        assertEquals("All data cleared.", clearAllDataMessage(undoAvailable = false))
        assertEquals(
            "All data cleared. You can undo this once from Settings.",
            clearAllDataMessage(undoAvailable = true)
        )
        assertEquals("Nice work – goal reached!", goalAddMoneyMessage(justReached = true))
        assertEquals("Added money to goal", goalAddMoneyMessage(justReached = false))
    }

    @Test
    fun clearingAlreadyEmptyDataLeavesNoUndoCopy() = runBlocking {
        repository.clearAllData(keepUndo = false)
        repository.clearAllData()
        assertFalse(repository.hasUndoRestore())
        assertEquals("All data cleared.", clearAllDataMessage(repository.hasUndoRestore()))
    }

    private suspend fun balance(id: Long) = database.accountDao().getAccountById(id)!!.balance
    private suspend fun balances(vararg ids: Long) = ids.associateWith { balance(it) }
    private suspend fun owed(debtId: Long) = database.debtDao().getDebtById(debtId)!!.amountOwed()
}
