package hu.kretaplus.app

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import hu.kretaplus.app.widget.Widgets
import hu.kretaplus.kit.KretaDate
import hu.kretaplus.kit.Lesson
import hu.kretaplus.kit.Snapshot
import hu.kretaplus.kit.TodayLogic
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.Instant

/**
 * Everything that has to happen at a given time without the app open: the smart alarm, the
 * morning brief and the widget refresh at lesson boundaries. Re-planned after every sync, on boot
 * and whenever a setting changes.
 */
object Scheduler {
    const val ACTION_ALARM = "hu.kretaplus.app.ALARM"
    const val ACTION_ALARM_STOP = "hu.kretaplus.app.ALARM_STOP"
    const val ACTION_ALARM_SNOOZE = "hu.kretaplus.app.ALARM_SNOOZE"
    const val ACTION_BRIEF = "hu.kretaplus.app.BRIEF"
    const val ACTION_TICK = "hu.kretaplus.app.WIDGET_TICK"
    const val CH_ALARM = "alarm"
    const val ALARM_NOTIFICATION = 5151
    const val EXTRA_TITLE = "title"
    const val EXTRA_TEXT = "text"

    private fun am(ctx: Context) = ctx.getSystemService(AlarmManager::class.java)

    private fun pi(ctx: Context, action: String, code: Int, extras: Intent.() -> Unit = {}): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, code, Intent(ctx, SystemReceiver::class.java).setAction(action).apply(extras),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    fun canExact(ctx: Context): Boolean = Build.VERSION.SDK_INT < 31 || am(ctx).canScheduleExactAlarms()

