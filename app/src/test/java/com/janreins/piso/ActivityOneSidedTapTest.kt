package com.janreins.piso

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.janreins.piso.data.local.AppDatabase
import com.janreins.piso.data.local.UserProfileManager
import com.janreins.piso.data.models.Account
import com.janreins.piso.data.models.Debt
import com.janreins.piso.data.models.Investment
import com.janreins.piso.data.repository.FinanceRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** After an investment or card is deleted, tapping its leftover entry shows the blocked-change message. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ActivityOneSidedTapTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private val manager: UserProfileManager
        get() = UserProfileManager.getInstance(ApplicationProvider.getApplicationContext())

    private lateinit var database: AppDatabase
    private lateinit var repository: FinanceRepository

    @Before
    fun setup() {
        manager.createProfile("Jan", null)
        database = AppDatabase.getDatabase(ApplicationProvider.getApplicationContext())
        repository = FinanceRepository(database)
        runBlocking { repository.clearAllData() }
    }

    @After
    fun tearDown() {
        runBlocking { repository.clearAllData() }
        manager.clearProfile()
    }

    @Test
    fun tappingABuyAfterTheInvestmentIsDeletedShowsTheMessage() {
        runBlocking {
            val wallet = repository.insertAccount(Account(name = "Wallet", kind = "Cash", balance = 10000.0))
            repository.insertAccount(Account(name = "Bank", kind = "Bank", balance = 4000.0))
            val fundId = repository.insertInvestment(Investment(name = "Index Fund", kind = "Stocks", currentValue = 0.0))
            repository.buyInvestment(fundId, 500.0, wallet)
            repository.deleteInvestment(database.investmentDao().getInvestmentById(fundId)!!)
        }

        compose.onNodeWithTag("nav_activity").performClick()
        compose.onNodeWithTag("activity_screen").assertIsDisplayed()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Bought Index Fund").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Bought Index Fund").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("To change this, delete it here and record it again").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("To change this, delete it here and record it again").assertIsDisplayed()
        compose.onNodeWithTag("transaction_amount_input").assertDoesNotExist()
    }

    @Test
    fun tappingASaleAfterTheInvestmentIsDeletedShowsTheMessage() {
        runBlocking {
            val wallet = repository.insertAccount(Account(name = "Wallet", kind = "Cash", balance = 10000.0))
            repository.insertAccount(Account(name = "Bank", kind = "Bank", balance = 4000.0))
            val fundId = repository.insertInvestment(Investment(name = "Index Fund", kind = "Stocks", currentValue = 3000.0))
            repository.sellInvestment(fundId, 400.0, wallet)
            repository.deleteInvestment(database.investmentDao().getInvestmentById(fundId)!!)
        }

        compose.onNodeWithTag("nav_activity").performClick()
        compose.onNodeWithTag("activity_screen").assertIsDisplayed()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Sold Index Fund").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Sold Index Fund").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("To change this, delete it here and record it again").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("To change this, delete it here and record it again").assertIsDisplayed()
        compose.onNodeWithTag("transaction_amount_input").assertDoesNotExist()
    }

    @Test
    fun tappingACardPaymentAfterTheCardIsDeletedShowsTheMessage() {
        runBlocking {
            val wallet = repository.insertAccount(Account(name = "Wallet", kind = "Cash", balance = 5000.0))
            repository.insertAccount(Account(name = "Bank", kind = "Bank", balance = 4000.0))
            val cardId = repository.insertDebt(
                Debt(name = "BPI Card", kind = "Credit Card", originalAmount = 50000.0, remainingAmount = 0.0, tracksPurchases = true)
            )
            repository.recordCardPurchase(cardId, 800.0, "Food")
            repository.recordDebtPayment(cardId, 800.0, wallet)
            repository.deleteDebt(database.debtDao().getDebtById(cardId)!!)
        }

        compose.onNodeWithTag("nav_activity").performClick()
        compose.onNodeWithTag("activity_screen").assertIsDisplayed()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Payment for BPI Card").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Payment for BPI Card").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("To change this, delete it here and record it again").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("To change this, delete it here and record it again").assertIsDisplayed()
        compose.onNodeWithTag("transaction_amount_input").assertDoesNotExist()
    }
}
