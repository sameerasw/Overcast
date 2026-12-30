package com.sameerasw.overcast.weather.icons

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.net.Uri
import android.provider.OpenableColumns
import android.util.LruCache
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toDrawable
import com.caverock.androidsvg.SVG
import com.caverock.androidsvg.SVGParseException
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.sameerasw.overcast.weather.WeatherDetailSlot
import com.sameerasw.overcast.weather.WeatherIconSlot
import com.sameerasw.overcast.weather.WeatherIconStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.security.MessageDigest

class WeatherIconPack(val id: String, val name: String, val author: String?, val styles: List<ImportedIconSet>)

class ImportedIconSet internal constructor(
    override val id: String,
    private val name: String,
    override val tintable: Boolean,
    private val folder: File,
    private val keys: Set<String>,
) : WeatherIconSet {
    override fun label(context: Context): String = name

    override fun art(slot: WeatherIconSlot): WeatherIconArt =
        picture(listOf(slot.packKey) + neighbours(slot).map { it.packKey }) ?: builtIn.art(slot)

    override fun art(slot: WeatherDetailSlot): WeatherIconArt = picture(listOf(slot.packKey) + neighbours(slot)) ?: builtIn.art(slot)

    private val builtIn: WeatherIconStyle get() = if (tintable) WeatherIconStyle.ROUNDED else WeatherIconStyle.METEOCONS

    private fun picture(candidates: List<String>): WeatherIconArt? =
        candidates.firstOrNull { it in keys }?.let { WeatherIconArt.Picture(File(folder, "$it.png"), "$id.$it", tintable) }

    // A night sky or a storm has no stand-in that wouldn't mislead, so those go straight to the built-in icon.
    private fun neighbours(slot: WeatherIconSlot): List<WeatherIconSlot> = when (slot) {
        WeatherIconSlot.PARTLY_CLOUDY_DAY, WeatherIconSlot.PARTLY_CLOUDY_NIGHT, WeatherIconSlot.FOG -> listOf(WeatherIconSlot.CLOUDY)
        WeatherIconSlot.DRIZZLE -> listOf(WeatherIconSlot.RAIN)
        WeatherIconSlot.RAIN -> listOf(WeatherIconSlot.HEAVY_RAIN, WeatherIconSlot.DRIZZLE)
        WeatherIconSlot.HEAVY_RAIN -> listOf(WeatherIconSlot.RAIN)
        WeatherIconSlot.SLEET -> listOf(WeatherIconSlot.HAIL, WeatherIconSlot.SNOW)
        WeatherIconSlot.SNOW -> listOf(WeatherIconSlot.SLEET)
        WeatherIconSlot.HAIL -> listOf(WeatherIconSlot.SLEET)
        WeatherIconSlot.CLEAR_DAY, WeatherIconSlot.CLEAR_NIGHT, WeatherIconSlot.CLOUDY, WeatherIconSlot.THUNDERSTORM -> emptyList()
    }

    private fun neighbours(slot: WeatherDetailSlot): List<String> = when (slot) {
        WeatherDetailSlot.HUMIDITY -> listOf(WeatherDetailSlot.DEW_POINT.packKey)
        WeatherDetailSlot.DEW_POINT -> listOf(WeatherDetailSlot.HUMIDITY.packKey)
        WeatherDetailSlot.WIND -> listOf(WeatherDetailSlot.GUSTS.packKey)
        WeatherDetailSlot.GUSTS -> listOf(WeatherDetailSlot.WIND.packKey)
        WeatherDetailSlot.RAIN_CHANCE -> listOf(WeatherIconSlot.HEAVY_RAIN.packKey, WeatherIconSlot.RAIN.packKey)
        WeatherDetailSlot.PRECIPITATION -> listOf(WeatherIconSlot.RAIN.packKey, WeatherIconSlot.HEAVY_RAIN.packKey)
        WeatherDetailSlot.UV, WeatherDetailSlot.TEMPERATURE -> listOf(WeatherIconSlot.CLEAR_DAY.packKey)
        WeatherDetailSlot.CLOUD_COVER -> listOf(WeatherIconSlot.CLOUDY.packKey)
        WeatherDetailSlot.VISIBILITY -> listOf(WeatherIconSlot.FOG.packKey)
        WeatherDetailSlot.PRESSURE, WeatherDetailSlot.ALTITUDE -> emptyList()
    }
}

