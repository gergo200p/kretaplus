package hu.kretaplus.app

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Small user preferences, backed by SharedPreferences and mirrored into Compose state so the UI
 * recomposes when they change. With no context (screenshots, previews) they live in memory only.
 */
class Settings(context: Context?) {
    private val prefs: SharedPreferences? = context?.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private fun str(key: String, def: String) = prefs?.getString(key, def) ?: def
    private fun bool(key: String, def: Boolean) = prefs?.getBoolean(key, def) ?: def
    private fun int(key: String, def: Int) = prefs?.getInt(key, def) ?: def

    var accent by mutableStateOf(str("accent", "RedPen"))
        private set
    var gradeReveal by mutableStateOf(bool("gradeReveal", true))
        private set
    var morningBrief by mutableStateOf(bool("morningBrief", true))
        private set
    var morningMinutes by mutableIntStateOf(int("morningBriefMinutes", 390))
        private set
    var notifyGrades by mutableStateOf(bool("notifyGrades", true))
        private set
    var notifyTests by mutableStateOf(bool("notifyTests", true))
        private set
    var notifyCancel by mutableStateOf(bool("notifyCancel", true))
        private set
    var liveLesson by mutableStateOf(bool("liveLesson", true))
        private set
    var alarmLead by mutableIntStateOf(int("alarmLead", 75))
        private set
    /** Revision steps ticked off, `id|id|…` (shared by the Today tab and the test page). */
    var revisionDone by mutableStateOf(str("revisionDone", ""))
        private set
    var doneHomework by mutableStateOf(str("doneHomework", ""))
        private set
    var lastBriefDay by mutableStateOf(str("lastBriefDay", ""))
        private set
    /** Smart alarm: rings [alarmLead] minutes before the first lesson of the next school day. */
    var alarmEnabled by mutableStateOf(bool("alarmEnabled", false))
        private set
    /** Human-readable next alarm ("holnap 6:45 · Matematika"), written by the scheduler. */
    var nextAlarm by mutableStateOf(str("nextAlarm", ""))
        private set
    var biometricLock by mutableStateOf(bool("biometricLock", false))
        private set
    /** Launcher icon: Ink, Paper or Highlighter. */
    var appIcon by mutableStateOf(str("appIcon", "Ink"))
        private set

    fun updateAccent(v: String) { accent = v; prefs?.edit()?.putString("accent", v)?.apply() }
    fun updateGradeReveal(v: Boolean) { gradeReveal = v; prefs?.edit()?.putBoolean("gradeReveal", v)?.apply() }
    fun updateMorningBrief(v: Boolean) { morningBrief = v; prefs?.edit()?.putBoolean("morningBrief", v)?.apply() }
    fun updateMorningMinutes(v: Int) { morningMinutes = v; prefs?.edit()?.putInt("morningBriefMinutes", v)?.apply() }
    fun updateNotifyGrades(v: Boolean) { notifyGrades = v; prefs?.edit()?.putBoolean("notifyGrades", v)?.apply() }
    fun updateNotifyTests(v: Boolean) { notifyTests = v; prefs?.edit()?.putBoolean("notifyTests", v)?.apply() }
    fun updateNotifyCancel(v: Boolean) { notifyCancel = v; prefs?.edit()?.putBoolean("notifyCancel", v)?.apply() }
    fun updateLiveLesson(v: Boolean) { liveLesson = v; prefs?.edit()?.putBoolean("liveLesson", v)?.apply() }
    fun updateAlarmLead(v: Int) { alarmLead = v; prefs?.edit()?.putInt("alarmLead", v)?.apply() }
    fun updateRevisionDone(v: String) { revisionDone = v; prefs?.edit()?.putString("revisionDone", v)?.apply() }
    fun updateDoneHomework(v: String) { doneHomework = v; prefs?.edit()?.putString("doneHomework", v)?.apply() }
    fun updateAlarmEnabled(v: Boolean) { alarmEnabled = v; prefs?.edit()?.putBoolean("alarmEnabled", v)?.apply() }
    fun updateNextAlarm(v: String) { nextAlarm = v; prefs?.edit()?.putString("nextAlarm", v)?.apply() }
    fun updateBiometricLock(v: Boolean) { biometricLock = v; prefs?.edit()?.putBoolean("biometricLock", v)?.apply() }
    fun updateAppIcon(v: String) { appIcon = v; prefs?.edit()?.putString("appIcon", v)?.apply() }
    fun updateLastBriefDay(v: String) { lastBriefDay = v; prefs?.edit()?.putString("lastBriefDay", v)?.apply() }

    fun string(key: String): String? = prefs?.getString(key, null)
    fun putString(key: String, v: String?) { prefs?.edit()?.apply { if (v == null) remove(key) else putString(key, v) }?.apply() }
}
