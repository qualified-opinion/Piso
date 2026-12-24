package com.janreins.piso

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.janreins.piso.data.local.UserProfileManager
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The real screen switch in MainActivity: app, lock screen, app again. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MainActivityKeepsEntryTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private val manager: UserProfileManager
        get() = UserProfileManager.getInstance(ApplicationProvider.getApplicationContext())

    @After
    fun tearDown() = manager.clearProfile()

    private fun openAddExpense() {
        compose.onNodeWithTag("home_screen_content").performScrollToNode(hasTestTag("home_add_expense_button"))
        compose.onNodeWithTag("home_add_expense_button").performClick()
    }

    @Test
    fun lockingHidesTheFormAndUnlockingBringsItBackAsTyped() {
        compose.runOnUiThread { manager.createProfile("Juan", "987654") }
        openAddExpense()
        compose.onNodeWithTag("transaction_amount_input").performTextReplacement("432.10")

        compose.runOnUiThread { manager.lock() }
        compose.onNodeWithTag("lock_screen").assertIsDisplayed()
        compose.onNodeWithTag("transaction_amount_input").assertDoesNotExist()

        compose.runOnUiThread { manager.unlock("987654") }
        compose.onNodeWithTag("transaction_amount_input").assertTextContains("432.10")
    }

    @Test
    fun nothingTypedSurvivesAReset() {
        compose.runOnUiThread { manager.createProfile("Juan", "987654") }
        openAddExpense()
        compose.onNodeWithTag("transaction_amount_input").performTextReplacement("432.10")

        compose.runOnUiThread { manager.lock() }
        compose.onNodeWithTag("lock_screen").assertIsDisplayed()
        compose.runOnUiThread { manager.clearProfile() }
        compose.waitForIdle()
        compose.runOnUiThread { manager.createProfile("Maria", null) }
        compose.onNodeWithTag("home_screen_content").assertExists()
        compose.onNodeWithTag("transaction_amount_input").assertDoesNotExist()
    }
}
