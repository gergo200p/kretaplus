package hu.kretaplus.app

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.app.PendingIntent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import hu.kretaplus.kit.KretaDate
import hu.kretaplus.kit.Snapshot
import hu.kretaplus.kit.TodayLogic
import java.time.Instant

/** The three questions the iOS app answers through Siri, as answers on their own. */
object Answers {
    fun nextLesson(s: Snapshot, now: Instant): String {
        val current = s.lessons.firstOrNull { !it.isCancelled && it.start <= now && now < it.end }
        val next = s.lessons.filter { !it.isCancelled && it.start > now }.minByOrNull { it.start } ?: return "Nincs több óra a láthatáron."
        val day = if (KretaDate.isSameDay(next.start, now)) "" else KretaDate.dayLabel(next.start) + " "
        val room = if (next.room.isNotEmpty()) " · ${next.room}" else ""
        val now0 = current?.let { "Most: ${it.displayName}. " } ?: ""
        return "${now0}Következő: $day${KretaDate.time(next.start)} ${next.displayName}$room"
    }

    fun nextTest(s: Snapshot, now: Instant): String {
        val t = s.tests.filter { it.date >= KretaDate.startOfDay(now) }.minByOrNull { it.date } ?: return "Nincs bejelentett számonkérés."
        val d = KretaDate.daysBetween(now, t.date)
        val whenText = when (d) { 0 -> "ma"; 1 -> "holnap"; else -> "$d nap múlva (${KretaDate.dayLabel(t.date, false)})" }
        return "${t.subject.name} ${t.mode.lowercase()} $whenText${if (t.topic.isNotEmpty()) ": ${t.topic}" else ""}"
    }

    fun homeworkTomorrow(s: Snapshot, now: Instant, done: Set<String>): String {
        val target = TodayLogic.nextSchoolDay(now, s.lessons)?.first ?: KretaDate.addDays(1, KretaDate.startOfDay(now))
        val hw = s.homework.filter { KretaDate.isSameDay(it.dueAt, target) && it.id !in done }
        if (hw.isEmpty()) return "Nincs nyitott házi ${KretaDate.dayLabel(target, false)}-ra."
        return "${hw.size} házi: " + hw.joinToString(", ") { it.subject.name }
    }
}

/** Long-press shortcuts on the launcher icon. Their long labels carry the current answer. */
object Shortcuts {
    fun update(ctx: Context, s: Snapshot, now: Instant, done: Set<String>) {
        fun intent(tab: String, route: String? = null, inbox: String? = null) =
            Intent(ctx, MainActivity::class.java).setAction(Intent.ACTION_VIEW)
                .putExtra("startTab", tab).apply { route?.let { putExtra("route", it) }; inbox?.let { putExtra("inboxSection", it) } }
        fun sc(id: String, short: String, long: String, icon: Int, i: Intent) =
            ShortcutInfoCompat.Builder(ctx, id).setShortLabel(short).setLongLabel(long.take(90))
                .setIcon(IconCompat.createWithResource(ctx, icon)).setIntent(i).build()
        val list = listOf(
            sc("next-lesson", "Következő órám", Answers.nextLesson(s, now), R.drawable.ic_sc_lesson, intent("today")),
            sc("next-test", "Következő dolgozat", Answers.nextTest(s, now), R.drawable.ic_sc_test, intent("tests", route = "firstTest")),
            sc("homework", "Holnapi házi", Answers.homeworkTomorrow(s, now, done), R.drawable.ic_sc_homework, intent("inbox", inbox = "Homework")),
        )
        runCatching { ShortcutManagerCompat.setDynamicShortcuts(ctx, list) }
    }
}

/** Quick Settings tile: opens today's timetable; the subtitle shows the next lesson. */
class TimetableTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        val tile = qsTile ?: return
        val model = KretaPlusApp.model(applicationContext)
        if (model.phase == AppModel.Phase.Loading) model.bootstrap()
        tile.label = getString(R.string.tile_label)
        tile.icon = Icon.createWithResource(this, R.drawable.ic_tile_timetable)
        tile.state = Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= 29) {
            val s = model.snapshot
            val now = Instant.now()
            tile.subtitle = s?.lessons?.filter { !it.isCancelled && it.end > now }?.minByOrNull { it.start }
                ?.let { "${KretaDate.time(it.start)} ${it.displayName}" } ?: "Kréta+"
        }
        tile.updateTile()
    }

    override fun onClick() {
        super.onClick()
        val i = Intent(this, MainActivity::class.java).putExtra("startTab", "today").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 40, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        } else {
            @Suppress("DEPRECATION", "StartActivityAndCollapseDeprecated")
            startActivityAndCollapse(i)
        }
    }
}

/** Alternate launcher icons (Tinta, Papír, Szövegkiemelő) as activity aliases. */
object AppIcons {
    val all = listOf("Ink" to "Tinta", "Paper" to "Papír", "Highlighter" to "Szövegkiemelő")

    fun apply(ctx: Context, name: String) {
        val pm = ctx.packageManager
        for ((n, _) in all) {
            val state = if (n == name) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            pm.setComponentEnabledSetting(ComponentName(ctx.packageName, "hu.kretaplus.app.Launcher$n"), state, PackageManager.DONT_KILL_APP)
        }
    }

    fun preview(name: String): Int = when (name) {
        "Paper" -> R.mipmap.ic_launcher_paper_bg
        "Highlighter" -> R.mipmap.ic_launcher_highlighter_bg
        else -> R.mipmap.ic_launcher_ink_bg
    }
}
