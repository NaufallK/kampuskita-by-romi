package dev.ellis.kampuzzz.data

/**
 * Cybercampus sends SKP dates in different formats. Examples are 2025-08-02, 13-NOV-25, and
 * 2025-09-10. This object converts each date to one display format. The raw string does not go
 * to the screen.
 */
object Dates {
    private val months = listOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des")

    private val byName =
        mapOf(
            "jan" to 1,
            "feb" to 2,
            "mar" to 3,
            "apr" to 4,
            "may" to 5,
            "mei" to 5,
            "jun" to 6,
            "jul" to 7,
            "aug" to 8,
            "agu" to 8,
            "agt" to 8,
            "sep" to 9,
            "oct" to 10,
            "okt" to 10,
            "nov" to 11,
            "dec" to 12,
            "des" to 12,
        )

    private val isoPattern = Regex("^(\\d{4})-(\\d{1,2})-(\\d{1,2})$")
    private val namedMonthPattern = Regex("^(\\d{1,2})[-/ ]([A-Za-z]{3,})[-/ ](\\d{2,4})$")
    private val slashPattern = Regex("^(\\d{1,2})/(\\d{1,2})/(\\d{2,4})$")

    fun display(raw: String): String {
        val text = raw.trim()
        if (text.isEmpty()) return ""
        val parts = parse(text) ?: return text
        val (year, month, day) = parts
        if (month !in 1..12) return text
        return "$day ${months[month - 1]} $year"
    }

    private fun parse(text: String): Triple<Int, Int, Int>? {
        isoPattern.find(text)?.let { m ->
            return Triple(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())
        }
        namedMonthPattern.find(text)?.let { m ->
            val month = byName[m.groupValues[2].lowercase().take(3)] ?: return null
            return Triple(fullYear(m.groupValues[3]), month, m.groupValues[1].toInt())
        }
        slashPattern.find(text)?.let { m ->
            return Triple(fullYear(m.groupValues[3]), m.groupValues[2].toInt(), m.groupValues[1].toInt())
        }
        return null
    }

    private val iso = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
    private val weekdays = listOf("Min", "Sen", "Sel", "Rab", "Kam", "Jum", "Sab")
    private val fullWeekdays = listOf("Minggu", "Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu")

    private fun calendar(isoDate: String): java.util.Calendar? =
        runCatching {
            val date = iso.parse(isoDate) ?: return null
            java.util.Calendar
                .getInstance()
                .apply { time = date }
        }.getOrNull()

    fun dayOfMonth(isoDate: String): String = calendar(isoDate)?.get(java.util.Calendar.DAY_OF_MONTH)?.toString().orEmpty()

    fun weekday(isoDate: String): String {
        val index = calendar(isoDate)?.get(java.util.Calendar.DAY_OF_WEEK)?.minus(1) ?: return ""
        return weekdays.getOrElse(index) { "" }
    }

    /** Returns the full weekday name for a date that [display] accepts. */
    fun weekdayFullOf(raw: String): String {
        val (year, month, day) = parse(raw.trim()) ?: return ""
        val calendar =
            java.util.Calendar.getInstance().apply {
                set(year, month - 1, day)
            }
        val index = calendar.get(java.util.Calendar.DAY_OF_WEEK) - 1
        return fullWeekdays.getOrElse(index) { "" }
    }

    fun sortKey(raw: String): Long {
        val (year, month, day) = parse(raw.trim()) ?: return Long.MAX_VALUE
        val calendar =
            java.util.Calendar.getInstance().apply {
                clear()
                set(year, month - 1, day)
            }
        return calendar.timeInMillis
    }

    private fun fullYear(raw: String): Int {
        val value = raw.toInt()
        return if (value < 100) 2000 + value else value
    }
}
