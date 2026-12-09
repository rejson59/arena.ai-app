package pl.arenapilot.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

enum class EventType { PLAN, TOOL, BASH, SEARCH, FILE, IMAGE, QUESTION, RESULT, ERROR, NOTE, STATUS }

enum class SessionStatus { RUNNING, WAITING_FOR_YOU, STALLED, DONE, FAILED, IDLE }

data class AgentEvent(
    val id: String = UUID.randomUUID().toString(),
    val sessionId: String,
    val at: Long = System.currentTimeMillis(),
    val type: EventType = EventType.STATUS,
    val title: String,
    val detail: String = "",
    val cost: Double = 0.0
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("sessionId", sessionId)
        put("at", at)
        put("type", type.name)
        put("title", title)
        put("detail", detail)
        put("cost", cost)
    }

    companion object {
        fun fromJson(o: JSONObject) = AgentEvent(
            id = o.optString("id", UUID.randomUUID().toString()),
            sessionId = o.optString("sessionId", "unknown"),
            at = o.optLong("at", System.currentTimeMillis()),
            type = runCatching { EventType.valueOf(o.optString("type", "STATUS")) }
                .getOrDefault(EventType.STATUS),
            title = o.optString("title", ""),
            detail = o.optString("detail", ""),
            cost = o.optDouble("cost", 0.0)
        )
    }
}

data class AgentSession(
    val id: String,
    val title: String,
    val status: SessionStatus = SessionStatus.RUNNING,
    val startedAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val step: Int = 0,
    val totalSteps: Int = 0,
    val cost: Double = 0.0,
    val source: String = "webview",
    val url: String = "",
    val unread: Boolean = false,
    val review: Boolean = false
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("status", status.name)
        put("startedAt", startedAt)
        put("updatedAt", updatedAt)
        put("step", step)
        put("totalSteps", totalSteps)
        put("cost", cost)
        put("source", source)
        put("url", url)
        put("unread", unread)
        put("review", review)
    }

    companion object {
        fun fromJson(o: JSONObject) = AgentSession(
            id = o.optString("id", UUID.randomUUID().toString()),
            title = o.optString("title", "Sesja agenta"),
            status = runCatching { SessionStatus.valueOf(o.optString("status", "RUNNING")) }
                .getOrDefault(SessionStatus.RUNNING),
            startedAt = o.optLong("startedAt", System.currentTimeMillis()),
            updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
            step = o.optInt("step", 0),
            totalSteps = o.optInt("totalSteps", 0),
            cost = o.optDouble("cost", 0.0),
            source = o.optString("source", "webview"),
            url = o.optString("url", ""),
            unread = o.optBoolean("unread", false),
            review = o.optBoolean("review", false)
        )
    }
}

data class Diagnostics(
    val observerVersion: Int = 0,
    val lastEventAt: Long = 0,
    val lastHeartbeat: Long = 0,
    val duplicates: Int = 0,
    val eventsIngested: Int = 0,
    val lastMessage: String = ""
)

/** Lightweight in-app i18n: Compose observes [lang], so switching is instant. */
object T {
    var lang: String by mutableStateOf("pl")
    fun s(pl: String, en: String): String = if (lang == "en") en else pl
}

object Settings {
    private const val PREFS = "arena_pilot"
    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isDemo(c: Context) = prefs(c).getBoolean("demo", true)
    fun setDemo(c: Context, v: Boolean) = prefs(c).edit().putBoolean("demo", v).apply()

    fun isMonitoring(c: Context) = prefs(c).getBoolean("monitoring", false)
    fun setMonitoring(c: Context, v: Boolean) = prefs(c).edit().putBoolean("monitoring", v).apply()

    fun alertsEnabled(c: Context) = prefs(c).getBoolean("alerts", true)
    fun setAlerts(c: Context, v: Boolean) = prefs(c).edit().putBoolean("alerts", v).apply()

    fun ecoMode(c: Context) = prefs(c).getBoolean("eco", false)
    fun setEco(c: Context, v: Boolean) = prefs(c).edit().putBoolean("eco", v).apply()

    fun language(c: Context) = prefs(c).getString("lang", "pl") ?: "pl"
    fun setLanguage(c: Context, v: String) {
        prefs(c).edit().putString("lang", v).apply()
        T.lang = v
    }

    fun budget(c: Context) = prefs(c).getFloat("budget", 5f).toDouble()
    fun setBudget(c: Context, v: Double) = prefs(c).edit().putFloat("budget", v.toFloat()).apply()

