package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.domain.BlockedUser
import com.example.ui.screens.BlockedAccountScreen
import com.example.ui.screens.IdentityClaimScreen
import com.example.ui.theme.CelciusTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `read app name string from context matches Celcius`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Celcius", appName)
    }

    @Test
    fun `identity claim screen invokes claim callback and exposes bootstrap when needed`() {
        var claimedName = ""
        var claimedNim = ""
        composeRule.setContent {
            CelciusTheme {
                IdentityClaimScreen(
                    userEmail = "mahasiswa@contoh.ac.id",
                    needsBootstrap = true,
                    infoBanner = null,
                    isLoading = false,
                    errorMessage = null,
                    successMessage = null,
                    onClaim = { n, nim ->
                        claimedName = n
                        claimedNim = nim
                    },
                    onBootstrap = { _, _, _ -> },
                    onSignOut = {}
                )
            }
        }

        composeRule.onNodeWithText("Klaim Identitas Kelas").assertIsDisplayed()
        composeRule.onNodeWithTag("open_bootstrap_button").assertIsDisplayed()
        composeRule.onNodeWithTag("claim_name_input").performTextInput("Siti Aminah")
        composeRule.onNodeWithTag("claim_nim_input").performTextInput("041")
        composeRule.onNodeWithTag("claim_submit_button").performClick()

        assertEquals("Siti Aminah", claimedName)
        assertEquals("041", claimedNim)
    }

    @Test
    fun `blocked account screen displays reason and sign out action`() {
        var signedOut = false
        composeRule.setContent {
            CelciusTheme {
                BlockedAccountScreen(
                    blocked = BlockedUser(userId = "u1", rosterId = "r1", reason = "Klaim tidak sah"),
                    onSignOut = { signedOut = true }
                )
            }
        }

        composeRule.onNodeWithText("Akses Akun Diblokir").assertIsDisplayed()
        composeRule.onNodeWithTag("blocked_sign_out_button").performClick()
        assertEquals(true, signedOut)
    }
}
