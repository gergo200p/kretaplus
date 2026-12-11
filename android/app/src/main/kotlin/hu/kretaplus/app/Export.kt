package hu.kretaplus.app

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import androidx.core.content.FileProvider
import hu.kretaplus.kit.KretaDate
import hu.kretaplus.kit.Lesson
import hu.kretaplus.kit.Snapshot
import hu.kretaplus.kit.TodayLogic
import java.io.File
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** Calendar export as an .ics file (opened by the calendar app, or shared), smart alarm via the Clock app. */
object Export {
    private val stamp = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC)
    private val day = DateTimeFormatter.ofPattern("yyyyMMdd").withZone(KretaDate.zone)

    private fun esc(s: String) = s.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace("\n", "\\n")

    fun ics(s: Snapshot, now: Instant, includeTimetable: Boolean): Pair<String, Int> {
        val out = StringBuilder("BEGIN:VCALENDAR\r\nVERSION:2.0\r\nPRODID:-//Kreta+//HU\r\nCALSCALE:GREGORIAN\r\n")
        var n = 0
        val today = KretaDate.startOfDay(now)
        fun event(uid: String, summary: String, desc: String, allDayOn: Instant?, start: Instant?, end: Instant?) {
            out.append("BEGIN:VEVENT\r\nUID:$uid@kretaplus\r\nDTSTAMP:${stamp.format(now)}\r\n")
            if (allDayOn != null) {
                out.append("DTSTART;VALUE=DATE:${day.format(allDayOn)}\r\nDTEND;VALUE=DATE:${day.format(KretaDate.addDays(1, allDayOn))}\r\n")
            } else {
                out.append("DTSTART:${stamp.format(start)}\r\nDTEND:${stamp.format(end)}\r\n")
            }
            out.append("SUMMARY:${esc(summary)}\r\nDESCRIPTION:${esc(desc)}\r\nEND:VEVENT\r\n")
            n++
        }
        for (t in s.tests.filter { it.date >= today }) {
            event("test-${t.id}", "${t.subject.name}: ${t.mode}", t.topic, t.date, null, null)
        }
        for (h in s.homework.filter { it.dueAt >= today }) {
            event("hw-${h.id}", "Házi: ${h.subject.name}", h.text, KretaDate.startOfDay(h.dueAt), null, null)
        }
        if (includeTimetable) {
            val until = KretaDate.addDays(14, today)
            for (l in s.lessons.filter { it.start >= today && it.start < until && !it.isCancelled }) {
                event("lesson-${l.id}", l.displayName, listOf(l.room, l.substituteTeacher ?: l.teacher).filter { it.isNotEmpty() }.joinToString(" · "), null, l.start, l.end)
            }
        }
        out.append("END:VCALENDAR\r\n")
        return out.toString() to n
    }

    /** Writes the calendar and opens it with whatever handles text/calendar (falls back to the share sheet). */
    fun exportCalendar(ctx: Context, s: Snapshot, now: Instant, includeTimetable: Boolean): String {
        val (text, n) = ics(s, now, includeTimetable)
        val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
        val f = File(dir, "kretaplus.ics").apply { writeText(text) }
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "text/calendar").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            ctx.startActivity(view)
            "$n esemény megnyitva a naptárban."
        } catch (_: ActivityNotFoundException) {
            val send = Intent(Intent.ACTION_SEND).setType("text/calendar").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            ctx.startActivity(Intent.createChooser(send, "Naptár exportálása").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "$n esemény — válaszd ki a naptárat."
        }
    }

    /**
     * Open homework as reminders (the Android stand-in for Apple Reminders): one short event per
     * homework at 18:00 the evening before it is due, with an alert at that time.
     */
    fun homeworkIcs(s: Snapshot, now: Instant, done: Set<String>): Pair<String, Int> {
        val out = StringBuilder("BEGIN:VCALENDAR\r\nVERSION:2.0\r\nPRODID:-//Kreta+//HU\r\nCALSCALE:GREGORIAN\r\n")
        var n = 0
        for (h in s.homework.filter { it.dueAt > now && it.id !in done }) {
            val at = KretaDate.addDays(-1, KretaDate.startOfDay(h.dueAt)).plusSeconds(18 * 3600L)
            val start = if (at > now) at else now.plusSeconds(600)
            out.append("BEGIN:VEVENT\r\nUID:hw-reminder-${h.id}@kretaplus\r\nDTSTAMP:${stamp.format(now)}\r\n")
            out.append("DTSTART:${stamp.format(start)}\r\nDTEND:${stamp.format(start.plusSeconds(900))}\r\n")
            out.append("SUMMARY:${esc("Házi: ${h.subject.name}")}\r\nDESCRIPTION:${esc(h.text + "\nHatáridő: " + KretaDate.dayLabel(h.dueAt))}\r\n")
            out.append("BEGIN:VALARM\r\nACTION:DISPLAY\r\nDESCRIPTION:${esc("Házi: ${h.subject.name}")}\r\nTRIGGER:PT0M\r\nEND:VALARM\r\nEND:VEVENT\r\n")
            n++
        }
        out.append("END:VCALENDAR\r\n")
        return out.toString() to n
    }

    fun exportHomeworkReminders(ctx: Context, s: Snapshot, now: Instant, done: Set<String>): String {
        val (text, n) = homeworkIcs(s, now, done)
        if (n == 0) return "Nincs nyitott házi."
        return openIcs(ctx, text, "kretaplus-hazi.ics", n)
    }

    private fun openIcs(ctx: Context, text: String, name: String, n: Int): String {
        val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
        val f = File(dir, name).apply { writeText(text) }
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "text/calendar").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            ctx.startActivity(view)
            "$n esemény megnyitva a naptárban."
        } catch (_: ActivityNotFoundException) {
            val send = Intent(Intent.ACTION_SEND).setType("text/calendar").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            ctx.startActivity(Intent.createChooser(send, "Naptár exportálása").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "$n esemény — válaszd ki a naptárat."
        }
    }

    /** First non-cancelled lesson of the next school day, and when to wake for it. */
    fun wakeTime(s: Snapshot, now: Instant, leadMinutes: Int): Pair<Instant, Lesson>? {
        val (_, lessons) = TodayLogic.nextSchoolDay(now, s.lessons) ?: return null
        val first = lessons.firstOrNull { !it.isCancelled } ?: return null
        return first.start.minusSeconds(leadMinutes * 60L) to first
    }

    /**
     * Hands the alarm to the Clock app. Android alarms are time-of-day alarms (they ring at the next
     * occurrence), so this is only offered when the wake time is within the next 24 hours.
     */
    fun setAlarm(ctx: Context, at: Instant, lesson: Lesson, now: Instant): String {
        if (at <= now) return "Ez az időpont már elmúlt."
        if (at.epochSecond - now.epochSecond > 24 * 3600) return "Az ébresztőt a tanítási nap előtti napon tudod beállítani."
        val z = KretaDate.local(at)
        val i = Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, z.hour)
            .putExtra(AlarmClock.EXTRA_MINUTES, z.minute)
            .putExtra(AlarmClock.EXTRA_MESSAGE, "Első óra ${KretaDate.time(lesson.start)}: ${lesson.displayName}")
            .putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try { ctx.startActivity(i); "Beállítva: ${KretaDate.dayLabel(at)} ${KretaDate.time(at)}" }
        catch (_: ActivityNotFoundException) { "Nincs óra alkalmazás, ami ébresztőt tudna állítani." }
    }

    fun sharePng(ctx: Context, files: List<File>) {
        val uris = ArrayList(files.map { FileProvider.getUriForFile(ctx, ctx.packageName + ".files", it) })
        val send = if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
        else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        send.setType("image/png").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(send, "Wrapped megosztása").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
