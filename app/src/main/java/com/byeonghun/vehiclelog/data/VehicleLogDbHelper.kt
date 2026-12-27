package com.byeonghun.vehiclelog.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * 차량일지 로컬 SQLite 데이터베이스.
 * Room/kapt 없이 표준 SQLiteOpenHelper만 사용해 빌드 충돌을 피합니다.
 *
 * 버전 이력
 * - v1 (앱 1.0): vehicle_logs 테이블
 * - v2 (앱 1.1): vehicle_logs 에 GPS 컬럼 추가 + gps_points 테이블 추가
 * - v3 (앱 1.2): vehicle_logs 에 운임·부가세·거래처 컬럼 추가 (fare_won, vat_mode, vat_won, client_name)
 *   → onUpgrade 에서는 기존 기록을 절대 지우지 않고 ALTER TABLE / CREATE TABLE IF NOT EXISTS 만 사용합니다.
 *   → v1.0/v1.1 에서 올라온 기존 행은 fare_won=0, vat_mode='NONE', vat_won=0, client_name='' 로 채워집니다.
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
        db.execSQL(CREATE_TABLE_GPS_POINTS)
        db.execSQL(CREATE_INDEX_GPS_LOG)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            migrateToV2(db)
        }
        if (oldVersion < 3) {
            migrateToV3(db)
        }
    }

    /** v1.0 → v1.1: 기존 vehicle_logs 데이터는 그대로 두고 GPS 관련 컬럼·테이블만 추가합니다. */
    private fun migrateToV2(db: SQLiteDatabase) {
        addColumnIfMissing(db, TABLE_LOGS, COL_GPS_MEASURED, "INTEGER NOT NULL DEFAULT 0")
        addColumnIfMissing(db, TABLE_LOGS, COL_GPS_START_AT, "INTEGER NOT NULL DEFAULT 0")
        addColumnIfMissing(db, TABLE_LOGS, COL_GPS_END_AT, "INTEGER NOT NULL DEFAULT 0")
        addColumnIfMissing(db, TABLE_LOGS, COL_GPS_POINT_COUNT, "INTEGER NOT NULL DEFAULT 0")
        addColumnIfMissing(db, TABLE_LOGS, COL_GPS_DISTANCE_M, "REAL NOT NULL DEFAULT 0")
        db.execSQL(CREATE_TABLE_GPS_POINTS)
        db.execSQL(CREATE_INDEX_GPS_LOG)
    }

    /**
     * v1.1 → v1.2: 기존 vehicle_logs 데이터는 그대로 두고 운임·부가세·거래처 컬럼만 추가합니다.
     * 부가세 구분 기본값은 'NONE'(없음)이라 기존 기록에 부가세가 임의로 붙지 않습니다.
     */
    private fun migrateToV3(db: SQLiteDatabase) {
        addColumnIfMissing(db, TABLE_LOGS, COL_FARE_WON, "INTEGER NOT NULL DEFAULT 0")
        addColumnIfMissing(db, TABLE_LOGS, COL_VAT_MODE, "TEXT NOT NULL DEFAULT 'NONE'")
        addColumnIfMissing(db, TABLE_LOGS, COL_VAT_WON, "INTEGER NOT NULL DEFAULT 0")
        addColumnIfMissing(db, TABLE_LOGS, COL_CLIENT_NAME, "TEXT NOT NULL DEFAULT ''")
    }

    /** 테이블에 해당 컬럼이 없을 때만 ALTER TABLE ADD COLUMN 을 실행합니다. (중복 실행 안전) */
    private fun addColumnIfMissing(
        db: SQLiteDatabase,
        table: String,
        column: String,
        definition: String,
    ) {
        var exists = false
        db.rawQuery("PRAGMA table_info($table)", null).use { cursor ->
            val nameIndex = cursor.getColumnIndex("name")
            while (cursor.moveToNext()) {
                if (nameIndex >= 0 && cursor.getString(nameIndex) == column) {
                    exists = true
                    break
                }
            }
        }
        if (!exists) {
            db.execSQL("ALTER TABLE $table ADD COLUMN $column $definition")
        }
    }

    companion object {
        const val DATABASE_NAME = "vehicle_log.db"
        const val DATABASE_VERSION = 3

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

        // v1.2(운임·부가세·거래처) 추가 컬럼
        const val COL_FARE_WON = "fare_won"
        const val COL_VAT_MODE = "vat_mode"
        const val COL_VAT_WON = "vat_won"
        const val COL_CLIENT_NAME = "client_name"

        // v1.1(GPS) 추가 컬럼
        const val COL_GPS_MEASURED = "gps_measured"
        const val COL_GPS_START_AT = "gps_start_at"
        const val COL_GPS_END_AT = "gps_end_at"
        const val COL_GPS_POINT_COUNT = "gps_point_count"
        const val COL_GPS_DISTANCE_M = "gps_distance_m"

        // v1.1(GPS) 포인트 로그 테이블
        const val TABLE_GPS_POINTS = "gps_points"
        const val COL_GP_ID = "id"
        const val COL_GP_LOG_ID = "log_id"
        const val COL_GP_SEQ = "seq"
        const val COL_GP_TIMESTAMP = "timestamp"
        const val COL_GP_LAT = "lat"
        const val COL_GP_LNG = "lng"
        const val COL_GP_ACCURACY = "accuracy"
        const val COL_GP_CUMULATIVE_M = "cumulative_m"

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
                $COL_UPDATED_AT INTEGER NOT NULL DEFAULT 0,
                $COL_GPS_MEASURED INTEGER NOT NULL DEFAULT 0,
                $COL_GPS_START_AT INTEGER NOT NULL DEFAULT 0,
                $COL_GPS_END_AT INTEGER NOT NULL DEFAULT 0,
                $COL_GPS_POINT_COUNT INTEGER NOT NULL DEFAULT 0,
                $COL_GPS_DISTANCE_M REAL NOT NULL DEFAULT 0,
                $COL_FARE_WON INTEGER NOT NULL DEFAULT 0,
                $COL_VAT_MODE TEXT NOT NULL DEFAULT 'NONE',
                $COL_VAT_WON INTEGER NOT NULL DEFAULT 0,
                $COL_CLIENT_NAME TEXT NOT NULL DEFAULT ''
            )
        """

        private const val CREATE_INDEX_DATE =
            "CREATE INDEX idx_vehicle_logs_date ON $TABLE_LOGS ($COL_DATE)"

        private const val CREATE_TABLE_GPS_POINTS = """
            CREATE TABLE IF NOT EXISTS $TABLE_GPS_POINTS (
                $COL_GP_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_GP_LOG_ID INTEGER NOT NULL,
                $COL_GP_SEQ INTEGER NOT NULL,
                $COL_GP_TIMESTAMP INTEGER NOT NULL,
                $COL_GP_LAT REAL NOT NULL,
                $COL_GP_LNG REAL NOT NULL,
                $COL_GP_ACCURACY REAL NOT NULL DEFAULT 0,
                $COL_GP_CUMULATIVE_M REAL NOT NULL DEFAULT 0
            )
        """

        private const val CREATE_INDEX_GPS_LOG =
            "CREATE INDEX IF NOT EXISTS idx_gps_points_log ON $TABLE_GPS_POINTS ($COL_GP_LOG_ID)"
    }
}
