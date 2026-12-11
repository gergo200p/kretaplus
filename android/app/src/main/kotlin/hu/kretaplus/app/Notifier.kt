package hu.kretaplus.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import hu.kretaplus.app.design.gradeText
import hu.kretaplus.kit.KretaDate
import hu.kretaplus.kit.LessonPhase
import hu.kretaplus.kit.Snapshot
import hu.kretaplus.kit.TodayLogic
import java.time.Instant

/** Local notifications: new grades, new tests, cancelled lessons, morning brief, the live lesson. */
object Notifier {
    private const val CH_GRADES = "grades"
    private const val CH_TESTS = "tests"
    private const val CH_CHANGES = "changes"
    private const val CH_BRIEF = "brief"
    private const val CH_LIVE = "live"
    private const val LIVE_ID = 4242

    fun createChannels(ctx: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannels(listOf(
            NotificationChannel(CH_GRADES, "Új jegyek", NotificationManager.IMPORTANCE_DEFAULT),
            NotificationChannel(CH_TESTS, "Új számonkérések", NotificationManager.IMPORTANCE_DEFAULT),
            NotificationChannel(CH_CHANGES, "Órarendváltozás", NotificationManager.IMPORTANCE_DEFAULT),
            NotificationChannel(CH_BRIEF, "Reggeli összefoglaló", NotificationManager.IMPORTANCE_DEFAULT),
            NotificationChannel(CH_LIVE, "Élő óra (visszaszámláló)", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) },
        ))
    }

    private fun allowed(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun openApp(ctx: Context): PendingIntent = PendingIntent.getActivity(
        ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    @Suppress("MissingPermission")
    private fun post(ctx: Context, channel: String, id: String, title: String, body: String) {
        if (!allowed(ctx)) return
        val n = NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_notify)
            .setColor(0xFFE5322D.toInt())
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(openApp(ctx))
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(id.hashCode(), n) }
    }

    fun markAllSeen(s: Snapshot, local: LocalState) = local.copy(
        notifiedGradeIds = s.grades.map { it.id }.toSet(),
        notifiedTestIds = s.tests.map { it.id }.toSet(),
        notifiedCancelIds = s.lessons.filter { it.isCancelled }.map { it.id }.toSet(),
    )

    fun notifyChanges(ctx: Context, old: Snapshot, new: Snapshot, start: LocalState, settings: Settings, now: Instant): LocalState {
        var local = if (start.notifiedGradeIds.isEmpty()) markAllSeen(old, start) else start
        val newGrades = new.grades.filter { it.id !in local.notifiedGradeIds }
        if (settings.notifyGrades) for (g in newGrades.take(5)) {
            post(ctx, CH_GRADES, "grade-${g.id}", "Új jegy: ${g.subject.name}",
                if (settings.gradeReveal) "Nyisd meg, és kapard le. ${g.mode ?: ""}" else "${gradeText(g)} — ${g.topic ?: g.mode ?: ""}")
        }
        local = local.copy(notifiedGradeIds = local.notifiedGradeIds + newGrades.map { it.id })

        val newTests = new.tests.filter { it.id !in local.notifiedTestIds && it.date >= KretaDate.startOfDay(now) }
        if (settings.notifyTests) for (t in newTests.take(5)) {
            post(ctx, CH_TESTS, "test-${t.id}", "Új számonkérés: ${t.subject.name}", "${KretaDate.dayLabel(t.date)} — ${t.topic.ifEmpty { t.mode }}")
        }
        local = local.copy(notifiedTestIds = local.notifiedTestIds + new.tests.map { it.id })

        val cancelled = new.lessons.filter { it.isCancelled && it.start > now && it.id !in local.notifiedCancelIds }
        if (settings.notifyCancel) for (l in cancelled.take(3)) {
            post(ctx, CH_CHANGES, "cancel-${l.id}", "Elmarad: ${l.displayName}", "${KretaDate.dayLabel(l.start)}, ${KretaDate.time(l.start)}")
        }
        return local.copy(notifiedCancelIds = local.notifiedCancelIds + cancelled.map { it.id })
    }

    /**
     * Morning brief: sent once per school day by the background worker, at or after the chosen time
     * (WorkManager runs about hourly, so it can arrive up to an hour late).
     */
    fun morningBrief(ctx: Context, s: Snapshot, settings: Settings, now: Instant) {
        if (!settings.morningBrief) return
        val today = KretaDate.startOfDay(now)
        val key = KretaDate.queryString(today)
        if (settings.lastBriefDay == key) return
        val briefAt = today.plusSeconds(settings.morningMinutes * 60L)
        val firstToday = TodayLogic.lessons(now, s.lessons).firstOrNull { !it.isCancelled } ?: return
        if (now < briefAt || now >= firstToday.start) return
        val lessons = TodayLogic.lessons(now, s.lessons)
        val parts = mutableListOf("Első óra ${KretaDate.time(firstToday.start)}: ${firstToday.displayName}, ${firstToday.room}.")
        val tests = s.tests.filter { KretaDate.isSameDay(it.date, now) }
        if (tests.isNotEmpty()) parts += "Ma: " + tests.joinToString(", ") { "${it.subject.name} ${it.mode.lowercase()}" } + "."
        val hw = s.homework.filter { KretaDate.isSameDay(it.dueAt, now) }
        if (hw.isNotEmpty()) parts += "${hw.size} házi esedékes."
        val changes = lessons.count { it.isCancelled || it.isSubstituted }
        if (changes > 0) parts += "$changes változás az órarendben."
        post(ctx, CH_BRIEF, "brief-$key", "Reggeli összefoglaló", parts.joinToString(" "))
        settings.updateLastBriefDay(key)
    }

    /** Ongoing notification with a countdown to the end of the current lesson (Android's Live Activity). */
    @Suppress("MissingPermission")
    fun updateLiveLesson(ctx: Context, s: Snapshot, settings: Settings, now: Instant) {
        val nm = NotificationManagerCompat.from(ctx)
        val phase = TodayLogic.phase(now, s.lessons)
        if (!settings.liveLesson || !allowed(ctx) || phase !is LessonPhase.InLesson) { nm.cancel(LIVE_ID); return }
        val l = phase.lesson
        val next = TodayLogic.lessons(now, s.lessons).firstOrNull { it.start >= l.end && !it.isCancelled }
        val n = NotificationCompat.Builder(ctx, CH_LIVE)
            .setSmallIcon(R.drawable.ic_notify)
            .setColor(0xFFF4E04D.toInt())
            .setContentTitle("${l.number?.let { "$it. óra · " } ?: ""}${l.displayName}")
            .setContentText(next?.let { "Utána: ${it.displayName} · ${it.room} · ${KretaDate.time(it.start)}" } ?: "Ez az utolsó óra mára.")
            .setWhen(l.end.toEpochMilli())
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setTimeoutAfter(maxOf(1_000L, l.end.toEpochMilli() - now.toEpochMilli()))
            .setContentIntent(openApp(ctx))
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .build()
        runCatching { nm.notify(LIVE_ID, n) }
    }
}
