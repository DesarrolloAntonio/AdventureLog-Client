package com.desarrollodroide.adventurelog.core.network.model

import com.desarrollodroide.adventurelog.core.model.SearchTarget
import com.desarrollodroide.adventurelog.core.model.target
import com.desarrollodroide.adventurelog.core.network.di.apiJson
import com.desarrollodroide.adventurelog.core.network.model.response.SearchHitDTO
import com.desarrollodroide.adventurelog.core.network.model.response.toDomainModel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** What a search result opens, from what a 0.14 server answers. */
class SearchHitTargetTest {

    private fun target(json: String) = apiJson.decodeFromString<SearchHitDTO>(json).toDomainModel().target()

    @Test
    fun `a stay opens the trip it belongs to`() = assertEquals(
        SearchTarget.Collection("c1", "Lisbon & Sintra"),
        target("""{"type":"lodging","id":"l1","title":"Casa in Alfama","subtitle":"Lisbon & Sintra","url":"/collections/c1","meta":{"collection_id":"c1","collection_name":"Lisbon & Sintra"}}""")
    )

    @Test
    fun `a place and a collection open themselves`() {
        assertEquals(SearchTarget.Place("p1"), target("""{"type":"location","id":"p1","title":"Alfama","meta":{"category_name":"City"}}"""))
        assertEquals(SearchTarget.Collection("c1", "Lisbon"), target("""{"type":"collection","id":"c1","title":"Lisbon","meta":{"is_shared":false}}"""))
    }

    @Test
    fun `a note in no trip and a city open nothing`() {
        assertNull(target("""{"type":"note","id":"n1","title":"Tram 28","url":"/collections","meta":{}}"""))
        assertNull(target("""{"type":"city","id":"ES-SA-1","title":"Salamanca"}"""))
    }
}
