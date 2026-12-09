package pl.arenapilot.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings as AndroidSettings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Accent = Color(0xFF7C9CFF)
private val Muted = Color(0xFF9AA6C8)
private val CardBg = Color(0xFF171C2E)
private val Track = Color(0xFF2A3350)

@Composable
fun ArenaPilotTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent,
            secondary = Color(0xFF63D8C0),
            background = Color(0xFF0E1220),
            surface = CardBg,
            onPrimary = Color.White,
            onBackground = Color(0xFFE8ECFF),
            onSurface = Color(0xFFE8ECFF)
        ),
        content = content
    )
}

private enum class Screen { HOME, CHAT, BROWSER, SETTINGS }

@Composable
fun AppRoot() {
    val context = LocalContext.current
    val sessions by AppRepository.sessions.collectAsState()
    val events by AppRepository.events.collectAsState()
    val diagnostics by AppRepository.diagnostics.collectAsState()
    val openRequest by AppRepository.openRequest.collectAsState()

    var screen by remember { mutableStateOf(Screen.HOME) }
    var sessionId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(openRequest) {
        val id = openRequest
        if (id != null) {
            sessionId = id
            screen = Screen.CHAT
            AppRepository.markRead(id)
            AppRepository.consumeOpenRequest()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(containerColor = CardBg) {
                val entries = listOf(
                    Screen.HOME to T.s("Start", "Home"),
                    Screen.CHAT to T.s("Czat", "Chat"),
                    Screen.BROWSER to T.s("Arena", "Arena"),
                    Screen.SETTINGS to T.s("Ustawienia", "Settings")
                )
                entries.forEach { (target, label) ->
                    NavigationBarItem(
                        selected = screen == target,
                        onClick = { screen = target },
                        icon = {
                            Text(
                                when (target) {
                                    Screen.HOME -> "◉"
                                    Screen.CHAT -> "▤"
                                    Screen.BROWSER -> "◎"
                                    Screen.SETTINGS -> "⚙"
                                },
                                fontSize = 18.sp,
                                color = if (screen == target) Accent else Muted
                            )
                        },
                        label = { Text(label, fontSize = 10.sp, maxLines = 1) },
                        alwaysShowLabel = true
                    )
                }
            }
        }
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (screen) {
                Screen.HOME -> HomeScreen(
                    sessions = sessions,
                    onOpen = { id ->
                        sessionId = id
                        AppRepository.markRead(id)
                        screen = Screen.CHAT
                    }
                )
                Screen.CHAT -> ChatScreen(
                    sessions = sessions,
                    events = events,
                    sessionId = sessionId,
                    onSelect = { sessionId = it }
                )
                Screen.BROWSER -> BrowserScreen()
                Screen.SETTINGS -> SettingsScreen(diagnostics = diagnostics)
            }
        }
    }
}

@Composable
private fun Header(title: String, subtitle: String) {
    Column(Modifier.padding(bottom = 4.dp)) {
        Text(title, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE8ECFF))
        Spacer(Modifier.height(4.dp))
        Text(subtitle, fontSize = 12.sp, color = Muted)
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = Muted,
        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
    )
}

@Composable
private fun HomeScreen(sessions: List<AgentSession>, onOpen: (String) -> Unit) {
    val context = LocalContext.current
    val active = sessions.count {
        it.status == SessionStatus.RUNNING || it.status == SessionStatus.WAITING_FOR_YOU ||
            it.status == SessionStatus.STALLED
    }
    val done = sessions.count { it.status == SessionStatus.DONE }
    val cost = sessions.sumOf { it.cost }
    var demo by remember { mutableStateOf(Settings.isDemo(context)) }
    var monitoring by remember { mutableStateOf(Settings.isMonitoring(context)) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Header(
                T.s("Mission Control", "Mission Control"),
                T.s("Status Twoich agentów w jednym miejscu", "All your agents in one place")
            )
        }
        item { KpiRow(active, done, cost, sessions.size) }
        item {
            Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        T.s("Sterowanie", "Controls"),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            modifier = Modifier.weight(1f),
                            onClick = {
                                if (demo) AppRepository.stopDemo(context)
                                else AppRepository.startDemo(context)
                                demo = !demo
                            }
                        ) {
                            Text(
                                if (demo) T.s("Zatrzymaj demo", "Stop demo")
                                else T.s("Włącz demo", "Start demo"),
                                fontSize = 12.sp
                            )
                        }
                        Button(
                            modifier = Modifier.weight(1f),
                            onClick = {
                                val intent = Intent(context, MonitorService::class.java)
                                if (monitoring) context.stopService(intent)
                                else ContextCompat.startForegroundService(context, intent)
                                monitoring = !monitoring
                            }
                        ) {
                            Text(
                                if (monitoring) T.s("Wyłącz powiadomienia", "Stop live alerts")
                                else T.s("Włącz powiadomienia", "Start live alerts"),
                                fontSize = 12.sp
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        T.s(
                            "Powiadomienia działają w tle tak długo, jak działa aplikacja. W ustawieniach wyłącz optymalizację baterii.",
                            "Notifications keep working while the app process runs. Disable battery optimisation in settings."
                        ),
                        fontSize = 11.sp,
                        color = Muted
                    )
                }
            }
        }
        item {
            SectionTitle(T.s("Sesje", "Sessions") + " (${sessions.size})")
        }
        if (sessions.isEmpty()) {
            item {
                Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp)) {
                        Text(T.s("Brak sesji", "No sessions yet"), fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            T.s(
                                "Włącz demo albo otwórz zakładkę Arena, aby rozpocząć monitorowanie.",
                                "Start the demo feed or open the Arena tab to begin monitoring."
                            ),
                            fontSize = 12.sp,
                            color = Muted
                        )
                    }
                }
            }
        }
        items(sessions, key = { it.id }) { session ->
            SessionCard(session = session, onClick = { onOpen(session.id) })
        }
    }
}

