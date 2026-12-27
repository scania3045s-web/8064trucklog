package com.byeonghun.vehiclelog.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * 차량일지 로컬 SQLite 데이터베이스.
 * Room/kapt 없이 표준 SQLiteOpenHelper만 사용해 빌드 충돌을 피합니다.
 */
class VehicleLogDbHelper(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    DATABASE_NAME,
    null,
    DATABASE_VERSION,
) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(CREATE_TABLE_LOGS)
        db.execSQL(CREATE_INDEX_DATE)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // 버전 1이 최초 버전입니다. 이후 스키마 변경 시 여기에 마이그레이션을 추가합니다.
        if (oldVersion < newVersion) {
            db.execSQL("DROP TABLE IF EXISTS $TABLE_LOGS")
            onCreate(db)
        }
    }

    companion object {
        const val DATABASE_NAME = "vehicle_log.db"
        const val DATABASE_VERSION = 1

        const val TABLE_LOGS = "vehicle_logs"

        const val COL_ID = "id"
        const val COL_DATE = "date"
        const val COL_VEHICLE_NO = "vehicle_no"
        const val COL_ROUTE = "route"
        const val COL_START_KM = "start_km"
        const val COL_END_KM = "end_km"
        const val COL_DISTANCE_KM = "distance_km"
        const val COL_FUEL_COST = "fuel_cost"
        const val COL_OTHER_COST = "other_cost"
        const val COL_MEMO = "memo"
        const val COL_CREATED_AT = "created_at"
        const val COL_UPDATED_AT = "updated_at"

        private const val CREATE_TABLE_LOGS = """
            CREATE TABLE $TABLE_LOGS (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_DATE TEXT NOT NULL,
                $COL_VEHICLE_NO TEXT NOT NULL DEFAULT '',
                $COL_ROUTE TEXT NOT NULL DEFAULT '',
                $COL_START_KM INTEGER NOT NULL DEFAULT 0,
                $COL_END_KM INTEGER NOT NULL DEFAULT 0,
                $COL_DISTANCE_KM INTEGER NOT NULL DEFAULT 0,
                $COL_FUEL_COST INTEGER NOT NULL DEFAULT 0,
                $COL_OTHER_COST INTEGER NOT NULL DEFAULT 0,
                $COL_MEMO TEXT NOT NULL DEFAULT '',
                $COL_CREATED_AT INTEGER NOT NULL DEFAULT 0,
                $COL_UPDATED_AT INTEGER NOT NULL DEFAULT 0
            )
        """

        private const val CREATE_INDEX_DATE =
            "CREATE INDEX idx_vehicle_logs_date ON $TABLE_LOGS ($COL_DATE)"
    }
}
