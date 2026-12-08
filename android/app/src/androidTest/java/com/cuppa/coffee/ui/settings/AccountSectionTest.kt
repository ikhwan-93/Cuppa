package com.cuppa.coffee.ui.settings

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cuppa.coffee.R
import com.cuppa.coffee.data.sync.SyncStatus
import com.cuppa.coffee.ui.theme.CuppaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The account section as the user sees it: one sentence per refusal, one line
 * per sync state, and the two actions that must never be reachable while a
 * request is in flight. Rendered from state alone, so nothing here reaches the
 * network or the device's real session.
 */
@RunWith(AndroidJUnit4::class)
class AccountSectionTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val signIns = mutableListOf<Pair<String, String>>()
    private val creations = mutableListOf<Pair<String, String>>()
    private var synced = 0
    private var signedOut = 0

    private val shownAccount = mutableStateOf<AccountState>(AccountState.SignedOut)
    private val shownSync = mutableStateOf<SyncStatus?>(null)
    private val shownConfigured = mutableStateOf(true)
    private var started = false

    /** One composition per test; later calls re-render it with the new state. */
    private fun show(
        account: AccountState = AccountState.SignedOut,
        sync: SyncStatus? = null,
        configured: Boolean = true,
    ) {
        shownAccount.value = account
        shownSync.value = sync
        shownConfigured.value = configured
        if (!started) {
            started = true
            compose.setContent {
                CuppaTheme {
                    // A column, exactly as Settings stacks it, so no two controls
                    // overlap and a click lands on the control it names.
                    Column(
                        Modifier.requiredWidth(400.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AccountSection(
                            account = shownAccount.value,
                            sync = shownSync.value,
                            configured = shownConfigured.value,
                            onSignIn = { email, password -> signIns += email to password },
                            onCreate = { email, password -> creations += email to password },
                            onSyncNow = { synced++ },
                            onSignOut = { signedOut++ },
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun string(id: Int, vararg args: Any): String = compose.activity.getString(id, *args)

    @Test
    fun aSignedOutDeviceShowsTheFormTheTwoActionsAndNoAccountControls() {
        show(AccountState.SignedOut, SyncStatus.SIGNED_OUT)

        compose.onNodeWithTag("account-email").assertExists()
        compose.onNodeWithTag("account-password").assertExists()
        compose.onNodeWithText(string(R.string.account_sign_in)).assertIsEnabled()
        compose.onNodeWithText(string(R.string.account_create)).assertIsEnabled()
        compose.onNodeWithTag("sync-status").assertExists()
        compose.onNodeWithText(string(R.string.sync_signed_out)).assertExists()
        compose.onNodeWithText(string(R.string.account_sign_out)).assertDoesNotExist()
        compose.onNodeWithText(string(R.string.account_sync_now)).assertDoesNotExist()
    }

    @Test
    fun theTypedCredentialsReachTheCallerForBothActions() {
        show()

        compose.onNodeWithTag("account-email").performTextInput("brew@example.com")
        compose.onNodeWithTag("account-password").performTextInput("CuppaSync2026")
        compose.waitForIdle()
        // The keyboard would otherwise cover the two actions below them.
        Espresso.closeSoftKeyboard()
        compose.waitForIdle()
        compose.onNodeWithText(string(R.string.account_sign_in)).performClick()
        compose.onNodeWithText(string(R.string.account_create)).performClick()
        compose.waitForIdle()

        assertEquals(listOf("brew@example.com" to "CuppaSync2026"), signIns)
        assertEquals(listOf("brew@example.com" to "CuppaSync2026"), creations)
    }

    @Test
    fun aRequestInFlightDisablesBothActions() {
        show(AccountState.Busy)

        compose.onNodeWithText(string(R.string.account_sign_in)).assertIsNotEnabled()
        compose.onNodeWithText(string(R.string.account_create)).assertIsNotEnabled()
    }

    @Test
    fun aSignedInDeviceNamesTheAccountAndOffersSyncAndSignOut() {
        show(AccountState.SignedIn("brew@example.com"), SyncStatus.SYNCED)

        compose.onNodeWithText(string(R.string.account_signed_in, "brew@example.com")).assertExists()
        compose.onNodeWithTag("account-email").assertDoesNotExist()
        compose.onNodeWithText(string(R.string.sync_synced)).assertExists()

        compose.onNodeWithText(string(R.string.account_sync_now)).performClick()
        compose.onNodeWithText(string(R.string.account_sign_out)).performClick()
        compose.waitForIdle()

        assertEquals(1, synced)
        assertEquals(1, signedOut)
    }

    @Test
    fun everyRefusalHasItsOwnSentence() {
        val expected = mapOf(
            AccountError.INVALID_EMAIL to R.string.account_err_invalid_email,
            AccountError.SHORT_PASSWORD to R.string.account_err_short_password,
            AccountError.WRONG_PASSWORD to R.string.account_err_wrong_password,
            AccountError.UNCONFIRMED to R.string.account_err_unconfirmed,
            AccountError.DUPLICATE to R.string.account_err_duplicate,
            AccountError.OFFLINE to R.string.account_err_offline,
            AccountError.RATE_LIMITED to R.string.account_err_rate_limited,
            AccountError.SERVER to R.string.account_err_server,
        )
        assertEquals(
            "every refusal must be covered by this test",
            AccountError.entries.toSet(),
            expected.keys,
        )

        val sentences = expected.values.map { string(it) }.toSet()
        assertEquals("no two refusals may share a sentence", expected.size, sentences.size)

        expected.forEach { (error, id) ->
            show(AccountState.Refused(error))
            compose.onNodeWithTag("account-status").assertExists()
            compose.onNodeWithText(string(id)).assertExists()
        }
    }

    @Test
    fun aRateLimitedAttemptReadsAsAWaitAndNotAsABadPassword() {
        show(AccountState.Refused(AccountError.RATE_LIMITED))

        val sentence = string(R.string.account_err_rate_limited)
        compose.onNodeWithText(sentence).assertExists()
        compose.onNodeWithText(string(R.string.account_err_wrong_password)).assertDoesNotExist()
        assertTrue(
            "the sentence must tell the user to wait, was: $sentence",
            sentence.contains("wait", ignoreCase = true),
        )
    }

    @Test
    fun aPendingConfirmationNamesTheAddressItWasSentTo() {
        show(AccountState.ConfirmationSent("brew@example.com"))

        compose.onNodeWithText(string(R.string.account_confirmation_sent, "brew@example.com")).assertExists()
        compose.onNodeWithTag("account-email").assertExists()
    }

    @Test
    fun eachSyncStateShowsItsOwnLineAndAnUnavailableSyncShowsNone() {
        val expected = mapOf(
            SyncStatus.SYNCED to R.string.sync_synced,
            SyncStatus.OFFLINE to R.string.sync_offline,
            SyncStatus.NOT_ON_ACCOUNT to R.string.sync_not_on_account,
            SyncStatus.SIGNED_OUT to R.string.sync_signed_out,
        )

        expected.forEach { (status, id) ->
            show(AccountState.SignedIn("brew@example.com"), status)
            compose.onNodeWithText(string(id)).assertExists()
        }

        show(AccountState.SignedIn("brew@example.com"), SyncStatus.UNAVAILABLE)
        compose.onNodeWithTag("sync-status").assertDoesNotExist()

        show(AccountState.SignedIn("brew@example.com"), null)
        compose.onNodeWithTag("sync-status").assertDoesNotExist()
    }

    @Test
    fun anUnconfiguredBuildSaysSoAndOffersNoForm() {
        show(AccountState.SignedOut, configured = false)

        compose.onNodeWithText(string(R.string.account_unavailable)).assertExists()
        compose.onNodeWithTag("account-email").assertDoesNotExist()
        compose.onNodeWithText(string(R.string.account_sign_in)).assertDoesNotExist()
    }
}
