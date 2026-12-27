package com.byeonghun.vehiclelog.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase

/** 선택한 목록(예: 한 달)의 요약 집계. 금액 단위는 원, 거리는 km 입니다. */
data class LogSummary(
    val count: Int = 0,
    val totalDistanceKm: Long = 0L,
    val totalFareWon: Long = 0L,
    val totalVatWon: Long = 0L,
    val totalBilledWon: Long = 0L,
    val totalFuelWon: Long = 0L,
    val totalOtherWon: Long = 0L,
    val totalExpenseWon: Long = 0L,
)

/**
 * SQLite에 저장된 차량일지를 읽고 쓰는 저장소.
 * GPS 포인트 로그(gps_points)도 같은 저장소에서 함께 저장·삭제합니다.
 */
class VehicleLogRepository(context: Context) {

    private val helper = VehicleLogDbHelper(context.applicationContext)

    companion object {
        /** 목록의 합계를 한 번에 계산합니다. (v1.2: 운임 공급가·부가세·청구합계 반영) */
        fun summarize(logs: List<VehicleLog>): LogSummary {
            var distance = 0L
            var fare = 0L
            var vat = 0L
            var billed = 0L
            var fuel = 0L
            var other = 0L
            logs.forEach { log ->
                distance += log.distanceKm
                fare += log.fareWon
                vat += log.vatWon
                billed += log.billedTotalWon
                fuel += log.fuelCost
                other += log.otherCost
            }
            return LogSummary(
                count = logs.size,
                totalDistanceKm = distance,
                totalFareWon = fare,
                totalVatWon = vat,
                totalBilledWon = billed,
                totalFuelWon = fuel,
                totalOtherWon = other,
                totalExpenseWon = fuel + other,
            )
        }
    }

    /**
     * [startDateIso] 이상, [endDateIsoExclusive] 미만 날짜의 차량일지를 최신 날짜순으로 반환합니다.
     * 날짜는 "yyyy-MM-dd" ISO 문자열이라 문자열 비교만으로 기간을 정확히 걸러낼 수 있습니다.
     */
    fun getLogsBetween(startDateIso: String, endDateIsoExclusive: String): List<VehicleLog> {
        return queryLogs(
            selection = "${VehicleLogDbHelper.COL_DATE} >= ? AND ${VehicleLogDbHelper.COL_DATE} < ?",
            selectionArgs = arrayOf(startDateIso, endDateIsoExclusive),
        )
    }

    /** 전체 기간의 차량일지를 최신 날짜순으로 반환합니다. (전체 CSV 내보내기용) */
    fun getAllLogs(): List<VehicleLog> {
        return queryLogs(selection = null, selectionArgs = null)
    }

    /** 가장 최근에 입력한 차량번호를 반환합니다. 없으면 빈 문자열입니다. */
    fun lastVehicleNo(): String {
        val sql = "SELECT ${VehicleLogDbHelper.COL_VEHICLE_NO} FROM ${VehicleLogDbHelper.TABLE_LOGS} " +
            "WHERE ${VehicleLogDbHelper.COL_VEHICLE_NO} <> '' " +
            "ORDER BY ${VehicleLogDbHelper.COL_UPDATED_AT} DESC, ${VehicleLogDbHelper.COL_ID} DESC LIMIT 1"
        helper.readableDatabase.rawQuery(sql, null).use { cursor ->
            if (cursor.moveToFirst()) {
                return cursor.getString(0) ?: ""
            }
        }
        return ""
    }

