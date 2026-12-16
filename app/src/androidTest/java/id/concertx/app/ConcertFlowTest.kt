package id.concertx.app

import android.Manifest
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.closeSoftKeyboard
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.pressBack
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.action.ViewActions.swipeUp
import androidx.test.espresso.assertion.ViewAssertions.doesNotExist
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.isEnabled
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import org.hamcrest.Matchers.not
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class ConcertFlowTest {
    @get:Rule
    val smsPermission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.SEND_SMS)

    @Test
    fun registerVerifySearchBuyManageTicketsAndLogOut() {
        val app = ApplicationProvider.getApplicationContext<ConcertXApplication>()
        val username = "labtester${System.currentTimeMillis() % 100_000}"
        val previousSender = app.otp.sender
        var receivedCode = ""
        var testAccount: Account? = null
        app.signOut()
        app.otp.sender = SmsSender { phone, code ->
            assertEquals("081200001234", phone)
            receivedCode = code
        }

        try {
            ActivityScenario.launch(AuthActivity::class.java).use {
                capture(app, "01-sign-in")
                onView(withId(R.id.switch_page)).perform(scrollTo(), click())
                capture(app, "02-register")
                fill(R.id.username, username)
                fill(R.id.password, "festival123")
                fill(R.id.email, "labtester@example.com")
                fill(R.id.phone, "081200001234")
                onView(withId(R.id.submit)).perform(scrollTo(), click())
                waitForText("Sign in", R.id.title)

                fill(R.id.password, "festival123")
                onView(withId(R.id.submit)).perform(scrollTo(), click())
                waitForText("Enter your code", R.id.title)
                assertTrue(receivedCode.matches(Regex("[0-9]{6}")))
                capture(app, "03-sms-code", settleMillis = 2_200)
                val incorrect = if (receivedCode == "000000") "000001" else "000000"
                fill(R.id.otp_code, incorrect)
                onView(withId(R.id.submit)).perform(scrollTo(), click())
                onView(withId(R.id.title)).check(matches(withText("Enter your code")))
                fill(R.id.otp_code, receivedCode)
                onView(withId(R.id.submit)).perform(scrollTo(), click())

                waitForText("Find your next show", R.id.section_title)
                testAccount = app.signedInAccount()
                await("live API concerts in SQLite") { app.database.concerts().size == 3 }
                val startingStock = checkNotNull(app.database.concert(1)).stock
                assertTrue(startingStock >= 3)
                onView(withText("Lany: A Beautiful Blur World Tour")).check(matches(isDisplayed()))
                capture(app, "04-discover", settleMillis = 2_200)

                onView(withId(R.id.search_icon)).perform(click())
                onView(withId(R.id.query)).perform(replaceText("no matching concert"))
                onView(withId(R.id.empty)).check(matches(isDisplayed()))
                onView(withId(R.id.query)).perform(replaceText("bEAuTi"))
                closeSoftKeyboard()
                onView(withText("Lany: A Beautiful Blur World Tour")).check(matches(isDisplayed()))
                await("only matching search results") {
                    runCatching {
                        onView(withText("NIKI: Buzz World Tour")).check(doesNotExist())
                    }.isSuccess
                }
                capture(app, "05-search")
                onView(withText("Lany: A Beautiful Blur World Tour")).perform(click())
                onView(withId(R.id.buy)).check(matches(not(isEnabled())))
                capture(app, "06-detail")
                fill(R.id.quantity, (startingStock + 1).toString())
                onView(withId(R.id.buy)).check(matches(not(isEnabled())))
                fill(R.id.quantity, "2")
                onView(withId(R.id.buy)).perform(scrollTo(), click())
                assertEquals(startingStock - 2, app.database.concert(1)?.stock)
                onView(withId(R.id.detail_root)).perform(swipeUp())
                capture(app, "07-purchase-and-map", settleMillis = 2_200)
                pressBack()
                pressBack()

                onView(withId(R.id.nav_transactions)).perform(click())
                onView(withId(R.id.current_quantity)).check(matches(withText("Quantity: 2")))
                capture(app, "08-tickets")
                onView(withId(R.id.new_quantity)).perform(replaceText("0"))
                closeSoftKeyboard()
                onView(withId(R.id.update)).perform(click())
                onView(withId(R.id.quantity_error)).check(matches(isDisplayed()))
                onView(withId(R.id.new_quantity)).perform(replaceText("3"))
                closeSoftKeyboard()
                onView(withId(R.id.update)).perform(click())
                onView(withId(R.id.current_quantity)).check(matches(withText("Quantity: 3")))
                assertEquals(startingStock - 3, app.database.concert(1)?.stock)

                onView(withId(R.id.delete)).perform(click())
                onView(withText("Delete this purchase?")).check(matches(isDisplayed()))
                onView(withText("Cancel")).perform(click())
                onView(withId(R.id.current_quantity)).check(matches(withText("Quantity: 3")))
                onView(withId(R.id.delete)).perform(click())
                onView(withId(android.R.id.button1)).perform(click())
                onView(withId(R.id.status_text)).check(matches(isDisplayed()))
                assertEquals(startingStock, app.database.concert(1)?.stock)

                onView(withId(R.id.nav_profile)).perform(click())
                onView(withId(R.id.profile_username)).check(matches(withText(username)))
                capture(app, "09-profile")
                onView(withId(R.id.logout)).perform(scrollTo(), click())
                onView(withId(android.R.id.button1)).perform(click())
                waitForText("Sign in", R.id.title)
                assertEquals(null, app.signedInAccount())
            }
        } finally {
            testAccount?.let { account ->
                app.database.purchases(account.id).forEach { app.database.deletePurchase(account.id, it.id) }
            }
            app.otp.sender = previousSender
            app.signOut()
        }
    }

    private fun fill(id: Int, value: String) {
        onView(withId(id)).perform(scrollTo(), replaceText(value))
        closeSoftKeyboard()
    }

    private fun waitForText(text: String, id: Int) {
        await(text) {
            runCatching {
                onView(withId(id)).check(matches(withText(text)))
            }.isSuccess
        }
    }

    private fun await(description: String, condition: () -> Boolean) {
        val timeout = SystemClock.elapsedRealtime() + 20_000
        while (SystemClock.elapsedRealtime() < timeout) {
            if (condition()) return
            SystemClock.sleep(150)
        }
        error("Timed out waiting for $description")
    }

    private fun capture(app: ConcertXApplication, name: String, settleMillis: Long = 450) {
        if (InstrumentationRegistry.getArguments().getString("captureScreens") != "true") return
        SystemClock.sleep(settleMillis)
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val directory = File(app.cacheDir, "project-screens").apply { mkdirs() }
        val screenshot = automation.takeScreenshot() ?: error("Could not capture $name")
        try {
            File(directory, "$name.png").outputStream().use { screenshot.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } finally {
            screenshot.recycle()
        }
    }
}
