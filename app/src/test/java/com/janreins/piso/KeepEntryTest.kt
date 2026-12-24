package com.janreins.piso

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.janreins.piso.data.models.Account
import com.janreins.piso.data.models.Transaction
import com.janreins.piso.ui.activity.TransactionDialog
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The Add/Edit transaction form keeps what was typed, and starts with the account last used. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class KeepEntryTest {
    @get:Rule val compose = createComposeRule()

    private val wallet = Account(id = 1, name = "Wallet", kind = "Cash", balance = 100.0)
    private val bank = Account(id = 2, name = "Bank", kind = "Bank", balance = 100.0)
    private val gcash = Account(id = 3, name = "GCash", kind = "E-wallet", balance = 100.0)
    private val accounts = listOf(wallet, bank, gcash)

    @Test
    fun aHalfTypedEntryIsStillThereAfterTheLockScreen() {
        var locked by mutableStateOf(false)
        var saved: Transaction? = null
        compose.setContent {
            MaterialTheme {
                // The same arrangement as MainActivity: the lock screen replaces the app
                val state = rememberSaveableStateHolder()
                if (!locked) {
                    state.SaveableStateProvider("app") {
                        TransactionDialog(accounts = accounts, onDismiss = {}, onSave = { saved = it })
                    }
                }
            }
        }
        compose.onNodeWithText("Income").performClick()
        compose.onNodeWithTag("transaction_amount_input").performTextReplacement("1250.50")
        compose.onNodeWithTag("transaction_account_select").performScrollTo().performClick()
        compose.onNodeWithText("GCash", substring = true).performClick()
        compose.onNodeWithTag("transaction_note_input").performScrollTo().performTextReplacement("Bonus")

        compose.runOnIdle { locked = true }
        compose.onNodeWithTag("transaction_amount_input").assertDoesNotExist()
        compose.runOnIdle { locked = false }

        compose.onNodeWithTag("transaction_save_button").performClick()
        compose.runOnIdle {
            val tx = requireNotNull(saved)
            assertEquals("INCOME", tx.type)
            assertEquals(1250.50, tx.amount, 0.0)
            assertEquals(3L, tx.accountId)
            assertEquals("Bonus", tx.note)
        }
    }

    @Test
    fun anEditedEntryKeepsItsChangesWhenTheScreenIsRebuilt() {
        val original = Transaction(id = 7, type = "EXPENSE", category = "Food", amount = 80.0, note = "Lunch", accountId = 2)
        var saved: Transaction? = null
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            MaterialTheme {
                TransactionDialog(initialTransaction = original, accounts = accounts, onDismiss = {}, onSave = { saved = it })
            }
        }
        compose.onNodeWithTag("transaction_amount_input").performTextReplacement("95")
        restoration.emulateSavedInstanceStateRestore()

        compose.onNodeWithTag("transaction_save_button").performClick()
        compose.runOnIdle { assertEquals(original.copy(amount = 95.0), saved) }
    }

    @Test
    fun aNewEntryStartsWithTheLastUsedAccountUntilOneIsPicked() {
        val history = listOf(
            Transaction(id = 1, type = "INCOME", amount = 10.0, accountId = 2),
            Transaction(id = 2, type = "EXPENSE", amount = 10.0, accountId = 3)
        )
        compose.setContent {
            MaterialTheme {
                TransactionDialog(accounts = accounts, transactions = history, onDismiss = {}, onSave = {})
            }
        }
        compose.onNodeWithTag("transaction_account_select").performScrollTo().assertIsDisplayed().assertTextContains("GCash")
        compose.onNodeWithText("Income").performScrollTo().performClick()
        compose.onNodeWithTag("transaction_account_select").assertTextContains("Bank")

        compose.onNodeWithTag("transaction_account_select").performScrollTo().performClick()
        compose.onNodeWithText("Wallet", substring = true).performClick()
        compose.onNodeWithText("Expense").performScrollTo().performClick()
        compose.onNodeWithTag("transaction_account_select").assertTextContains("Wallet")
    }
}
