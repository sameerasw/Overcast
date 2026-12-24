package com.sameerasw.overcast.weather.icons

import com.sameerasw.overcast.weather.WeatherDetailSlot
import com.sameerasw.overcast.weather.WeatherIconSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class IconPackReaderTest {
    @Test
    fun readsIconsByName() {
        val pack = read("clear_day.svg" to "a", "Partly-Cloudy Night.PNG" to "b", "humidity.webp" to "c", "notes.txt" to "d", "unknown.png" to "e")
        assertEquals("My pack", pack.name)
        assertNull(pack.author)
        assertEquals("My pack", pack.styles.single().name)
        assertEquals(setOf("clear_day", "partly_cloudy_night", "humidity"), pack.styles.single().icons.keys)
        assertFalse(pack.styles.single().tint)
    }

    @Test
    fun treatsEachFolderAsAStyle() {
        val pack = read("Icons/Light/rain.png" to "a", "Icons/Dark/rain.png" to "b", "Icons/extras/logo.png" to "c", "__MACOSX/Icons/Light/._rain.png" to "d")
        assertEquals(listOf("Light", "Dark"), pack.styles.map { it.name })
        assertEquals("b", text(pack.styles[1], "rain"))
    }

    @Test
    fun mapsFilesFromTheManifest() {
        val manifest = """{"name":"Mine","author":"Me","styles":[
            {"name":"Filled","folder":"filled","tint":true,"icons":{"clear_day":"sun.svg","rain":"../shared/wet.png","made_up":"nope.png"}},
            {"folder":"plain"}]}"""
        val pack = read(
            "root/pack.json" to manifest, "root/filled/sun.svg" to "sun", "root/filled/snow.svg" to "snow",
            "root/shared/wet.png" to "wet", "root/plain/fog.png" to "fog",
        )
        assertEquals("Mine", pack.name)
        assertEquals("Me", pack.author)
        assertEquals(setOf("clear_day", "rain", "snow"), pack.styles[0].icons.keys)
        assertEquals("wet", text(pack.styles[0], "rain"))
        assertTrue(pack.styles[0].tint)
        assertEquals("Mine", pack.styles[1].name)
    }

    @Test
    fun acceptsASingleStyleManifest() {
        val pack = read("pack.json" to "\uFEFF{\"name\":\"One\",\"tint\":true,\"icons\":{\"cloudy\":\"img/c.png\"}}", "img/c.png" to "c")
        assertEquals("c", text(pack.styles.single(), "cloudy"))
        assertTrue(pack.styles.single().tint)
    }

    @Test
    fun reportsWhatIsWrong() {
        assertFails(IconPackException.Reason.NOT_A_ZIP) { IconPackReader.read("not a zip".byteInputStream(), "x") }
        assertFails(IconPackException.Reason.NOT_A_ZIP) { IconPackReader.read(zip("rain.png" to "a".repeat(5_000)).copyOf(60).inputStream(), "x") }
        assertFails(IconPackException.Reason.NO_ICONS) { read("sun.png" to "a") }
        assertFails(IconPackException.Reason.NO_ICONS) { read("humidity.png" to "a") }
        assertFails(IconPackException.Reason.BAD_MANIFEST) { read("pack.json" to "{oops", "rain.png" to "a") }
        assertFails(IconPackException.Reason.BAD_MANIFEST) { read("pack.json" to "[]", "rain.png" to "a") }
        assertFails(IconPackException.Reason.BAD_MANIFEST) { read("pack.json" to "{\"icons\":{\"rain\":{}}}", "rain.png" to "a") }
        assertFails(IconPackException.Reason.MISSING_FILE, "gone.png") { read("pack.json" to "{\"icons\":{\"rain\":\"gone.png\"}}") }
        assertFails(IconPackException.Reason.UNSUPPORTED_FILE, "rain.xml") { read("pack.json" to "{\"icons\":{\"rain\":\"rain.xml\"}}", "rain.xml" to "a") }
        assertFails(IconPackException.Reason.TOO_LARGE) { read("rain.png" to "a".repeat(3 * 1024 * 1024)) }
        assertFails(IconPackException.Reason.TOO_LARGE) { read("junk.bin" to "a".repeat(33 * 1024 * 1024), "rain.png" to "a") }
    }

    @Test
    fun weatherAndDetailNamesNeverClash() {
        val names = WeatherIconSlot.entries.map { it.packKey } + WeatherDetailSlot.entries.map { it.packKey }
        assertEquals(names.size, names.toSet().size)
    }

    private fun text(style: IconPackContents.Style, key: String) = String(style.icons.getValue(key).bytes)

    private fun read(vararg files: Pair<String, String>) = IconPackReader.read(zip(*files).inputStream(), "My pack")

    private fun zip(vararg files: Pair<String, String>): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            files.forEach { (path, content) ->
                zip.putNextEntry(ZipEntry(path))
                zip.write(content.toByteArray())
                zip.closeEntry()
            }
        }
        return output.toByteArray()
    }

    private fun assertFails(reason: IconPackException.Reason, detail: String? = null, block: () -> Unit) {
        try {
            block()
        } catch (e: IconPackException) {
            assertEquals(reason, e.reason)
            if (detail != null) assertEquals(detail, e.detail)
            return
        }
        fail("Expected $reason")
    }
}
