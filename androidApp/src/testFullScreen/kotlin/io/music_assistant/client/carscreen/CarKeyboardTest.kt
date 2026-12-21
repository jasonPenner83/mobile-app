package io.music_assistant.client.carscreen

import android.app.Application
import android.content.ComponentName
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.music_assistant.client.api.ServiceClient
import io.music_assistant.client.support.FakeServiceClient
import io.music_assistant.client.support.ServerMediaItemFixtures
import io.music_assistant.client.support.get
import io.music_assistant.client.support.launchLoggedInApp
import io.music_assistant.client.support.pages.assertMediaDisplayed
import io.music_assistant.client.support.pages.clickSearch
import io.music_assistant.client.support.rules.createTestRuleChain
import musicassistantclient.composeapp.generated.resources.Res
import musicassistantclient.composeapp.generated.resources.search_query_label
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.koin.java.KoinJavaComponent.inject
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The real search screen at the size of the car screen, typed into with the on-screen keys. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w800dp-h480dp-land-mdpi")
class CarKeyboardTest {
    private val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: RuleChain = createTestRuleChain()
        .around(HostActivityRule())
        .around(composeTestRule)

    private val serviceClient: FakeServiceClient by inject(ServiceClient::class.java)

    @Test
    fun `keys type into the search field and enter starts the search`() {
        val album = ServerMediaItemFixtures.album(name = "The Exploding Onion Conspiracy")
        serviceClient.addItems(album)
        val searchPage = launchLoggedInApp(composeTestRule, serviceClient).clickSearch()
        composeTestRule.onNodeWithText(Res.string.search_query_label.get()).performClick()

        composeTestRule.runOnUiThread { CarKeyboard(composeTestRule.activity).show() }
        listOf("⇪", "O", "n", "i", "o", "n", "s", "⌫").forEach(::press)
        composeTestRule.onNodeWithText("Onion").assertIsDisplayed()

        press("Enter")
        searchPage.assertMediaDisplayed(album)
    }

    private fun press(label: String) {
        composeTestRule.runOnUiThread {
            val key = checkNotNull(findKey(composeTestRule.activity.window.decorView, label)) { "No key $label" }
            if (!key.performClick()) {
                // ⌫ repeats while it is held, so it listens for touches.
                val now = SystemClock.uptimeMillis()
                listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP).forEach {
                    key.dispatchTouchEvent(MotionEvent.obtain(now, now, it, 1f, 1f, 0))
                }
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun findKey(view: View, label: String): TextView? = when (view) {
        is TextView -> view.takeIf { it.text.toString() == label }
        is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { findKey(view.getChildAt(it), label) }
        else -> null
    }

    /** The Compose test manifest is in the debug build only, so this adds its host activity. */
    private class HostActivityRule : ExternalResource() {
        override fun before() {
            val context = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(context.packageManager)
                .addActivityIfNotPresent(ComponentName(context, ComponentActivity::class.java))
        }
    }
}