    fun muteUntil(c: Context) = prefs(c).getLong("mute_until", 0L)
    fun isMuted(c: Context) = System.currentTimeMillis() < muteUntil(c)
    fun muteFor(c: Context, minutes: Int) =
        prefs(c).edit().putLong("mute_until", System.currentTimeMillis() + minutes * 60_000L).apply()
    fun unmute(c: Context) = prefs(c).edit().putLong("mute_until", 0L).apply()

    fun autoUpdate(c: Context) = prefs(c).getBoolean("auto_update", true)
    fun setAutoUpdate(c: Context, v: Boolean) = prefs(c).edit().putBoolean("auto_update", v).apply()

    fun autoDownload(c: Context) = prefs(c).getBoolean("auto_download", true)
    fun setAutoDownload(c: Context, v: Boolean) = prefs(c).edit().putBoolean("auto_download", v).apply()

    fun wifiOnlyUpdates(c: Context) = prefs(c).getBoolean("wifi_only_updates", true)
    fun setWifiOnlyUpdates(c: Context, v: Boolean) {
        prefs(c).edit().putBoolean("wifi_only_updates", v).apply()
        ArenaPilotApp.scheduleUpdateChecks(c)
    }

    fun lastUpdateCheck(c: Context) = prefs(c).getLong("last_update_check", 0L)
    fun setLastUpdateCheck(c: Context, v: Long) =
        prefs(c).edit().putLong("last_update_check", v).apply()

    fun telemetryEnabled(c: Context) = prefs(c).getBoolean("telemetry_enabled", false)
    fun setTelemetryEnabled(c: Context, v: Boolean) =
        prefs(c).edit().putBoolean("telemetry_enabled", v).apply()

    fun telemetryEndpoint(c: Context) = prefs(c).getString("telemetry_endpoint", "") ?: ""
    fun setTelemetryEndpoint(c: Context, v: String) =
        prefs(c).edit().putString("telemetry_endpoint", v.trim()).apply()

    fun telemetryKey(c: Context) = prefs(c).getString("telemetry_key", "") ?: ""
    fun setTelemetryKey(c: Context, v: String) =
        prefs(c).edit().putString("telemetry_key", v.trim()).apply()

    fun themeDark(c: Context) = prefs(c).getBoolean("theme_dark", false)
    fun setThemeDark(c: Context, v: Boolean) = prefs(c).edit().putBoolean("theme_dark", v).apply()
}

private val SECRET_PATTERNS = listOf(
    Regex("(?i)\\b(?:sk|pk|api)[-_][a-z0-9]{16,}\\b"),
    Regex("(?i)\\bbearer\\s+[a-z0-9._-]{12,}\\b"),
    Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}"),
    Regex("\\b[0-9a-fA-F]{32,}\\b")
)

/** Never persist raw secrets, tokens or e-mail addresses. */
fun redact(text: String): String {
    var out = text
    for (pattern in SECRET_PATTERNS) out = out.replace(pattern, "[REDACTED]")
    return out
}

class EventStore(private val context: Context) {
    private val file = File(context.filesDir, "events.json")
    private val lock = Any()

    fun context(): Context = context.applicationContext

    fun load(): Pair<List<AgentSession>, List<AgentEvent>> = synchronized(lock) {
        if (!file.exists()) return emptyList<AgentSession>() to emptyList<AgentEvent>()
        return try {
            val root = JSONObject(file.readText())
            val sessions = root.optJSONArray("sessions") ?: JSONArray()
            val events = root.optJSONArray("events") ?: JSONArray()
            val s = (0 until sessions.length()).map { AgentSession.fromJson(sessions.getJSONObject(it)) }
            val e = (0 until events.length()).map { AgentEvent.fromJson(events.getJSONObject(it)) }
            s to e
        } catch (e: Exception) {
            emptyList<AgentSession>() to emptyList<AgentEvent>()
        }
    }

    fun save(sessions: List<AgentSession>, events: List<AgentEvent>) = synchronized(lock) {
        try {
            val root = JSONObject()
            root.put("version", 1)
            root.put("savedAt", System.currentTimeMillis())
            root.put("sessions", JSONArray().also { arr -> sessions.forEach { arr.put(it.toJson()) } })
            root.put("events", JSONArray().also { arr -> events.forEach { arr.put(it.toJson()) } })
            file.writeText(root.toString())
        } catch (e: Exception) {
            // Storage failure must never break monitoring.
        }
    }

    fun export(): String = synchronized(lock) {
        if (file.exists()) file.readText() else "{}"
    }

    fun clear() = synchronized(lock) { file.delete() }
}

private data class DemoStep(
    val session: String,
    val sessionTitle: String,
    val type: String,
    val title: String,
    val detail: String
)

object AppRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var store: EventStore? = null
    private var demoJob: Job? = null
    private val seen = HashSet<String>()

    private val _sessions = MutableStateFlow<List<AgentSession>>(emptyList())
    val sessions: StateFlow<List<AgentSession>> = _sessions.asStateFlow()

    private val _events = MutableStateFlow<List<AgentEvent>>(emptyList())
    val events: StateFlow<List<AgentEvent>> = _events.asStateFlow()

    private val _diagnostics = MutableStateFlow(Diagnostics())
    val diagnostics: StateFlow<Diagnostics> = _diagnostics.asStateFlow()

    private val _pendingReply = MutableStateFlow<String?>(null)
    val pendingReply: StateFlow<String?> = _pendingReply.asStateFlow()

    private val _openRequest = MutableStateFlow<String?>(null)
    val openRequest: StateFlow<String?> = _openRequest.asStateFlow()

    @Synchronized
    fun init(context: Context) {
        if (store != null) return
        val app = context.applicationContext
        store = EventStore(app)
        T.lang = Settings.language(app)
        val (s, e) = store!!.load()
        if (s.isNotEmpty()) {
            _sessions.value = s
            _events.value = e
        }
    }

    fun heartbeat() {
        _diagnostics.value = _diagnostics.value.copy(lastHeartbeat = System.currentTimeMillis())
    }

    fun log(message: String) {
        _diagnostics.value = _diagnostics.value.copy(lastMessage = redact(message).take(200))
        runCatching {
            store?.let { Telemetry.record(it.context(), "APP", "INFO", message) }
        }
    }

    fun ingest(json: String) {
        val raw = runCatching { JSONObject(json) }.getOrNull() ?: return
        val hash = raw.optString("hash").ifBlank {
            raw.optString("type") + raw.optString("title") + raw.optString("detail").take(120)
        }
        synchronized(seen) {
            if (seen.contains(hash)) {
                _diagnostics.value = _diagnostics.value.copy(
                    duplicates = _diagnostics.value.duplicates + 1
                )
                return
            }
            seen.add(hash)
            if (seen.size > 800) seen.clear()
        }

        val type = runCatching { EventType.valueOf(raw.optString("type", "STATUS").uppercase()) }
            .getOrDefault(EventType.STATUS)
        val event = AgentEvent(
            sessionId = raw.optString("sessionId", "webview-session").ifBlank { "webview-session" },
            at = raw.optLong("ts", System.currentTimeMillis()),
            type = type,
            title = redact(raw.optString("title", "Zdarzenie").take(200)),
            detail = redact(raw.optString("detail", "").take(800)),
            cost = raw.optDouble("cost", 0.0)
        )
        addEvent(event)
        updateSession(event, raw)
        _diagnostics.value = _diagnostics.value.copy(
            observerVersion = raw.optInt("version", _diagnostics.value.observerVersion),
            lastEventAt = event.at,
            eventsIngested = _diagnostics.value.eventsIngested + 1,
            lastMessage = event.title
        )
        persist()
    }

    private fun addEvent(event: AgentEvent) {
        _events.value = (_events.value + event).takeLast(500)
    }

    private fun updateSession(event: AgentEvent, raw: JSONObject) {
        val list = _sessions.value.toMutableList()
        val index = list.indexOfFirst { it.id == event.sessionId }
        val status = when (event.type) {
            EventType.QUESTION -> SessionStatus.WAITING_FOR_YOU
            EventType.ERROR -> SessionStatus.FAILED
            EventType.RESULT ->
                if (event.title.contains("complete", ignoreCase = true)) SessionStatus.DONE
                else SessionStatus.RUNNING
            EventType.STATUS -> if (index < 0) SessionStatus.RUNNING else list[index].status
            else -> SessionStatus.RUNNING
        }
        val current = if (index >= 0) list[index] else AgentSession(
            id = event.sessionId,
            title = raw.optString("sessionTitle", "").ifBlank { T.s("Sesja agenta", "Agent session") },
            status = SessionStatus.RUNNING,
            startedAt = event.at,
            updatedAt = event.at,
            source = raw.optString("source", "webview").ifBlank { "webview" },
            url = raw.optString("url", "")
        )
        val updated = current.copy(
            status = status,
            updatedAt = event.at,
            step = current.step + 1,
            totalSteps = maxOf(current.totalSteps, current.step + 2),
            cost = current.cost + event.cost,
            unread = true
        )
        if (index >= 0) list[index] = updated else list.add(0, updated)
        _sessions.value = list.sortedByDescending { it.updatedAt }
    }

    private fun touchSession(sessionId: String, at: Long) {
        _sessions.value = _sessions.value.map {
            if (it.id == sessionId) it.copy(updatedAt = at) else it
        }
    }

    fun addNote(sessionId: String, text: String) {
        if (text.isBlank()) return
        val event = AgentEvent(
            sessionId = sessionId,
            type = EventType.NOTE,
            title = T.s("Notatka", "Note"),
            detail = redact(text.trim())
        )
        addEvent(event)
        touchSession(sessionId, event.at)
        persist()
    }

    fun markForReview(sessionId: String) {
        _sessions.value = _sessions.value.map { if (it.id == sessionId) it.copy(review = true) else it }
        addNote(sessionId, T.s("Oznaczono do przejrzenia", "Marked for review"))
    }

    fun markRead(sessionId: String) {
        _sessions.value = _sessions.value.map { if (it.id == sessionId) it.copy(unread = false) else it }
    }

    fun markStaleSessions(): Int {
        val now = System.currentTimeMillis()
        var changed = 0
        val updated = _sessions.value.map { session ->
            if ((session.status == SessionStatus.RUNNING ||
                    session.status == SessionStatus.WAITING_FOR_YOU) &&
                now - session.updatedAt > 180_000
            ) {
                changed++
                session.copy(status = SessionStatus.STALLED)
            } else session
        }
        if (changed > 0) {
            _sessions.value = updated
            persist()
        }
        return changed
    }

    fun queueReply(text: String, sessionId: String?) {
        _pendingReply.value = text
        addNote(sessionId ?: (_sessions.value.firstOrNull()?.id ?: "webview-session"),
            T.s("Odpowiedź: ", "Reply: ") + text)
    }

    fun consumeReply(result: String?) {
        _pendingReply.value = null
        log(T.s("Wynik wstrzyknięcia odpowiedzi: ", "Reply injection result: ") + (result ?: "n/a"))
    }

    fun requestOpenSession(sessionId: String) { _openRequest.value = sessionId }
    fun consumeOpenRequest() { _openRequest.value = null }

    fun eventsFor(sessionId: String) = _events.value.filter { it.sessionId == sessionId }

    fun startDemo(context: Context) {
        Settings.setDemo(context, true)
        if (demoJob?.isActive == true) return
        _sessions.value = emptyList()
        _events.value = emptyList()
        seen.clear()

        val script = listOf(
            DemoStep("demo-web", "Landing dla kawiarni", "PLAN", "Plan zadania", "7 kroków: struktura, style, treści, obrazy, testy"),
            DemoStep("demo-research", "Deep research: rynek PL", "SEARCH", "Searching the web", "Szukam raportów branżowych za 2026"),
            DemoStep("demo-web", "Landing dla kawiarni", "FILE", "Zapis pliku", "index.html · hero section"),
            DemoStep("demo-web", "Landing dla kawiarni", "IMAGE", "Generowanie obrazu", "Zdjęcie wnętrza kawiarni · 1024x1024"),
            DemoStep("demo-web", "Landing dla kawiarni", "BASH", "Running bash", "npm run build"),
            DemoStep("demo-research", "Deep research: rynek PL", "TOOL", "Reading a web page", "Raport branżowy, strona 4"),
            DemoStep("demo-research", "Deep research: rynek PL", "QUESTION", "Agent czeka na odpowiedź", "Czy zawęzić analizę do woj. śląskiego?"),
            DemoStep("demo-web", "Landing dla kawiarni", "RESULT", "Session complete", "3 pliki · podgląd gotowy"),
            DemoStep("demo-web", "Landing dla kawiarni", "PLAN", "Plan zadania", "Nowa iteracja po feedbacku"),
            DemoStep("demo-research", "Deep research: rynek PL", "RESULT", "Zmiany w kodzie", "Raport zapisany w workspace")
        )

        demoJob = scope.launch {
            var i = 0
            while (isActive) {
                val step = script[i % script.size]
                val payload = JSONObject()
                    .put("type", step.type)
                    .put("title", step.title)
                    .put("detail", step.detail)
                    .put("sessionId", step.session)
                    .put("sessionTitle", step.sessionTitle)
                    .put("source", "demo")
                    .put("hash", "demo-$i")
                    .put("cost", 0.04)
                    .put("ts", System.currentTimeMillis())
                ingest(payload.toString())
                i++
                delay(4_500)
            }
        }
    }

    fun stopDemo(context: Context) {
        demoJob?.cancel()
        demoJob = null
        Settings.setDemo(context, false)
    }

    fun exportData(): String = store?.export() ?: "{}"

    fun wipe(context: Context) {
        demoJob?.cancel()
        demoJob = null
        _sessions.value = emptyList()
        _events.value = emptyList()
        _pendingReply.value = null
        seen.clear()
        store?.clear()
        Settings.setDemo(context, false)
    }

    private fun persist() {
        val snapshotSessions = _sessions.value
        val snapshotEvents = _events.value
        scope.launch(Dispatchers.IO) { store?.save(snapshotSessions, snapshotEvents) }
    }
}
