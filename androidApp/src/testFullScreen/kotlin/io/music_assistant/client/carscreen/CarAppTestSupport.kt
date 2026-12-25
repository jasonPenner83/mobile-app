package io.music_assistant.client.carscreen

import android.app.Application
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import io.music_assistant.client.support.FakeServiceClient
import io.music_assistant.client.support.launchApp
import org.junit.rules.ExternalResource
import org.robolectric.Shadows.shadowOf

/** The size of the car screen. */
internal const val CAR_SCREEN = "w800dp-h480dp-land-mdpi"

/** The page objects expect the bottom bar of a phone, and the car screen has the navigation rail. */
internal fun launchLoggedInCarApp(composeTestRule: ComposeContentTestRule, serviceClient: FakeServiceClient) {
    launchApp(composeTestRule).connect()
    listOf("Username" to serviceClient.username, "Password" to serviceClient.password).forEach { (field, value) ->
        composeTestRule.onNodeWithText(field).performScrollTo().performTextReplacement(value)
    }
    composeTestRule.onNodeWithText("Login").performScrollTo().performClick()
}

internal fun hasLabel(label: String) =
    hasText(label, substring = true) or hasContentDescription(label, substring = true)

/** The Compose test manifest is in the debug build only, so this adds its host activity. */
internal class HostActivityRule : ExternalResource() {
    override fun before() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(context.packageManager)
            .addActivityIfNotPresent(ComponentName(context, ComponentActivity::class.java))
    }
}
