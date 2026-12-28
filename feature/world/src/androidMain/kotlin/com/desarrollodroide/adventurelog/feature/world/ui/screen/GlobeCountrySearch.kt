package com.desarrollodroide.adventurelog.feature.world.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.desarrollodroide.adventurelog.core.model.Country
import com.desarrollodroide.adventurelog.feature.ui.components.ContentColumn
import com.desarrollodroide.adventurelog.feature.ui.components.FormHeader
import com.desarrollodroide.adventurelog.feature.ui.components.SegmentedListDefaults
import com.desarrollodroide.adventurelog.feature.ui.components.SimpleSearchBar
import com.desarrollodroide.adventurelog.feature.world.matchingCountries
import com.desarrollodroide.adventurelog.feature.world.ui.components.CountryRow

/** Finds any country from the globe, including those too small to tap. Selecting one records no visit. */
@Composable
internal fun GlobeCountrySearch(
    countries: List<Country>,
    onBack: () -> Unit,
    onSelect: (Country) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val matches = remember(countries, query) { countries.matchingCountries(query) }
    ContentColumn(Modifier.safeDrawingPadding()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
                .semantics { paneTitle = "Find a country" },
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FormHeader(title = "Find a country", onClose = onBack)
            SimpleSearchBar(
                searchQuery = query,
                onSearchQueryChange = { query = it },
                placeholder = "Search countries",
            )
            if (matches.isEmpty()) {
                Text(
                    text = "No countries found",
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            } else {
                // A new query starts at the top of its results.
                key(query) {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(SegmentedListDefaults.Gap)) {
                        itemsIndexed(matches, key = { _, country -> country.id }) { index, country ->
                            CountryRow(
                                country = country,
                                shape = SegmentedListDefaults.shapeFor(index, matches.size),
                                onClick = { onSelect(country) },
                            )
                        }
                    }
                }
            }
        }
    }
}
