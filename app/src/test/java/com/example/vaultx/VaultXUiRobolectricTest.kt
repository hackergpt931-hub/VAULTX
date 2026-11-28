package com.example.vaultx

import android.content.ClipboardManager
import android.content.Context
import android.view.WindowManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.MainActivity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp")
class VaultXUiRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `flag secure toggles cleanly, home tab always returns to dashboard, and lock works`() {
        val initialFlags = composeRule.activity.window.attributes.flags
        assertTrue((initialFlags and WindowManager.LayoutParams.FLAG_SECURE) != 0)

        composeRule.waitUntil(timeoutMillis = 10000) {
            composeRule.onAllNodesWithTag("welcome_create_vault_button").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("welcome_create_vault_button")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("vault_setup_continue_button")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("master_password_input").performTextInput("VaultX#Robolectric2026")
        composeRule.onNodeWithTag("master_password_confirm_input").performTextInput("VaultX#Robolectric2026")
        composeRule.onNodeWithTag("acknowledge_no_recovery_bypass_checkbox")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("create_vault_submit_button")
            .performScrollTo()
            .performClick()

        composeRule.waitUntil(timeoutMillis = 15000) {
            composeRule.onAllNodesWithTag("recovery_setup_continue_button").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("recovery_setup_continue_button")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("biometric_skip_button")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        // Should now be on Dashboard
        composeRule.onNodeWithTag("dashboard_security_card").assertIsDisplayed()

        // Regression test: Dashboard -> Audit -> Notes -> Home must land on Dashboard (NOT Audit)
        composeRule.onNodeWithTag("dashboard_security_card").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_notes").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_dashboard").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_security_card").assertIsDisplayed()

        // Regression test: Disabling FLAG_SECURE in Settings clears Window FLAG_SECURE
        composeRule.onNodeWithTag("dashboard_settings_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_flag_secure_switch")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_disable_flag_secure_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5000) {
            (composeRule.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) == 0
        }
        assertFalse((composeRule.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0)

        // Re-enable FLAG_SECURE and verify Generator + Clipboard security banner
        composeRule.onNodeWithTag("settings_flag_secure_switch")
            .performScrollTo()
            .performClick()
        composeRule.waitUntil(timeoutMillis = 5000) {
            (composeRule.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0
        }
        composeRule.onNodeWithTag("top_bar_back_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("nav_generator").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("copy_generated_password_button").performClick()
        composeRule.waitForIdle()

        val clipboard = ApplicationProvider.getApplicationContext<Context>()
            .getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        assertTrue(clipboard.hasPrimaryClip())
        composeRule.onNodeWithTag("clipboard_status_banner").assertIsDisplayed()

        composeRule.onNodeWithTag("clear_clipboard_now_button").performClick()

        // Create an entry via FAB, open details, verify Duplicate opens confirmation dialog
        composeRule.onNodeWithTag("nav_dashboard").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_add_fab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("entry_title_input").performTextInput("Test Portal")
        composeRule.onNodeWithTag("save_entry_button").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5000) {
            composeRule.onAllNodesWithTag("nav_browser").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("nav_browser").performClick()
        composeRule.waitUntil(timeoutMillis = 5000) {
            composeRule.onAllNodesWithTag("vault_search_input").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Test Portal").performClick()
        composeRule.waitUntil(timeoutMillis = 5000) {
            composeRule.onAllNodesWithTag("details_duplicate_button").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("details_duplicate_button")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_duplicate_button").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("top_bar_back_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5000) {
            composeRule.onAllNodesWithTag("nav_dashboard").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("nav_dashboard").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("lock_vault_button").performClick()
        composeRule.waitForIdle()

        // Auth screen must now be displayed
        composeRule.onNodeWithTag("auth_master_password_input").assertIsDisplayed()

        // Wrong password fails cleanly
        composeRule.onNodeWithTag("auth_master_password_input").performTextInput("WrongPass")
        composeRule.onNodeWithTag("auth_unlock_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("auth_unlock_button").assertIsDisplayed()
    }
}
