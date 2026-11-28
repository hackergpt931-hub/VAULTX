package com.example.vaultx

import android.content.ClipboardManager
import android.content.Context
import android.view.WindowManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.MainActivity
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
    fun `flag secure is enabled on activity window and onboarding reaches dashboard and locks`() {
        val flags = composeRule.activity.window.attributes.flags
        assertTrue((flags and WindowManager.LayoutParams.FLAG_SECURE) != 0)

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

        // Navigate to Password Generator and copy password
        composeRule.onNodeWithTag("nav_generator").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("copy_generated_password_button").performClick()
        composeRule.waitForIdle()

        val clipboard = ApplicationProvider.getApplicationContext<Context>()
            .getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        assertTrue(clipboard.hasPrimaryClip())
        composeRule.onNodeWithTag("clipboard_status_banner").assertIsDisplayed()

        // Clear clipboard and lock vault
        composeRule.onNodeWithTag("clear_clipboard_now_button").performClick()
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
