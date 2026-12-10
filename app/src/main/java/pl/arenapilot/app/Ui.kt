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
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/*
 * Visual language follows Arena's 2026 rebrand: weathered notebook paper,
 * worn-leather darks, thin vertical measurement lines (the "pillar"),
 * an academic serif for headlines, monospace for technical numbers, and the
 * five brand colours used as semantic status accents.
 */
object Brand {
    var dark: Boolean by mutableStateOf(false)

    val yellow = Color(0xFFF0B400)
    val red = Color(0xFFF0503C)
    val blue = Color(0xFF288CF0)
    val green = Color(0xFF3CB43C)
    val teal = Color(0xFF28B4B4)

    private val paper = Color(0xFFF5F0DC)
    private val paperSurface = Color(0xFFFBF7E9)
    private val leather = Color(0xFF262622)
    private val leatherSurface = Color(0xFF33322A)

    val bg: Color get() = if (dark) leather else paper
    val surface: Color get() = if (dark) leatherSurface else paperSurface
    val ink: Color get() = if (dark) Color(0xFFF3ECD8) else Color(0xFF262622)
    val muted: Color get() = if (dark) Color(0xFFA79E86) else Color(0xFF6B6152)
    val track: Color get() = if (dark) Color(0xFF454238) else Color(0xFFE0D8BE)
    val line: Color get() = if (dark) Color(0xFF57523F) else Color(0xFFCFC5A6)
}

private val Serif = FontFamily.Serif
private val Mono = FontFamily.Monospace

@Composable
fun ArenaPilotTheme(content: @Composable () -> Unit) {
    val scheme = if (Brand.dark) {
        darkColorScheme(
            primary = Brand.blue,
            secondary = Brand.teal,
            background = Brand.bg,
            surface = Brand.surface,
            onPrimary = Color.White,
            onBackground = Brand.ink,
            onSurface = Brand.ink
        )
    } else {
        lightColorScheme(
            primary = Brand.blue,
            secondary = Brand.teal,
            background = Brand.bg,
            surface = Brand.surface,
            onPrimary = Color.White,
            onBackground = Brand.ink,
            onSurface = Brand.ink
        )
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

private enum class Screen { HOME, CHAT, BROWSER, SETTINGS }

/** Original "pillar" mark used throughout the UI. */
@Composable
private fun PillarMark(modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.width(22.dp).height(2.dp).background(Brand.yellow))
        Spacer(Modifier.height(3.dp))
        Box(Modifier.width(18.dp).height(2.dp).background(Brand.ink))
        Spacer(Modifier.height(2.dp))
        Box(Modifier.width(9.dp).height(20.dp).background(Brand.ink))
        Spacer(Modifier.height(2.dp))
        Box(Modifier.width(24.dp).height(3.dp).background(Brand.ink))
    }
}

@Composable
private fun MeasurementRule() {
    Box(Modifier.fillMaxWidth().height(2.dp)) {
        Box(
            Modifier.fillMaxWidth().height(1.dp)
                .align(Alignment.Center)
                .background(Brand.line)
        )
        Box(Modifier.width(42.dp).height(2.dp).background(Brand.yellow))
    }
}

