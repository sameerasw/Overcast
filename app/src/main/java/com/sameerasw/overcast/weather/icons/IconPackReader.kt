package com.sameerasw.overcast.weather.icons

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.JsonParser
import com.sameerasw.overcast.weather.WeatherDetailSlot
import com.sameerasw.overcast.weather.WeatherIconSlot
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.Locale
import java.util.zip.ZipInputStream

class IconPackException(val reason: Reason, val detail: String? = null) : Exception(detail) {
    enum class Reason { NOT_A_ZIP, TOO_LARGE, NO_ICONS, BAD_MANIFEST, MISSING_FILE, UNSUPPORTED_FILE, UNREADABLE_IMAGE }
}

class IconFile(val path: String, val bytes: ByteArray) {
    val isSvg: Boolean get() = path.endsWith(".svg", ignoreCase = true)
}

class IconPackContents(val name: String, val author: String?, val styles: List<Style>) {
    class Style(val name: String, val tint: Boolean, val icons: Map<String, IconFile>)
}

// Format: docs/ICON_PACKS.md. Entry paths are only ever used as lookup keys, never to write files.
object IconPackReader {
    private const val MANIFEST = "pack.json"
    private const val MAX_ENTRIES = 2_000
    private const val MAX_FILE_BYTES = 2 * 1024 * 1024
    private const val MAX_TOTAL_BYTES = 32 * 1024 * 1024
    private const val MAX_STYLES = 12
    private const val MAX_NAME_LENGTH = 40
    private val IMAGE_TYPES = setOf("png", "webp", "svg")

    val WEATHER_KEYS: Set<String> = WeatherIconSlot.entries.map { it.packKey }.toSet()
    private val KEYS: Set<String> = WEATHER_KEYS + WeatherDetailSlot.entries.map { it.packKey }

    fun read(input: InputStream, fallbackName: String): IconPackContents {
        val files = unzip(input)
        val manifestPath = files.keys.filter { it.substringAfterLast('/').equals(MANIFEST, ignoreCase = true) }.minByOrNull { path -> path.count { it == '/' } }
        val contents = if (manifestPath != null) fromManifest(files, manifestPath, fallbackName) else fromNames(files, fallbackName)
        if (contents.styles.isEmpty() || contents.styles.any { style -> style.icons.keys.none { it in WEATHER_KEYS } }) {
            throw IconPackException(IconPackException.Reason.NO_ICONS)
        }
        return contents
    }

