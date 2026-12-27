package com.byeonghun.vehiclelog.util

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.byeonghun.vehiclelog.data.VehicleLog
import java.io.File
import java.time.YearMonth
import java.util.Locale

/**
 * 차량일지를 CSV 파일로 만들어 공유 Intent를 생성합니다.
 * - UTF-8 BOM(\uFEFF)을 앞에 붙여 엑셀에서 한글이 깨지지 않게 합니다.
 * - 파일은 cacheDir/exports/ 에 저장하고 FileProvider로 안전하게 공유합니다.
 * - v1.1: 기존 11개 컬럼 뒤에 GPS 관련 컬럼 5개를 덧붙입니다. (기존 엑셀 서식·자동화와 호환 유지)
 * - v1.2: 기존 16개 컬럼은 그대로 두고 뒤에 거래처·운임(공급가)·부가세구분·부가세(원)·청구합계(원) 5개를 덧붙입니다.
 */
object CsvExporter {

    private const val UTF8_BOM = "\uFEFF"

    private val headers = listOf(
        "번호", "날짜", "차량번호", "구간/용도", "시작km", "종료km", "주행거리(km)",
        "주유비(원)", "기타경비(원)", "경비합계(원)", "메모",
        "GPS측정", "GPS출발", "GPS도착", "GPS거리(m)", "GPS포인트수",
        "거래처", "운임(공급가)", "부가세구분", "부가세(원)", "청구합계(원)",
    )

    fun buildCsv(logs: List<VehicleLog>): String {
        val builder = StringBuilder()
        builder.append(UTF8_BOM)
        builder.append(headers.joinToString(separator = ",") { escape(it) }).append("\r\n")
        logs.forEachIndexed { index, log ->
            val gps = log.gpsMeasured
            val row = listOf(
                (index + 1).toString(),
                log.date,
                log.vehicleNo,
                log.route,
                if (log.startKm > 0L) log.startKm.toString() else "",
                if (log.endKm > 0L) log.endKm.toString() else "",
                log.distanceKm.toString(),
                log.fuelCost.toString(),
                log.otherCost.toString(),
                log.expenseTotal.toString(),
                log.memo,
                if (gps) "Y" else "",
                if (gps && log.gpsStartAt > 0L) Formats.dateTimeFromMillis(log.gpsStartAt) else "",
                if (gps && log.gpsEndAt > 0L) Formats.dateTimeFromMillis(log.gpsEndAt) else "",
                if (gps) String.format(Locale.US, "%.1f", log.gpsDistanceM) else "",
                if (gps) log.gpsPointCount.toString() else "",
                log.clientName,
                log.fareWon.toString(),
                log.vatModeKind.csvLabel,
                log.vatWon.toString(),
                log.billedTotalWon.toString(),
            )
            builder.append(row.joinToString(separator = ",") { escape(it) }).append("\r\n")
        }
        return builder.toString()
    }

    /** 쉼표·따옴표·줄바꿈이 포함된 값은 큰따옴표로 감싸고 따옴표는 두 번 써서 이스케이프합니다. */
    private fun escape(value: String): String {
        val normalized = value.replace("\r\n", "\n").replace('\r', '\n').trim()
        val needsQuotes =
            normalized.contains(',') || normalized.contains('"') || normalized.contains('\n')
        return if (needsQuotes) {
            "\"${normalized.replace("\"", "\"\"")}\""
        } else {
            normalized
        }
    }

    /**
     * CSV 파일을 cacheDir/exports/ 에 새로 쓰고 File 객체를 반환합니다. 이전 내보내기 파일은 정리합니다.
     * [fileLabel]은 파일 이름에 붙는 꼬리표입니다. 예: "2026-12", "전체"
     */
    fun exportToCache(context: Context, logs: List<VehicleLog>, fileLabel: String): File {
        val exportDir = File(context.cacheDir, "exports")
        if (!exportDir.exists()) exportDir.mkdirs()
        exportDir.listFiles()?.forEach { old -> if (old.isFile) old.delete() }

        val file = File(exportDir, "차량일지_${fileLabel}.csv")
        file.writeText(buildCsv(logs), Charsets.UTF_8)
        return file
    }

    /** 월별 파일 이름 꼬리표: 예 "2026-12" */
    fun monthLabel(month: YearMonth): String =
        "${month.year}-${month.monthValue.toString().padStart(2, '0')}"

    /** 카카오톡·이메일·엑셀 등에서 바로 받을 수 있는 공유 Intent를 만듭니다. */
    fun buildShareIntent(context: Context, file: File): Intent {
        val authority = "${context.packageName}.fileprovider"
        val contentUri = FileProvider.getUriForFile(context, authority, file)
        return Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, contentUri)
            putExtra(Intent.EXTRA_SUBJECT, file.nameWithoutExtension)
            clipData = ClipData.newUri(context.contentResolver, file.name, contentUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