@Composable
fun AppRoot() {
    val context = LocalContext.current
    val sessions by AppRepository.sessions.collectAsState()
    val events by AppRepository.events.collectAsState()
    val diagnostics by AppRepository.diagnostics.collectAsState()
    val openRequest by AppRepository.openRequest.collectAsState()
    val updateState by Updater.state.collectAsState()

    var screen by remember { mutableStateOf(Screen.HOME) }
    var sessionId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        Brand.dark = Settings.themeDark(context)
        Updater.autoCheck(context)
    }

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
        containerColor = Brand.bg,
        bottomBar = {
            NavigationBar(containerColor = Brand.surface) {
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
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                if (screen == target) {
                                    Box(
                                        Modifier.width(18.dp).height(2.dp)
                                            .background(Brand.yellow)
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    when (target) {
                                        Screen.HOME -> "◉"
                                        Screen.CHAT -> "▤"
                                        Screen.BROWSER -> "◎"
                                        Screen.SETTINGS -> "⚙"
                                    },
                                    fontSize = 16.sp,
                                    color = if (screen == target) Brand.blue else Brand.muted
                                )
                            }
                        },
                        label = {
                            Text(
                                label,
                                fontSize = 10.sp,
                                fontFamily = Mono,
                                maxLines = 1,
                                color = if (screen == target) Brand.ink else Brand.muted
                            )
                        },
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
                    updateState = updateState,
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
private fun Header(kicker: String, title: String, subtitle: String) {
    Row(verticalAlignment = Alignment.Top) {
        PillarMark(Modifier.padding(top = 8.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                kicker.uppercase(),
                fontFamily = Mono,
                fontSize = 10.sp,
                color = Brand.muted
            )
            Spacer(Modifier.height(6.dp))
            Text(
                title,
                fontFamily = Serif,
                fontStyle = FontStyle.Italic,
                fontWeight = FontWeight.Bold,
                fontSize = 27.sp,
                color = Brand.ink
            )
            Spacer(Modifier.height(4.dp))
            Text(subtitle, fontSize = 12.sp, color = Brand.muted)
        }
    }
    Spacer(Modifier.height(14.dp))
    MeasurementRule()
    Spacer(Modifier.height(6.dp))
}

@Composable
private fun SectionTitle(text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(top = 10.dp, bottom = 4.dp)
    ) {
        Box(Modifier.width(2.dp).height(12.dp).background(Brand.teal))
        Spacer(Modifier.width(8.dp))
        Text(text.uppercase(), fontFamily = Mono, fontSize = 10.sp, color = Brand.muted)
    }
}