@Composable
private fun KpiRow(active: Int, done: Int, cost: Double, total: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        KpiCard(T.s("Aktywne", "Active"), active.toString(), Modifier.weight(1f))
        KpiCard(T.s("Gotowe", "Done"), done.toString(), Modifier.weight(1f))
        KpiCard(T.s("Sesje", "Total"), total.toString(), Modifier.weight(1f))
        KpiCard(T.s("Szac. koszt", "Est. cost"), money(cost), Modifier.weight(1f))
    }
}

@Composable
private fun KpiCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(shape = RoundedCornerShape(14.dp), modifier = modifier) {
        Column(Modifier.padding(10.dp)) {
            Text(label, fontSize = 10.sp, color = Muted, maxLines = 1)
            Spacer(Modifier.height(4.dp))
            Text(value, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Accent)
        }
    }
}

@Composable
private fun SessionCard(session: AgentSession, onClick: () -> Unit) {
    Card(
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().clickable { onClick() }
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(10.dp).background(statusColor(session.status), CircleShape)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    session.title,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (session.unread) {
                    Text("●", fontSize = 10.sp, color = Accent)
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "${statusLabel(session.status)} · ${T.s("krok", "step")} ${session.step}/${maxOf(session.totalSteps, session.step + 1)} · ${durationLabel(session.startedAt)} · ${money(session.cost)}",
                fontSize = 11.sp,
                color = Muted
            )
            Spacer(Modifier.height(10.dp))
            val fraction = if (session.totalSteps <= 0) 0.15f
            else (session.step.toFloat() / session.totalSteps.toFloat()).coerceIn(0.05f, 1f)
            Box(
                Modifier.fillMaxWidth().height(4.dp)
                    .clip(RoundedCornerShape(2.dp)).background(Track)
            ) {
                Box(
                    Modifier.fillMaxWidth(fraction).height(4.dp)
                        .clip(RoundedCornerShape(2.dp)).background(statusColor(session.status))
                )
            }
            if (session.review) {
                Spacer(Modifier.height(6.dp))
                Text(T.s("Oznaczono do przejrzenia", "Marked for review"), fontSize = 10.sp, color = Color(0xFFFFC46B))
            }
        }
    }
}

@Composable
private fun ChatScreen(
    sessions: List<AgentSession>,
    events: List<AgentEvent>,
    sessionId: String?,
    onSelect: (String) -> Unit
) {
    var note by remember { mutableStateOf("") }
    val selected = sessionId ?: sessions.firstOrNull()?.id
    val visible = events.filter { it.sessionId == selected }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Header(
            T.s("Czat z agentem", "Agent chat"),
            T.s("Każdy krok, narzędzie i plik jako wiadomość", "Every step, tool and file as a message")
        )
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            sessions.forEach { session ->
                Button(onClick = { onSelect(session.id) }) {
                    Text(
                        session.title.take(22),
                        fontSize = 11.sp,
                        color = if (session.id == selected) Color.White else Muted
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        if (visible.isEmpty()) {
            Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp)) {
                    Text(T.s("Jeszcze brak zdarzeń", "No events yet"), fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        T.s("Włącz demo lub otwórz zakładkę Arena.", "Start the demo or open the Arena tab."),
                        fontSize = 12.sp,
                        color = Muted
                    )
                }
            }
        }
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(visible, key = { it.id }) { event -> EventBubble(event) }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text(T.s("Twoja notatka…", "Your note…"), fontSize = 12.sp) },
                singleLine = true
            )
            Spacer(Modifier.width(8.dp))
            Button(onClick = {
                if (selected != null && note.isNotBlank()) {
                    AppRepository.addNote(selected, note)
                    note = ""
                }
            }) { Text(T.s("Dodaj", "Add"), fontSize = 12.sp) }
        }
    }
}

