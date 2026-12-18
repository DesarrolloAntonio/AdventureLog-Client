package com.desarrollodroide.adventurelog.feature.world

import java.io.File
import java.util.zip.GZIPInputStream
import kotlin.test.Test
import kotlin.test.assertEquals

class GlobeCoverageTest {
    // AdventureLog v0.14.0, countries-states-cities-database v5.2.0, countries.json iso2.
    private val serverCodes = """
        AD AE AF AG AI AL AM AO AQ AR AS AT AU AW AX AZ BA BB BD BE BF BG BH BI BJ
        BL BM BN BO BQ BR BS BT BV BW BY BZ CA CC CD CF CG CH CI CK CL CM
        CN CO CR CU CV CW CX CY CZ DE DJ DK DM DO DZ EC EE EG EH ER ES ET
        FI FJ FK FM FO FR GA GB GD GE GF GG GH GI GL GM GN GP GQ GR GS GT
        GU GW GY HK HM HN HR HT HU ID IE IL IM IN IO IQ IR IS IT JE JM JO
        JP KE KG KH KI KM KN KP KR KW KY KZ LA LB LC LI LK LR LS LT LU LV
        LY MA MC MD ME MF MG MH MK ML MM MN MO MP MQ MR MS MT MU MV MW MX
        MY MZ NA NC NE NF NG NI NL NO NP NR NU NZ OM PA PE PF PG PH PK PL
        PM PN PR PS PT PW PY QA RE RO RS RU RW SA SB SC SD SE SG SH SI SJ
        SK SL SM SN SO SR SS ST SV SX SY SZ TC TD TF TG TH TJ TK TL TM TN
        TO TR TT TV TW TZ UA UG UM US UY UZ VA VC VE VG VI VN VU WF WS XK
        YE YT ZA ZM ZW
    """.trimIndent().split(Regex("\\s+")).toSet()

    @Test
    fun cameraTargetsMatchTheBundledCountryIndices() {
        val file = File("src/androidMain/assets/earth.bin.gz")
        val bytes = GZIPInputStream(file.inputStream()).use { it.readBytes() }
        fun center(lon: Float, lat: Float): String {
            val pixel = requireNotNull(Camera(lon, lat, 5f).pixel(.5f, .5f))
            val index = bytes[512 + pixel].toInt() and 255
            return String(bytes, index * 2, 2, Charsets.US_ASCII)
        }
        assertEquals("DK", center(9.5f, 56f))
        assertEquals("US", center(-105f, 40f))
        assertEquals("AU", center(135f, -25f))
        assertEquals("--", center(-30f, 30f))
    }

    @Test
    fun countriesWithoutSelectablePixels() {
        val asset = File("src/androidMain/assets/earth.bin.gz")
        val bytes = GZIPInputStream(asset.inputStream()).use { it.readBytes() }
        assertEquals(512 + 4096 * 2048, bytes.size)
        val codes = String(bytes, 0, 512, Charsets.US_ASCII).chunked(2)
        // Count actual pixels. A tiny polygon may have been overwritten by its neighbour.
        val seen = BooleanArray(256)
        for (i in 512 until bytes.size) seen[bytes[i].toInt() and 255] = true
        val shapes = codes.filterIndexed { index, _ -> seen[index] }.toSet()
        assertEquals(250, serverCodes.size)
        assertEquals(setOf("--", "??"), shapes - serverCodes)
        assertEquals(setOf("BV", "GI", "MC", "UM"), serverCodes - shapes)
    }
}
