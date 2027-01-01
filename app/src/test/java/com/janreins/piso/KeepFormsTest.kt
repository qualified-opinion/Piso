package com.janreins.piso

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextReplacement
import com.janreins.piso.data.models.Account
import com.janreins.piso.data.models.Debt
import com.janreins.piso.ui.accounts.AccountDialog
import com.janreins.piso.ui.budgets.BudgetDialog
import com.janreins.piso.ui.debts.CardPurchaseDialog
import com.janreins.piso.ui.debts.DebtDialog
import com.janreins.piso.ui.goals.GoalDialog
import com.janreins.piso.ui.invest.InvestDialog
import com.janreins.piso.ui.recurring.RecurringDialog
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Half-filled forms keep what was typed after a lock or a rotation. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class KeepFormsTest {
    @get:Rule val compose = createComposeRule()

    private val wallet = Account(id = 1, name = "Wallet", kind = "Cash", balance = 100.0)
    private val card = Debt(
        id = 4,
        name = "Visa",
        kind = "Credit Card",
        originalAmount = 1000.0,
        remainingAmount = 200.0,
        tracksPurchases = true
    )

    @Test
    fun aHalfFilledGoalIsStillThereAfterTheLockScreen() {
        var locked by mutableStateOf(false)
        compose.setContent {
            MaterialTheme {
                val state = rememberSaveableStateHolder()
                if (!locked) {
                    state.SaveableStateProvider("app") {
                        GoalDialog(accounts = listOf(wallet), onDismiss = {}, onSave = { _, _ -> })
                    }
                }
            }
        }
        compose.onNodeWithTag("goal_name_input").performTextReplacement("Japan trip")
        compose.onNodeWithTag("goal_target_input").performTextReplacement("50000")

        compose.runOnIdle { locked = true }
        compose.onNodeWithTag("goal_name_input").assertDoesNotExist()
        compose.runOnIdle { locked = false }

        compose.onNodeWithTag("goal_name_input").assertTextContains("Japan trip")
        compose.onNodeWithTag("goal_target_input").assertTextContains("50000")
    }

    @Test
    fun aHalfFilledGoalKeepsItsTextWhenTheScreenIsRebuilt() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            MaterialTheme {
                GoalDialog(accounts = listOf(wallet), onDismiss = {}, onSave = { _, _ -> })
            }
        }
        compose.onNodeWithTag("goal_name_input").performTextReplacement("Emergency")
        compose.onNodeWithTag("goal_target_input").performTextReplacement("12000")
        restoration.emulateSavedInstanceStateRestore()

        compose.onNodeWithTag("goal_name_input").assertTextContains("Emergency")
        compose.onNodeWithTag("goal_target_input").assertTextContains("12000")
    }

    @Test
    fun aHalfFilledDebtKeepsItsTextWhenTheScreenIsRebuilt() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            MaterialTheme {
                DebtDialog(onDismiss = {}, onSave = { _, _ -> })
            }
        }
        compose.onNodeWithTag("debt_name_input").performTextReplacement("Friend loan")
        compose.onNodeWithTag("debt_original_input").performTextReplacement("3000")
        restoration.emulateSavedInstanceStateRestore()

        compose.onNodeWithTag("debt_name_input").assertTextContains("Friend loan")
        compose.onNodeWithTag("debt_original_input").assertTextContains("3000")
    }

    @Test
    fun aHalfFilledCardPurchaseKeepsItsTextWhenTheScreenIsRebuilt() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            MaterialTheme {
                CardPurchaseDialog(
                    card = card,
                    categories = emptyList(),
                    subcategories = emptyList(),
                    onDismiss = {},
                    onConfirm = { _, _, _, _, _ -> }
                )
            }
        }
        compose.onNodeWithTag("card_purchase_amount_input").performTextReplacement("250.50")
        compose.onNodeWithTag("card_purchase_note_input").performTextReplacement("Groceries")
        restoration.emulateSavedInstanceStateRestore()

        compose.onNodeWithTag("card_purchase_amount_input").assertTextContains("250.50")
        compose.onNodeWithTag("card_purchase_note_input").assertTextContains("Groceries")
    }

    @Test
    fun aHalfFilledAccountKeepsItsTextWhenTheScreenIsRebuilt() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            MaterialTheme {
                AccountDialog(onDismiss = {}, onSave = {})
            }
        }
        compose.onNodeWithTag("account_name_input").performTextReplacement("GCash")
        compose.onNodeWithTag("account_balance_input").performTextReplacement("1500")
        restoration.emulateSavedInstanceStateRestore()

        compose.onNodeWithTag("account_name_input").assertTextContains("GCash")
        compose.onNodeWithTag("account_balance_input").assertTextContains("1500")
    }

    @Test
    fun aHalfFilledBudgetKeepsItsTextWhenTheScreenIsRebuilt() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            MaterialTheme {
                BudgetDialog(onDismiss = {}, onSave = {})
            }
        }
        compose.onNodeWithTag("budget_limit_input").performTextReplacement("4500")
        restoration.emulateSavedInstanceStateRestore()

        compose.onNodeWithTag("budget_limit_input").assertTextContains("4500")
    }

    @Test
    fun aHalfFilledInvestmentKeepsItsTextWhenTheScreenIsRebuilt() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            MaterialTheme {
                InvestDialog(onDismiss = {}, onSave = {})
            }
        }
        compose.onNodeWithTag("invest_name_input").performTextReplacement("Index fund")
        compose.onNodeWithTag("invest_value_input").performTextReplacement("8000")
        restoration.emulateSavedInstanceStateRestore()

        compose.onNodeWithTag("invest_name_input").assertTextContains("Index fund")
        compose.onNodeWithTag("invest_value_input").assertTextContains("8000")
    }

    @Test
    fun aHalfFilledRecurringFormKeepsItsTextWhenTheScreenIsRebuilt() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            MaterialTheme {
                RecurringDialog(
                    accounts = listOf(wallet),
                    categories = emptyList(),
                    subcategories = emptyList(),
                    onDismiss = {},
                    onSave = {}
                )
            }
        }
        compose.onNodeWithTag("recurring_amount_input").performTextReplacement("99")
        compose.onNodeWithTag("recurring_note_input").performTextReplacement("Netflix")
        restoration.emulateSavedInstanceStateRestore()

        compose.onNodeWithTag("recurring_amount_input").assertTextContains("99")
        compose.onNodeWithTag("recurring_note_input").assertTextContains("Netflix")
    }
}
