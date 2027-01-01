package com.janreins.piso

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.janreins.piso.data.local.UserProfileManager
import com.janreins.piso.data.models.Account
import com.janreins.piso.data.models.BackupData
import com.janreins.piso.ui.settings.pinLockoutWaitMessage
import com.janreins.piso.util.BackupCrypto
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PinLockoutDialogsTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private val manager: UserProfileManager
        get() = UserProfileManager.getInstance(ApplicationProvider.getApplicationContext())

    /** Frozen so the 30-second lockout cannot expire while Compose is settling. */
    private var frozenElapsed = 1_000_000L

    @Before
    fun setUp() {
        frozenElapsed = 1_000_000L
        UserProfileManager.elapsedRealtimeForTests = { frozenElapsed }
        compose.runOnUiThread { manager.createProfile("Juan", "987654") }
        compose.waitForIdle()
    }

    @After
    fun tearDown() {
        manager.clearProfile()
        UserProfileManager.elapsedRealtimeForTests = null
    }

    private fun openSettings() {
        compose.onNodeWithTag("nav_more").performClick()
        compose.onNodeWithTag("more_screen_content").performScrollToNode(hasTestTag("more_settings_button"))
        compose.onNodeWithTag("more_settings_button").performClick()
        compose.onNodeWithTag("settings_screen").assertIsDisplayed()
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasTestTag("change_pin_button")).fetchSemanticsNodes().isNotEmpty() &&
                compose.onAllNodes(hasTestTag("remove_pin_button")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("settings_screen_content")
            .performScrollToNode(hasTestTag("change_pin_button"))
        compose.onNodeWithTag("change_pin_button").assertIsDisplayed()
        compose.onNodeWithTag("remove_pin_button").assertIsDisplayed()
    }

    private fun startLockout() {
        repeat(5) { manager.verifyPin("000000") }
        assertTrue(manager.getLockoutRemainingSeconds() in 1..30)
    }

    private fun openPinDialog(buttonTag: String, waitTag: String) {
        compose.onNodeWithTag(buttonTag).performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasTestTag(waitTag)).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun changePinShowsTheLockoutWaitInsteadOfCallingThePinWrong() {
        startLockout()
        openSettings()
        openPinDialog("change_pin_button", "change_pin_lockout_wait")

        compose.onNodeWithTag("change_pin_lockout_wait").assertIsDisplayed()
        compose.onNodeWithText("Too many tries. Wait", substring = true).assertIsDisplayed()
        compose.onNodeWithTag("pin_key_1").assertIsNotEnabled()
        compose.onNodeWithText("Incorrect current PIN.").assertDoesNotExist()
    }

    @Test
    fun removePinShowsTheLockoutWaitInsteadOfCallingThePinWrong() {
        startLockout()
        openSettings()
        openPinDialog("remove_pin_button", "remove_pin_lockout_wait")

        compose.onNodeWithTag("remove_pin_lockout_wait").assertIsDisplayed()
        compose.onNodeWithText("Too many tries. Wait", substring = true).assertIsDisplayed()
        compose.onNodeWithTag("pin_key_1").assertIsNotEnabled()
        compose.onNodeWithText("Incorrect PIN.").assertDoesNotExist()
    }

    @Test
    fun pinLockoutWaitMessageUsesSingularSecondForOne() {
        assertEquals("Too many tries. Wait 1 second.", pinLockoutWaitMessage(1))
    }

    @Test
    fun pastingAPasswordProtectedBackupShowsOnlyThePasswordDialog() {
        val plain = BackupData(
            accounts = listOf(Account(id = 1, name = "Wallet", kind = "Cash", balance = 10.0)),
            transactions = emptyList(),
            budgets = emptyList(),
            goals = emptyList(),
            debts = emptyList(),
            investments = emptyList()
        ).toJsonString()
        val locked = BackupCrypto.encrypt(plain, "correct horse".toCharArray(), 20_000)

        openSettings()
        compose.onNodeWithTag("settings_screen_content")
            .performScrollToNode(hasTestTag("import_text_fallback_button"))
        compose.onNodeWithTag("import_text_fallback_button").performClick()
        compose.onNodeWithText("Paste Backup JSON").assertIsDisplayed()
        compose.onNodeWithTag("import_json_input").performTextReplacement(locked)
        compose.onNodeWithTag("confirm_paste_import_button").performClick()

        compose.waitUntil(10_000) {
            compose.onAllNodes(androidx.compose.ui.test.hasTestTag("unlock_backup_password_input"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("unlock_backup_password_input").assertIsDisplayed()
        compose.onNodeWithText("Paste Backup JSON").assertDoesNotExist()
        compose.onNodeWithTag("import_json_input").assertDoesNotExist()
        assertFalse(manager.isLocked.value)
    }
}
