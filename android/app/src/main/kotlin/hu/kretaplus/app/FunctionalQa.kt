package hu.kretaplus.app

import android.content.Context
import android.os.Bundle
import android.util.Log
import hu.kretaplus.kit.KretaDate
import hu.kretaplus.kit.LessonState
import hu.kretaplus.kit.TodayLogic

/**
 * Hooks for the on-device functional test (scripts/android/functional.sh), only together with the
 * `uitest` launch flag. Each runs the app's real code path; the test then checks the result from
 * outside (dumpsys, the UI tree), the way a user would see it.
 *
 * - `qaAlarmIn` (seconds): a real alarm through AlarmManager → SystemReceiver → ring().
 * - `qaServices`: the background jobs on demand: live-lesson notification, launcher shortcuts,
 *   morning brief, and the change notifications for a sync that brought two new grades, a new
 *   test and a cancelled lesson.
 */
object FunctionalQa {
    private const val TAG = "KretaPlusQA"

    fun run(ctx: Context, model: AppModel, e: Bundle) {
        e.getInt("qaAlarmIn", 0).takeIf { it > 0 }?.let {
            Scheduler.testAlarm(ctx, it)
            Log.i(TAG, "test alarm in $it s")
        }
        if (e.getBoolean("qaServices", false)) services(ctx, model)
    }

    private fun services(ctx: Context, model: AppModel) {
        val s = model.snapshot ?: run { Log.w(TAG, "no snapshot"); return }
        val now = model.now
        val st = model.settings
        Notifier.updateLiveLesson(ctx, s, st, now)
        Shortcuts.update(ctx, s, now, model.doneHomework)

        // Morning brief: as if the worker ran a minute before today's first lesson.
        st.updateLastBriefDay("")
        TodayLogic.lessons(now, s.lessons).firstOrNull { !it.isCancelled }?.let { first ->
            Notifier.morningBrief(ctx, s, st, first.start.minusSeconds(60))
        }

        // A sync that brought the two newest grades, the newest upcoming test and today's cancellations.
        val newGrades = s.grades.sortedByDescending { it.recordedAt }.take(2).map { it.id }.toSet()
        val newTest = s.tests.filter { it.date >= KretaDate.startOfDay(now) }.maxByOrNull { it.date }?.id
        val old = s.copy(
            grades = s.grades.filter { it.id !in newGrades },
            tests = s.tests.filter { it.id != newTest },
            lessons = s.lessons.map { if (it.isCancelled) it.copy(state = LessonState.Normal) else it },
        )
        val seen = Notifier.markAllSeen(old, model.local)
        Notifier.notifyChanges(ctx, old, s, seen, st, now)
        Log.i(TAG, "services done: grades=${newGrades.size} test=${newTest != null} cancelled=${s.lessons.count { it.isCancelled && it.start > now }}")
    }
}
