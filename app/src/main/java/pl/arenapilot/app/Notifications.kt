package pl.arenapilot.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Notifications {
    const val CHANNEL_LIVE = "arena_live"
    const val CHANNEL_ATTENTION = "arena_attention"
    const val CHANNEL_ERRORS = "arena_errors"
    const val CHANNEL_DIGEST = "arena_digest"
    const val CHANNEL_UPDATES = "arena_updates"

    const val ID_SUMMARY = 1001
    const val ID_UPDATE = 4500
    const val ID_SESSION_BASE = 2000
    const val ID_ALERT_BASE = 4000
    const val GROUP = "arena_pilot_sessions"
    const val KEY_REPLY = "arena_reply_text"
    const val EXTRA_SESSION_ID = "session_id"

    const val ACTION_MUTE = "pl.arenapilot.app.ACTION_MUTE"
    const val ACTION_REVIEW = "pl.arenapilot.app.ACTION_REVIEW"

    private var lastAttentionKey: String? = null

    private fun hasPermission(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }

    private fun safeNotify(context: Context, id: Int, notification: android.app.Notification) {
        try {
            if (hasPermission(context)) NotificationManagerCompat.from(context).notify(id, notification)
        } catch (e: SecurityException) {
            AppRepository.log("notification blocked: ${e.message}")
        }
    }

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channels = listOf(
            NotificationChannel(
                CHANNEL_LIVE,
                context.getString(R.string.channel_live),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.channel_live_desc)
                setSound(null, null)
                enableVibration(false)
            },
            NotificationChannel(
                CHANNEL_ATTENTION,
                context.getString(R.string.channel_attention),
                NotificationManager.IMPORTANCE_HIGH
            ).apply { description = context.getString(R.string.channel_attention_desc) },
            NotificationChannel(
                CHANNEL_ERRORS,
                context.getString(R.string.channel_errors),
                NotificationManager.IMPORTANCE_HIGH
            ).apply { description = context.getString(R.string.channel_errors_desc) },
            NotificationChannel(
                CHANNEL_DIGEST,
                context.getString(R.string.channel_digest),
                NotificationManager.IMPORTANCE_LOW
            ).apply { description = context.getString(R.string.channel_digest_desc) },
            NotificationChannel(
                CHANNEL_UPDATES,
                context.getString(R.string.channel_updates),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = context.getString(R.string.channel_updates_desc) }
        )
        manager.createNotificationChannels(channels)
    }

    private fun openAppIntent(context: Context, sessionId: String? = null): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (sessionId != null) putExtra(EXTRA_SESSION_ID, sessionId)
        }
        return PendingIntent.getActivity(
            context,
            sessionId?.hashCode() ?: 0,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun actionIntent(
        context: Context,
        action: String,
        sessionId: String,
        receiver: Class<out BroadcastReceiver>,
        mutable: Boolean = false
    ): PendingIntent {
        val intent = Intent(context, receiver)
            .setAction(action)
            .putExtra(EXTRA_SESSION_ID, sessionId)
        val flag = if (mutable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
            PendingIntent.FLAG_MUTABLE else PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(
            context,
            (action + sessionId).hashCode(),
            intent,
            flag or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    fun buildServiceNotification(context: Context): android.app.Notification =
        NotificationCompat.Builder(context, CHANNEL_LIVE)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(T.s("Monitorowanie aktywne", "Monitoring active"))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent(context))
            .setColor(ContextCompat.getColor(context, R.color.accent))
            .build()

    fun showLive(
        context: Context,
        sessions: List<AgentSession>,
        events: List<AgentEvent>
    ) {
        val active = sessions.filter {
            it.status == SessionStatus.RUNNING ||
                it.status == SessionStatus.WAITING_FOR_YOU ||
                it.status == SessionStatus.STALLED
        }.take(5)

        val recentLines = active.take(3).map {
            "${statusLabel(context, it.status)} · ${it.title}"
        }
        val summary = NotificationCompat.Builder(context, CHANNEL_LIVE)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.notif_group))
            .setContentText(T.s("${active.size} aktywnych sesji", "${active.size} active sessions"))
            .setStyle(NotificationCompat.InboxStyle().also { style ->
                style.setBigContentTitle(context.getString(R.string.app_name))
                recentLines.forEach { style.addLine(it) }
            })
            .setGroup(GROUP)
            .setGroupSummary(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent(context))
            .setColor(ContextCompat.getColor(context, R.color.accent))
            .build()
        safeNotify(context, ID_SUMMARY, summary)

        active.forEachIndexed { index, session ->
            safeNotify(
                context,
                ID_SESSION_BASE + index,
                buildSessionNotification(context, session, events)
            )
            maybeShowAttention(context, session, index)
        }

        for (index in active.size until 5) {
            NotificationManagerCompat.from(context).cancel(ID_SESSION_BASE + index)
        }
    }

    private fun buildSessionNotification(
        context: Context,
        session: AgentSession,
        events: List<AgentEvent>
    ): android.app.Notification {
        val person = Person.Builder().setName(session.title).build()
        val style = NotificationCompat.MessagingStyle(person)
            .setConversationTitle(session.title)
        val recent = events.filter { it.sessionId == session.id }.takeLast(4)
        if (recent.isEmpty()) {
            style.addMessage(T.s("Agent pracuje…", "Agent is working…"), session.updatedAt, person)
        } else {
            recent.forEach { event ->
                val line = if (event.detail.isBlank()) event.title
                else "${event.title} · ${event.detail}"
                style.addMessage(line.take(300), event.at, person)
            }
        }

        val channel = when (session.status) {
            SessionStatus.WAITING_FOR_YOU, SessionStatus.FAILED -> CHANNEL_ATTENTION
            else -> CHANNEL_LIVE
        }
        val subtitle = buildString {
            append(statusLabel(context, session.status))
            append(" · ")
            append(T.s("krok", "step"))
            append(" ${session.step}/${maxOf(session.totalSteps, session.step + 1)}")
            append(" · ")
            append(elapsedLabel(session.startedAt))
        }

        val builder = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(session.title)
            .setContentText(subtitle)
            .setStyle(style)
            .setGroup(GROUP)
            .setGroupSummary(false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setWhen(session.updatedAt)
            .setShowWhen(true)
            .setContentIntent(openAppIntent(context, session.id))
            .setColor(ContextCompat.getColor(context, R.color.accent))
            .addAction(
                R.drawable.ic_notification,
                context.getString(R.string.notif_action_open),
                openAppIntent(context, session.id)
            )
            .addAction(
                R.drawable.ic_notification,
                context.getString(R.string.notif_action_mute),
                actionIntent(context, ACTION_MUTE, session.id, ActionReceiver::class.java)
            )
            .addAction(
                R.drawable.ic_notification,
                context.getString(R.string.notif_action_review),
                actionIntent(context, ACTION_REVIEW, session.id, ActionReceiver::class.java)
            )

        val reply = RemoteInput.Builder(KEY_REPLY)
            .setLabel(context.getString(R.string.notif_reply_label))
            .build()
        val replyAction = NotificationCompat.Action.Builder(
            R.drawable.ic_notification,
            T.s("Odpowiedz", "Reply"),
            actionIntent(context, "REPLY", session.id, ReplyReceiver::class.java, mutable = true)
        ).addRemoteInput(reply).build()
        builder.addAction(replyAction)

        return builder.build()
    }

    private fun maybeShowAttention(context: Context, session: AgentSession, index: Int) {
        if (!Settings.alertsEnabled(context) || Settings.isMuted(context)) return
        if (session.status != SessionStatus.WAITING_FOR_YOU &&
            session.status != SessionStatus.FAILED &&
            session.status != SessionStatus.STALLED
        ) return
        val key = "${session.id}:${session.status}"
        if (key == lastAttentionKey) return
        lastAttentionKey = key

        val channel = if (session.status == SessionStatus.FAILED) CHANNEL_ERRORS else CHANNEL_ATTENTION
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(
                when (session.status) {
                    SessionStatus.WAITING_FOR_YOU -> T.s("Agent czeka na Ciebie", "Agent needs you")
                    SessionStatus.FAILED -> T.s("Błąd w sesji", "Session error")
                    else -> T.s("Agent utknął", "Agent stalled")
                }
            )
            .setContentText(session.title)
            .setContentIntent(openAppIntent(context, session.id))
            .setAutoCancel(true)
            .setColor(ContextCompat.getColor(context, R.color.accent))
            .build()
        safeNotify(context, ID_ALERT_BASE + index, notification)
    }

    fun showStall(context: Context, count: Int) {
        val notification = NotificationCompat.Builder(context, CHANNEL_ERRORS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(T.s("$count sesji bez aktywności", "$count sessions stalled"))
            .setContentText(T.s("Otwórz aplikację, aby wznowić monitoring", "Open the app to resume monitoring"))
            .setContentIntent(openAppIntent(context))
            .setAutoCancel(true)
            .build()
        safeNotify(context, ID_ALERT_BASE + 90, notification)
    }

    fun showReplyQueued(context: Context, text: String) {
        val notification = NotificationCompat.Builder(context, CHANNEL_LIVE)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(T.s("Odpowiedź zakolejkowana", "Reply queued"))
            .setContentText(redact(text).take(120))
            .setContentIntent(openAppIntent(context))
            .setAutoCancel(true)
            .build()
        safeNotify(context, ID_ALERT_BASE + 91, notification)
    }

    fun showMuted(context: Context) {
        val until = SimpleDateFormat("HH:mm", Locale.getDefault())
            .format(Date(Settings.muteUntil(context)))
        val notification = NotificationCompat.Builder(context, CHANNEL_LIVE)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(T.s("Wyciszone do $until", "Muted until $until"))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setGroup(GROUP)
            .setGroupSummary(true)
            .setContentIntent(openAppIntent(context))
            .build()
        safeNotify(context, ID_SUMMARY, notification)
    }

    fun showResumeAfterBoot(context: Context) {
        val notification = NotificationCompat.Builder(context, CHANNEL_DIGEST)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(T.s("Wznów monitorowanie", "Resume monitoring"))
            .setContentText(T.s("Dotknij, aby wrócić do podglądu agentów", "Tap to return to agent monitoring"))
            .setContentIntent(openAppIntent(context))
            .setAutoCancel(true)
            .build()
        safeNotify(context, ID_ALERT_BASE + 92, notification)
    }

    fun showUpdateAvailable(context: Context, info: UpdateInfo) {
        val installIntent = PendingIntent.getBroadcast(
            context,
            77,
            Intent(context, InstallReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_UPDATES)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(
                T.s("Aktualizacja ${info.version} dostępna", "Update ${info.version} available")
            )
            .setContentText(
                T.s(
                    "Pobrana automatycznie · dotknij, aby zainstalować",
                    "Downloaded automatically · tap to install"
                )
            )
            .setContentIntent(openAppIntent(context))
            .addAction(
                R.drawable.ic_notification,
                T.s("Zainstaluj", "Install"),
                installIntent
            )
            .setAutoCancel(true)
            .setColor(ContextCompat.getColor(context, R.color.accent))
            .build()
        safeNotify(context, ID_UPDATE, notification)
    }

    fun cancelLive(context: Context) {
        val manager = NotificationManagerCompat.from(context)
        for (index in 0 until 5) manager.cancel(ID_SESSION_BASE + index)
    }
}

private fun statusLabel(context: Context, status: SessionStatus): String = when (status) {
    SessionStatus.RUNNING -> T.s("Pracuje", "Running")
    SessionStatus.WAITING_FOR_YOU -> T.s("Czeka na Ciebie", "Needs you")
    SessionStatus.STALLED -> T.s("Brak aktywności", "Stalled")
    SessionStatus.DONE -> T.s("Zakończona", "Done")
    SessionStatus.FAILED -> T.s("Błąd", "Failed")
    SessionStatus.IDLE -> T.s("Bezczynna", "Idle")
}

private fun elapsedLabel(startedAt: Long): String {
    val seconds = ((System.currentTimeMillis() - startedAt) / 1000).coerceAtLeast(0)
    return "%02d:%02d".format(seconds / 60, seconds % 60)
}

class MonitorService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var collector: Job? = null

    override fun onCreate() {
        super.onCreate()
        AppRepository.init(this)
        Notifications.createChannels(this)
        startForeground(Notifications.ID_SUMMARY, Notifications.buildServiceNotification(this))
        collector = scope.launch {
            combine(AppRepository.sessions, AppRepository.events) { sessions, events ->
                sessions to events
            }.collect { (sessions, events) ->
                if (Settings.isMuted(this@MonitorService)) {
                    Notifications.showMuted(this@MonitorService)
                } else {
                    Notifications.showLive(this@MonitorService, sessions, events)
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Settings.setMonitoring(this, true)
        return START_STICKY
    }

    override fun onDestroy() {
        collector?.cancel()
        scope.cancel()
        Settings.setMonitoring(this, false)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

class ReplyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val results = RemoteInput.getResultsFromIntent(intent) ?: return
        val text = results.getCharSequence(Notifications.KEY_REPLY)?.toString()?.trim().orEmpty()
        if (text.isEmpty()) return
        AppRepository.init(context)
        AppRepository.queueReply(text, intent.getStringExtra(Notifications.EXTRA_SESSION_ID))
        Notifications.showReplyQueued(context, text)
    }
}

class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AppRepository.init(context)
        when (intent.action) {
            Notifications.ACTION_MUTE -> {
                Settings.muteFor(context, 30)
                Notifications.cancelLive(context)
                Notifications.showMuted(context)
            }
            Notifications.ACTION_REVIEW -> {
                val id = intent.getStringExtra(Notifications.EXTRA_SESSION_ID)
                if (!id.isNullOrBlank()) AppRepository.markForReview(id)
            }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        AppRepository.init(context)
        ArenaPilotApp.scheduleStallChecks(context)
        ArenaPilotApp.scheduleUpdateChecks(context)
        if (Settings.isMonitoring(context)) Notifications.showResumeAfterBoot(context)
    }
}

/** Notification action: launch the system installer, or open the app if nothing is downloaded yet. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val file = Updater.readyFile(context)
        if (file != null) {
            Updater.install(context, file)
        } else {
            val open = Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(open) }
        }
    }
}
