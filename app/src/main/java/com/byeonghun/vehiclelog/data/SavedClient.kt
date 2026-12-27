package com.byeonghun.vehiclelog.data

/**
 * v1.3: 주거래처(자주 쓰는 거래처) 1곳.
 *
 * 기록을 저장할 때마다 거래처 이름이 비어 있지 않으면 [VehicleLogRepository.upsertClient] 가
 * 자동으로 저장·갱신합니다. 마지막으로 저장한 기록의 구간·운임(공급가)·부가세 구분을 기억해
 * 바텀시트에서 칩 한 번으로 불러올 수 있습니다.
 *
 * - [lastFareWon] 은 항상 **공급가액** 입니다. (vehicle_logs.fare_won 과 같은 의미)
 * - 부가세 구분이 '포함'이면 입력 칸 금액은 [lastInputWon] 으로 복원합니다.
 */
data class SavedClient(
    val name: String,
    val lastRoute: String = "",
    val lastFareWon: Long = 0L,
    val lastVatMode: String = VatMode.EXCLUDED.code,
    val useCount: Int = 1,
    val lastUsedAt: Long = 0L,
) {
    /** 부가세 구분 enum (알 수 없는 값이면 NONE) */
    val vatModeKind: VatMode
        get() = VatMode.fromCode(lastVatMode)

    /** 최근 운임을 EditSheet 운임 입력 칸에 넣을 금액으로 복원합니다. (포함이면 공급가×1.1 반올림) */
    val lastInputWon: Long
        get() = VatCalc.inputFromSupply(vatModeKind, lastFareWon)
}
