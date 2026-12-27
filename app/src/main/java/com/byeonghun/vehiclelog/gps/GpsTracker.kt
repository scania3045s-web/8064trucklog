package com.byeonghun.vehiclelog.gps

import android.location.Location
import com.byeonghun.vehiclelog.data.GpsPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * GPS 주행 1회의 측정 결과. 주행 종료 시점에 만들어지며 기록 저장 시 gps_points 로 저장됩니다.
 */
data class GpsTrip(
    val startTimeMillis: Long,
    val endTimeMillis: Long,
    val distanceMeters: Double,
    val points: List<GpsPoint>,
)

/**
 * 화면(카드·바텀시트·위젯)이 관찰하는 GPS 주행 상태.
 */
data class GpsState(
    val tracking: Boolean = false,
    val startTimeMillis: Long = 0L,
    val distanceMeters: Double = 0.0,
    /** 채택된 GPS 포인트 개수 (출발 지점 포함) */
    val pointCount: Int = 0,
    /** 가장 최근 양호하게 채택된 위치의 정확도(m) */
    val lastAccuracyMeters: Float? = null,
    /** 가장 최근에 들어온 GPS 위치의 정확도(m) */
    val latestFixAccuracyMeters: Float? = null,
    /** 가장 최근 GPS 위치가 필터(정확도·점프)로 버려졌는지 */
    val latestFixRejected: Boolean = false,
    /** 주행 종료 직후의 측정 결과. 화면이 가져간 뒤 consumeFinishedTrip() 으로 비웁니다. */
    val finishedTrip: GpsTrip? = null,
    /** 서비스 시작 실패 등 화면에 알릴 오류 메시지 */
    val errorMessage: String? = null,
)

/**
 * GPS 주행거리 누적기.
 *
 * LocationManager.GPS_PROVIDER 에서 들어온 위치를 아래 규칙으로 필터링해 누적합니다.
 * 1) 정확도: location.hasAccuracy() && accuracy <= 35m 인 위치만 사용
 * 2) 점프 필터: 이전 채택 지점에서의 거리 ÷ 경과 시간이 200 km/h(≈55.6 m/s)를 넘으면 무시
 * 3) 최소 거리: 이전 채택 지점과의 거리가 10m 이상일 때만 누적
 *
 * 상태는 [state] StateFlow 로 노출되어 Compose 화면·위젯이 같은 값을 관찰합니다.
 */
object GpsTracker {

    /** 이보다 정확도가 나쁜 GPS 위치는 버립니다. */
    const val MAX_ACCURACY_METERS = 35f

    /** 이전 채택 지점에서 이만큼(미터) 이상 이동해야 누적합니다. */
    const val MIN_POINT_DISTANCE_METERS = 10f

    /** 비정상 점프 판정 기준 속도: 200 km/h ≈ 55.6 m/s */
    const val MAX_SPEED_MPS = 200.0 / 3.6

    private val _state = MutableStateFlow(GpsState())
    val state: StateFlow<GpsState> = _state.asStateFlow()

    private val points = ArrayList<GpsPoint>()
    private var hasAnchor = false
    private var anchorLat = 0.0
    private var anchorLng = 0.0
    private var anchorTime = 0L
    private var cumulativeMeters = 0.0
    private var sessionStartMillis = 0L

    /** 새 주행 기록 세션을 시작합니다. */
    fun startSession(): Long {
        points.clear()
        hasAnchor = false
        cumulativeMeters = 0.0
        sessionStartMillis = System.currentTimeMillis()
        _state.value = GpsState(tracking = true, startTimeMillis = sessionStartMillis)
        return sessionStartMillis
    }