@Composable
private fun HomeScreen(
    sessions: List<AgentSession>,
    updateState: UpdateState,
    onOpen: (String) -> Unit
) {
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
                "arena pilot · ${Updater.currentVersion()}",
                T.s("Frontier, pod kontrolą", "The frontier, in view"),
                T.s("Status Twoich agentów w jednym miejscu", "All your agents in one place")
            )
        }
        if (updateState.stage == UpdateStage.AVAILABLE ||
            updateState.stage == UpdateStage.READY ||
            updateState.stage == UpdateStage.DOWNLOADING
        ) {
            item { UpdateBanner(updateState) }
        }
        item { KpiRow(active, done, cost, sessions.size) }
        item {
            Card(
                shape = RoundedCornerShape(4.dp),
                colors = CardDefaults.cardColors(containerColor = Brand.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row {
                    Box(Modifier.width(3.dp).height(112.dp).background(Brand.blue))
                    Column(Modifier.padding(14.dp)) {
                        Text(
                            T.s("Sterowanie", "Controls"),
                            fontFamily = Serif,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = Brand.ink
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
                                    fontSize = 11.sp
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
                                    if (monitoring) T.s("Wyłącz alerty", "Stop live alerts")
                                    else T.s("Włącz alerty", "Start live alerts"),
                                    fontSize = 11.sp
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            T.s(
                                "Stałe powiadomienie działa tak długo, jak działa aplikacja. Wyłącz optymalizację baterii w ustawieniach.",
                                "The ongoing notification works while the app process runs. Disable battery optimisation in settings."
                            ),
                            fontSize = 11.sp,
                            color = Brand.muted
                        )
                    }
                }
            }
        }
        item { SectionTitle(T.s("Sesje", "Sessions") + " / ${sessions.size}") }
        if (sessions.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(4.dp),
                    colors = CardDefaults.cardColors(containerColor = Brand.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(20.dp)) {
                        Text(
                            T.s("Brak sesji", "No sessions yet"),
                            fontFamily = Serif,
                            fontWeight = FontWeight.Bold,
                            color = Brand.ink
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            T.s(
                                "Włącz demo albo otwórz zakładkę Arena, aby rozpocząć monitorowanie.",
                                "Start the demo feed or open the Arena tab to begin monitoring."
                            ),
                            fontSize = 12.sp,
                            color = Brand.muted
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
private fun UpdateBanner(state: UpdateState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    Card(
        shape = RoundedCornerShape(4.dp),
        colors = CardDefaults.cardColors(containerColor = Brand.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row {
            Box(Modifier.width(3.dp).height(96.dp).background(Brand.yellow))
            Column(Modifier.padding(14.dp)) {
                Text(
                    when (state.stage) {
                        UpdateStage.READY ->
                            T.s("Aktualizacja gotowa", "Update ready to install")
                        UpdateStage.DOWNLOADING ->
                            T.s("Pobieranie… ${state.progress}%", "Downloading… ${state.progress}%")
                        else -> T.s(
                            "Nowa wersja ${state.info?.version ?: ""}",
                            "Version ${state.info?.version ?: ""} available"
                        )
                    },
                    fontFamily = Serif,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = Brand.ink
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    enabled = state.stage != UpdateStage.DOWNLOADING,
                    onClick = {
                        scope.launch {
                            val file = if (state.stage == UpdateStage.READY) {
                                Updater.readyFile(context)
                            } else {
                                state.info?.let { Updater.download(context, it) }
                            }
                            if (file != null) Updater.install(context, file)
                        }
                    }
                ) {
                    Text(
                        if (state.stage == UpdateStage.DOWNLOADING)
                            T.s("Pobieranie…", "Downloading…")
                        else T.s("Zainstaluj aktualizację", "Install update"),
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun KpiRow(active: Int, done: Int, cost: Double, total: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        KpiCard(T.s("Aktywne", "Active"), active.toString(), Brand.blue, Modifier.weight(1f))
        KpiCard(T.s("Gotowe", "Done"), done.toString(), Brand.green, Modifier.weight(1f))
        KpiCard(T.s("Sesje", "Total"), total.toString(), Brand.teal, Modifier.weight(1f))
        KpiCard(T.s("Szac. koszt", "Est. cost"), money(cost), Brand.yellow, Modifier.weight(1f))
    }
}

@Composable
private fun KpiCard(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Card(
        shape = RoundedCornerShape(4.dp),
        colors = CardDefaults.cardColors(containerColor = Brand.surface),
        modifier = modifier
    ) {
        Column {
            Box(Modifier.fillMaxWidth().height(3.dp).background(accent))
            Column(Modifier.padding(10.dp)) {
                Text(label, fontSize = 10.sp, color = Brand.muted, maxLines = 1)
                Spacer(Modifier.height(4.dp))
                Text(
                    value,
                    fontFamily = Mono,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = Brand.ink,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun SessionCard(session: AgentSession, onClick: () -> Unit) {
    val color = statusColor(session.status)
    Card(
        shape = RoundedCornerShape(4.dp),
        colors = CardDefaults.cardColors(containerColor = Brand.surface),
        modifier = Modifier.fillMaxWidth().clickable { onClick() }
    ) {
        Row {
            Box(Modifier.width(3.dp).height(112.dp).background(color))
            Column(Modifier.padding(14.dp).fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).background(color, CircleShape))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        session.title,
                        fontFamily = Serif,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = Brand.ink,
                        modifier = Modifier.weight(1f)
                    )
                    if (session.unread) Text("●", fontSize = 10.sp, color = Brand.red)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "${statusLabel(session.status)} · ${T.s("krok", "step")} ${session.step}/${maxOf(session.totalSteps, session.step + 1)} · ${durationLabel(session.startedAt)} · ${money(session.cost)}",
                    fontFamily = Mono,
                    fontSize = 10.sp,
                    color = Brand.muted
                )
                Spacer(Modifier.height(10.dp))
                val fraction = if (session.totalSteps <= 0) 0.15f
                else (session.step.toFloat() / session.totalSteps.toFloat()).coerceIn(0.05f, 1f)
                Box(
                    Modifier.fillMaxWidth().height(3.dp)
                        .clip(RoundedCornerShape(2.dp)).background(Brand.track)
                ) {
                    Box(
                        Modifier.fillMaxWidth(fraction).height(3.dp)
                            .clip(RoundedCornerShape(2.dp)).background(color)
                    )
                }
                if (session.review) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        T.s("Do przejrzenia", "Marked for review"),
                        fontFamily = Mono,
                        fontSize = 10.sp,
                        color = Brand.yellow
                    )
                }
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
            "session log",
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
                    Text(session.title.take(22), fontSize = 11.sp, fontFamily = Mono)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        if (visible.isEmpty()) {
            Card(
                shape = RoundedCornerShape(4.dp),
                colors = CardDefaults.cardColors(containerColor = Brand.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(20.dp)) {
                    Text(
                        T.s("Jeszcze brak zdarzeń", "No events yet"),
                        fontFamily = Serif,
                        fontWeight = FontWeight.Bold,
                        color = Brand.ink
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        T.s("Włącz demo lub otwórz zakładkę Arena.", "Start the demo or open the Arena tab."),
                        fontSize = 12.sp,
                        color = Brand.muted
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
    val color = when (event.type) {
        EventType.ERROR -> Brand.red
        EventType.QUESTION -> Brand.yellow
        EventType.RESULT -> Brand.green
        EventType.BASH -> Brand.teal
        EventType.NOTE -> Brand.blue
        else -> Brand.blue
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start
    ) {
        Card(
            shape = RoundedCornerShape(4.dp),
            colors = CardDefaults.cardColors(containerColor = Brand.surface),
            modifier = Modifier.fillMaxWidth(0.9f)
        ) {
            Row {
                Box(Modifier.width(3.dp).height(72.dp).background(color))
                Column(Modifier.padding(12.dp)) {
                    Text(
                        "${iconFor(event.type)}  ${event.title}",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = if (event.type == EventType.ERROR) Brand.red else Brand.ink
                    )
                    if (event.detail.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(event.detail, fontSize = 12.sp, color = Brand.muted)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(formatTime(event.at), fontFamily = Mono, fontSize = 10.sp, color = Brand.muted)
                }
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
            "embedded session",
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
        Card(
            shape = RoundedCornerShape(4.dp),
            colors = CardDefaults.cardColors(containerColor = Brand.surface),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                T.s(
                    "Integracja nieoficjalna: logowanie w WebView może wymagać dodatkowych zgód. Tryb demo działa zawsze. Dane nie opuszczają urządzenia.",
                    "Unofficial integration: WebView login may require extra consent. Demo mode always works. No data leaves this device."
                ),
                fontSize = 11.sp,
                color = Brand.muted,
                modifier = Modifier.padding(12.dp)
            )
        }
        Spacer(Modifier.height(10.dp))
        Box(
            Modifier.weight(1f).fillMaxWidth()
                .clip(RoundedCornerShape(4.dp))
                .background(Brand.surface)
        ) {
            androidx.compose.runtime.key(loaded) { ArenaBrowser(url = loaded) }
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
    var dark by remember { mutableStateOf(Settings.themeDark(context)) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Header(
                "preferences",
                T.s("Ustawienia", "Settings"),
                T.s("Prywatność, powiadomienia i diagnostyka", "Privacy, notifications and diagnostics")
            )
        }
        item { SectionTitle(T.s("Wygląd", "Appearance")) }
        item {
            Card(
                shape = RoundedCornerShape(4.dp),
                colors = CardDefaults.cardColors(containerColor = Brand.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    PillarMark()
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            T.s("Motyw", "Theme"),
                            fontFamily = Serif,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = Brand.ink
                        )
                        Text(
                            T.s("Pergamin / skóra · styl arena.ai", "Notebook paper / worn leather · arena.ai style"),
                            fontSize = 11.sp,
                            color = Brand.muted
                        )
                    }
                    Button(onClick = {
                        dark = !dark
                        Brand.dark = dark
                        Settings.setThemeDark(context, dark)
                    }) {
                        Text(
                            if (dark) T.s("Skóra", "Leather") else T.s("Pergamin", "Paper"),
                            fontSize = 11.sp
                        )
                    }
                }
            }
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
            Card(
                shape = RoundedCornerShape(4.dp),
                colors = CardDefaults.cardColors(containerColor = Brand.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(T.s("Język / Language", "Language"), modifier = Modifier.weight(1f), fontSize = 13.sp, color = Brand.ink)
                    Button(onClick = {
                        language = if (language == "pl") "en" else "pl"
                        Settings.setLanguage(context, language)
                    }) { Text(if (language == "pl") "PL" else "EN", fontSize = 12.sp) }
                }
            }
        }
        item {
            Card(
                shape = RoundedCornerShape(4.dp),
                colors = CardDefaults.cardColors(containerColor = Brand.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        T.s("Budżet dzienny ($)", "Daily budget ($)"),
                        modifier = Modifier.weight(1f),
                        fontSize = 13.sp,
                        color = Brand.ink
                    )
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
        item { SectionTitle(T.s("Aktualizacje", "Updates")) }
        item { UpdateSettingsCard() }
        item { SectionTitle(T.s("Diagnostyka", "Diagnostics")) }
        item { DiagnosticsCard() }
        item { SectionTitle(T.s("Niezawodność", "Reliability")) }
        item {
            Card(
                shape = RoundedCornerShape(4.dp),
                colors = CardDefaults.cardColors(containerColor = Brand.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text(
                        T.s("Wyłącz optymalizację baterii", "Disable battery optimisation"),
                        fontFamily = Serif,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = Brand.ink
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        T.s("Dzięki temu stałe powiadomienie nie znika w tle.", "Keeps the ongoing notification alive."),
                        fontSize = 11.sp,
                        color = Brand.muted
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
                    }) { Text(T.s("Otwórz ustawienia systemowe", "Open system settings"), fontSize = 11.sp) }
                }
            }
        }
        item {
            Card(
                shape = RoundedCornerShape(4.dp),
                colors = CardDefaults.cardColors(containerColor = Brand.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(14.dp)) {
                    DiagnosticLine(T.s("Wersja obserwatora", "Observer version"), diagnostics.observerVersion.toString())
                    DiagnosticLine(T.s("Zdarzeń", "Events ingested"), diagnostics.eventsIngested.toString())
                    DiagnosticLine(T.s("Duplikaty", "Duplicates dropped"), diagnostics.duplicates.toString())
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
                }) { Text(T.s("Eksportuj dane", "Export data"), fontSize = 11.sp) }
                Button(modifier = Modifier.weight(1f), onClick = {
                    AppRepository.wipe(context)
                    demo = false
                }) { Text(T.s("Usuń wszystko", "Wipe everything"), fontSize = 11.sp) }
            }
        }
        item {
            Text(
                T.s(
                    "Arena Pilot nie ma konta ani telemetrii domyślnie. Dane zostają na urządzeniu, dopóki nie włączysz raportów.",
                    "Arena Pilot has no account and no telemetry by default. Data stays on this device until you enable reports."
                ),
                fontSize = 11.sp,
                color = Brand.muted,
                modifier = Modifier.padding(vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun UpdateSettingsCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by Updater.state.collectAsState()
    var auto by remember { mutableStateOf(Settings.autoUpdate(context)) }
    var autoDownload by remember { mutableStateOf(Settings.autoDownload(context)) }
    var wifiOnly by remember { mutableStateOf(Settings.wifiOnlyUpdates(context)) }

    Card(
        shape = RoundedCornerShape(4.dp),
        colors = CardDefaults.cardColors(containerColor = Brand.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(
                T.s("Wersja", "Version") + " ${Updater.currentVersion()}",
                fontFamily = Serif,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = Brand.ink
            )
            Spacer(Modifier.height(4.dp))
            Text(
                when (state.stage) {
                    UpdateStage.IDLE -> T.s("Jeszcze nie sprawdzono", "Not checked yet")
                    UpdateStage.CHECKING -> T.s("Sprawdzam wydania…", "Checking releases…")
                    UpdateStage.UP_TO_DATE -> T.s("Masz najnowszą wersję", "You are up to date")
                    UpdateStage.AVAILABLE -> T.s("Dostępna wersja ${state.info?.version ?: ""}", "Version ${state.info?.version ?: ""} available")
                    UpdateStage.DOWNLOADING -> T.s("Pobieranie… ${state.progress}%", "Downloading… ${state.progress}%")
                    UpdateStage.READY -> T.s("Gotowa do instalacji", "Ready to install")
                    UpdateStage.ERROR -> T.s("Błąd: ${state.message}", "Error: ${state.message}")
                },
                fontFamily = Mono,
                fontSize = 11.sp,
                color = Brand.muted
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    modifier = Modifier.weight(1f),
                    onClick = { scope.launch { Updater.autoCheck(context, force = true) } }
                ) { Text(T.s("Sprawdź", "Check now"), fontSize = 11.sp) }
                Button(
                    modifier = Modifier.weight(1f),
                    enabled = state.stage != UpdateStage.DOWNLOADING,
                    onClick = {
                        scope.launch {
                            val file = if (state.stage == UpdateStage.READY) {
                                Updater.readyFile(context)
                            } else {
                                state.info?.let { Updater.download(context, it) }
                            }
                            if (file != null) Updater.install(context, file)
                        }
                    }
                ) {
                    Text(
                        if (state.stage == UpdateStage.READY) T.s("Zainstaluj", "Install")
                        else T.s("Pobierz i zainstaluj", "Download & install"),
                        fontSize = 11.sp
                    )
                }
            }
            if (!Updater.canInstallUpdates(context)) {
                Spacer(Modifier.height(8.dp))
                Text(
                    T.s("Wymagana zgoda na instalację z nieznanych źródeł.", "Allow installing unknown apps to enable updates."),
                    fontSize = 11.sp,
                    color = Brand.red
                )
                Spacer(Modifier.height(6.dp))
                Button(onClick = { Updater.openInstallPermissionSettings(context) }) {
                    Text(T.s("Otwórz ustawienia", "Open settings"), fontSize = 11.sp)
                }
            }
            Spacer(Modifier.height(10.dp))
            SettingsToggle(
                T.s("Sprawdzaj automatycznie", "Check automatically"),
                T.s("Przy starcie i co 12 godzin", "On launch and every 12 hours"),
                auto
            ) { auto = it; Settings.setAutoUpdate(context, it) }
            Spacer(Modifier.height(6.dp))
            SettingsToggle(
                T.s("Pobieraj w tle", "Download in background"),
                T.s("APK czeka gotowy w powiadomieniu", "APK is ready in the notification"),
                autoDownload
            ) { autoDownload = it; Settings.setAutoDownload(context, it) }
            Spacer(Modifier.height(6.dp))
            SettingsToggle(
                T.s("Tylko przez Wi-Fi", "Wi-Fi only"),
                T.s("Nie pobieraj po sieci komórkowej", "Avoid mobile data"),
                wifiOnly
            ) { wifiOnly = it; Settings.setWifiOnlyUpdates(context, it) }
            Spacer(Modifier.height(8.dp))
            Text(
                T.s(
                    "Android zawsze wymaga jednego potwierdzenia w instalatorze — to jedyny krok, którego apka nie zrobi za Ciebie.",
                    "Android always needs one confirmation in the installer — the only step the app cannot do for you."
                ),
                fontSize = 10.sp,
                color = Brand.muted
            )
        }
    }
}

@Composable
private fun DiagnosticsCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var enabled by remember { mutableStateOf(Settings.telemetryEnabled(context)) }
    var endpoint by remember { mutableStateOf(Telemetry.effectiveEndpoint(context)) }
    var key by remember { mutableStateOf(Telemetry.effectiveKey(context)) }
    var showDictionary by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    val count = Telemetry.count(context)

    Card(
        shape = RoundedCornerShape(4.dp),
        colors = CardDefaults.cardColors(containerColor = Brand.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(
                T.s("Raporty diagnostyczne", "Diagnostic reports"),
                fontFamily = Serif,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = Brand.ink
            )
            Spacer(Modifier.height(4.dp))
            Text(
                T.s(
                    "Wyłączone domyślnie. Włączasz sam, widzisz dokładnie co jest wysyłane.",
                    "Off by default. You enable it and you see exactly what is sent."
                ),
                fontSize = 11.sp,
                color = Brand.muted
            )
            Spacer(Modifier.height(8.dp))
            DiagnosticLine(T.s("Zbuforowane wpisy", "Buffered entries"), count.toString())
            DiagnosticLine(T.s("Tryb", "Mode"), if (Telemetry.isConfigured(context)) "opt-in · Supabase" else T.s("tylko lokalnie", "local only"))
            Spacer(Modifier.height(8.dp))
            SettingsToggle(
                T.s("Automatyczne raporty", "Automatic reports"),
                T.s("Wysyłanie zredagowanych logów technicznych", "Upload redacted technical logs"),
                enabled
            ) { enabled = it; Settings.setTelemetryEnabled(context, it) }
            if (enabled) {
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = endpoint,
                    onValueChange = { endpoint = it; Settings.setTelemetryEndpoint(context, it) },
                    label = { Text("Supabase project URL", fontSize = 11.sp) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 11.sp)
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it; Settings.setTelemetryKey(context, it) },
                    label = { Text("Publishable / anon key", fontSize = 11.sp) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 11.sp)
                )
            }
            Spacer(Modifier.height(8.dp))
            Button(onClick = { showDictionary = !showDictionary }) {
                Text(T.s("Co dokładnie wysyłamy?", "What exactly is sent?"), fontSize = 11.sp)
            }
            if (showDictionary) {
                Spacer(Modifier.height(8.dp))
                Text(
                    T.s(
                        "Wysyłane: wersja apki, wersja Androida, losowy anonimowy ID instalacji, znacznik czasu, kategoria, poziom i krótka zredagowana wiadomość techniczna, liczniki. Nigdy: treść promptów, zawartość strony, pliki, ciasteczka, tokeny, maile, schowek, lokalizacja.",
                        "Sent: app version, Android version, random anonymous install id, timestamp, category, level, short redacted technical message, counters. Never: prompt text, page content, files, cookies, tokens, e-mails, clipboard, location."
                    ),
                    fontSize = 10.sp,
                    color = Brand.muted
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(modifier = Modifier.weight(1f), onClick = {
                    scope.launch {
                        if (Telemetry.isConfigured(context)) {
                            val result = Telemetry.upload(context)
                            status = result.fold(
                                { n -> T.s("Wysłano $n wpisów", "Sent $n entries") },
                                { e -> T.s("Błąd: ${e.message}", "Error: ${e.message}") }
                            )
                        } else {
                            Telemetry.share(context)
                            status = T.s("Raport udostępniony", "Report shared")
                        }
                    }
                }) { Text(T.s("Wyślij / udostępnij", "Send / share"), fontSize = 10.sp) }
                Button(modifier = Modifier.weight(1f), onClick = {
                    Telemetry.clear(context)
                    status = T.s("Logi usunięte", "Logs cleared")
                }) { Text(T.s("Wyczyść logi", "Clear logs"), fontSize = 10.sp) }
            }
            if (status.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(status, fontFamily = Mono, fontSize = 10.sp, color = Brand.teal)
            }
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
    Card(
        shape = RoundedCornerShape(4.dp),
        colors = CardDefaults.cardColors(containerColor = Brand.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Brand.ink)
                Text(subtitle, fontSize = 10.sp, color = Brand.muted)
            }
            Switch(checked = checked, onCheckedChange = onChange)
        }
    }
}

@Composable
private fun DiagnosticLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, fontSize = 11.sp, color = Brand.muted, modifier = Modifier.weight(1f))
        Text(
            value,
            fontFamily = Mono,
            fontSize = 11.sp,
            color = Brand.blue,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun statusColor(status: SessionStatus): Color = when (status) {
    SessionStatus.RUNNING -> Brand.blue
    SessionStatus.WAITING_FOR_YOU -> Brand.yellow
    SessionStatus.STALLED -> Brand.teal
    SessionStatus.DONE -> Brand.green
    SessionStatus.FAILED -> Brand.red
    SessionStatus.IDLE -> Brand.muted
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