    private fun unzip(input: InputStream): Map<String, IconFile> {
        val files = LinkedHashMap<String, IconFile>()
        var entries = 0
        var total = 0
        try {
            ZipInputStream(input).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (++entries > MAX_ENTRIES) throw IconPackException(IconPackException.Reason.TOO_LARGE)
                    val path = entry.name.replace('\\', '/').trimStart('/')
                    val name = path.substringAfterLast('/')
                    val wanted = !entry.isDirectory && !name.startsWith(".") && !path.startsWith("__MACOSX/") &&
                        (extension(name) in IMAGE_TYPES || name.equals(MANIFEST, ignoreCase = true))
                    // Skipped entries still count, since the stream has to inflate them to move on.
                    val bytes = readLimited(zip, MAX_TOTAL_BYTES - total, keep = wanted)
                    total += bytes.second
                    if (wanted) {
                        if (bytes.second > MAX_FILE_BYTES) throw IconPackException(IconPackException.Reason.TOO_LARGE, name)
                        files[path] = IconFile(path, bytes.first)
                    }
                }
            }
        } catch (e: IOException) {
            throw IconPackException(IconPackException.Reason.NOT_A_ZIP, e.message)
        } catch (e: IllegalArgumentException) {
            throw IconPackException(IconPackException.Reason.NOT_A_ZIP, e.message)
        }
        if (entries == 0) throw IconPackException(IconPackException.Reason.NOT_A_ZIP)
        return files
    }

    private fun readLimited(input: InputStream, limit: Int, keep: Boolean): Pair<ByteArray, Int> {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var size = 0
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            size += read
            if (size > limit) throw IconPackException(IconPackException.Reason.TOO_LARGE)
            if (keep && size <= MAX_FILE_BYTES) output.write(buffer, 0, read)
        }
        return output.toByteArray() to size
    }

    private fun fromNames(files: Map<String, IconFile>, packName: String): IconPackContents {
        val styles = files.values.groupBy { it.path.substringBeforeLast('/', "") }
            .mapNotNull { (folder, images) ->
                val icons = named(images)
                if (icons.keys.none { it in WEATHER_KEYS }) return@mapNotNull null
                IconPackContents.Style(clean(folder.substringAfterLast('/'), packName), tint = false, icons = icons)
            }
            .take(MAX_STYLES)
        return IconPackContents(clean(packName, packName), null, styles)
    }

    private fun fromManifest(files: Map<String, IconFile>, manifestPath: String, fallbackName: String): IconPackContents {
        val root = manifestPath.substringBeforeLast('/', "")
        return try {
            val json = JsonParser.parseString(String(files.getValue(manifestPath).bytes, Charsets.UTF_8).removePrefix("\uFEFF")).asJsonObject
            val name = clean(json.text("name"), fallbackName)
            val styles = json.present("styles")?.asJsonArray?.map { it.asJsonObject } ?: listOf(json)
            IconPackContents(
                name = name,
                author = json.text("author")?.trim()?.take(MAX_NAME_LENGTH)?.takeIf { it.isNotEmpty() },
                styles = styles.take(MAX_STYLES).map { style(files, root, it, name) },
            )
        } catch (e: JsonParseException) {
            throw IconPackException(IconPackException.Reason.BAD_MANIFEST, e.message)
        } catch (e: IllegalStateException) {
            throw IconPackException(IconPackException.Reason.BAD_MANIFEST, e.message)
        } catch (e: UnsupportedOperationException) {
            throw IconPackException(IconPackException.Reason.BAD_MANIFEST, e.message)
        }
    }

    private fun style(files: Map<String, IconFile>, root: String, json: JsonObject, packName: String): IconPackContents.Style {
        val folder = join(root, json.text("folder").orEmpty())
        val icons = LinkedHashMap(named(files.values.filter { it.path.substringBeforeLast('/', "") == folder }))
        json.present("icons")?.asJsonObject?.entrySet()?.forEach { (rawKey, value) ->
            val key = normalize(rawKey)
            if (key !in KEYS) return@forEach
            val path = value.asString
            if (extension(path) !in IMAGE_TYPES) throw IconPackException(IconPackException.Reason.UNSUPPORTED_FILE, path)
            icons[key] = files[join(folder, path)] ?: throw IconPackException(IconPackException.Reason.MISSING_FILE, path)
        }
        return IconPackContents.Style(clean(json.text("name"), packName), json.present("tint")?.asBoolean ?: false, icons)
    }

    private fun named(images: List<IconFile>): Map<String, IconFile> =
        images.filter { extension(it.path) in IMAGE_TYPES }
            .associateBy { normalize(it.path.substringAfterLast('/').substringBeforeLast('.')) }
            .filterKeys { it in KEYS }

    private fun join(folder: String, path: String): String =
        "$folder/$path".split('/').fold(emptyList<String>()) { parts, part ->
            when (part) {
                "", "." -> parts
                ".." -> parts.dropLast(1)
                else -> parts + part
            }
        }.joinToString("/")

    private fun normalize(name: String): String = name.trim().lowercase(Locale.ROOT).replace('-', '_').replace(' ', '_')

    private fun extension(path: String): String = path.substringAfterLast('.', "").lowercase(Locale.ROOT)

    private fun clean(name: String?, fallback: String): String =
        (name?.trim()?.takeIf { it.isNotEmpty() } ?: fallback).take(MAX_NAME_LENGTH)

    private fun JsonObject.present(key: String): JsonElement? = get(key)?.takeUnless { it.isJsonNull }

    private fun JsonObject.text(key: String): String? = present(key)?.asString
}

internal val WeatherIconSlot.packKey: String get() = name.lowercase(Locale.ROOT)
internal val WeatherDetailSlot.packKey: String get() = name.lowercase(Locale.ROOT)
