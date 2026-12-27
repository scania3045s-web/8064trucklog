package com.byeonghun.vehiclelog.util

import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale

/**
 * 금액·거리·날짜 표시 형식을 한 곳에서 관리합니다.
 */
object Formats {

    private val numberFormat: NumberFormat = NumberFormat.getNumberInstance(Locale.KOREA)

    private val displayDateFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("M월 d일 (E)", Locale.KOREAN)

    private val fullDateFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy년 M월 d일 (E)", Locale.KOREAN)

    /** 예: 1,250,000원, -30,000원 */
    fun won(amount: Long): String {
        val formatted = numberFormat.format(if (amount < 0) -amount else amount)
        return if (amount < 0) "-${formatted}원" else "${formatted}원"
    }

    /** 예: 120 km, 1,234 km */
    fun km(distance: Long): String = "${numberFormat.format(distance)} km"

    /** 숫자 문자열("1250000")을 천 단위 콤마가 들어간 문자열("1,250,000")로 바꿉니다. */
    fun formatDigitsWithCommas(digits: String): String {
        if (digits.isEmpty()) return ""
        val number = digits.toLongOrNull() ?: return digits
        return numberFormat.format(number)
    }

    fun parseDate(isoDate: String): LocalDate {
        return try {
            LocalDate.parse(isoDate)
        } catch (e: DateTimeParseException) {
            LocalDate.now()
        }
    }

    fun toIso(date: LocalDate): String = date.toString()

    /** 예: "12월 27일 (일)" */
    fun displayDate(isoDate: String): String = displayDateFormatter.format(parseDate(isoDate))

    /** 예: "2026년 12월 27일 (일)" */
    fun fullDate(isoDate: String): String = fullDateFormatter.format(parseDate(isoDate))

    /** 예: "2026년 12월" */
    fun monthTitle(month: YearMonth): String = "${month.year}년 ${month.monthValue}월"

    /** 월의 시작일(포함)과 다음 달 시작일(미포함)을 ISO 문자열로 반환합니다. */
    fun monthRange(month: YearMonth): Pair<String, String> =
        month.atDay(1).toString() to month.plusMonths(1).atDay(1).toString()

    /** Material3 DatePicker는 UTC 자정 기준 밀리초를 사용합니다. */
    fun dateToUtcMillis(isoDate: String): Long =
        parseDate(isoDate).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    fun utcMillisToIso(millis: Long): String =
        Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toString()

    fun yearMonthFromIso(isoDate: String): YearMonth = YearMonth.from(parseDate(isoDate))
}
