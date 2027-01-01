package com.madroid.clockwall

import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.decoder.Version
import com.madroid.clockwall.repo.Endpoints
import com.madroid.clockwall.setup.Cities
import com.madroid.clockwall.setup.QrDecoder
import com.madroid.clockwall.setup.SetupPayload
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * Checks android/setup-qr/index.html against the app, using fixtures made from the page's own script
 * by tools/setup-qr/make-fixtures.js: ZXing must read every code it makes, and its city list, address
 * check and payload must match the app's.
 */
class SetupPageTest {
    private val fx: JsonObject = Json.parseToJsonElement(
        SetupPageTest::class.java.classLoader!!.getResource("qr/fixtures.json")!!.readText(),
    ).jsonObject

    private class Code(val text: String, val version: Int, val size: Int, val dark: Array<BooleanArray>)

    private fun codes(key: String) = fx[key]!!.jsonArray.map { e ->
        val o = e.jsonObject
        val size = o["size"]!!.jsonPrimitive.int
        val rows = o["rows"]!!.jsonArray.map { it.jsonPrimitive.content }
        val dark = Array(size) { y -> BooleanArray(size) { x -> (rows[y][x / 4].digitToInt(16) shr (3 - x % 4)) and 1 == 1 } }
        Code(o["text"]!!.jsonPrimitive.content, o["version"]!!.jsonPrimitive.int, size, dark)
    }

    /** The code drawn as a greyscale frame: [scale] pixels a module, a 4-module quiet zone, on a larger background. */
    private fun frame(c: Code, scale: Int, margin: Int = 0, dark: Int = 0, light: Int = 255, noise: Int = 0, bg: Int = light, seed: Int = 1): Triple<ByteArray, Int, Int> {
        val side = (c.size + 8) * scale
        val w = side + 2 * margin
        val h = side + 2 * margin
        val rnd = Random(seed)
        val px = ByteArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            val qx = (x - margin) / scale - 4
            val qy = (y - margin) / scale - 4
            val inside = x >= margin && y >= margin && x < margin + side && y < margin + side
            var v = if (!inside) bg else if (qx in 0 until c.size && qy in 0 until c.size && c.dark[qy][qx]) dark else light
            if (noise > 0) v += rnd.nextInt(-noise, noise + 1)
            px[y * w + x] = v.coerceIn(0, 255).toByte()
        }
        return Triple(px, w, h)
    }

    @Test fun errorCorrectionTablesMatchZXing() {
        val ecc = fx["tables"]!!.jsonObject["ecc"]!!.jsonArray
        val blocks = fx["tables"]!!.jsonObject["blocks"]!!.jsonArray
        val levels = listOf(ErrorCorrectionLevel.L, ErrorCorrectionLevel.M, ErrorCorrectionLevel.Q, ErrorCorrectionLevel.H)
        for ((i, level) in levels.withIndex()) for (v in 1..40) {
            val zx = Version.getVersionForNumber(v).getECBlocksForLevel(level)
            assertEquals("ECC codewords per block, version $v level $level", zx.ecCodewordsPerBlock, ecc[i].jsonArray[v].jsonPrimitive.int)
            assertEquals("number of blocks, version $v level $level", zx.numBlocks, blocks[i].jsonArray[v].jsonPrimitive.int)
        }
    }

    @Test fun zxingReadsEveryVersionThePageMakes() {
        val all = codes("perVersion")
        assertEquals((1..40).toList(), all.map { it.version })
        for (c in all) {
            val (px, w, h) = frame(c, scale = 3)
            assertEquals("version ${c.version}", c.text, QrDecoder.decode(px, w, h))
        }
    }

    @Test fun zxingReadsThePayloadsLikeACameraWould() {
        for ((i, c) in codes("samples").withIndex()) {
            // Clean, then a dim, noisy, low-contrast picture of a screen on a grey background.
            val (clean, w, h) = frame(c, scale = 4)
            assertEquals(c.text, QrDecoder.decode(clean, w, h))
            // The page draws every code about the same size on screen, so small codes get more pixels a module.
            val scale = maxOf(3, 260 / (c.size + 8))
            val (rough, rw, rh) = frame(c, scale = scale, margin = 120, dark = 60, light = 190, noise = 35, bg = 110, seed = i)
            assertEquals("sample $i through noise", c.text, QrDecoder.decode(rough, rw, rh))
            // Light on dark, as if a phone showed the code in dark mode.
            val (inv, iw, ih) = frame(c, scale = 4, dark = 255, light = 0)
            assertEquals("sample $i inverted", c.text, QrDecoder.decode(inv, iw, ih))
        }
    }

    @Test fun aCodeMadeElsewhereFromJustTheSecretAddressIsRead() {
        // What any ordinary QR maker gives for the address alone. Made up: never a real iCal link.
        val fake = "https://calendar.google.com/calendar/ical/wall.test%40example.com/private-00000000000000000000000000000000/basic.ics"
        val m = com.google.zxing.qrcode.QRCodeWriter().encode(fake, com.google.zxing.BarcodeFormat.QR_CODE, 0, 0)
        val c = Code(fake, 0, m.width, Array(m.height) { y -> BooleanArray(m.width) { x -> m.get(x, y) } })
        val (px, w, h) = frame(c, scale = 6, margin = 60, dark = 40, light = 210, noise = 20, bg = 120)
        val text = QrDecoder.decode(px, w, h)!!
        val p = (SetupPayload.parse(text) as SetupPayload.Result.Ok).payload
        assertEquals(fake, p.calendarUrl)
        assertEquals(null, p.location)
    }

    @Test fun samplesAreValidSetupCodes() {
        for (c in codes("samples")) {
            val r = SetupPayload.parse(c.text)
            assertTrue(c.text.take(30), r is SetupPayload.Result.Ok)
            // The page and the app write the payload the same way.
            assertEquals(c.text, SetupPayload.encode((r as SetupPayload.Result.Ok).payload))
        }
    }

    @Test fun cityListMatchesTheApp() {
        val page = fx["cities"]!!.jsonArray.map { it.jsonArray }
        assertEquals(Cities.ALL.size, page.size)
        for ((c, p) in Cities.ALL.zip(page)) {
            assertEquals(c.name, p[0].jsonPrimitive.content)
            assertEquals(c.region, p[1].jsonPrimitive.content)
            assertEquals(c.name, c.latitude, p[2].jsonPrimitive.double, 0.0)
            assertEquals(c.name, c.longitude, p[3].jsonPrimitive.double, 0.0)
        }
    }

    @Test fun citySearchMatchesTheApp() {
        for (e in fx["search"]!!.jsonArray) {
            val q = e.jsonObject["q"]!!.jsonPrimitive.content
            val names = (e.jsonObject["names"] as JsonArray).map { it.jsonPrimitive.content }
            assertEquals("search \"$q\"", names, Cities.search(q).map { it.name })
        }
    }

    @Test fun addressCheckMatchesTheApp() {
        for (e in fx["calendarUrls"]!!.jsonArray) {
            val url = e.jsonObject["url"]!!.jsonPrimitive.content
            assertEquals(url.replace(Regex("private-0+"), "private-…"), e.jsonObject["ok"]!!.jsonPrimitive.boolean, Endpoints.isCalendarUrl(url))
        }
    }
}