object WeatherIconPacks {
    const val ICON_PX = 256

    private const val DIRECTORY = "icon_packs"
    private const val INDEX = "index.json"
    private const val ID_PREFIX = "pack:"
    private const val ID_LENGTH = 12
    private const val MAX_IMAGE_PX = 8_192
    private const val MAX_ZIP_BYTES = 32 * 1024 * 1024
    private const val CACHE_BYTES = 8 * 1024 * 1024

    private val importLock = Mutex()
    private val _packs = MutableStateFlow<List<WeatherIconPack>?>(null)
    val packs: StateFlow<List<WeatherIconPack>?> = _packs.asStateFlow()

    private val bitmaps = object : LruCache<String, Bitmap>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }

    @Synchronized
    fun load(context: Context): List<WeatherIconPack> =
        _packs.value ?: directory(context).listFiles().orEmpty()
            .filter { it.isDirectory }
            .sortedBy { it.lastModified() }
            .mapNotNull { readPack(it) }
            .also { _packs.value = it }

    fun resolve(context: Context, id: String?): WeatherIconSet {
        if (id == null || !id.startsWith(ID_PREFIX)) return WeatherIconStyle.fromId(id)
        return load(context).firstNotNullOfOrNull { pack -> pack.styles.firstOrNull { it.id == id } } ?: WeatherIconStyle.Default
    }

    fun bitmap(art: WeatherIconArt.Picture, sizePx: Int = ICON_PX): Bitmap? {
        val key = "${art.key}@$sizePx"
        bitmaps.get(key)?.let { return it }
        val full = BitmapFactory.decodeFile(art.file.path) ?: return null
        val sized = if (full.width == sizePx) full else Bitmap.createScaledBitmap(full, sizePx, sizePx, true)
        bitmaps.put(key, sized)
        return sized
    }

    fun drawable(context: Context, art: WeatherIconArt): Drawable? = when (art) {
        is WeatherIconArt.Resource -> ContextCompat.getDrawable(context, art.res)?.mutate()
        is WeatherIconArt.Picture -> bitmap(art)?.toDrawable(context.resources)?.apply { setFilterBitmap(true) }
    }

    // The id comes from the zip itself, so importing the same file again brings back a style that a restored backup refers to.
    suspend fun import(context: Context, uri: Uri): WeatherIconPack = withContext(Dispatchers.IO) {
        importLock.withLock {
            val zip = readZip(context, uri)
            val contents = IconPackReader.read(ByteArrayInputStream(zip), displayName(context, uri))
            val id = MessageDigest.getInstance("SHA-256").digest(zip).joinToString("") { "%02x".format(it) }.take(ID_LENGTH)
            val root = directory(context).apply { mkdirs() }
            val staging = File(context.cacheDir, "$DIRECTORY-$id")
            try {
                staging.deleteRecursively()
                write(contents, staging)
                val target = File(root, id)
                target.deleteRecursively()
                if (!staging.renameTo(target)) {
                    if (!staging.copyRecursively(target, overwrite = true)) throw IOException("Can't save icon pack")
                }
            } finally {
                staging.deleteRecursively()
            }
            bitmaps.evictAll()
            reload(context).first { it.id == id }
        }
    }

    suspend fun delete(context: Context, pack: WeatherIconPack) = withContext(Dispatchers.IO) {
        importLock.withLock {
            File(directory(context), pack.id).deleteRecursively()
            bitmaps.evictAll()
            reload(context)
        }
        Unit
    }

    @Synchronized
    private fun reload(context: Context): List<WeatherIconPack> {
        _packs.value = null
        return load(context)
    }

    private fun directory(context: Context) = File(context.applicationContext.filesDir, DIRECTORY)

    private fun readZip(context: Context, uri: Uri): ByteArray {
        val stream = context.contentResolver.openInputStream(uri) ?: throw IOException("Can't open icon pack")
        return stream.use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                output.write(buffer, 0, read)
                if (output.size() > MAX_ZIP_BYTES) throw IconPackException(IconPackException.Reason.TOO_LARGE)
            }
            output.toByteArray()
        }
    }

    private fun displayName(context: Context, uri: Uri): String {
        val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
        return name?.substringBeforeLast('.')?.takeIf { it.isNotBlank() } ?: "Icons"
    }

    private fun write(contents: IconPackContents, folder: File) {
        val styles = JsonArray()
        contents.styles.forEachIndexed { index, style ->
            val styleFolder = File(folder, index.toString()).apply { mkdirs() }
            style.icons.forEach { (key, file) ->
                val bitmap = rasterize(file)
                File(styleFolder, "$key.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                bitmap.recycle()
            }
            styles.add(
                JsonObject().apply {
                    addProperty("name", style.name)
                    addProperty("tint", style.tint)
                },
            )
        }
        val index = JsonObject().apply {
            addProperty("name", contents.name)
            contents.author?.let { addProperty("author", it) }
            add("styles", styles)
        }
        File(folder, INDEX).writeText(index.toString())
    }

    private fun readPack(folder: File): WeatherIconPack? = runCatching {
        val index = JsonParser.parseString(File(folder, INDEX).readText()).asJsonObject
        WeatherIconPack(
            id = folder.name,
            name = index.get("name").asString,
            author = index.get("author")?.asString,
            styles = index.getAsJsonArray("styles").mapIndexed { i, element ->
                val style = element.asJsonObject
                val styleFolder = File(folder, i.toString())
                ImportedIconSet(
                    id = "$ID_PREFIX${folder.name}/$i",
                    name = style.get("name").asString,
                    tintable = style.get("tint").asBoolean,
                    folder = styleFolder,
                    keys = styleFolder.list().orEmpty().map { it.removeSuffix(".png") }.toSet(),
                )
            },
        )
    }.getOrNull()

    private fun rasterize(file: IconFile): Bitmap = if (file.isSvg) rasterizeSvg(file) else rasterizeBitmap(file)

    private fun rasterizeSvg(file: IconFile): Bitmap = try {
        SVG.setInternalEntitiesEnabled(false)
        val svg = SVG.getFromInputStream(ByteArrayInputStream(file.bytes))
        if (svg.documentViewBox == null) {
            val width = svg.documentWidth
            val height = svg.documentHeight
            if (width <= 0f || height <= 0f) throw unreadable(file)
            svg.setDocumentViewBox(0f, 0f, width, height)
        }
        svg.setDocumentWidth("100%")
        svg.setDocumentHeight("100%")
        Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888).also {
            svg.renderToCanvas(Canvas(it), RectF(0f, 0f, ICON_PX.toFloat(), ICON_PX.toFloat()))
        }
    } catch (_: SVGParseException) {
        throw unreadable(file)
    }

    private fun rasterizeBitmap(file: IconFile): Bitmap {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(file.bytes, 0, file.bytes.size, options)
        val longest = maxOf(options.outWidth, options.outHeight)
        if (minOf(options.outWidth, options.outHeight) <= 0 || longest > MAX_IMAGE_PX) throw unreadable(file)
        var sample = 1
        while (longest / (sample * 2) >= ICON_PX) sample *= 2
        val source = BitmapFactory.decodeByteArray(file.bytes, 0, file.bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: throw unreadable(file)
        val scale = ICON_PX.toFloat() / maxOf(source.width, source.height)
        val width = source.width * scale
        val height = source.height * scale
        val left = (ICON_PX - width) / 2f
        val top = (ICON_PX - height) / 2f
        val result = Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888)
        Canvas(result).drawBitmap(source, null, RectF(left, top, left + width, top + height), Paint(Paint.FILTER_BITMAP_FLAG))
        source.recycle()
        return result
    }

    private fun unreadable(file: IconFile) = IconPackException(IconPackException.Reason.UNREADABLE_IMAGE, file.path.substringAfterLast('/'))
}
