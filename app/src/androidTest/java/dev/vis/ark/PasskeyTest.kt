package dev.vis.ark

import android.app.PendingIntent
import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.gms.tasks.TaskCompletionSource
import com.google.android.gms.tasks.Tasks
import dev.vis.ark.browser.Passkeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.geckoview.GeckoResult
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** A passkey request that Google Play services refuses, or never answers, has to reach the page as an error. */
@RunWith(AndroidJUnit4::class)
class PasskeyTest {
    private val inst get() = InstrumentationRegistry.getInstrumentation()

    /** The error the page would get, or null if it is still waiting after [seconds]. */
    private fun errorFor(task: com.google.android.gms.tasks.Task<PendingIntent>, seconds: Long): String? {
        val done = CountDownLatch(1)
        var error: String? = null
        inst.runOnMainSync {
            val result = GeckoResult<Any>()
            result.accept({ done.countDown() }, { e -> error = e?.message; done.countDown() })
            Passkeys.onSignIntent(task, {}, result)
        }
        done.await(seconds, TimeUnit.SECONDS)
        return error
    }

    @Test fun aRefusedRequestEndsRightAway() =
        assertEquals("NOT_ALLOWED_ERR", errorFor(Tasks.forException(Exception("statusCode=RESTRICTED_PROFILE")), 5))

    @Test fun aRequestNobodyAnswersEnds() =
        assertEquals("NOT_ALLOWED_ERR", errorFor(TaskCompletionSource<PendingIntent>().task, 15))

    @Test fun anAnsweredRequestGoesOnToTheSheet() {
        val sheet = PendingIntent.getActivity(inst.targetContext, 0, Intent("test"), PendingIntent.FLAG_IMMUTABLE)
        val opened = CountDownLatch(1)
        var failed = false
        inst.runOnMainSync {
            val result = GeckoResult<Any>()
            result.accept({}, { failed = true })
            Passkeys.onSignIntent(Tasks.forResult(sheet), { if (it == sheet) opened.countDown() }, result)
        }
        assertTrue(opened.await(5, TimeUnit.SECONDS))
        inst.waitForIdleSync()
        assertFalse(failed)
    }

    @Test fun onlyGooglesRefusalIsBlamedOnGoogle() {
        assertTrue(Passkeys.refused(Exception("17: API: Fido.FIDO2_PRIVILEGED_API is not available on this device. Connection failed with: X{statusCode=RESTRICTED_PROFILE}")))
        assertFalse(Passkeys.refused(Exception("Timed out waiting for Task")))
    }
}
