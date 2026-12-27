package com.byeonghun.vehiclelog.ocr

import java.math.BigDecimal
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

/**
 * OCR로 읽은 텍스트 한 줄과 화면상의 위치(픽셀 좌표).
 * ML Kit 의 [com.google.mlkit.vision.text.Text.Line.boundingBox] 를 옮겨 담습니다.
 * 좌표가 없으면(단위 테스트의 글자 목록 등) 0 으로 둡니다.
 */
data class OcrLine(
    val text: String,
    val left: Int = 0,
    val top: Int = 0,
    val right: Int = 0,
    val bottom: Int = 0,
) {
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f
    val height: Int get() = bottom - top
}

/**
 * 스카니아 트럭 계기판 LCD에서 읽어낸 값.
 * 못 읽은 항목은 null 이며, [date] 는 사진 워터마크의 날짜(YYYY-MM-DD)입니다.
 */
data class DashboardOcrResult(
    val totKm: Double? = null,
    val avgSpeedKmh: Double? = null,
    val avgFuelKmPerL: Double? = null,
    val tripTKm: Double? = null,
    val date: String? = null,
    val rawLines: List<String> = emptyList(),
) {
    /** 주행거리·평균속도·평균연비·T 중 하나라도 읽었는지 (날짜·원문 줄은 제외) */
    val hasNumbers: Boolean
        get() = totKm != null || avgSpeedKmh != null || avgFuelKmPerL != null || tripTKm != null

    val hasAnyValue: Boolean
        get() = hasNumbers || date != null
}

/** OCR 결과 숫자를 화면·메모에 쓰는 문자열로 바꿉니다. */
object DashboardOcrFormat {
    /** 512.5 → "512.5", 48.0 → "48", 3456.50 → "3456.5" */
    fun number(value: Double): String {
        if (value.isNaN() || value.isInfinite()) return ""
        return if (value == Math.floor(value) && abs(value) < 1e15) {
            value.toLong().toString()
        } else {
            BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()
        }
    }

    /** 평균연비는 소수 둘째 자리까지 보여 줍니다. 4.2 → "4.20" */
    fun fuel(value: Double): String = String.format(Locale.US, "%.2f", value)
}

/**
 * 스카니아 계기판 LCD 전용 파서 (v1.3).
 *
 * 사진에서 읽히는 대표 항목 (아래는 이해를 돕기 위한 가짜 예시 수치):
 * - `TOT 512.5 km`  → 주행거리 [DashboardOcrResult.totKm]
 * - `AVE 48 km/h`   → 평균 속도 [DashboardOcrResult.avgSpeedKmh]
 * - `AVE 4.25 km/l` → 평균 연비 [DashboardOcrResult.avgFuelKmPerL]  (상단 순간연비 `1.8 km/l` 는 AVE 라벨이 없어 제외)
 * - `T 3456.5km`    → 트립/누적 [DashboardOcrResult.tripTKm]
 * - `2025. 3. 18. 오후 2:05:11` → 날짜 [DashboardOcrResult.date]
 *
 * ML Kit 은 라벨(`TOT`, `AVE`, `T`)과 숫자를 한 줄로 묶어 주기도 하고(예: "TOT 512.5 km")
 * 아이콘 때문에 다른 줄로 나누기도 합니다. 그래서 같은 줄의 라벨을 먼저 보고,
 * 라벨이 없으면 같은 행(y 좌표가 가까운 왼쪽 줄)에 있는 라벨과 위치로 연결합니다.
 */
object DashboardOcrParser {

    private enum class UnitKind { KMH, KML, KM }

    private enum class LabelKind { TOT, AVE, T }

    private data class Token(
        val value: Double,
        val rawNumber: String,
        val unit: UnitKind,
        val lineIndex: Int,
        val box: OcrLine,
        var label: LabelKind?,
    )

    private data class LabelLine(
        val kind: LabelKind,
        val box: OcrLine,
        val lineIndex: Int,
        val endIndex: Int,
    )

