package com.davidbrazuna.droidmentor

import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import com.davidbrazuna.droidmentor.ui.chat.CHAT_INPUT_TAG
import org.junit.Rule
import org.junit.Test

class MainActivityTest {

    // Launches the real MainActivity, with the real ChatViewModel
    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun typed_text_survives_activity_recreation() {
        // Arrange: text typed but not sent, so it lives only in the ViewModel
        // (sent messages come from Room and would survive even without it)
        val question = "What is a ViewModel?"
        composeTestRule.onNodeWithTag(CHAT_INPUT_TAG).performTextInput(question)

        // Act: same as a rotation, the Activity is destroyed and created again
        composeTestRule.activityRule.scenario.recreate()

        // Assert: the new Activity shows the same text
        composeTestRule.onNodeWithTag(CHAT_INPUT_TAG).assertTextContains(question)
    }
}
