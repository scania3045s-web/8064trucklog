package com.byeonghun.vehiclelog.data

/**
 * 차량일지 1건을 나타내는 데이터 모델.
 * date는 "yyyy-MM-dd" 형식의 ISO 문자열로 저장합니다.
 * startKm / endKm는 선택 입력이고, distanceKm는 시작·종료 km 자동 계산값 또는 직접 입력값입니다.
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
) {
    /** 주유비 + 기타경비 */
    val expenseTotal: Long
        get() = fuelCost + otherCost

    /** 검색어가 차량번호·구간/용도·메모 중 하나에 포함되는지 확인합니다. */
    fun matches(keyword: String): Boolean {
        val query = keyword.trim().lowercase()
        if (query.isEmpty()) return true
        return vehicleNo.lowercase().contains(query) ||
            route.lowercase().contains(query) ||
            memo.lowercase().contains(query)
    }
}
