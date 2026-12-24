package com.desarrollodroide.adventurelog.feature.collections

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import coil3.ImageLoader
import com.desarrollodroide.adventurelog.core.testing.testTransportation
import com.desarrollodroide.adventurelog.feature.collections.ui.screens.AddEditCollectionScreen
import com.desarrollodroide.adventurelog.feature.collections.ui.screens.addEdit.data.CollectionFormData
import com.desarrollodroide.adventurelog.feature.collections.ui.screens.addEditTransportation.AddEditTransportationContent
import com.desarrollodroide.adventurelog.feature.ui.di.LocalImageLoader
import org.junit.Test

/** The collection and transport forms, after the system closes the app in the background. */
@OptIn(ExperimentalTestApi::class)
class TypedFormsSurviveOnScreenTest {

    /** Holds a screen the way an activity does: what it saved is all that a new one starts with. */
    private class Activity {
        private var registry by mutableStateOf(SaveableStateRegistry(null) { true })
        private var open by mutableStateOf(true)

        @Composable
        fun Show(content: @Composable () -> Unit) {
            if (!open) return
            CompositionLocalProvider(
                LocalSaveableStateRegistry provides registry,
                LocalImageLoader provides ImageLoader(LocalContext.current)
            ) { content() }
        }

        fun closedAndOpenedAgain(test: ComposeUiTest) {
            val saved = test.runOnIdle { registry.performSave() }
            test.runOnIdle { open = false }
            test.runOnIdle {
                registry = SaveableStateRegistry(saved) { true }
                open = true
            }
            test.waitForIdle()
        }
    }

    private val activity = Activity()

    private fun ComposeUiTest.typeInto(field: String, text: String) =
        onNode(hasSetTextAction() and hasText(field)).performTextInput(text)

    private fun ComposeUiTest.assertTyped() =
        onNode(hasSetTextAction() and hasText("QA_", substring = true)).assertIsDisplayed()

    @Test
    fun aNewCollectionComesBackAsItWasTyped() = runComposeUiTest {
        setContent { activity.Show { AddEditCollectionScreen(onNavigateBack = {}, onSave = {}) } }
        typeInto("Collection name", "QA_Trip")

        activity.closedAndOpenedAgain(this)

        assertTyped()
    }

    @Test
    fun anEditedCollectionComesBackWithItsChanges() = runComposeUiTest {
        setContent {
            activity.Show {
                AddEditCollectionScreen(onNavigateBack = {}, onSave = {}, initialData = CollectionFormData(name = "Lisbon"))
            }
        }
        typeInto("Lisbon", "QA_")

        activity.closedAndOpenedAgain(this)

        assertTyped()
    }

    /** The transport is read again on the way back, so the form first draws with none. */
    @Test
    fun anEditedTransportComesBackWithItsChanges() = runComposeUiTest {
        setContent {
            activity.Show {
                var read by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) { read = true }
                AddEditTransportationContent(
                    isEditMode = true,
                    existingTransportation = if (read) testTransportation("Train") else null,
                    transportationTypes = listOf("train"),
                    onNavigateBack = {},
                    onSave = {},
                    onGenerateDescription = { _, _ -> },
                    isGeneratingDescription = false
                )
            }
        }
        typeInto("Train", "QA_")

        activity.closedAndOpenedAgain(this)

        assertTyped()
    }
}
