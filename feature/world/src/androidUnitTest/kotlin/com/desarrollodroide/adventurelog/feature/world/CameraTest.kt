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

    @Test fun aspectPreservesPhysicalOffsetsAndRejectsCorners() {
        val c = Camera(12f, -20f, 1f)
        val dx = 20f
        val dy = -15f
        val square = c.pixel((50f + dx) / 100f, (50f + dy) / 100f, 100f, 100f)
        val portrait = c.pixel((50f + dx) / 100f, (100f + dy) / 200f, 100f, 200f)
        val landscape = c.pixel((100f + dx) / 200f, (50f + dy) / 100f, 200f, 100f)
        assertNotNull(square)
        assertEquals(square, portrait)
        assertEquals(square, landscape)

        for ((w, h) in listOf(100f to 200f, 200f to 100f)) {
            assertNull(c.pixel(0f, 0f, w, h))
            assertNull(c.pixel(1f, 0f, w, h))
            assertNull(c.pixel(0f, 1f, w, h))
            assertNull(c.pixel(1f, 1f, w, h))
        }
    }

    @Test fun lerpToWrapsAcrossAntimeridianAndClampsOvershoot() {
        val start = Camera(170f, 10f, 2f)
        val target = Camera(-170f, -20f, 4f)
        assertEquals(start, start.lerpTo(target, 0f))
        assertEquals(target, start.lerpTo(target, 1f))

        val mid = start.lerpTo(target, 0.5f)
        assertEquals(-180f, mid.lon, 1e-4f)
        assertEquals(-5f, mid.lat, 1e-4f)
        assertEquals(3f, mid.scale, 1e-4f)

        val reverseMid = target.lerpTo(start, 0.5f)
        assertEquals(-180f, reverseMid.lon, 1e-4f)

        val over = Camera(0f, 85f, 15f).lerpTo(Camera(0f, 90f, 16f), 2f)
        assertEquals(90f, over.lat, 1e-4f)
        assertEquals(16f, over.scale, 1e-4f)

        val under = Camera(0f, -85f, 1.5f).lerpTo(Camera(0f, -90f, 1f), 2f)
        assertEquals(-90f, under.lat, 1e-4f)
        assertEquals(1f, under.scale, 1e-4f)
    }
}