    // 숫자 + 단위. km/h 와 km/l(소문자 l·대문자 I·숫자 1 오인식 허용)을 km 보다 먼저 잡습니다.
    // 단위의 m 은 n/r 로 잘못 읽히는 경우가 있어 함께 허용합니다. (kn, kr)
    private val VALUE_REGEX = Regex(
        """(\d[\d,]*(?:\.\d+)?)\s*(k[mrn]\s*/\s*h|k[mrn]\s*/\s*[lI1]|k[mrn])(?![A-Za-z])""",
        RegexOption.IGNORE_CASE,
    )

    // 라벨은 줄 맨 앞(기호·아이콘 문자 뒤)에 옵니다.
    private val TOT_REGEX = Regex("""^T[O0]T(?![A-Za-z])""")
    private val AVE_REGEX = Regex("""^AV[EF](?![A-Za-z])""")
    // TOT 와 구분되는 한 글자 T 라벨 (예: "T 3456.5km", "T3456.5km")
    private val T_REGEX = Regex("""^T(?!OT)(?![A-Za-z])""")

    // 2025. 3. 18. / 2025-03-18 / 2025/03/18 모양의 날짜
    private val DATE_REGEX = Regex("""(\d{4})\s*[.\-/]\s*(\d{1,2})\s*[.\-/]\s*(\d{1,2})(?!\d)""")

    /**
     * OCR 줄 목록(좌표 포함)을 계기판 값으로 해석합니다.
     * 확인되지 않는 항목은 null 로 둡니다. (추측으로 채우지 않습니다)
     */
    fun parse(lines: List<OcrLine>): DashboardOcrResult {
        val cleanLines = lines.filter { it.text.isNotBlank() }
        val rawLines = cleanLines.map { it.text.trim() }
        if (cleanLines.isEmpty()) return DashboardOcrResult(rawLines = rawLines)

        val date = parseDate(cleanLines)
        val labelLines = ArrayList<LabelLine>()
        cleanLines.forEachIndexed { index, line ->
            val found = detectLabel(line.text) ?: return@forEachIndexed
            labelLines.add(LabelLine(found.first, line, index, found.second))
        }

        val tokens = ArrayList<Token>()
        cleanLines.forEachIndexed { index, line ->
            val labelInfo = detectLabel(line.text)
            VALUE_REGEX.findAll(line.text).forEach { match ->
                val rawNumber = match.groupValues[1]
                val value = rawNumber.replace(",", "").toDoubleOrNull() ?: return@forEach
                val unit = classifyUnit(match.groupValues[2])
                var label: LabelKind? = null
                if (labelInfo != null && match.range.first >= labelInfo.second - 1) {
                    label = labelInfo.first
                }
                tokens.add(Token(value, rawNumber, unit, index, line, label))
            }
        }

        // 같은 줄에 라벨이 없던 숫자는 같은 행(y 가까움) 왼쪽의 라벨 줄과 연결합니다.
        tokens.filter { it.label == null }.forEach { token ->
            val best = labelLines
                .filter { it.lineIndex != token.lineIndex }
                .filter { it.box.centerX < token.box.centerX }
                .filter { abs(it.box.centerY - token.box.centerY) <= SAME_ROW_RATIO * max(it.box.height, token.box.height) }
                .minByOrNull { abs(it.box.centerY - token.box.centerY) + 0.02f * abs(it.box.centerX - token.box.centerX) }
            if (best != null) token.label = best.kind
        }

        val plainKm = tokens.filter { it.unit == UnitKind.KM }

        // 주행거리(TOT): TOT 라벨에 붙은 km. 없으면 T(누적)를 제외한 km 중 가장 큰 값.
        val totKm = plainKm
            .filter { it.label == LabelKind.TOT }
            .maxByOrNull { it.value }?.value
            ?: plainKm
                .filter { it.label != LabelKind.T }
                .maxByOrNull { it.value }?.value

        // 트립/누적(T): 한 글자 T 라벨에 붙은 km
        val tripTKm = plainKm
            .filter { it.label == LabelKind.T }
            .maxByOrNull { it.value }?.value

        // 평균 속도: AVE + km/h. 하나뿐이면 그것, 여러 개면 AVE 라벨 우선.
        val speedTokens = tokens.filter { it.unit == UnitKind.KMH }
        val avgSpeedKmh = speedTokens.firstOrNull { it.label == LabelKind.AVE }?.value
            ?: speedTokens.maxByOrNull { it.value }?.value

        // 평균 연비: AVE + km/l 우선, 없으면 소수 둘째 자리, 없으면 화면 아래쪽 값.
        val avgFuelKmPerL = pickAverageFuel(tokens.filter { it.unit == UnitKind.KML })

        return DashboardOcrResult(
            totKm = totKm,
            avgSpeedKmh = avgSpeedKmh,
            avgFuelKmPerL = avgFuelKmPerL,
            tripTKm = tripTKm,
            date = date,
            rawLines = rawLines,
        )
    }