    fun createChannel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        val ch = NotificationChannel(CH_ALARM, "Okos ébresztő", NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
            )
            enableVibration(true)
            setBypassDnd(true)
        }
        nm.createNotificationChannel(ch)
    }

    // ——— Plan ———

    fun replan(ctx: Context, model: AppModel) {
        if (model.isUiTest) return
        val s = model.snapshot
        planAlarm(ctx, s, model.settings, model.now)
        planBrief(ctx, model.settings, model.now)
        planTick(ctx, s, model.now)
    }

    /** First non-cancelled lesson that is still worth waking up for: today's if there is time, else the next school day's. */
    fun nextWake(s: Snapshot, now: Instant, leadMinutes: Int): Pair<Instant, Lesson>? {
        TodayLogic.lessons(now, s.lessons).firstOrNull { !it.isCancelled }?.let { first ->
            val at = first.start.minusSeconds(leadMinutes * 60L)
            if (at > now) return at to first
        }
        return Export.wakeTime(s, now, leadMinutes)
    }

    fun planAlarm(ctx: Context, s: Snapshot?, settings: Settings, now: Instant) {
        val op = pi(ctx, ACTION_ALARM, 10)
        val wake = if (settings.alarmEnabled && s != null) nextWake(s, now, settings.alarmLead) else null
        if (wake == null) {
            am(ctx).cancel(op)
            settings.updateNextAlarm("")
            return
        }
        val (at, lesson) = wake
        setAlarm(ctx, at.toEpochMilli(), op, lesson)
        val day = when (KretaDate.daysBetween(now, at)) { 0 -> "ma"; 1 -> "holnap"; else -> KretaDate.dayLabel(at) }
        settings.updateNextAlarm("$day ${KretaDate.time(at)} · első óra ${KretaDate.time(lesson.start)} ${lesson.displayName}")
    }

    private fun setAlarm(ctx: Context, atMillis: Long, op: PendingIntent, lesson: Lesson?) {
        val show = PendingIntent.getActivity(
            ctx, 11, Intent(ctx, MainActivity::class.java).putExtra("startTab", "more"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        runCatching {
            if (canExact(ctx)) am(ctx).setAlarmClock(AlarmManager.AlarmClockInfo(atMillis, show), op)
            else am(ctx).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, op)
            android.util.Log.i("KretaPlus", "alarm scheduled in ${(atMillis - System.currentTimeMillis() + 500) / 1000} s (exact=${canExact(ctx)})")
        }.onFailure { android.util.Log.w("KretaPlus", "alarm not scheduled: $it") }
    }

    /** Functional test only: the real alarm broadcast [seconds] from now, through the same AlarmManager path. */
    fun testAlarm(ctx: Context, seconds: Int) = setAlarm(ctx, System.currentTimeMillis() + seconds * 1000L, pi(ctx, ACTION_ALARM, 16), null)

    /** Android 14+: the full-screen alarm page needs this special permission (Settings → Apps → Kréta+). */
    fun canFullScreen(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 34 || ctx.getSystemService(NotificationManager::class.java)?.canUseFullScreenIntent() != false

    fun snooze(ctx: Context, minutes: Int = 5) {
        NotificationManagerCompat.from(ctx).cancel(ALARM_NOTIFICATION)
        setAlarm(ctx, System.currentTimeMillis() + minutes * 60_000L, pi(ctx, ACTION_ALARM, 12), null)
    }

    fun stopRinging(ctx: Context) {
        NotificationManagerCompat.from(ctx).cancel(ALARM_NOTIFICATION)
    }

    /** The morning brief: once a day at the chosen time (it only speaks on school days). */
    fun planBrief(ctx: Context, settings: Settings, now: Instant) {
        val op = pi(ctx, ACTION_BRIEF, 20)
        if (!settings.morningBrief) { am(ctx).cancel(op); return }
        var at = KretaDate.startOfDay(now).plusSeconds(settings.morningMinutes * 60L)
        if (at <= now) at = KretaDate.addDays(1, KretaDate.startOfDay(now)).plusSeconds(settings.morningMinutes * 60L)
        runCatching {
            if (canExact(ctx)) am(ctx).setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), op)
            else am(ctx).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), op)
        }
    }

    /** Widgets flip "now/next" at lesson boundaries (not waking the phone for it). */
    fun planTick(ctx: Context, s: Snapshot?, now: Instant) {
        val op = pi(ctx, ACTION_TICK, 30)
        val next = s?.lessons?.asSequence()?.flatMap { sequenceOf(it.start, it.end) }?.filter { it > now }?.minOrNull()
        val at = minOf(next ?: now.plusSeconds(3600), now.plusSeconds(3600))
        runCatching { am(ctx).set(AlarmManager.RTC, at.toEpochMilli() + 1000, op) }
    }

    // ——— Ring ———

    @Suppress("MissingPermission")
    fun ring(ctx: Context, model: AppModel) {
        val s = model.snapshot
        val first = s?.let { snap -> TodayLogic.lessons(model.now, snap.lessons).firstOrNull { !it.isCancelled && it.start > model.now } }
        val title = "Jó reggelt!"
        val text = first?.let { "Első óra ${KretaDate.time(it.start)}: ${it.displayName}${if (it.room.isNotEmpty()) " · ${it.room}" else ""}" } ?: "Ideje felkelni."
        val full = PendingIntent.getActivity(
            ctx, 13, Intent(ctx, AlarmActivity::class.java).putExtra(EXTRA_TITLE, title).putExtra(EXTRA_TEXT, text)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(ctx, CH_ALARM)
            .setSmallIcon(R.drawable.ic_notify)
            .setColor(0xFFF4E04D.toInt())
            .setContentTitle(title)
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setFullScreenIntent(full, true)
            .setContentIntent(full)
            .setOngoing(true)
            .addAction(0, "Szundi 5 perc", pi(ctx, ACTION_ALARM_SNOOZE, 14))
            .addAction(0, "Leállítás", pi(ctx, ACTION_ALARM_STOP, 15))
            .build()
        n.flags = n.flags or android.app.Notification.FLAG_INSISTENT
        runCatching { NotificationManagerCompat.from(ctx).notify(ALARM_NOTIFICATION, n) }
    }
}

/** Alarm, brief, widget tick, boot and app update all land here. */
class SystemReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val ctx = context.applicationContext
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Main).launch {
            try {
                val model = KretaPlusApp.model(ctx)
                if (model.phase == AppModel.Phase.Loading) model.bootstrap()
                when (intent.action) {
                    Scheduler.ACTION_ALARM -> { Scheduler.ring(ctx, model); Scheduler.planAlarm(ctx, model.snapshot, model.settings, model.now.plusSeconds(60)) }
                    Scheduler.ACTION_ALARM_STOP -> Scheduler.stopRinging(ctx)
                    Scheduler.ACTION_ALARM_SNOOZE -> Scheduler.snooze(ctx)
                    Scheduler.ACTION_BRIEF -> {
                        model.snapshot?.let { Notifier.morningBrief(ctx, it, model.settings, model.now) }
                        Scheduler.planBrief(ctx, model.settings, model.now.plusSeconds(60))
                    }
                    Scheduler.ACTION_TICK -> {
                        model.afterDataChange()
                        Scheduler.planTick(ctx, model.snapshot, model.now)
                    }
                    else -> { // BOOT_COMPLETED, MY_PACKAGE_REPLACED, alarm permission granted
                        Scheduler.replan(ctx, model)
                        Widgets.refresh(ctx)
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }
}
