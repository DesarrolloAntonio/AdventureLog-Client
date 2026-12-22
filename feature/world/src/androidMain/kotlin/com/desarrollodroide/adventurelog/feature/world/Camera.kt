package com.desarrollodroide.adventurelog.feature.world

import kotlin.math.*

internal data class Camera(val lon: Float, val lat: Float, val scale: Float) {
    // Match the shader's orthographic projection and texture wrapping.
    fun pixel(u: Float, v: Float, width: Float = 1f, height: Float = 1f): Int? {
        val short = min(width, height)
        if (short <= 0f) return null
        val x = (2*u-1) * width / short / (0.916*scale)
        val y = (1-2*v) * height / short / (0.916*scale)
        if (x*x+y*y > 1) return null
        val z = sqrt(1-x*x-y*y)
        val t = lat * PI / 180
        val lon = this.lon/360.0 + atan2(x, z*cos(t)-y*sin(t))/(2*PI)
        val lat = asin((y*cos(t)+z*sin(t)).coerceIn(-1.0,1.0))
        val col = ((2.5+lon)*4096).toInt() % 4096
        val row = ((0.5-lat/PI)*2048).toInt().coerceIn(0,2047)
        return row*4096+col
    }

    fun lerpTo(target: Camera, fraction: Float): Camera {
        val deltaLon = (((target.lon - lon) % 360f) + 540f) % 360f - 180f
        val wrappedLon = (((lon + deltaLon * fraction) % 360f) + 540f) % 360f - 180f
        return Camera(
            lon = wrappedLon,
            lat = (lat + (target.lat - lat) * fraction).coerceIn(-90f, 90f),
            scale = (scale + (target.scale - scale) * fraction).coerceIn(1f, 16f),
        )
    }
}
