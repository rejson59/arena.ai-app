package pl.arenapilot.app

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipFile

private val RELEASES_URL =
    "https://api.github.com/repos/${BuildConfig.UPDATE_REPO}/releases/latest"

data class UpdateInfo(
    val version: String,
    val tag: String,
    val notes: String,
    val downloadUrl: String,
    val size: Long,
    val publishedAt: String
)

enum class UpdateStage { IDLE, CHECKING, UP_TO_DATE, AVAILABLE, DOWNLOADING, READY, ERROR }

data class UpdateState(
    val stage: UpdateStage = UpdateStage.IDLE,
    val info: UpdateInfo? = null,
    val progress: Int = 0,
    val message: String = ""
)

/**
 * Self-updater for the sideloaded APK.
 *
 * Android never allows a fully silent install for an app from an unknown source:
 * the system install dialog always needs one user confirmation. What this gives
 * us instead is: automatic check (WorkManager), automatic download in the
 * background, a notification with an "Install" action, and one tap in the
 * system dialog. No browser, no re-downloading the whole APK by hand.
 */
object Updater {
    private val _state = MutableStateFlow(UpdateState())
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    fun currentVersion(): String = BuildConfig.VERSION_NAME

    private fun parseVersion(value: String): List<Int> =
        value.removePrefix("v").substringBefore("-").split(".")
            .map { it.toIntOrNull() ?: 0 }

    fun isNewer(remote: String, local: String): Boolean {
        val r = parseVersion(remote)
        val l = parseVersion(local)
        for (i in 0 until maxOf(r.size, l.size)) {
            val a = r.getOrElse(i) { 0 }
            val b = l.getOrElse(i) { 0 }
            if (a > b) return true
            if (a < b) return false
        }
        return false
    }

    suspend fun check(context: Context): UpdateInfo? = withContext(Dispatchers.IO) {
        _state.value = UpdateState(stage = UpdateStage.CHECKING)
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(RELEASES_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 12_000
                readTimeout = 12_000
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "ArenaPilot/${currentVersion()}")
            }
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                _state.value = UpdateState(
                    stage = UpdateStage.ERROR,
                    message = "GitHub API: HTTP ${connection.responseCode}"
                )
                return@withContext null
            }
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val root = JSONObject(body)
            val tag = root.optString("tag_name", "")
            val version = tag.removePrefix("v")
            val assets: JSONArray = root.optJSONArray("assets") ?: JSONArray()

            var apkUrl = ""
            var apkSize = 0L
            for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                if (asset.optString("name", "").endsWith(".apk", ignoreCase = true)) {
                    apkUrl = asset.optString("browser_download_url", "")
                    apkSize = asset.optLong("size", 0L)
                    break
                }
            }
            if (tag.isBlank() || apkUrl.isBlank()) {
                _state.value = UpdateState(
                    stage = UpdateStage.ERROR,
                    message = T.s("Wydanie nie zawiera pliku APK", "Release has no APK asset")
                )
                return@withContext null
            }

            val info = UpdateInfo(
                version = version,
                tag = tag,
                notes = root.optString("body", ""),
                downloadUrl = apkUrl,
                size = apkSize,
                publishedAt = root.optString("published_at", "")
            )
            if (!isNewer(info.version, currentVersion())) {
                _state.value = UpdateState(stage = UpdateStage.UP_TO_DATE, info = info)
                return@withContext null
            }
            _state.value = UpdateState(stage = UpdateStage.AVAILABLE, info = info)
            info
        } catch (e: Exception) {
            _state.value = UpdateState(
                stage = UpdateStage.ERROR,
                message = e.message ?: e.javaClass.simpleName
            )
            null
        } finally {
            connection?.disconnect()
        }
    }

    /** Called on app start and by the periodic worker. */
    suspend fun autoCheck(context: Context, force: Boolean = false) {
        if (!force && !Settings.autoUpdate(context)) return
        val last = Settings.lastUpdateCheck(context)
        if (!force && System.currentTimeMillis() - last < 6 * 60 * 60 * 1000L) return
        val info = check(context)
        Settings.setLastUpdateCheck(context, System.currentTimeMillis())
        if (info != null && Settings.autoDownload(context)) {
            download(context, info)
        }
    }

    suspend fun download(context: Context, info: UpdateInfo): File? = withContext(Dispatchers.IO) {
        _state.value = UpdateState(
            stage = UpdateStage.DOWNLOADING,
            info = info,
            progress = 0
        )
        val directory = File(context.filesDir, "updates").apply { mkdirs() }
        val target = File(directory, "arena-pilot-${info.version}.apk")
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(info.downloadUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "ArenaPilot/${currentVersion()}")
            }
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                error("HTTP ${connection.responseCode}")
            }
            val total = connection.contentLengthLong
            connection.inputStream.use { input ->
                FileOutputStream(target).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var written = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        written += read
                        if (total > 0) {
                            val percent = ((written * 100) / total).toInt().coerceIn(0, 100)
                            if (percent != _state.value.progress) {
                                _state.value = _state.value.copy(progress = percent)
                            }
                        }
                    }
                }
            }
            if (!looksLikeApk(target)) {
                target.delete()
                error(T.s("Pobrany plik nie jest poprawnym APK", "Downloaded file is not a valid APK"))
            }
            _state.value = UpdateState(
                stage = UpdateStage.READY,
                info = info,
                progress = 100,
                message = target.absolutePath
            )
            target
        } catch (e: Exception) {
            target.delete()
            _state.value = UpdateState(
                stage = UpdateStage.ERROR,
                info = info,
                message = e.message ?: e.javaClass.simpleName
            )
            null
        } finally {
            connection?.disconnect()
        }
    }

    private fun looksLikeApk(file: File): Boolean = try {
        ZipFile(file).use { zip ->
            zip.getEntry("AndroidManifest.xml") != null && zip.getEntry("classes.dex") != null
        }
    } catch (e: Exception) {
        false
    }

    fun readyFile(context: Context): File? {
        val directory = File(context.filesDir, "updates")
        return directory.listFiles { f -> f.name.endsWith(".apk") && looksLikeApk(f) }
            ?.maxByOrNull { it.lastModified() }
    }

    fun clearDownloads(context: Context) {
        File(context.filesDir, "updates").listFiles()?.forEach { it.delete() }
    }

    fun install(context: Context, file: File? = readyFile(context)) {
        if (file == null || !file.exists()) {
            _state.value = _state.value.copy(
                stage = UpdateStage.ERROR,
                message = T.s("Brak pobranego pliku APK", "No downloaded APK found")
            )
            return
        }
        try {
            val uri: Uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            _state.value = _state.value.copy(
                stage = UpdateStage.ERROR,
                message = e.message ?: e.javaClass.simpleName
            )
        }
    }

    /** True when the user granted "install unknown apps" for this app. */
    fun canInstallUpdates(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            @Suppress("DEPRECATION")
            android.provider.Settings.Secure.getInt(
                context.contentResolver,
                android.provider.Settings.Secure.INSTALL_NON_MARKET_APPS, 0
            ) == 1
        }

    fun openInstallPermissionSettings(context: Context) {
        val intent = Intent(
            android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }
}