@Composable
private fun EventBubble(event: AgentEvent) {
    val mine = event.type == EventType.NOTE
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start
    ) {
        Card(
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(0.88f)
        ) {
            Column(Modifier.padding(12.dp)) {
                Text(
                    "${iconFor(event.type)}  ${event.title}",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = if (event.type == EventType.ERROR) Color(0xFFFF8A8A) else Color(0xFFE8ECFF)
                )
                if (event.detail.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(event.detail, fontSize = 12.sp, color = Muted)
                }
                Spacer(Modifier.height(6.dp))
                Text(formatTime(event.at), fontSize = 10.sp, color = Muted)
            }
        }
    }
}

@Composable
private fun BrowserScreen() {
    var address by remember { mutableStateOf(ARENA_URL) }
    var loaded by remember { mutableStateOf(ARENA_URL) }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Header(
            T.s("Arena w aplikacji", "Arena in-app"),
            T.s("Obserwator działa wyłącznie na Twojej sesji", "Observer runs only on your own session")
        )
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp)
            )
            Spacer(Modifier.width(8.dp))
            Button(onClick = { loaded = address.trim().ifBlank { ARENA_URL } }) {
                Text(T.s("Idź", "Go"), fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(8.dp))
        Card(shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
            Text(
                T.s(
                    "Integracja nieoficjalna: logowanie w WebView może wymagać dodatkowych zgód. Tryb demo działa zawsze. Dane nie opuszczają urządzenia.",
                    "Unofficial integration: WebView login may require extra consent. Demo mode always works. No data leaves this device."
                ),
                fontSize = 11.sp,
                color = Muted,
                modifier = Modifier.padding(12.dp)
            )
        }
        Spacer(Modifier.height(10.dp))
        Box(
            Modifier.weight(1f).fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(CardBg)
        ) {
            androidx.compose.runtime.key(loaded) {
                ArenaBrowser(url = loaded)
            }
        }
    }
}

