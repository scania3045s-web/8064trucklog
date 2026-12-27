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
 * - v4 (앱 1.3): 거래처 자동저장용 saved_clients 테이블 추가 (name PK, last_route, last_fare_won,
 *   last_vat_mode, use_count, last_used_at) + 기존 vehicle_logs 의 거래처를 saved_clients 로 자동 시드.
 *   → vehicle_logs 의 기존 행·컬럼은 절대 수정하지 않습니다.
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
        db.execSQL(CREATE_TABLE_SAVED_CLIENTS)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            migrateToV2(db)
        }
        if (oldVersion < 3) {
            migrateToV3(db)
        }
        if (oldVersion < 4) {
            migrateToV4(db)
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

    /**
     * v1.2 → v1.3: saved_clients 테이블을 새로 만들고, 기존 vehicle_logs 의 거래처(client_name)들을
     * 자주 쓰는 거래처 목록으로 자동 시드합니다. 기존 기록 행은 읽기만 하고 그대로 둡니다.
     */
    private fun migrateToV4(db: SQLiteDatabase) {
        db.execSQL(CREATE_TABLE_SAVED_CLIENTS)
        db.execSQL(SEED_SAVED_CLIENTS)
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
        const val DATABASE_VERSION = 4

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

        // v1.3(주거래처 자동저장) 테이블
        const val TABLE_SAVED_CLIENTS = "saved_clients"
        const val COL_SC_NAME = "name"
        const val COL_SC_LAST_ROUTE = "last_route"
        const val COL_SC_LAST_FARE_WON = "last_fare_won"
        const val COL_SC_LAST_VAT_MODE = "last_vat_mode"
        const val COL_SC_USE_COUNT = "use_count"
        const val COL_SC_LAST_USED_AT = "last_used_at"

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

        /** v1.3: 자주 쓰는 거래처. name 이 기본키라 같은 이름은 한 줄로 합쳐집니다. */
        private const val CREATE_TABLE_SAVED_CLIENTS = """
            CREATE TABLE IF NOT EXISTS $TABLE_SAVED_CLIENTS (
                $COL_SC_NAME TEXT PRIMARY KEY,
                $COL_SC_LAST_ROUTE TEXT NOT NULL DEFAULT '',
                $COL_SC_LAST_FARE_WON INTEGER NOT NULL DEFAULT 0,
                $COL_SC_LAST_VAT_MODE TEXT NOT NULL DEFAULT 'EXCLUDED',
                $COL_SC_USE_COUNT INTEGER NOT NULL DEFAULT 1,
                $COL_SC_LAST_USED_AT INTEGER NOT NULL DEFAULT 0
            )
        """

        /**
         * v3 → v4 시드: 기존 vehicle_logs 의 비어 있지 않은 거래처를 집계해 saved_clients 에 넣습니다.
         * - use_count: 그 거래처로 저장된 기록 수
         * - last_*: 가장 최근 기록(날짜 내림차순, 같으면 id 내림차순)의 구간·공급가·부가세 구분
         * - last_used_at: 그 거래처 기록 중 가장 최근 updated_at (0 이면 created_at)
         * 이미 있는 거래처는 건드리지 않는다(INSERT OR IGNORE).
         */
        private const val SEED_SAVED_CLIENTS = """
            INSERT OR IGNORE INTO $TABLE_SAVED_CLIENTS (
                $COL_SC_NAME, $COL_SC_LAST_ROUTE, $COL_SC_LAST_FARE_WON,
                $COL_SC_LAST_VAT_MODE, $COL_SC_USE_COUNT, $COL_SC_LAST_USED_AT
            )
            SELECT TRIM(l.$COL_CLIENT_NAME) AS cname,
                (SELECT l2.$COL_ROUTE FROM $TABLE_LOGS l2
                    WHERE TRIM(l2.$COL_CLIENT_NAME) = TRIM(l.$COL_CLIENT_NAME)
                    ORDER BY l2.$COL_DATE DESC, l2.$COL_ID DESC LIMIT 1),
                (SELECT l2.$COL_FARE_WON FROM $TABLE_LOGS l2
                    WHERE TRIM(l2.$COL_CLIENT_NAME) = TRIM(l.$COL_CLIENT_NAME)
                    ORDER BY l2.$COL_DATE DESC, l2.$COL_ID DESC LIMIT 1),
                (SELECT l2.$COL_VAT_MODE FROM $TABLE_LOGS l2
                    WHERE TRIM(l2.$COL_CLIENT_NAME) = TRIM(l.$COL_CLIENT_NAME)
                    ORDER BY l2.$COL_DATE DESC, l2.$COL_ID DESC LIMIT 1),
                COUNT(*),
                COALESCE(MAX(CASE WHEN l.$COL_UPDATED_AT > 0 THEN l.$COL_UPDATED_AT ELSE l.$COL_CREATED_AT END), 0)
            FROM $TABLE_LOGS l
            WHERE TRIM(l.$COL_CLIENT_NAME) <> ''
            GROUP BY TRIM(l.$COL_CLIENT_NAME)
        """
    }
}
