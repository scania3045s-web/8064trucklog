package com.byeonghun.vehiclelog.data

/**
 * v1.2: 부가세 구분.
 * DB의 vat_mode 컬럼에는 [code] 문자열('EXCLUDED' / 'INCLUDED' / 'NONE')이 저장됩니다.
 *
 * - EXCLUDED: 별도 10%  → 입력액이 공급가, 부가세 = round(입력액 × 0.1), 합계 = 공급가 + 부가세
 * - INCLUDED: 포함 역산  → 입력액이 합계, 공급가 = round(입력액 ÷ 1.1), 부가세 = 입력액 − 공급가
 * - NONE    : 없음/면세 → 입력액이 공급가, 부가세 = 0, 합계 = 입력액
 */
enum class VatMode(val code: String, val chipLabel: String, val csvLabel: String) {
    EXCLUDED("EXCLUDED", "별도 10%", "별도 10%"),
    INCLUDED("INCLUDED", "포함", "포함"),
    NONE("NONE", "없음", "없음");

    companion object {
        /** 알 수 없는 값(빈 문자열·컬럼 없음 포함)은 안전하게 [NONE]으로 읽습니다. */
        fun fromCode(code: String?): VatMode =
            entries.firstOrNull { it.code.equals(code?.trim(), ignoreCase = true) } ?: NONE
    }
}

/** 부가세 계산 결과 (원 단위, 공급가액 기준으로 저장). */
data class VatSplit(val supplyWon: Long, val vatWon: Long, val totalWon: Long)

object VatCalc {

    /** [mode]와 입력 금액으로 공급가·부가세·합계를 계산합니다. (원 단위 반올림) */
    fun split(mode: VatMode, inputWon: Long): VatSplit {
        val amount = if (inputWon < 0L) 0L else inputWon
        return when (mode) {
            VatMode.EXCLUDED -> {
                val vat = Math.round(amount * 0.1)
                VatSplit(supplyWon = amount, vatWon = vat, totalWon = amount + vat)
            }
            VatMode.INCLUDED -> {
                val supply = Math.round(amount / 1.1)
                VatSplit(supplyWon = supply, vatWon = amount - supply, totalWon = amount)
            }
            VatMode.NONE -> VatSplit(supplyWon = amount, vatWon = 0L, totalWon = amount)
        }
    }

    /**
     * 저장된 공급가(fare_won)·부가세(vat_won)에서 EditSheet의 운임 입력 칸에 복원할 금액을 구합니다.
     * - INCLUDED: 입력 칸에는 합계(공급가 + 부가세)를 복원
     * - EXCLUDED / NONE: 입력 칸에는 공급가를 복원
     */
    fun inputFromStored(mode: VatMode, fareWon: Long, vatWon: Long): Long =
        if (mode == VatMode.INCLUDED) fareWon + vatWon else fareWon

    /**
     * v1.3: 저장된 공급가액만으로 EditSheet 운임 입력 칸에 넣을 금액을 복원합니다.
     * (주거래처의 최근 운임을 불러올 때 사용)
     * - INCLUDED: 입력 금액은 합계이므로 공급가 × 1.1 반올림
     * - EXCLUDED / NONE: 공급가 그대로
     */
    fun inputFromSupply(mode: VatMode, fareWon: Long): Long {
        val supply = if (fareWon < 0L) 0L else fareWon
        return when (mode) {
            VatMode.INCLUDED -> Math.round(supply * 1.1)
            VatMode.EXCLUDED, VatMode.NONE -> supply
        }
    }
}
