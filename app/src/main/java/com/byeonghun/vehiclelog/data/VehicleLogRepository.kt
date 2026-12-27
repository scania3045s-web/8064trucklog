package com.byeonghun.vehiclelog.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor

/**
 * SQLite에 저장된 차량일지를 읽고 쓰는 저장소.
 */
class VehicleLogRepository(context: Context) {

    private val helper = VehicleLogDbHelper(context.applicationContext)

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

    fun insert(log: VehicleLog): Long {
        val values = log.toContentValues(isNew = true)
        return helper.writableDatabase.insert(VehicleLogDbHelper.TABLE_LOGS, null, values)
    }

    fun update(log: VehicleLog): Int {
        val values = log.toContentValues(isNew = false)
        return helper.writableDatabase.update(
            VehicleLogDbHelper.TABLE_LOGS,
            values,
            "${VehicleLogDbHelper.COL_ID} = ?",
            arrayOf(log.id.toString()),
        )
    }

    fun delete(id: Long): Int {
        return helper.writableDatabase.delete(
            VehicleLogDbHelper.TABLE_LOGS,
            "${VehicleLogDbHelper.COL_ID} = ?",
            arrayOf(id.toString()),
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
        )
    }
}