    /**
     * LocationManager 에서 받은 GPS 위치 1건을 필터링해 누적합니다.
     * @return 이 위치를 포인트로 채택(누적)했으면 true
     */
    fun onLocationFix(location: Location): Boolean {
        if (!_state.value.tracking) return false

        val hasAccuracy = location.hasAccuracy()
        val accuracy = if (hasAccuracy) location.accuracy else Float.MAX_VALUE

        // 1) 정확도 필터: 정확도가 없거나 35m보다 나쁜 위치는 버립니다.
        if (!hasAccuracy || accuracy > MAX_ACCURACY_METERS) {
            _state.update {
                it.copy(
                    latestFixAccuracyMeters = if (hasAccuracy) accuracy else null,
                    latestFixRejected = true,
                )
            }
            return false
        }

        // 첫 양호한 위치는 출발 지점(누적 0m)으로 기록합니다.
        if (!hasAnchor) {
            hasAnchor = true
            anchorLat = location.latitude
            anchorLng = location.longitude
            anchorTime = location.time
            points.add(
                GpsPoint(
                    seq = 1,
                    timestamp = location.time,
                    lat = location.latitude,
                    lng = location.longitude,
                    accuracy = accuracy,
                    cumulativeM = 0.0,
                )
            )
            _state.update {
                it.copy(
                    distanceMeters = 0.0,
                    pointCount = points.size,
                    lastAccuracyMeters = accuracy,
                    latestFixAccuracyMeters = accuracy,
                    latestFixRejected = false,
                )
            }
            return true
        }

        val elapsedMillis = location.time - anchorTime
        if (elapsedMillis <= 0L) {
            _state.update {
                it.copy(latestFixAccuracyMeters = accuracy, latestFixRejected = true)
            }
            return false
        }

        val results = FloatArray(1)
        Location.distanceBetween(anchorLat, anchorLng, location.latitude, location.longitude, results)
        val distanceMeters = results[0].toDouble()
        val speedMps = distanceMeters / (elapsedMillis / 1000.0)

        // 2) 비정상 점프 필터: 200 km/h를 넘는 이동은 GPS 오차로 보고 무시합니다.
        if (speedMps > MAX_SPEED_MPS) {
            _state.update {
                it.copy(latestFixAccuracyMeters = accuracy, latestFixRejected = true)
            }
            return false
        }

        // 3) 최소 이동 거리: 이전 채택 지점에서 10m 미만이면 누적하지 않습니다.
        if (distanceMeters < MIN_POINT_DISTANCE_METERS) {
            _state.update {
                it.copy(
                    latestFixAccuracyMeters = accuracy,
                    latestFixRejected = false,
                    lastAccuracyMeters = accuracy,
                )
            }
            return false
        }

        cumulativeMeters += distanceMeters
        anchorLat = location.latitude
        anchorLng = location.longitude
        anchorTime = location.time
        points.add(
            GpsPoint(
                seq = points.size + 1,
                timestamp = location.time,
                lat = location.latitude,
                lng = location.longitude,
                accuracy = accuracy,
                cumulativeM = cumulativeMeters,
            )
        )
        _state.update {
            it.copy(
                distanceMeters = cumulativeMeters,
                pointCount = points.size,
                lastAccuracyMeters = accuracy,
                latestFixAccuracyMeters = accuracy,
                latestFixRejected = false,
            )
        }
        return true
    }

    /**
     * 주행을 종료하고 측정 결과를 반환합니다.
     * 결과는 [GpsState.finishedTrip] 에도 들어가 화면이 자동으로 바텀시트를 열 수 있습니다.
     */
    fun finishSession(endTimeMillis: Long = System.currentTimeMillis()): GpsTrip? {
        val current = _state.value
        if (!current.tracking) return current.finishedTrip

        val trip = GpsTrip(
            startTimeMillis = if (sessionStartMillis > 0L) sessionStartMillis else current.startTimeMillis,
            endTimeMillis = endTimeMillis,
            distanceMeters = cumulativeMeters,
            points = ArrayList(points),
        )
        points.clear()
        hasAnchor = false
        cumulativeMeters = 0.0
        sessionStartMillis = 0L
        _state.value = GpsState(tracking = false, finishedTrip = trip, errorMessage = current.errorMessage)
        return trip
    }

    /** 주행을 저장하지 않고 취소합니다. */
    fun cancelSession() {
        points.clear()
        hasAnchor = false
        cumulativeMeters = 0.0
        sessionStartMillis = 0L
        _state.value = GpsState()
    }

    /** 화면이 종료 결과를 받아간 뒤 비웁니다. */
    fun consumeFinishedTrip() {
        _state.update { if (it.finishedTrip != null) it.copy(finishedTrip = null) else it }
    }

    /** 서비스 시작 실패 같은 오류를 화면에 알립니다. */
    fun setError(message: String) {
        _state.value = GpsState(errorMessage = message)
    }

    /** 오류 메시지를 화면이 읽은 뒤 비웁니다. */
    fun clearError() {
        _state.update { if (it.errorMessage != null) it.copy(errorMessage = null) else it }
    }
}
