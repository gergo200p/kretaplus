@file:UseSerializers(InstantSerializer::class)

package hu.kretaplus.kit

import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import java.time.Instant

// Clean domain models, serializable for the offline cache. KRÉTA's own JSON is decoded by the DTOs in Dto.kt.

@Serializable
data class Subject(val id: String, val name: String, val category: String) {
    /** Key used to group grades/lessons of the same subject. */
    val key: String get() = name.folded
}

@Serializable
enum class GradeType { MidYear, Quarter, HalfYear, EndOfYear, Other }

@Serializable
data class Grade(
    val id: String,
    /** When the grade was given (KeszitesDatuma) */
    val date: Instant,
    /** When it was entered into the system (RogzitesDatuma) */
    val recordedAt: Instant,
    val seenAt: Instant? = null,
    val subject: Subject,
    val topic: String?,
    /** e.g. "Írásbeli témazáró dolgozat" */
    val mode: String?,
    val type: GradeType,
    /** 1…5 for normal grades, null for text-only evaluations */
    val value: Int?,
    val textValue: String,
    val weightPercent: Int,
    val teacher: String,
) {
    val countsInAverage: Boolean get() = type == GradeType.MidYear && value != null && weightPercent > 0
}

@Serializable
enum class LessonState { Normal, Cancelled }

@Serializable
data class Lesson(
    val id: String,
    val date: Instant,
    val start: Instant,
    val end: Instant,
    val subject: Subject?,
    val name: String,
    val number: Int?,
    val teacher: String,
    val substituteTeacher: String?,
    val room: String,
    val topic: String?,
    val state: LessonState,
    val announcedTestId: String? = null,
    val homeworkId: String? = null,
    /** "Jelen", "Hianyzas", "Keses" when the lesson was registered */
    val presence: String? = null,
) {
    val isCancelled: Boolean get() = state == LessonState.Cancelled
    val isSubstituted: Boolean get() = !substituteTeacher.isNullOrEmpty()
    val displayName: String get() = subject?.name ?: name
}

@Serializable
data class AnnouncedTest(
    val id: String,
    val date: Instant,
    val announcedAt: Instant,
    val subject: Subject,
    val topic: String,
    val mode: String,
    val teacher: String,
    val lessonNumber: Int?,
)

@Serializable
data class Homework(
    val id: String,
    val subject: Subject,
    val teacher: String,
    val text: String,
    val postedAt: Instant,
    val dueAt: Instant,
)

@Serializable enum class AbsenceKind { Absence, Late }
@Serializable enum class Justification { Justified, Pending, Unjustified }

@Serializable
data class Absence(
    val id: String,
    val subject: Subject?,
    val date: Instant,
    val lessonStart: Instant?,
    val lessonEnd: Instant?,
    val lessonNumber: Int?,
    val kind: AbsenceKind,
    val justification: Justification,
    val justificationType: String?,
    val minutesLate: Int?,
    val teacher: String,
)

@Serializable
data class Note(val id: String, val title: String, val body: String, val date: Instant, val teacher: String, val kind: String)

@Serializable
data class Message(
    val id: String,
    val messageId: String,
    val isRead: Boolean,
    val sender: String,
    val senderTitle: String?,
    val subject: String,
    val sentAt: Instant,
    val body: String?,
    val attachmentNames: List<String>,
)

@Serializable
enum class CalendarDayKind { SchoolDay, SchoolBreak, NoTeachingWorkday, FirstDay, LastDay, SemesterEnd, Holiday, Other }

@Serializable
data class SchoolCalendarDay(val id: String, val date: Instant, val kind: CalendarDayKind, val label: String)

@Serializable
data class ClassAverage(val subjectKey: String, val studentAverage: Double?, val classAverage: Double?)

@Serializable
data class Student(
    val name: String,
    val schoolName: String,
    val instituteCode: String,
    val className: String?,
    /** oktatasiNevelesiFeladatUid needed for class averages */
    val educationTaskUid: String? = null,
) {
    /** Hungarian order: family name first. */
    val firstName: String get() = name.split(" ").let { if (it.size > 1) it[1] else name }
}

@Serializable
data class Institute(val code: String, val name: String, val city: String)

/** Everything we know about one account at one moment. Persisted as the offline cache. */
@Serializable
data class Snapshot(
    val student: Student,
    val grades: List<Grade> = emptyList(),
    val lessons: List<Lesson> = emptyList(),
    val tests: List<AnnouncedTest> = emptyList(),
    val homework: List<Homework> = emptyList(),
    val absences: List<Absence> = emptyList(),
    val notes: List<Note> = emptyList(),
    val messages: List<Message> = emptyList(),
    val calendar: List<SchoolCalendarDay> = emptyList(),
    val classAverages: List<ClassAverage> = emptyList(),
    val fetchedAt: Instant,
) {
    /**
     * Merge a freshly fetched window into the cache: items with the same id are replaced,
     * lessons in the fetched date range are replaced wholesale (handles deletions).
     */
    fun merging(fresh: Snapshot, lessonFrom: Instant?, lessonTo: Instant?): Snapshot {
        fun <T> union(old: List<T>, new: List<T>, id: (T) -> String): List<T> {
            val ids = new.map(id).toSet()
            return old.filter { id(it) !in ids } + new
        }
        val mergedLessons = if (lessonFrom != null && lessonTo != null) {
            lessons.filter { it.start < lessonFrom || it.start > lessonTo } + fresh.lessons
        } else union(lessons, fresh.lessons) { it.id }
        val oldBodies = messages.mapNotNull { m -> m.body?.let { m.id to it } }.toMap()
        return fresh.copy(
            lessons = mergedLessons.sortedBy { it.start },
            grades = union(grades, fresh.grades) { it.id }.sortedByDescending { it.date },
            tests = union(tests, fresh.tests) { it.id }.sortedBy { it.date },
            homework = union(homework, fresh.homework) { it.id }.sortedBy { it.dueAt },
            absences = union(absences, fresh.absences) { it.id }.sortedByDescending { it.date },
            notes = union(notes, fresh.notes) { it.id }.sortedByDescending { it.date },
            // Keep previously downloaded message bodies.
            messages = union(messages, fresh.messages) { it.id }.map { if (it.body == null) it.copy(body = oldBodies[it.id]) else it }
                .sortedByDescending { it.sentAt },
            calendar = fresh.calendar.ifEmpty { calendar },
            classAverages = fresh.classAverages.ifEmpty { classAverages },
        )
    }
}

@Serializable
data class AccountInfo(
    val id: String,
    val displayName: String,
    val instituteCode: String,
    val schoolName: String,
    val isDemo: Boolean,
) {
    companion object {
        fun id(instituteCode: String, username: String): String =
            Pkce.sha256Hex("${instituteCode.lowercase()}|${username.lowercase()}").take(16)
    }
}