    /**
     * 좌표 없이 글자 줄만 있을 때의 편의 함수입니다.
     * 줄마다 가상의 행 좌표를 붙여 [parse] 를 호출합니다. (단위 테스트·빠른 확인용)
     */
    fun parseTexts(textLines: List<String>): DashboardOcrResult {
        val lines = textLines.mapIndexed { index, text ->
            val top = index * 100
            OcrLine(text = text, left = 0, top = top, right = 1000, bottom = top + 50)
        }
        return parse(lines)
    }

    private fun pickAverageFuel(fuelTokens: List<Token>): Double? {
        if (fuelTokens.isEmpty()) return null
        val aveTokens = fuelTokens.filter { it.label == LabelKind.AVE }
        if (aveTokens.isNotEmpty()) return aveTokens.maxByOrNull { it.value }?.value
        if (fuelTokens.size == 1) return fuelTokens.first().value

        // 순간연비(예: 1.8)와 평균연비(예: 4.25)가 함께 읽힌 경우:
        // 소수 둘째 자리까지 표시된 값 → 화면 아래쪽 값 순으로 평균연비를 고릅니다.
        val withTwoDecimals = fuelTokens.filter { decimalPlaces(it.rawNumber) >= 2 }
        val pool = if (withTwoDecimals.isNotEmpty()) withTwoDecimals else fuelTokens
        return pool.maxByOrNull { it.box.centerY }?.value
    }

    private fun classifyUnit(unitText: String): UnitKind {
        val compact = unitText.lowercase().replace(" ", "")
        return when {
            compact.contains('/') && compact.endsWith("h") -> UnitKind.KMH
            compact.contains('/') -> UnitKind.KML
            else -> UnitKind.KM
        }
    }

    private fun decimalPlaces(rawNumber: String): Int {
        val dot = rawNumber.indexOf('.')
        return if (dot < 0) 0 else rawNumber.length - dot - 1
    }

    /** 줄 맨 앞 라벨과 라벨이 끝나는 위치(원문 인덱스, exclusive)를 돌려줍니다. */
    private fun detectLabel(text: String): Pair<LabelKind, Int>? {
        val start = text.indexOfFirst { it.isLetter() }
        if (start < 0) return null
        val upper = text.substring(start).uppercase(Locale.US)
        val candidates = listOf(
            LabelKind.TOT to TOT_REGEX,
            LabelKind.AVE to AVE_REGEX,
            LabelKind.T to T_REGEX,
        )
        for ((kind, regex) in candidates) {
            val match = regex.find(upper) ?: continue
            if (match.range.first == 0) return kind to (start + match.range.last + 1)
        }
        return null
    }

    private fun parseDate(lines: List<OcrLine>): String? {
        for (line in lines) {
            for (match in DATE_REGEX.findAll(line.text)) {
                val year = match.groupValues[1].toIntOrNull() ?: continue
                val month = match.groupValues[2].toIntOrNull() ?: continue
                val day = match.groupValues[3].toIntOrNull() ?: continue
                if (year !in 2000..2100) continue
                val iso = try {
                    LocalDate.of(year, month, day).toString()
                } catch (e: Exception) {
                    continue
                }
                return iso
            }
        }
        return null
    }

    /** 같은 줄로 볼 세로 중심 거리 비율 (줄 높이 대비) */
    private const val SAME_ROW_RATIO = 0.7f
}
