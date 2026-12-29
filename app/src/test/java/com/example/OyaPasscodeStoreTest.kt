package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ui.auth.OyaPasscodeStore
import com.example.ui.auth.OyaSessionPrefs
import com.example.ui.auth.PasscodeVerifyResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OyaPasscodeStoreTest {

    @Test
    fun `session stays active within 30 days and expires after 30 days idle`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val startMs = 1_700_000_000_000L
        OyaSessionPrefs.setRememberLoginEnabled(context, true)
        OyaSessionPrefs.markSignedIn(context, nowMillis = startMs)

        val day29 = startMs + (29L * 24L * 60L * 60L * 1000L)
        assertFalse(OyaSessionPrefs.isSessionExpiredByIdle(context, day29))
        assertTrue(OyaSessionPrefs.shouldAutoRestoreSession(context, day29))

        val day31 = startMs + (31L * 24L * 60L * 60L * 1000L)
        assertTrue(OyaSessionPrefs.isSessionExpiredByIdle(context, day31))
        assertFalse(OyaSessionPrefs.shouldAutoRestoreSession(context, day31))

        OyaSessionPrefs.markExplicitSignOut(context)
        assertFalse(OyaSessionPrefs.shouldAutoRestoreSession(context, day29))
    }

    @Test
    fun `passcode save verify lockout and clear work as expected`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val uid = "uid_test_123"
        OyaPasscodeStore.clearPasscode(context, uid)
        assertFalse(OyaPasscodeStore.hasPasscode(context, uid))

        val saved = OyaPasscodeStore.savePasscode(
            context = context,
            uid = uid,
            oyaId = "player_one",
            avatarId = "avatar_lion",
            displayName = "Player One",
            passcode = "2580"
        )
        assertTrue(saved)
        assertTrue(OyaPasscodeStore.hasPasscode(context, uid))

        val quick = OyaPasscodeStore.getSavedQuickProfile(context)
        assertNotNull(quick)
        assertEquals("player_one", quick?.oyaId)

        // Ensure raw passcode is never stored in prefs
        val prefs = context.getSharedPreferences("oya_passcode_prefs", Context.MODE_PRIVATE)
        val rawStored = prefs.all.values.joinToString("|")
        assertFalse("Plaintext passcode must not be stored", rawStored.contains("2580"))

        assertEquals(PasscodeVerifyResult.Success, OyaPasscodeStore.verifyPasscode(context, uid, "2580", 1_000L))

        val fail1 = OyaPasscodeStore.verifyPasscode(context, uid, "1111", 2_000L)
        assertEquals(PasscodeVerifyResult.Invalid(4), fail1)

        repeat(3) {
            OyaPasscodeStore.verifyPasscode(context, uid, "1111", 2_000L)
        }
        val locked = OyaPasscodeStore.verifyPasscode(context, uid, "1111", 2_000L)
        assertTrue(locked is PasscodeVerifyResult.LockedOut)

        // Still locked even with correct PIN until timeout expires
        val stillLocked = OyaPasscodeStore.verifyPasscode(context, uid, "2580", 10_000L)
        assertTrue(stillLocked is PasscodeVerifyResult.LockedOut)

        // Succeeds after 30s lockout window
        assertEquals(PasscodeVerifyResult.Success, OyaPasscodeStore.verifyPasscode(context, uid, "2580", 35_000L))

        OyaPasscodeStore.clearPasscode(context, uid)
        assertFalse(OyaPasscodeStore.hasPasscode(context, uid))
        assertNull(OyaPasscodeStore.getSavedQuickProfile(context))
    }
}
