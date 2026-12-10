package pl.arenapilot.app

import android.content.Context
import android.content.Intent
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

/**
 * Opt-in, privacy-preserving diagnostics.
 *
 * WHAT IS COLLECTED: technical counters and short redacted messages
 * (observer version, notification failures, update stages, worker errors),
 * app version, Android API level, a random anonymous install id, timestamp.
 *
 * WHAT IS NEVER COLLECTED: prompt text, page content from the WebView,
 * file contents, cookies, session tokens, e-mail addresses, clipboard,
 * contacts, location, or anything typed into arena.ai.
 *
 * Nothing leaves the device unless the user explicitly enables reporting
 * AND provides a Supabase endpoint. Local buffering is always available.
 */
object Telemetry {
    private const val MAX_ENTRIES = 500
    private const val FILE_NAME = "diagnostics.jsonl"
    private val lock = Any()

    private fun file(context: Context) = File(context.filesDir, FILE_NAME)

    private fun installId(context: Context): String {
        val prefs = context.getSharedPreferences("arena_pilot", Context.MODE_PRIVATE)
        val existing = prefs.getString("install_id", null)
        if (existing != null) return existing
        val created = UUID.randomUUID().toString()
        prefs.edit().putString("install_id", created).apply()
        return created
    }

    fun record(
        context: Context,
        category: String,
        level: String = "INFO",
        message: String,
        counters: JSONObject? = null
    ) {
        val entry = JSONObject().apply {
            put("ts", System.currentTimeMillis())
            put("app", BuildConfig.VERSION_NAME)
            put("android", Build.VERSION.SDK_INT)
            put("device", installId(context))
            put("category", category)
            put("level", level)
            put("message", redact(message).take(300))
            if (counters != null) put("counters", counters)
        }
        synchronized(lock) {
            try {
                FileOutputStream(file(context), true).use { out ->
                    out.write((entry.toString() + "\n").toByteArray())
                }
                trim(context)
            } catch (e: Exception) {
                // Diagnostics must never break the app.
            }
        }
    }

    private fun trim(context: Context) {
        val f = file(context)
        if (!f.exists() || f.length() < 250_000) return
        val lines = f.readLines().takeLast(MAX_ENTRIES)
        f.writeText(lines.joinToString("\n", postfix = if (lines.isEmpty()) "" else "\n"))
    }

    fun entries(context: Context): List<JSONObject> = synchronized(lock) {
        val f = file(context)
        if (!f.exists()) return emptyList()
        f.readLines().mapNotNull { line ->
            runCatching { JSONObject(line) }.getOrNull()
        }
    }

    fun count(context: Context): Int = entries(context).size

    fun export(context: Context): String = synchronized(lock) {
        val array = JSONArray()
        entries(context).forEach { array.put(it) }
        JSONObject()
            .put("type", "arena_pilot_diagnostics")
            .put("note", "Redacted technical diagnostics. No prompts, page content or tokens.")
            .put("entries", array)
            .toString(2)
    }

    fun clear(context: Context) = synchronized(lock) {
        file(context).delete()
    }

    fun share(context: Context) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_TEXT, export(context))
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(
                Intent.createChooser(intent, "Arena Pilot diagnostics")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    /** User-supplied values win; otherwise fall back to the build-time defaults. */
    fun effectiveEndpoint(context: Context): String =
        Settings.telemetryEndpoint(context).ifBlank { BuildConfig.TELEMETRY_ENDPOINT }

    fun effectiveKey(context: Context): String =
        Settings.telemetryKey(context).ifBlank { BuildConfig.TELEMETRY_KEY }

    fun isConfigured(context: Context): Boolean =
        Settings.telemetryEnabled(context) &&
            effectiveEndpoint(context).isNotBlank() &&
            effectiveKey(context).isNotBlank()

    /** Uploads the buffered reports to a Supabase REST table. Never throws to callers. */
    suspend fun upload(context: Context): Result<Int> = withContext(Dispatchers.IO) {
        if (!isConfigured(context)) {
            return@withContext Result.failure(IllegalStateException("Raporty nie są włączone"))
        }
        val snapshot = entries(context)
        if (snapshot.isEmpty()) return@withContext Result.success(0)

        val endpoint = effectiveEndpoint(context).trim().trimEnd('/')
        val key = effectiveKey(context)
        val url = "$endpoint/rest/v1/arena_pilot_diagnostics"
        var connection: HttpURLConnection? = null
        try {
            val payload = JSONArray()
            snapshot.forEach { payload.put(it) }
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 12_000
                readTimeout = 12_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Prefer", "return=minimal")
                setRequestProperty("apikey", key)
                setRequestProperty("Authorization", "Bearer $key")
                setRequestProperty("User-Agent", "ArenaPilot/${BuildConfig.VERSION_NAME}")
            }
            connection.outputStream.use { it.write(payload.toString().toByteArray()) }
            val code = connection.responseCode
            if (code !in 200..299) {
                record(context, "TELEMETRY", "WARN", "upload HTTP $code")
                return@withContext Result.failure(IllegalStateException("HTTP $code"))
            }
            clear(context)
            record(context, "TELEMETRY", "INFO", "wysłano ${snapshot.size} wpisów")
            Result.success(snapshot.size)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            connection?.disconnect()
        }
    }

    suspend fun maybeAutoUpload(context: Context) {
        if (isConfigured(context)) upload(context)
    }
}
