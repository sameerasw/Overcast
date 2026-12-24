package com.sameerasw.overcast.weather.scene

import android.content.Context
import android.content.SharedPreferences
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.weather.provider.ProviderHttp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

// Everyone downloads the same whole catalogue, every pack of it, and the place is matched on the device,
// so requests never hint at a location.
object SceneCatalog {
    private const val URL_BASE = "https://sameerasw.com/overcast/"
    private const val FILE = "scenes.json"
    private const val PACKS_DIR = "scene_packs"
    private const val PREFS = "scene_catalog"
    private const val KEY_NEXT_CHECK = "next_check"
    private const val KEY_LAST_CHECK = "last_check"
    private const val KEY_ETAG = "etag"
    private const val CHECK_INTERVAL_MS = 24 * 60 * 60_000L
    private const val RETRY_INTERVAL_MS = 60 * 60_000L
    private const val MANUAL_INTERVAL_MS = 5 * 60_000L
    private const val TIMEOUT_MS = 15_000
    private const val MAX_BYTES = 8 * 1024 * 1024

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val loadMutex = Mutex()
    private val refreshMutex = Mutex()
    private val _scenes = MutableStateFlow<List<PlaceScene>>(emptyList())
    val scenes: StateFlow<List<PlaceScene>> = _scenes

    @Volatile private var revision = -1

    suspend fun load(context: Context): List<PlaceScene> {
        if (revision >= 0) return _scenes.value
        return loadMutex.withLock {
            if (revision < 0) {
                val app = context.applicationContext
                val newest = withContext(Dispatchers.IO) {
                    val bundled = runCatching { app.assets.open(FILE).bufferedReader().use { it.readText() } }.getOrNull()?.let(SceneCatalogData::parse)
                    val downloaded = runCatching { file(app).takeIf { it.exists() }?.readText() }.getOrNull()?.let(SceneCatalogData::parse)
                        ?.let { withPacks(app, it) }
                    // Without the file there is no ETag to send, so a damaged copy gets downloaded again.
                    if (downloaded == null) file(app).delete()
                    listOfNotNull(downloaded, bundled).maxByOrNull { it.revision }
                }
                _scenes.value = newest?.scenes.orEmpty()
                revision = newest?.revision ?: 0
            }
            _scenes.value
        }
    }

    fun refreshIfDue(context: Context) = launchRefresh(context) { prefs, now ->
        val next = prefs.getLong(KEY_NEXT_CHECK, 0L)
        now >= next || next - now > CHECK_INTERVAL_MS
    }

    // For a refresh the user asked for. The website caches the catalogue for as long as the interval.
    fun refreshNow(context: Context) {
        if (!SettingsRepository(context).isLocationSceneEnabled()) return
        launchRefresh(context) { prefs, now -> now - prefs.getLong(KEY_LAST_CHECK, 0L) !in 0 until MANUAL_INTERVAL_MS }
    }

    // Skips every limit and the saved ETag. Returns the revision in use, or null when the download failed.
    suspend fun forceRefresh(context: Context): Int? = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        load(app)
        refreshMutex.withLock { if (fetch(app, null)) revision else null }
    }

    private fun launchRefresh(context: Context, isDue: (SharedPreferences, Long) -> Boolean) {
        val app = context.applicationContext
        scope.launch {
            if (!refreshMutex.tryLock()) return@launch
            try {
                refresh(app, isDue)
            } finally {
                refreshMutex.unlock()
            }
        }
    }

    private suspend fun refresh(context: Context, isDue: (SharedPreferences, Long) -> Boolean) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (!isDue(prefs, now)) return
        if (SettingsRepository(context).isApiFrozen()) return
        load(context)
        fetch(context, prefs.getString(KEY_ETAG, null)?.takeIf { file(context).exists() })
    }

    private fun fetch(context: Context, etag: String?): Boolean {
        val now = System.currentTimeMillis()
        val succeeded = runCatching { download(FILE, etag)?.let { (json, newTag) -> store(context, json, newTag) } }.isSuccess
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong(KEY_LAST_CHECK, now)
            .putLong(KEY_NEXT_CHECK, now + if (succeeded) CHECK_INTERVAL_MS else RETRY_INTERVAL_MS)
            .apply()
        return succeeded
    }

    private fun store(context: Context, json: String, etag: String?) {
        val data = SceneCatalogData.parse(json) ?: throw IOException("Unreadable scene catalogue")
        if (data.revision < revision) return
        data.packs.filterNot { packFile(context, it).exists() }.forEach { pack ->
            val content = download(pack.file, null)?.first ?: throw IOException("Missing scene pack")
            if (sha256(content) != pack.sha256) throw IOException("Scene pack doesn't match the catalogue")
            save(packFile(context, pack), content)
        }
        val complete = withPacks(context, data) ?: throw IOException("Unreadable scene pack")
        save(file(context), json)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_ETAG, etag).apply()
        val current = data.packs.map { packFile(context, it).name }
        File(context.filesDir, PACKS_DIR).listFiles()?.filterNot { it.name in current }?.forEach { it.delete() }
        if (data.revision > revision) {
            revision = data.revision
            _scenes.value = complete.scenes
        }
    }

    // Null unless every pack is there, so a half-finished download never replaces a working catalogue.
    private fun withPacks(context: Context, data: SceneCatalogData): SceneCatalogData? {
        val extra = data.packs.map { pack ->
            runCatching { packFile(context, pack).readText() }.getOrNull()?.let(SceneCatalogData::parsePack) ?: return null
        }
        return SceneCatalogData(data.revision, (data.scenes + extra.flatten()).distinctBy { it.id }, data.packs)
    }

    private fun save(target: File, content: String) {
        target.parentFile?.mkdirs()
        val temp = File(target.path + ".tmp")
        temp.writeText(content)
        if (!temp.renameTo(target)) throw IOException("Can't save ${target.name}")
    }

    private fun sha256(content: String): String =
        MessageDigest.getInstance("SHA-256").digest(content.toByteArray()).joinToString("") { "%02x".format(it) }

    private fun packFile(context: Context, pack: ScenePack) = File(File(context.filesDir, PACKS_DIR), "${pack.sha256}.json")

    // Null when the server says the saved copy is still current.
    private fun download(file: String, etag: String?): Pair<String, String?>? {
        val connection = URL(URL_BASE + file).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("User-Agent", ProviderHttp.USER_AGENT)
            etag?.let { connection.setRequestProperty("If-None-Match", it) }
            return when (val code = connection.responseCode) {
                HttpURLConnection.HTTP_NOT_MODIFIED -> null
                HttpURLConnection.HTTP_OK -> connection.inputStream.use { it.readLimited() } to connection.getHeaderField("ETag")
                else -> throw IOException("HTTP $code")
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun InputStream.readLimited(): String {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        while (true) {
            val count = read(buffer)
            if (count < 0) break
            if (out.size() + count > MAX_BYTES) throw IOException("Scene catalogue is too large")
            out.write(buffer, 0, count)
        }
        return out.toString("UTF-8")
    }

    private fun file(context: Context) = File(context.filesDir, FILE)
}