@Composable
private fun SettingsScreen(diagnostics: Diagnostics) {
    val context = LocalContext.current
    var alerts by remember { mutableStateOf(Settings.alertsEnabled(context)) }
    var eco by remember { mutableStateOf(Settings.ecoMode(context)) }
    var language by remember { mutableStateOf(Settings.language(context)) }
    var budget by remember { mutableStateOf("%.2f".format(Settings.budget(context))) }
    var demo by remember { mutableStateOf(Settings.isDemo(context)) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Header(
                T.s("Ustawienia", "Settings"),
                T.s("Prywatność, powiadomienia i diagnostyka", "Privacy, notifications and diagnostics")
            )
        }
        item { SectionTitle(T.s("Ogólne", "General")) }
        item {
            SettingsToggle(
                T.s("Tryb demo", "Demo feed"),
                T.s("Realistyczne zdarzenia bez logowania", "Realistic events without signing in"),
                demo
            ) {
                demo = it
                if (it) AppRepository.startDemo(context) else AppRepository.stopDemo(context)
            }
        }
        item {
            SettingsToggle(
                T.s("Alerty priorytetowe", "Priority alerts"),
                T.s("Pytania, błędy i zastoje agentów", "Questions, errors and stalls"),
                alerts
            ) { alerts = it; Settings.setAlerts(context, it) }
        }
        item {
            SettingsToggle(
                T.s("Tryb oszczędzania baterii", "Battery saver"),
                T.s("Rzadsze odświeżanie w tle", "Less frequent background refresh"),
                eco
            ) { eco = it; Settings.setEco(context, it) }
        }
        item {
            Card(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                Row(
                    Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(T.s("Język / Language", "Language"), modifier = Modifier.weight(1f), fontSize = 13.sp)
                    Button(onClick = {
                        language = if (language == "pl") "en" else "pl"
                        Settings.setLanguage(context, language)
                    }) { Text(if (language == "pl") "PL" else "EN", fontSize = 12.sp) }
                }
            }
        }
        item {
            Card(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                Row(
                    Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(T.s("Budżet dzienny ($)", "Daily budget ($)"), modifier = Modifier.weight(1f), fontSize = 13.sp)
                    OutlinedTextField(
                        value = budget,
                        onValueChange = {
                            budget = it
                            it.toDoubleOrNull()?.let { value -> Settings.setBudget(context, value) }
                        },
                        modifier = Modifier.width(90.dp),
                        singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp)
                    )
                }
            }
        }
        item { SectionTitle(T.s("Niezawodność", "Reliability")) }
        item {
            Card(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Text(
                        T.s("Wyłącz optymalizację baterii", "Disable battery optimisation"),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        T.s(
                            "Dzięki temu stałe powiadomienie nie znika w tle.",
                            "Keeps the ongoing notification alive in the background."
                        ),
                        fontSize = 11.sp,
                        color = Muted
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                            val intent = Intent(
                                AndroidSettings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                Uri.parse("package:${context.packageName}")
                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            runCatching { context.startActivity(intent) }
                        }
                    }) { Text(T.s("Otwórz ustawienia systemowe", "Open system settings"), fontSize = 12.sp) }
                }
            }
        }
        item { SectionTitle(T.s("Diagnostyka", "Diagnostics")) }
        item {
            Card(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    DiagnosticLine(T.s("Wersja obserwatora", "Observer version"), diagnostics.observerVersion.toString())
                    DiagnosticLine(T.s("Zdarzeń", "Events ingested"), diagnostics.eventsIngested.toString())
                    DiagnosticLine(T.s("Duplikaty odrzucone", "Duplicates dropped"), diagnostics.duplicates.toString())
                    DiagnosticLine(T.s("Ostatnie zdarzenie", "Last event"), formatTime(diagnostics.lastEventAt))
                    DiagnosticLine(T.s("Ostatni heartbeat", "Last heartbeat"), formatTime(diagnostics.lastHeartbeat))
                    DiagnosticLine(T.s("Ostatni log", "Last log"), diagnostics.lastMessage.ifBlank { "—" })
                }
            }
        }
        item { SectionTitle(T.s("Dane", "Data")) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(modifier = Modifier.weight(1f), onClick = {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "application/json"
                        putExtra(Intent.EXTRA_TEXT, AppRepository.exportData())
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    runCatching {
                        context.startActivity(
                            Intent.createChooser(send, "Arena Pilot").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }) { Text(T.s("Eksportuj dane", "Export data"), fontSize = 12.sp) }
                Button(modifier = Modifier.weight(1f), onClick = {
                    AppRepository.wipe(context)
                    demo = false
                }) { Text(T.s("Usuń wszystko", "Wipe everything"), fontSize = 12.sp) }
            }
        }
        item {
            Text(
                T.s(
                    "Arena Pilot nie ma konta, serwera ani telemetrii. Wszystkie dane zostają na urządzeniu.",
                    "Arena Pilot has no account, server or telemetry. All data stays on this device."
                ),
                fontSize = 11.sp,
                color = Muted,
                modifier = Modifier.padding(vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun SettingsToggle(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    Card(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(subtitle, fontSize = 11.sp, color = Muted)
            }
            Switch(checked = checked, onCheckedChange = onChange)
        }
    }
}

@Composable
private fun DiagnosticLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, fontSize = 11.sp, color = Muted, modifier = Modifier.weight(1f))
        Text(value, fontSize = 11.sp, color = Accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private fun statusColor(status: SessionStatus): Color = when (status) {
    SessionStatus.RUNNING -> Accent
    SessionStatus.WAITING_FOR_YOU -> Color(0xFFFFC46B)
    SessionStatus.STALLED -> Color(0xFFFF9A62)
    SessionStatus.DONE -> Color(0xFF63D8C0)
    SessionStatus.FAILED -> Color(0xFFFF6B6B)
    SessionStatus.IDLE -> Muted
}

private fun statusLabel(status: SessionStatus): String = when (status) {
    SessionStatus.RUNNING -> T.s("Pracuje", "Running")
    SessionStatus.WAITING_FOR_YOU -> T.s("Czeka na Ciebie", "Needs you")
    SessionStatus.STALLED -> T.s("Brak aktywności", "Stalled")
    SessionStatus.DONE -> T.s("Zakończona", "Done")
    SessionStatus.FAILED -> T.s("Błąd", "Failed")
    SessionStatus.IDLE -> T.s("Bezczynna", "Idle")
}

private fun iconFor(type: EventType): String = when (type) {
    EventType.PLAN -> "◇"
    EventType.TOOL -> "⚙"
    EventType.BASH -> "›_"
    EventType.SEARCH -> "⌕"
    EventType.FILE -> "▤"
    EventType.IMAGE -> "▧"
    EventType.QUESTION -> "?"
    EventType.RESULT -> "✓"
    EventType.ERROR -> "!"
    EventType.NOTE -> "✎"
    EventType.STATUS -> "●"
}

private fun money(value: Double): String =
    "${'$'}" + String.format(Locale.US, "%.2f", value)

private fun durationLabel(startedAt: Long): String {
    val seconds = ((System.currentTimeMillis() - startedAt) / 1000).coerceAtLeast(0)
    return "%02d:%02d".format(seconds / 60, seconds % 60)
}

private fun formatTime(timestamp: Long): String =
    if (timestamp <= 0) "—"
    else SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(timestamp))
