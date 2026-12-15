package com.desarrollodroide.adventurelog.feature.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import com.desarrollodroide.adventurelog.core.domain.usecase.WikipediaImageResult
import com.desarrollodroide.adventurelog.feature.ui.components.ImagesSection
import org.junit.Assert.assertEquals
import org.junit.Test

/** The form's Images section, where a photo can be looked up on Wikipedia. */
@OptIn(ExperimentalTestApi::class)
class ImagesSectionTest {

    // The keyboard offers a search key and covers the button: the key did nothing, so there was no
    // way on without closing the keyboard first.
    @Test
    fun theKeyboardsSearchKeyLooksThePhotoUp() = runComposeUiTest {
        val searched = mutableListOf<String>()
        setContent {
            ImagesSection(
                images = emptyList(),
                onImagesChange = {},
                wikipediaImageState = WikipediaImageResult.Idle,
                onSearchWikipediaImage = { searched += it },
                onResetWikipediaState = {},
                initiallyExpanded = true,
            )
        }

        onNodeWithText("Wikipedia").performClick()
        onNode(hasSetTextAction()).performImeAction()
        assertEquals("nothing typed, nothing to look up", emptyList<String>(), searched)

        onNode(hasSetTextAction()).performTextInput("Belém Tower")
        onNode(hasSetTextAction()).performImeAction()
        assertEquals(listOf("Belém Tower"), searched)
    }
}
