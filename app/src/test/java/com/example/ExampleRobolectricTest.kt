package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.preferences.SafetyPreferencesRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Kids Eye Safety", appName)
    }

    @Test
    fun `pin hashing verification and recovery preserves answer`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = SafetyPreferencesRepository(context)
        repo.setPinAndRecovery("4829", "Pet name?", "Tiger")

        assertTrue(repo.verifyPin("4829"))
        assertFalse(repo.verifyPin("1234"))
        assertTrue(repo.verifySecurityAnswer("  tiger "))
        assertFalse(repo.verifySecurityAnswer("lion"))

        repo.updatePinOnly("9901")
        assertTrue(repo.verifyPin("9901"))
        assertFalse(repo.verifyPin("4829"))
        assertTrue(repo.verifySecurityAnswer("Tiger"))
    }
}
