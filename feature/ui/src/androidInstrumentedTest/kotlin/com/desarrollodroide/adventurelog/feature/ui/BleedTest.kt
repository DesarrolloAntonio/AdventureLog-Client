package com.desarrollodroide.adventurelog.feature.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertLeftPositionInRootIsEqualTo
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.desarrollodroide.adventurelog.feature.ui.components.bleedHorizontally
import org.junit.Test

/** A row that runs out over the page's margin still starts where the page does. */
@OptIn(ExperimentalTestApi::class)
class BleedTest {

    private fun firstItemStartsAtTheMargin(items: Int) = runComposeUiTest {
        setContent {
            Box(Modifier.width(300.dp).padding(horizontal = 16.dp)) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth().bleedHorizontally(16.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                ) {
                    items(items) { Box(Modifier.size(50.dp).testTag("item $it")) }
                }
            }
        }
        onNodeWithTag("item 0").assertLeftPositionInRootIsEqualTo(16.dp)
    }

    @Test
    fun aRowThatScrollsStartsAtTheMargin() = firstItemStartsAtTheMargin(items = 12)

    // A short trip's days all fit, and the bar stood 16dp in from everything else on the page.
    @Test
    fun aRowThatFitsStartsAtTheMarginToo() = firstItemStartsAtTheMargin(items = 2)
}