    /**
     * 기록 1건을 저장합니다. [gpsPoints]가 있으면 같은 트랜잭션에서 GPS 포인트 로그도 함께 저장합니다.
     * v1.3: 거래처 이름이 비어 있지 않으면 주거래처(saved_clients)에도 자동 저장(use_count 증가)합니다.
     * @return 새로 생성된 vehicle_logs.id (실패 시 -1)
     */
    fun insert(log: VehicleLog, gpsPoints: List<GpsPoint>? = null): Long {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            val id = db.insert(VehicleLogDbHelper.TABLE_LOGS, null, log.toContentValues(isNew = true))
            if (id != -1L) {
                if (gpsPoints != null) {
                    replaceGpsPoints(db, id, gpsPoints)
                }
                val clientName = log.clientName.trim()
                if (clientName.isNotEmpty()) {
                    upsertClient(db, clientName, log.route.trim(), log.fareWon, log.vatModeKind)
                }
            }
            db.setTransactionSuccessful()
            return id
        } finally {
            db.endTransaction()
        }
    }

    /**
     * 기록 1건을 수정합니다. [gpsPoints]가 있으면 기존 GPS 포인트 로그를 새 측정값으로 교체합니다.
     * (gpsPoints == null 이면 기존 GPS 포인트 로그는 그대로 유지합니다.)
     * v1.3: 거래처 이름이 비어 있지 않으면 주거래처(saved_clients)의 최근 조건과 use_count 도 갱신합니다.
     */
    fun update(log: VehicleLog, gpsPoints: List<GpsPoint>? = null): Int {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            val rows = db.update(
                VehicleLogDbHelper.TABLE_LOGS,
                log.toContentValues(isNew = false),
                "${VehicleLogDbHelper.COL_ID} = ?",
                arrayOf(log.id.toString()),
            )
            if (rows > 0) {
                if (gpsPoints != null) {
                    replaceGpsPoints(db, log.id, gpsPoints)
                }
                val clientName = log.clientName.trim()
                if (clientName.isNotEmpty()) {
                    upsertClient(db, clientName, log.route.trim(), log.fareWon, log.vatModeKind)
                }
            }
            db.setTransactionSuccessful()
            return rows
        } finally {
            db.endTransaction()
        }
    }

    /** 기록과 연결된 GPS 포인트 로그를 함께 삭제합니다. */
    fun delete(id: Long): Int {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            db.delete(
                VehicleLogDbHelper.TABLE_GPS_POINTS,
                "${VehicleLogDbHelper.COL_GP_LOG_ID} = ?",
                arrayOf(id.toString()),
            )
            val rows = db.delete(
                VehicleLogDbHelper.TABLE_LOGS,
                "${VehicleLogDbHelper.COL_ID} = ?",
                arrayOf(id.toString()),
            )
            db.setTransactionSuccessful()
            return rows
        } finally {
            db.endTransaction()
        }
    }

    /** 특정 기록에 저장된 GPS 포인트 로그를 순번(seq) 오름차순으로 반환합니다. */
    fun getGpsPoints(logId: Long): List<GpsPoint> {
        val result = ArrayList<GpsPoint>()
        helper.readableDatabase.query(
            VehicleLogDbHelper.TABLE_GPS_POINTS,
            null,
            "${VehicleLogDbHelper.COL_GP_LOG_ID} = ?",
            arrayOf(logId.toString()),
            null,
            null,
            "${VehicleLogDbHelper.COL_GP_SEQ} ASC",
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(
                    GpsPoint(
                        logId = cursor.getLong(cursor.getColumnIndexOrThrow(VehicleLogDbHelper.COL_GP_LOG_ID)),
                        seq = cursor.getInt(cursor.getColumnIndexOrThrow(VehicleLogDbHelper.COL_GP_SEQ)),
                        timestamp = cursor.getLong(cursor.getColumnIndexOrThrow(VehicleLogDbHelper.COL_GP_TIMESTAMP)),
                        lat = cursor.getDouble(cursor.getColumnIndexOrThrow(VehicleLogDbHelper.COL_GP_LAT)),
                        lng = cursor.getDouble(cursor.getColumnIndexOrThrow(VehicleLogDbHelper.COL_GP_LNG)),
                        accuracy = cursor.getDouble(cursor.getColumnIndexOrThrow(VehicleLogDbHelper.COL_GP_ACCURACY)).toFloat(),
                        cumulativeM = cursor.getDouble(cursor.getColumnIndexOrThrow(VehicleLogDbHelper.COL_GP_CUMULATIVE_M)),
                    )
                )
            }
        }
        return result
    }

    /** 특정 기록에 저장된 GPS 포인트 개수를 반환합니다. */
    fun getGpsPointCount(logId: Long): Int {
        val sql = "SELECT COUNT(*) FROM ${VehicleLogDbHelper.TABLE_GPS_POINTS} " +
            "WHERE ${VehicleLogDbHelper.COL_GP_LOG_ID} = ?"
        helper.readableDatabase.rawQuery(sql, arrayOf(logId.toString())).use { cursor ->
            if (cursor.moveToFirst()) return cursor.getInt(0)
        }
        return 0
    }

    /** 기존 GPS 포인트를 지우고 새 포인트 목록으로 교체합니다. (이미 트랜잭션 안에서 호출) */
    private fun replaceGpsPoints(db: SQLiteDatabase, logId: Long, points: List<GpsPoint>) {
        db.delete(
            VehicleLogDbHelper.TABLE_GPS_POINTS,
            "${VehicleLogDbHelper.COL_GP_LOG_ID} = ?",
            arrayOf(logId.toString()),
        )
        points.forEachIndexed { index, point ->
            val values = ContentValues().apply {
                put(VehicleLogDbHelper.COL_GP_LOG_ID, logId)
                put(VehicleLogDbHelper.COL_GP_SEQ, if (point.seq > 0) point.seq else index + 1)
                put(VehicleLogDbHelper.COL_GP_TIMESTAMP, point.timestamp)
                put(VehicleLogDbHelper.COL_GP_LAT, point.lat)
                put(VehicleLogDbHelper.COL_GP_LNG, point.lng)
                put(VehicleLogDbHelper.COL_GP_ACCURACY, point.accuracy.toDouble())
                put(VehicleLogDbHelper.COL_GP_CUMULATIVE_M, point.cumulativeM)
            }
            db.insert(VehicleLogDbHelper.TABLE_GPS_POINTS, null, values)
        }
    }

    // ---------------------------------------------------------------------
    // v1.3: 주거래처(자주 쓰는 거래처) 자동저장·불러오기
    // ---------------------------------------------------------------------

    /**
     * 주거래처 목록을 자주 쓴 순(use_count 내림차순), 같으면 최근 사용 순(last_used_at 내림차순)으로
     * 반환합니다.
     */
    fun getSavedClients(): List<SavedClient> {
        val result = ArrayList<SavedClient>()
        val orderBy = "${VehicleLogDbHelper.COL_SC_USE_COUNT} DESC, " +
            "${VehicleLogDbHelper.COL_SC_LAST_USED_AT} DESC, " +
            "${VehicleLogDbHelper.COL_SC_NAME} ASC"
        helper.readableDatabase.query(
            VehicleLogDbHelper.TABLE_SAVED_CLIENTS,
            null,
            null,
            null,
            null,
            null,
            orderBy,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(
                    SavedClient(
                        name = cursor.getString(cursor.getColumnIndexOrThrow(VehicleLogDbHelper.COL_SC_NAME)) ?: "",
                        lastRoute = cursor.getString(cursor.getColumnIndexOrThrow(VehicleLogDbHelper.COL_SC_LAST_ROUTE)) ?: "",
                        lastFareWon = cursor.getLong(cursor.getColumnIndexOrThrow(VehicleLogDbHelper.COL_SC_LAST_FARE_WON)),
                        lastVatMode = VatMode.fromCode(
                            cursor.getString(cursor.getColumnIndexOrThrow(VehicleLogDbHelper.COL_SC_LAST_VAT_MODE)),
                        ).code,
                        useCount = cursor.getInt(cursor.getColumnIndexOrThrow(VehicleLogDbHelper.COL_SC_USE_COUNT)),
                        lastUsedAt = cursor.getLong(cursor.getColumnIndexOrThrow(VehicleLogDbHelper.COL_SC_LAST_USED_AT)),
                    )
                )
            }
        }
        return result
    }

    /**
     * 거래처를 주거래처 목록에 자동 저장합니다. (기록 저장 시 [insert]/[update] 가 자동 호출)
     * - 처음 보는 거래처: use_count = 1 로 추가
     * - 이미 있는 거래처: use_count + 1, 최근 구간·공급가·부가세 구분·사용 시각을 갱신
     * @return 저장했으면 true, 이름이 비어 있으면 false
     */
    fun upsertClient(
        name: String,
        lastRoute: String,
        lastFareWon: Long,
        vatMode: VatMode,
        usedAt: Long = System.currentTimeMillis(),
    ): Boolean {
        val trimmed = name.trim().take(30)
        if (trimmed.isEmpty()) return false
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            upsertClient(db, trimmed, lastRoute.trim(), lastFareWon, vatMode, usedAt)
            db.setTransactionSuccessful()
            return true
        } finally {
            db.endTransaction()
        }
    }

    /** 이미 트랜잭션 안에서 호출하는 주거래처 upsert. (ON CONFLICT UPSERT 는 오래된 SQLite 에서 못 써서 조회 후 갱신) */
    private fun upsertClient(
        db: SQLiteDatabase,
        name: String,
        lastRoute: String,
        lastFareWon: Long,
        vatMode: VatMode,
        usedAt: Long = System.currentTimeMillis(),
    ) {
        val existingCount: Int? = db.rawQuery(
            "SELECT ${VehicleLogDbHelper.COL_SC_USE_COUNT} FROM ${VehicleLogDbHelper.TABLE_SAVED_CLIENTS} " +
                "WHERE ${VehicleLogDbHelper.COL_SC_NAME} = ?",
            arrayOf(name),
        ).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else null
        }
        if (existingCount != null) {
            val values = ContentValues().apply {
                put(VehicleLogDbHelper.COL_SC_LAST_ROUTE, lastRoute)
                put(VehicleLogDbHelper.COL_SC_LAST_FARE_WON, lastFareWon)
                put(VehicleLogDbHelper.COL_SC_LAST_VAT_MODE, vatMode.code)
                put(VehicleLogDbHelper.COL_SC_USE_COUNT, existingCount + 1)
                put(VehicleLogDbHelper.COL_SC_LAST_USED_AT, usedAt)
            }
            db.update(
                VehicleLogDbHelper.TABLE_SAVED_CLIENTS,
                values,
                "${VehicleLogDbHelper.COL_SC_NAME} = ?",
                arrayOf(name),
            )
        } else {
            val values = ContentValues().apply {
                put(VehicleLogDbHelper.COL_SC_NAME, name)
                put(VehicleLogDbHelper.COL_SC_LAST_ROUTE, lastRoute)
                put(VehicleLogDbHelper.COL_SC_LAST_FARE_WON, lastFareWon)
                put(VehicleLogDbHelper.COL_SC_LAST_VAT_MODE, vatMode.code)
                put(VehicleLogDbHelper.COL_SC_USE_COUNT, 1)
                put(VehicleLogDbHelper.COL_SC_LAST_USED_AT, usedAt)
            }
            db.insert(VehicleLogDbHelper.TABLE_SAVED_CLIENTS, null, values)
        }
    }

    /**
     * 주거래처 목록에서만 제거합니다.
     * 이미 저장된 운행 기록의 거래처 이름(client_name)은 그대로 둡니다.
     */
    fun deleteClient(name: String): Int {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return 0
        return helper.writableDatabase.delete(
            VehicleLogDbHelper.TABLE_SAVED_CLIENTS,
            "${VehicleLogDbHelper.COL_SC_NAME} = ?",
            arrayOf(trimmed),
        )
    }

    private fun queryLogs(selection: String?, selectionArgs: Array<String>?): List<VehicleLog> {
        val logs = ArrayList<VehicleLog>()
        val orderBy =
            "${VehicleLogDbHelper.COL_DATE} DESC, ${VehicleLogDbHelper.COL_ID} DESC"
        helper.readableDatabase.query(
            VehicleLogDbHelper.TABLE_LOGS,
            null,
            selection,
            selectionArgs,
            null,
            null,
            orderBy,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                logs.add(cursor.toVehicleLog())
            }
        }
        return logs
    }

    private fun VehicleLog.toContentValues(isNew: Boolean): ContentValues {
        val now = System.currentTimeMillis()
        return ContentValues().apply {
            put(VehicleLogDbHelper.COL_DATE, date)
            put(VehicleLogDbHelper.COL_VEHICLE_NO, vehicleNo)
            put(VehicleLogDbHelper.COL_ROUTE, route)
            put(VehicleLogDbHelper.COL_START_KM, startKm)
            put(VehicleLogDbHelper.COL_END_KM, endKm)
            put(VehicleLogDbHelper.COL_DISTANCE_KM, distanceKm)
            put(VehicleLogDbHelper.COL_FUEL_COST, fuelCost)
            put(VehicleLogDbHelper.COL_OTHER_COST, otherCost)
            put(VehicleLogDbHelper.COL_MEMO, memo)
            put(VehicleLogDbHelper.COL_GPS_MEASURED, if (gpsMeasured) 1 else 0)
            put(VehicleLogDbHelper.COL_GPS_START_AT, gpsStartAt)
            put(VehicleLogDbHelper.COL_GPS_END_AT, gpsEndAt)
            put(VehicleLogDbHelper.COL_GPS_POINT_COUNT, gpsPointCount)
            put(VehicleLogDbHelper.COL_GPS_DISTANCE_M, gpsDistanceM)
            put(VehicleLogDbHelper.COL_FARE_WON, fareWon)
            put(VehicleLogDbHelper.COL_VAT_MODE, vatModeKind.code)
            put(VehicleLogDbHelper.COL_VAT_WON, vatWon)
            put(VehicleLogDbHelper.COL_CLIENT_NAME, clientName)
            if (isNew) {
                put(VehicleLogDbHelper.COL_CREATED_AT, now)
            }
            put(VehicleLogDbHelper.COL_UPDATED_AT, now)
        }
    }

    private fun Cursor.toVehicleLog(): VehicleLog {
        return VehicleLog(
            id = getLong(getColumnIndexOrThrow(VehicleLogDbHelper.COL_ID)),
            date = getString(getColumnIndexOrThrow(VehicleLogDbHelper.COL_DATE)) ?: "",
            vehicleNo = getString(getColumnIndexOrThrow(VehicleLogDbHelper.COL_VEHICLE_NO)) ?: "",
            route = getString(getColumnIndexOrThrow(VehicleLogDbHelper.COL_ROUTE)) ?: "",
            startKm = getLong(getColumnIndexOrThrow(VehicleLogDbHelper.COL_START_KM)),
            endKm = getLong(getColumnIndexOrThrow(VehicleLogDbHelper.COL_END_KM)),
            distanceKm = getLong(getColumnIndexOrThrow(VehicleLogDbHelper.COL_DISTANCE_KM)),
            fuelCost = getLong(getColumnIndexOrThrow(VehicleLogDbHelper.COL_FUEL_COST)),
            otherCost = getLong(getColumnIndexOrThrow(VehicleLogDbHelper.COL_OTHER_COST)),
            memo = getString(getColumnIndexOrThrow(VehicleLogDbHelper.COL_MEMO)) ?: "",
            gpsMeasured = getIntOrZero(VehicleLogDbHelper.COL_GPS_MEASURED) != 0,
            gpsStartAt = getLongOrZero(VehicleLogDbHelper.COL_GPS_START_AT),
            gpsEndAt = getLongOrZero(VehicleLogDbHelper.COL_GPS_END_AT),
            gpsPointCount = getIntOrZero(VehicleLogDbHelper.COL_GPS_POINT_COUNT),
            gpsDistanceM = getDoubleOrZero(VehicleLogDbHelper.COL_GPS_DISTANCE_M),
            fareWon = getLongOrZero(VehicleLogDbHelper.COL_FARE_WON),
            vatMode = VatMode.fromCode(getStringOrBlank(VehicleLogDbHelper.COL_VAT_MODE)).code,
            vatWon = getLongOrZero(VehicleLogDbHelper.COL_VAT_WON),
            clientName = getStringOrBlank(VehicleLogDbHelper.COL_CLIENT_NAME),
        )
    }

    // 새로 추가된 컬럼이 없는 예외적인 DB라도 앱이 죽지 않도록 기본값을 돌려주는 보조 읽기 함수
    private fun Cursor.getStringOrBlank(column: String): String {
        val index = getColumnIndex(column)
        return if (index >= 0 && !isNull(index)) getString(index) ?: "" else ""
    }

    // GPS·운임 컬럼이 없는 예외적인 DB라도 앱이 죽지 않도록 기본값을 돌려주는 보조 읽기 함수
    private fun Cursor.getLongOrZero(column: String): Long {
        val index = getColumnIndex(column)
        return if (index >= 0 && !isNull(index)) getLong(index) else 0L
    }

    private fun Cursor.getIntOrZero(column: String): Int {
        val index = getColumnIndex(column)
        return if (index >= 0 && !isNull(index)) getInt(index) else 0
    }

    private fun Cursor.getDoubleOrZero(column: String): Double {
        val index = getColumnIndex(column)
        return if (index >= 0 && !isNull(index)) getDouble(index) else 0.0
    }
}
