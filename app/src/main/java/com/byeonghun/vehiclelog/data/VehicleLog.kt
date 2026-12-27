package com.byeonghun.vehiclelog.data

/**
 * 차량일지 1건을 나타내는 데이터 모델.
 * date는 "yyyy-MM-dd" 형식의 ISO 문자열로 저장합니다.
 * startKm / endKm는 선택 입력이고, distanceKm는 시작·종료 km 자동 계산값 또는 직접 입력값입니다.
 *
 * v1.1(GPS 자동 기록)부터는 gpsMeasured 이하 필드가 추가되었습니다.
 * 기존 v1.0 기록은 gpsMeasured = false 로 읽힙니다.
 *
 * v1.2(운임·부가세·거래처)부터는 fareWon / vatMode / vatWon / clientName 이 추가되었습니다.
 * - [fareWon]은 항상 **공급가액**, [vatWon]은 **부가세 금액**을 저장합니다. (합계 = fareWon + vatWon)
 * - 기존 v1.0/v1.1 기록은 fareWon = 0, vatMode = "NONE", vatWon = 0, clientName = "" 으로 읽힙니다.
 */
data class VehicleLog(
    val id: Long = 0L,
    val date: String,
    val vehicleNo: String = "",
    val route: String = "",
    val startKm: Long = 0L,
    val endKm: Long = 0L,
    val distanceKm: Long = 0L,
    val fuelCost: Long = 0L,
    val otherCost: Long = 0L,
    val memo: String = "",
    /** GPS로 주행거리를 측정한 기록인지 여부 */
    val gpsMeasured: Boolean = false,
    /** GPS 주행 시작 시각(epoch millis), 측정하지 않았으면 0 */
    val gpsStartAt: Long = 0L,
    /** GPS 주행 종료 시각(epoch millis), 측정하지 않았으면 0 */
    val gpsEndAt: Long = 0L,
    /** 저장된 GPS 포인트 개수 */
    val gpsPointCount: Int = 0,
    /** GPS로 측정한 정확한 거리(미터). 소수점 반올림 전 값입니다. */
    val gpsDistanceM: Double = 0.0,
    /** v1.2: 운임 공급가액(원). 부가세 별도면 입력액, 포함이면 역산한 공급가가 저장됩니다. */
    val fareWon: Long = 0L,
    /** v1.2: 부가세 구분 코드 ('EXCLUDED' 별도 10% / 'INCLUDED' 포함 / 'NONE' 없음). 기본값은 없음 */
    val vatMode: String = VatMode.NONE.code,
    /** v1.2: 부가세 금액(원) */
    val vatWon: Long = 0L,
    /** v1.2: 거래처 (선택) */
    val clientName: String = "",
) {
    /** 주유비 + 기타경비 */
    val expenseTotal: Long
        get() = fuelCost + otherCost

    /** 부가세 구분 enum */
    val vatModeKind: VatMode
        get() = VatMode.fromCode(vatMode)

    /** 청구합계 = 공급가(운임) + 부가세 */
    val billedTotalWon: Long
        get() = fareWon + vatWon

    /** 검색어가 차량번호·거래처·구간/용도·메모 중 하나에 포함되는지 확인합니다. */
    fun matches(keyword: String): Boolean {
        val query = keyword.trim().lowercase()
        if (query.isEmpty()) return true
        return vehicleNo.lowercase().contains(query) ||
            clientName.lowercase().contains(query) ||
            route.lowercase().contains(query) ||
            memo.lowercase().contains(query)
    }
}
