package com.byeonghun.vehiclelog.data

/**
 * GPS 주행 기록 중 채택된 위치 1건. (gps_points 테이블 1행)
 * [logId]는 저장된 vehicle_logs.id 와 연결되며, 저장 전에는 0입니다.
 * [seq]는 1부터 시작하는 순번, [cumulativeM]은 출발 지점부터 누적된 거리(미터)입니다.
 */
data class GpsPoint(
    val logId: Long = 0L,
    val seq: Int,
    val timestamp: Long,
    val lat: Double,
    val lng: Double,
    val accuracy: Float,
    val cumulativeM: Double,
)
