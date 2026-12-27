package com.byeonghun.vehiclelog.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.byeonghun.vehiclelog.data.VehicleLog
import com.byeonghun.vehiclelog.util.Formats
import java.time.LocalDate

/**
 * 기록 추가/수정 바텀시트.
 * [initialLog]가 null이면 새 기록, 아니면 기존 기록 수정입니다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditLogSheet(
    initialLog: VehicleLog?,
    defaultVehicleNo: String,
    onDismiss: () -> Unit,
    onSave: (VehicleLog) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        EditLogForm(
            initialLog = initialLog,
            defaultVehicleNo = defaultVehicleNo,
            onCancel = onDismiss,
            onSave = onSave,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditLogForm(
    initialLog: VehicleLog?,
    defaultVehicleNo: String,
    onCancel: () -> Unit,
    onSave: (VehicleLog) -> Unit,
) {
    val isEditing = initialLog != null
    val logKey = initialLog?.id ?: 0L
    val todayIso = remember { LocalDate.now().toString() }
    val yesterdayIso = remember { LocalDate.now().minusDays(1).toString() }

    var date by rememberSaveable(logKey) { mutableStateOf(initialLog?.date ?: todayIso) }
    var vehicleNo by rememberSaveable(logKey) {
        mutableStateOf(initialLog?.vehicleNo?.takeIf { it.isNotBlank() } ?: defaultVehicleNo)
    }
    var route by rememberSaveable(logKey) { mutableStateOf(initialLog?.route ?: "") }
    var startKmText by rememberSaveable(logKey) {
        mutableStateOf(initialLog?.startKm?.takeIf { it > 0L }?.toString() ?: "")
    }
    var endKmText by rememberSaveable(logKey) {
        mutableStateOf(initialLog?.endKm?.takeIf { it > 0L }?.toString() ?: "")
    }
    var distanceText by rememberSaveable(logKey) {
        mutableStateOf(initialLog?.distanceKm?.takeIf { it > 0L }?.toString() ?: "")
    }
    var fuelDigits by rememberSaveable(logKey) {
        mutableStateOf(initialLog?.fuelCost?.takeIf { it > 0L }?.toString() ?: "")
    }
    var otherDigits by rememberSaveable(logKey) {
        mutableStateOf(initialLog?.otherCost?.takeIf { it > 0L }?.toString() ?: "")
    }
    var memo by rememberSaveable(logKey) { mutableStateOf(initialLog?.memo ?: "") }
    var autoCalculated by rememberSaveable(logKey) { mutableStateOf(false) }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var triedSave by rememberSaveable { mutableStateOf(false) }

    val startKmValue = startKmText.toLongOrNull()
    val endKmValue = endKmText.toLongOrNull()
    val kmRangeError = startKmValue != null && endKmValue != null && endKmValue <= startKmValue
    val distanceValue = distanceText.toLongOrNull() ?: 0L
    val routeMissing = route.isBlank() && distanceValue <= 0L
    val routeError = triedSave && routeMissing

    /** 시작 km·종료 km가 둘 다 있고 종료가 더 크면 주행거리를 자동 계산합니다. */
    fun applyAutoDistance(newStart: String, newEnd: String) {
        val start = newStart.toLongOrNull()
        val end = newEnd.toLongOrNull()
        val diff = if (start != null && end != null && end > start) end - start else null
        if (diff != null) {
            distanceText = diff.toString()
            autoCalculated = true
        } else if (autoCalculated) {
            distanceText = ""
            autoCalculated = false
        }
    }

    val saveLog: () -> Unit = {
        triedSave = true
        if (!routeMissing && !kmRangeError) {
            onSave(
                VehicleLog(
                    id = initialLog?.id ?: 0L,
                    date = date,
                    vehicleNo = vehicleNo.trim(),
                    route = route.trim(),
                    startKm = startKmValue ?: 0L,
                    endKm = endKmValue ?: 0L,
                    distanceKm = distanceValue,
                    fuelCost = fuelDigits.toLongOrNull() ?: 0L,
                    otherCost = otherDigits.toLongOrNull() ?: 0L,
                    memo = memo.trim(),
                )
            )
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = Formats.dateToUtcMillis(date),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            date = Formats.utcMillisToIso(millis)
                        }
                        showDatePicker = false
                    },
                ) {
                    Text("확인")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("취소")
                }
            },
        ) {
            DatePicker(
                state = datePickerState,
                showModeToggle = false,
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
    ) {
        Text(
            text = if (isEditing) "기록 수정" else "새 기록",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(14.dp))

        // 날짜 선택 (기본 오늘)
        Text(
            text = "날짜",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.height(6.dp))
        OutlinedButton(
            onClick = { showDatePicker = true },
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 14.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.CalendarMonth,
                contentDescription = null,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = Formats.fullDate(date),
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Start,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "변경",
                style = MaterialTheme.typography.labelMedium,
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = date == todayIso,
                onClick = { date = todayIso },
                label = { Text("오늘") },
            )
            FilterChip(
                selected = date == yesterdayIso,
                onClick = { date = yesterdayIso },
                label = { Text("어제") },
            )
        }
        Spacer(modifier = Modifier.height(14.dp))

        // 차량번호 (최근 입력한 번호가 기본값)
        OutlinedTextField(
            value = vehicleNo,
            onValueChange = { vehicleNo = it.take(20) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("차량번호") },
            placeholder = { Text("예: 12가 3456") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
        )
        Spacer(modifier = Modifier.height(10.dp))

        // 구간/용도 (한 줄)
        OutlinedTextField(
            value = route,
            onValueChange = { route = it.take(60) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("구간/용도") },
            placeholder = { Text("예: 인천→평택, 출고") },
            singleLine = true,
            isError = routeError,
            supportingText = if (routeError) {
                { Text("구간/용도를 적거나 주행거리를 입력해 주세요.") }
            } else {
                null
            },
            shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
        )
        Spacer(modifier = Modifier.height(10.dp))

        // 주행거리: 시작/종료 km 자동 계산 또는 직접 입력
        Text(
            text = "주행거리",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            NumberField(
                label = "시작 km",
                value = startKmText,
                onValueChange = { input ->
                    val digits = input.filter { it.isDigit() }.take(7)
                    startKmText = digits
                    applyAutoDistance(newStart = digits, newEnd = endKmText)
                },
                modifier = Modifier.weight(1f),
            )
            NumberField(
                label = "종료 km",
                value = endKmText,
                onValueChange = { input ->
                    val digits = input.filter { it.isDigit() }.take(7)
                    endKmText = digits
                    applyAutoDistance(newStart = startKmText, newEnd = digits)
                },
                modifier = Modifier.weight(1f),
                isError = kmRangeError,
            )
        }
        if (kmRangeError) {
            Text(
                text = "종료 km는 시작 km보다 커야 합니다.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(start = 4.dp, top = 4.dp),
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
            value = distanceText,
            onValueChange = { input ->
                distanceText = input.filter { it.isDigit() }.take(7)
                autoCalculated = false
            },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("주행거리 (km)") },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
            supportingText = {
                Text(
                    if (autoCalculated) {
                        "시작·종료 km에서 자동 계산됨"
                    } else {
                        "직접 입력하거나 시작·종료 km를 넣으면 자동 계산"
                    }
                )
            },
            shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Next,
            ),
        )
        Spacer(modifier = Modifier.height(6.dp))

        // 주유비 / 기타경비 (선택, 기본 0)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MoneyField(
                label = "주유비 (원)",
                value = fuelDigits,
                onValueChange = { fuelDigits = it },
                modifier = Modifier.weight(1f),
            )
            MoneyField(
                label = "기타경비 (원)",
                value = otherDigits,
                onValueChange = { otherDigits = it },
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(modifier = Modifier.height(10.dp))

        // 메모 (선택)
        OutlinedTextField(
            value = memo,
            onValueChange = { memo = it.take(200) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("메모 (선택)") },
            placeholder = { Text("예: 하이패스 3,200원, 정비 등") },
            minLines = 2,
            maxLines = 4,
            shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        )
        Spacer(modifier = Modifier.height(18.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier
                    .weight(1f)
                    .height(54.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text("취소", style = MaterialTheme.typography.titleSmall)
            }
            Button(
                onClick = saveLog,
                modifier = Modifier
                    .weight(2f)
                    .height(54.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text(
                    text = if (isEditing) "수정 저장" else "저장",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

/** km 입력 필드: 숫자만 허용합니다. */
@Composable
private fun NumberField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        label = { Text(text = label, style = MaterialTheme.typography.labelLarge) },
        singleLine = true,
        isError = isError,
        textStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Number,
            imeAction = ImeAction.Next,
        ),
        shape = RoundedCornerShape(14.dp),
    )
}

/** 금액 입력 필드: 숫자만 저장하고 화면에는 천 단위 콤마를 찍어 보여 줍니다. */
@Composable
private fun MoneyField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = remember(value) { Formats.formatDigitsWithCommas(value) },
        onValueChange = { input ->
            onValueChange(input.filter { it.isDigit() }.take(10))
        },
        modifier = modifier,
        label = { Text(text = label, style = MaterialTheme.typography.labelLarge) },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Number,
            imeAction = ImeAction.Next,
        ),
        shape = RoundedCornerShape(14.dp),
    )
}
