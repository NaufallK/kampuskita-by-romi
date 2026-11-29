package dev.ellis.kampuzzz.data

data class ScheduleItem(
    val day: String,
    val name: String,
    val className: String,
    val time: String,
    val room: String,
    val building: String,
    val lecturer: String,
)

data class CourseAttendance(
    val code: String,
    val name: String,
    val present: Int,
    val total: Int,
) {
    /** This ratio uses held meetings. It does not use the API percentage because that value counts meetings that did not occur. */
    val ratio: Float get() = if (total > 0) present.toFloat() / total else 0f
}

data class KhsRow(
    val name: String,
    val className: String,
    val sks: Int,
    val letter: String,
    val weight: Double,
)

data class Semester(
    val id: Int,
    val label: String,
    val year: Int,
    val isGenap: Boolean,
) {
    /** The position of the semester in the student's history. The count starts at 1. For example, 2025/2026 Ganjil for angkatan 2025 is semester 1. */
    fun ordinal(entryYear: Int): Int? {
        if (entryYear <= 0 || year <= 0) return null
        val n = (year - entryYear) * 2 + if (isGenap) 2 else 1
        return if (n in 1..30) n else null
    }
}

data class AttendanceMeeting(
    val date: String,
    val start: String,
    val end: String,
    val room: String,
    val presence: String,
)

data class SkpActivity(
    val semester: String,
    val name: String,
    val date: String,
    val score: String,
)
