package com.desarrollodroide.adventurelog.feature.world

import kotlin.test.*

class CameraTest {
    @Test fun centerSurvivesZoomAndWraps() {
        for (s in listOf(1f, 5f, 16f)) {
            assertEquals(1024*4096+2048, Camera(0f,0f,s).pixel(.5f,.5f))
            assertEquals(1024*4096, Camera(-180f,0f,s).pixel(.5f,.5f))
            assertEquals(Camera(-90f,30f,s).pixel(.5f,.5f), Camera(270f,30f,s).pixel(.5f,.5f))
        }
    }

    @Test fun northEastAndBackground() {
        val c = Camera(0f,0f,1f)
        assertNull(c.pixel(0f,0f))
        assertTrue(c.pixel(.6f,.4f)!! / 4096 < 1024)
        assertTrue(c.pixel(.6f,.4f)!! % 4096 > 2048)
    }
}
