package com.janreins.piso

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.janreins.piso.data.local.AppDatabase
import com.janreins.piso.data.local.UserProfileManager
import com.janreins.piso.data.models.Budget
import com.janreins.piso.data.models.Debt
import com.janreins.piso.data.repository.FinanceRepository
import com.janreins.piso.util.DateUtil
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The real screen switch in MainActivity: each listed form, lock screen, form again. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MainActivityKeepsFormsTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private val manager: UserProfileManager
        get() = UserProfileManager.getInstance(ApplicationProvider.getApplicationContext())

    @Before
    fun setUp() {
        compose.runOnUiThread { manager.createProfile("Juan", "987654") }
        compose.waitForIdle()
    }

    @After
    fun tearDown() = manager.clearProfile()

    private fun lockAndUnlock() {
        compose.runOnUiThread { manager.lock() }
        compose.onNodeWithTag("lock_screen").assertIsDisplayed()
        compose.runOnUiThread { manager.unlock("987654") }
        compose.waitForIdle()
    }

    private fun openMore(tag: String) {
        compose.onNodeWithTag("nav_more").performClick()
        compose.onNodeWithTag("more_screen_content").performScrollToNode(hasTestTag(tag))
        compose.onNodeWithTag(tag).performClick()
    }

    @Test
    fun aHalfFilledGoalComesBackAfterLockAndUnlock() {
        compose.onNodeWithTag("nav_goals").performClick()
        compose.onNodeWithTag("goals_fab").performClick()
        compose.onNodeWithTag("goal_name_input").performTextReplacement("Japan trip")
        compose.onNodeWithTag("goal_target_input").performTextReplacement("50000")

        compose.runOnUiThread { manager.lock() }
        compose.onNodeWithTag("goal_name_input").assertDoesNotExist()
        compose.runOnUiThread { manager.unlock("987654") }

        compose.onNodeWithTag("goal_name_input").assertTextContains("Japan trip")
        compose.onNodeWithTag("goal_target_input").assertTextContains("50000")
    }

    @Test
    fun aHalfFilledGoalComesBackAfterRotation() {
        compose.onNodeWithTag("nav_goals").performClick()
        compose.onNodeWithTag("goals_fab").performClick()
        compose.onNodeWithTag("goal_name_input").performTextReplacement("Japan trip")

        compose.activityRule.scenario.recreate()
        compose.waitForIdle()

        compose.onNodeWithTag("goal_name_input").assertTextContains("Japan trip")
    }

    @Test
    fun aHalfFilledDebtComesBackAfterLockAndUnlock() {
        openMore("more_debts_button")
        compose.onNodeWithTag("debts_fab").performClick()
        compose.onNodeWithTag("debt_name_input").performTextReplacement("Friend loan")
        compose.onNodeWithTag("debt_original_input").performTextReplacement("3000")

        lockAndUnlock()

        compose.onNodeWithTag("debt_name_input").assertTextContains("Friend loan")
        compose.onNodeWithTag("debt_original_input").assertTextContains("3000")
    }

    @Test
    fun aHalfFilledDebtComesBackAfterRotation() {
        openMore("more_debts_button")
        compose.onNodeWithTag("debts_fab").performClick()
        compose.onNodeWithTag("debt_name_input").performTextReplacement("Friend loan")

        compose.activityRule.scenario.recreate()
        compose.waitForIdle()

        compose.onNodeWithTag("debt_name_input").assertTextContains("Friend loan")
    }

    @Test
    fun aHalfFilledCardPurchaseComesBackAfterLockAndUnlock() {
        runBlocking {
            FinanceRepository(AppDatabase.getDatabase(ApplicationProvider.getApplicationContext()))
                .insertDebt(
                    Debt(
                        name = "Visa",
                        kind = "Credit Card",
                        originalAmount = 1000.0,
                        remainingAmount = 200.0,
                        tracksPurchases = true
                    )
                )
        }
        openMore("more_debts_button")
        compose.waitUntil(5_000) {
            compose.onAllNodes(androidx.compose.ui.test.hasTestTag("card_add_purchase_button"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("card_add_purchase_button").performClick()
        compose.onNodeWithTag("card_purchase_amount_input").performTextReplacement("250.50")
        compose.onNodeWithTag("card_purchase_note_input").performTextReplacement("Groceries")

        lockAndUnlock()

        compose.onNodeWithTag("card_purchase_amount_input").assertTextContains("250.50")
        compose.onNodeWithTag("card_purchase_note_input").assertTextContains("Groceries")
    }

    @Test
    fun aHalfFilledAccountComesBackAfterLockAndUnlock() {
        compose.onNodeWithTag("nav_accounts").performClick()
        compose.onNodeWithTag("accounts_fab").performClick()
        compose.onNodeWithTag("account_name_input").performTextReplacement("GCash")
        compose.onNodeWithTag("account_balance_input").performTextReplacement("1500")

        lockAndUnlock()

        compose.onNodeWithTag("account_name_input").assertTextContains("GCash")
        compose.onNodeWithTag("account_balance_input").assertTextContains("1500")
    }

    @Test
    fun aHalfFilledAccountComesBackAfterRotation() {
        compose.onNodeWithTag("nav_accounts").performClick()
        compose.onNodeWithTag("accounts_fab").performClick()
        compose.onNodeWithTag("account_name_input").performTextReplacement("GCash")

        compose.activityRule.scenario.recreate()
        compose.waitForIdle()

        compose.onNodeWithTag("account_name_input").assertTextContains("GCash")
    }

    @Test
    fun aHalfFilledBudgetComesBackAfterLockAndUnlock() {
        openMore("more_budgets_button")
        compose.onNodeWithTag("budgets_fab").performClick()
        compose.onNodeWithTag("budget_limit_input").performTextReplacement("4500")

        lockAndUnlock()

        compose.onNodeWithTag("budget_limit_input").assertTextContains("4500")
    }

    @Test
    fun aHalfFilledBudgetComesBackAfterRotation() {
        openMore("more_budgets_button")
        compose.onNodeWithTag("budgets_fab").performClick()
        compose.onNodeWithTag("budget_limit_input").performTextReplacement("4500")

        compose.activityRule.scenario.recreate()
        compose.waitForIdle()

        compose.onNodeWithTag("budget_limit_input").assertTextContains("4500")
    }

    @Test
    fun editingAPastMonthBudgetSurvivesRecreation() {
        val previousMonth = DateUtil.shiftMonthKey(DateUtil.getCurrentMonthKey(), -1)
        runBlocking {
            FinanceRepository(AppDatabase.getDatabase(ApplicationProvider.getApplicationContext()))
                .insertBudget(
                    Budget(
                        category = "Food",
                        limitAmount = 1234.0,
                        monthKey = previousMonth
                    )
                )
        }
        openMore("more_budgets_button")
        compose.onNodeWithTag("budget_prev_month_button").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasText("Food")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Food").performClick()
        compose.onNodeWithTag("budget_limit_input").performTextReplacement("1500")

        compose.activityRule.scenario.recreate()
        compose.waitForIdle()

        compose.onNodeWithTag("budget_limit_input").assertTextContains("1500")
    }

    @Test
    fun aHalfFilledInvestmentComesBackAfterLockAndUnlock() {
        openMore("more_invest_button")
        compose.onNodeWithTag("invest_fab").performClick()
        compose.onNodeWithTag("invest_name_input").performTextReplacement("Index fund")
        compose.onNodeWithTag("invest_value_input").performTextReplacement("8000")

        lockAndUnlock()

        compose.onNodeWithTag("invest_name_input").assertTextContains("Index fund")
        compose.onNodeWithTag("invest_value_input").assertTextContains("8000")
    }

    @Test
    fun aHalfFilledInvestmentComesBackAfterRotation() {
        openMore("more_invest_button")
        compose.onNodeWithTag("invest_fab").performClick()
        compose.onNodeWithTag("invest_name_input").performTextReplacement("Index fund")

        compose.activityRule.scenario.recreate()
        compose.waitForIdle()

        compose.onNodeWithTag("invest_name_input").assertTextContains("Index fund")
    }

    @Test
    fun aHalfFilledRecurringFormComesBackAfterLockAndUnlock() {
        openMore("more_recurring_button")
        compose.onNodeWithTag("recurring_fab").performClick()
        compose.onNodeWithTag("recurring_amount_input").performTextReplacement("99")
        compose.onNodeWithTag("recurring_note_input").performTextReplacement("Netflix")

        lockAndUnlock()

        compose.onNodeWithTag("recurring_amount_input").assertTextContains("99")
        compose.onNodeWithTag("recurring_note_input").assertTextContains("Netflix")
    }

    @Test
    fun aHalfFilledRecurringFormComesBackAfterRotation() {
        openMore("more_recurring_button")
        compose.onNodeWithTag("recurring_fab").performClick()
        compose.onNodeWithTag("recurring_note_input").performTextReplacement("Netflix")

        compose.activityRule.scenario.recreate()
        compose.waitForIdle()

        compose.onNodeWithTag("recurring_note_input").assertTextContains("Netflix")
    }

    @Test
    fun nothingTypedInAGoalFormSurvivesAReset() {
        compose.onNodeWithTag("nav_goals").performClick()
        compose.onNodeWithTag("goals_fab").performClick()
        compose.onNodeWithTag("goal_name_input").performTextReplacement("Japan trip")

        compose.runOnUiThread { manager.lock() }
        compose.onNodeWithTag("lock_screen").assertIsDisplayed()
        compose.runOnUiThread { manager.clearProfile() }
        compose.waitForIdle()
        compose.runOnUiThread { manager.createProfile("Maria", null) }
        compose.waitForIdle()
        compose.onNodeWithTag("welcome_screen").assertDoesNotExist()
        compose.onNodeWithTag("goal_name_input").assertDoesNotExist()
    }
}
