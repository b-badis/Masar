package com.morched.data.places

import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Lecture simplifiée du format OSM `opening_hours` (formes les plus courantes).
 * Renvoie null quand le format n'est pas compris : le lieu est alors affiché « horaires inconnus »,
 * jamais exclu à tort.
 */
object OpeningHours {

    private val DAYS = listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su")
    private val TIME_RANGE = Regex("""^(\d{1,2}):(\d{2})-(\d{1,2}):(\d{2})$""")

    fun isOpen(spec: String?, at: LocalDateTime): Boolean? {
        val text = spec?.trim()?.ifEmpty { null } ?: return null
        if (text == "24/7") return true
        val rules = text.split(";").map { it.trim() }.filter { it.isNotEmpty() }
        var result: Boolean? = null
        for (rule in rules) {
            val parsed = parseRule(rule) ?: return null
            if (at.dayOfWeek in parsed.days) {
                // Les règles suivantes remplacent les précédentes pour les jours concernés (sémantique OSM).
                result = parsed.isOff.not() && parsed.ranges.any { it.contains(at.toLocalTime()) }
            }
        }
        return result ?: false
    }

    private data class Rule(val days: Set<DayOfWeek>, val ranges: List<TimeRange>, val isOff: Boolean)

    private data class TimeRange(val start: LocalTime, val end: LocalTime?) {
        /** end = null signifie minuit (24:00). */
        fun contains(time: LocalTime): Boolean = when {
            end == null -> !time.isBefore(start)
            end.isAfter(start) -> !time.isBefore(start) && time.isBefore(end)
            // Plage qui passe minuit (ex. 18:00-02:00).
            else -> !time.isBefore(start) || time.isBefore(end)
        }
    }

    @Suppress("ReturnCount") // Analyseur : chaque forme invalide sort immédiatement.
    private fun parseRule(rule: String): Rule? {
        val parts = rule.split(Regex("\\s+"), limit = 2)
        val (daysPart, timesPart) = if (parts[0].first().isDigit()) {
            "Mo-Su" to rule
        } else {
            parts[0] to parts.getOrElse(1) { "" }
        }
        val days = parseDays(daysPart) ?: return null
        val times = timesPart.trim()
        if (times == "off" || times == "closed") return Rule(days, emptyList(), isOff = true)
        if (times.isEmpty()) return Rule(days, listOf(TimeRange(LocalTime.MIDNIGHT, null)), isOff = false)
        val ranges = times.split(",").map { parseRange(it.trim()) ?: return null }
        return Rule(days, ranges, isOff = false)
    }

    private fun parseDays(text: String): Set<DayOfWeek>? {
        val result = mutableSetOf<DayOfWeek>()
        for (token in text.split(",")) {
            result += parseDayToken(token) ?: return null
        }
        return result
    }

    /** « Mo » ou « Mo-Fr » (y compris une plage qui boucle, comme « Fr-Mo »). */
    private fun parseDayToken(token: String): Set<DayOfWeek>? {
        val range = token.split("-")
        val start = DAYS.indexOf(range.first()).takeIf { it >= 0 } ?: return null
        val end = if (range.size == 2) DAYS.indexOf(range[1]).takeIf { it >= 0 } ?: return null else start
        if (range.size > 2) return null
        val length = (end - start + DAYS.size) % DAYS.size
        return (0..length).map { DayOfWeek.of((start + it) % DAYS.size + 1) }.toSet()
    }

    private fun parseRange(text: String): TimeRange? {
        val values = TIME_RANGE.matchEntire(text)?.groupValues?.drop(1)?.map { it.toInt() } ?: return null
        val (startHour, startMinute, endHour) = values
        val endMinute = values.last()
        val start = LocalTime.of(startHour % HOURS_PER_DAY, startMinute)
        val end = if (endHour >= HOURS_PER_DAY) null else LocalTime.of(endHour, endMinute)
        return TimeRange(start, end)
    }

    private const val HOURS_PER_DAY = 24
}
