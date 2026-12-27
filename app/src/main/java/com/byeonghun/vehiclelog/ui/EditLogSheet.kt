package com.byeonghun.vehiclelog.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.byeonghun.vehiclelog.data.GpsPoint
import com.byeonghun.vehiclelog.data.SavedClient
import com.byeonghun.vehiclelog.data.VatCalc
import com.byeonghun.vehiclelog.data.VatMode
import com.byeonghun.vehiclelog.data.VehicleLog
import com.byeonghun.vehiclelog.gps.GpsState
import com.byeonghun.vehiclelog.gps.GpsTrip
import com.byeonghun.vehiclelog.ocr.DashboardOcr
import com.byeonghun.vehiclelog.ocr.DashboardOcrFormat
import com.byeonghun.vehiclelog.ocr.DashboardOcrResult
import com.byeonghun.vehiclelog.util.Formats
import kotlinx.coroutines.launch
import java.time.LocalDate

/** 계기판 OCR 메모 줄의 접두사 (다시 인식하면 이 줄만 새 값으로 교체) */
private const val DASHBOARD_MEMO_PREFIX = "계기판 인식"

/** 계기판 사진에서 숫자를 하나도 못 읽었을 때의 안내 */
private const val OCR_FAIL_MESSAGE =
    "숫자를 못 읽었어요. 계기판 화면이 크게, 빛 반사 덜하게 다시 찍어 주세요."

/**
 * 기록 추가/수정 바텀시트.
 * [initialLog]가 null이면 새 기록, 아니면 기존 기록 수정입니다.
 *
 * v1.1: [gpsTrip]이 있으면 GPS 측정값(주행거리·날짜·메모)을 자동으로 채웁니다.
 * 시트 안에서도 주행 시작/종료가 가능하며, 종료된 측정값은 [onSave]의 두 번째 인자로 넘겨
 * gps_points 테이블에 함께 저장됩니다. (GPS 측정이 없으면 null → 기존 포인트 유지)
 *
 * v1.2: 거래처(선택)와 운임(원) + 부가세 칩(별도 10% / 포함 / 없음)을 추가합니다.
 * 입력한 금액과 부가세 구분으로 공급가·부가세·합계를 실시간 계산해 미리 보여 주고,
 * 저장할 때는 공급가를 fareWon에, 부가세를 vatWon에 나누어 저장합니다.
 *
 * v1.3
 * - 계기판 사진 인식: `계기판 사진 인식` 버튼 → 카메라로 찍기/갤러리에서 고르기 → 온디바이스 OCR로
 *   주행거리(TOT)·날짜·메모(평균연비·평균속도·T)를 자동 입력합니다. 사용자가 언제든 직접 고칠 수 있습니다.
 * - 주거래처: `거래처` 칸 아래 `자주 쓰는 거래처` 칩을 누르면 거래처와 비어 있는 구간/운임/부가세를
 *   최근 값으로 채웁니다. 이미 적은 값이 있으면 "최근 조건 적용" 버튼으로 실수 없이 덮어쓸 수 있습니다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditLogSheet(
    initialLog: VehicleLog?,
    defaultVehicleNo: String,
    gpsTrip: GpsTrip? = null,
    gpsState: GpsState = GpsState(),
    initialOcrUri: Uri? = null,
    savedClients: List<SavedClient> = emptyList(),
    onDeleteSavedClient: (String) -> Unit = {},
    onStartTracking: () -> Unit = {},
    onStopTracking: () -> Unit = {},
    onCancelTracking: () -> Unit = {},
    onDismiss: () -> Unit,
    onSave: (VehicleLog, List<GpsPoint>?) -> Unit,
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
            gpsTrip = gpsTrip,
            gpsState = gpsState,
            initialOcrUri = initialOcrUri,
            savedClients = savedClients,
            onDeleteSavedClient = onDeleteSavedClient,
            onStartTracking = onStartTracking,
            onStopTracking = onStopTracking,
            onCancelTracking = onCancelTracking,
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
    gpsTrip: GpsTrip?,
    gpsState: GpsState,
    initialOcrUri: Uri?,
    savedClients: List<SavedClient>,
    onDeleteSavedClient: (String) -> Unit,
    onStartTracking: () -> Unit,
    onStopTracking: () -> Unit,
    onCancelTracking: () -> Unit,
    onCancel: () -> Unit,
    onSave: (VehicleLog, List<GpsPoint>?) -> Unit,
) {
    val isEditing = initialLog != null
    val logKey = initialLog?.id ?: 0L
    val todayIso = remember { LocalDate.now().toString() }
    val yesterdayIso = remember { LocalDate.now().minusDays(1).toString() }

    val gpsTripKey = gpsTrip?.let { "${it.startTimeMillis}-${it.endTimeMillis}-${it.points.size}" } ?: ""
    val gpsRoundedKmText = gpsTrip?.let { Math.round(it.distanceMeters / 1000.0).toString() }
    val gpsMemoInitial = gpsTrip?.let { buildGpsMemo(it) }

    var date by rememberSaveable(logKey) {
        mutableStateOf(
            initialLog?.date
                ?: gpsTrip?.let { Formats.isoDateFromMillis(it.endTimeMillis) }
                ?: todayIso
        )
    }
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
        mutableStateOf(
            initialLog?.distanceKm?.takeIf { it > 0L }?.toString()
                ?: gpsRoundedKmText
                ?: ""
        )
    }
    var fuelDigits by rememberSaveable(logKey) {
        mutableStateOf(initialLog?.fuelCost?.takeIf { it > 0L }?.toString() ?: "")
    }
    var otherDigits by rememberSaveable(logKey) {
        mutableStateOf(initialLog?.otherCost?.takeIf { it > 0L }?.toString() ?: "")
    }
    var clientName by rememberSaveable(logKey) {
        mutableStateOf(initialLog?.clientName ?: "")
    }
    // v1.2: 부가세 구분(기본 별도 10%)과 운임 입력값.
    // '포함'으로 저장된 기록은 입력 칸에 합계(공급가+부가세)를 복원합니다.
    var vatModeCode by rememberSaveable(logKey) {
        mutableStateOf(initialLog?.vatModeKind?.code ?: VatMode.EXCLUDED.code)
    }
    var fareDigits by rememberSaveable(logKey) {
        mutableStateOf(
            initialLog?.let { log ->
                VatCalc.inputFromStored(log.vatModeKind, log.fareWon, log.vatWon)
                    .takeIf { it > 0L }?.toString() ?: ""
            } ?: ""
        )
    }
    var memo by rememberSaveable(logKey) {
        mutableStateOf(
            initialLog?.memo?.takeIf { it.isNotBlank() }
                ?: gpsMemoInitial
                ?: ""
        )
    }
    var autoCalculated by rememberSaveable(logKey) { mutableStateOf(false) }
    var gpsAppliedKey by rememberSaveable(logKey) {
        mutableStateOf(if (gpsTrip != null) gpsTripKey else "")
    }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var triedSave by rememberSaveable { mutableStateOf(false) }

    // v1.3: 계기판 사진 OCR 인식 상태
    val context = LocalContext.current
    val ocrScope = rememberCoroutineScope()
    var ocrLoading by remember { mutableStateOf(false) }
    var ocrResult by remember { mutableStateOf<DashboardOcrResult?>(null) }
    var ocrError by remember { mutableStateOf<String?>(null) }
    // 사진에서 읽은 주행거리 원문(예: "512.5"). null 이 아니면 입력칸을 사진 값으로 채운 것이다.
    var ocrDistanceSource by rememberSaveable(logKey) { mutableStateOf<String?>(null) }
    var showOcrSourceDialog by remember { mutableStateOf(false) }
    var cameraUri by remember { mutableStateOf<Uri?>(null) }

    // v1.3: 주거래처(자주 쓰는 거래처) 상태
    // 부가세 칩을 사용자가 직접 누르면 true — 주거래처 칩이 부가세 구분을 덮어쓰지 않게 합니다.
    var vatModeTouched by rememberSaveable(logKey) { mutableStateOf(false) }
    var pendingClient by remember { mutableStateOf<SavedClient?>(null) }
    var clientToDelete by remember { mutableStateOf<String?>(null) }

    /** OCR 결과 중 읽어낸 숫자가 있으면 주행거리·날짜·메모에 반영합니다. */
    fun applyOcrResult(result: DashboardOcrResult) {
        ocrResult = result
        ocrDistanceSource = null
        if (!result.hasNumbers) {
            ocrError = OCR_FAIL_MESSAGE
            return
        }
        ocrError = null
        result.totKm?.let { km ->
            distanceText = Math.round(km).toString()
            autoCalculated = false
            ocrDistanceSource = DashboardOcrFormat.number(km)
        }
        result.date?.let { recognizedDate ->
            date = recognizedDate
        }
        buildDashboardMemoLine(result)?.let { line ->
            val otherLines = memo.lines().filterNot { it.trim().startsWith(DASHBOARD_MEMO_PREFIX) }
            memo = (otherLines.filter { it.isNotBlank() } + line).joinToString("\n").take(200)
        }
    }

    /** 사진 Uri → 온디바이스 OCR → 입력칸 반영 */
    fun runOcr(uri: Uri) {
        ocrLoading = true
        ocrError = null
        ocrResult = null
        ocrScope.launch {
            val result = try {
                DashboardOcr.recognize(context.applicationContext, uri)
            } catch (e: Exception) {
                DashboardOcrResult()
            }
            ocrLoading = false
            applyOcrResult(result)
        }
    }

    val ocrGalleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) runOcr(uri)
    }
    val ocrCameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = cameraUri
        cameraUri = null
        if (success && uri != null) runOcr(uri)
    }

    fun launchOcrCamera() {
        try {
            val uri = DashboardOcr.newCameraUri(context)
            cameraUri = uri
            ocrCameraLauncher.launch(uri)
        } catch (e: Exception) {
            ocrResult = null
            ocrError = "카메라를 열 수 없어요. 갤러리에서 사진을 골라 주세요."
        }
    }

    fun launchOcrGallery() {
        try {
            ocrGalleryLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        } catch (e: Exception) {
            ocrResult = null
            ocrError = "사진을 고를 수 없어요. 다시 시도해 주세요."
        }
    }

    // 시트가 열린 뒤(또는 열린 상태에서) GPS 주행이 끝나면 측정값을 입력칸에 자동으로 채웁니다.
    LaunchedEffect(gpsTripKey) {
        val trip = gpsTrip
        if (trip != null && gpsTripKey != gpsAppliedKey) {
            gpsAppliedKey = gpsTripKey
            date = Formats.isoDateFromMillis(trip.endTimeMillis)
            distanceText = Math.round(trip.distanceMeters / 1000.0).toString()
            autoCalculated = false
            ocrDistanceSource = null
            val gpsMemo = buildGpsMemo(trip)
            // 이전 GPS 자동측정 줄(재측정 시)은 새 측정값으로 바꾸고, 사용자가 적은 메모는 그대로 둡니다.
            val otherMemoLines = memo.lines().filterNot { it.trim().startsWith("GPS 자동측정") }
            memo = (otherMemoLines + gpsMemo).joinToString("\n").trim()
        }
    }

    // 메인 화면의 `📷 계기판` 버튼으로 사진을 고르고 시트가 열린 경우: 바로 OCR을 돌립니다.
    val initialOcrKey = initialOcrUri?.toString() ?: ""
    LaunchedEffect(initialOcrKey) {
        if (initialOcrUri != null && initialOcrKey.isNotEmpty()) {
            runOcr(initialOcrUri)
        }
    }

    val startKmValue = startKmText.toLongOrNull()
    val endKmValue = endKmText.toLongOrNull()
    val kmRangeError = startKmValue != null && endKmValue != null && endKmValue <= startKmValue
    val distanceValue = distanceText.toLongOrNull() ?: 0L
    val routeMissing = route.isBlank() && distanceValue <= 0L
    val routeError = triedSave && routeMissing

    // v1.2: 운임 입력값 × 부가세 구분 → 공급가·부가세·합계
    val vatMode = VatMode.fromCode(vatModeCode)
    val fareInput = fareDigits.toLongOrNull() ?: 0L
    val vatSplit = VatCalc.split(vatMode, fareInput)

    /**
     * 주거래처 칩을 누르면 거래처 이름을 채우고, 비어 있는 구간/운임/부가세만 최근 값으로 불러옵니다.
     * 이미 적은 값과 다른 최근 조건이 있으면 [pendingClient]에 남겨 "최근 조건 적용" 버튼을 보여 줍니다.
     * [force] = true 면 기존 값도 최근 조건으로 덮어씁니다.
     */
    fun applySavedClient(client: SavedClient, force: Boolean) {
        clientName = client.name.take(30)
        val mode = client.vatModeKind
        val restoredFare = client.lastInputWon
        var skipped = false

        if (vatModeTouched && vatMode != mode) {
            if (force) {
                vatModeCode = mode.code
            } else {
                skipped = true
            }
        } else {
            vatModeCode = mode.code
        }

        if (client.lastRoute.isNotBlank()) {
            if (force || route.isBlank()) {
                route = client.lastRoute.take(60)
            } else if (route.trim() != client.lastRoute.trim()) {
                skipped = true
            }
        }

        if (restoredFare > 0L) {
            if (force || fareDigits.isEmpty()) {
                fareDigits = restoredFare.toString()
            } else if (fareDigits.toLongOrNull() != restoredFare) {
                skipped = true
            }
        }

        pendingClient = if (skipped) client else null
    }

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
            val attachedPoints: List<GpsPoint>? = gpsTrip?.points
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
                    clientName = clientName.trim(),
                    fareWon = vatSplit.supplyWon,
                    vatMode = vatMode.code,
                    vatWon = vatSplit.vatWon,
                    memo = memo.trim(),
                    gpsMeasured = gpsTrip != null || initialLog?.gpsMeasured == true,
                    gpsStartAt = gpsTrip?.startTimeMillis ?: initialLog?.gpsStartAt ?: 0L,
                    gpsEndAt = gpsTrip?.endTimeMillis ?: initialLog?.gpsEndAt ?: 0L,
                    gpsPointCount = gpsTrip?.points?.size ?: initialLog?.gpsPointCount ?: 0,
                    gpsDistanceM = gpsTrip?.distanceMeters ?: initialLog?.gpsDistanceM ?: 0.0,
                ),
                attachedPoints,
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

    // v1.3: 계기판 사진 선택 대화상자 (카메라로 찍기 / 갤러리에서 고르기)
    if (showOcrSourceDialog) {
        AlertDialog(
            onDismissRequest = { showOcrSourceDialog = false },
            title = { Text("계기판 사진 인식") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "계기판 사진을 찍거나 갤러리에서 골라 주세요.\n사진은 휴대폰 안에서만 읽고 어디로도 보내지 않아요.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = {
                            showOcrSourceDialog = false
                            launchOcrCamera()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text("📷 카메라로 찍기", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            showOcrSourceDialog = false
                            launchOcrGallery()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text("🖼️ 갤러리에서 고르기", fontWeight = FontWeight.SemiBold)
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showOcrSourceDialog = false }) { Text("취소") }
            },
        )
    }

    // v1.3: 주거래처 삭제 확인 (목록에서만 빼고, 기존 운행 기록의 거래처 이름은 유지)
    val deletingClient = clientToDelete
    if (deletingClient != null) {
        AlertDialog(
            onDismissRequest = { clientToDelete = null },
            title = { Text("주거래처 삭제") },
            text = {
                Text(
                    "'$deletingClient'을(를) '자주 쓰는 거래처' 목록에서 뺄까요?\n" +
                        "이미 저장한 운행 기록의 거래처 이름은 그대로 남아요."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteSavedClient(deletingClient)
                        if (pendingClient?.name == deletingClient) {
                            pendingClient = null
                        }
                        clientToDelete = null
                    },
                ) {
                    Text(
                        text = "목록에서 삭제",
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { clientToDelete = null }) { Text("취소") }
            },
        )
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
        Spacer(modifier = Modifier.height(10.dp))

        // 시트 안에서도 주행 시작/종료 (또는 적용된 GPS 측정값 확인) 가능
        SheetGpsSection(
            gpsState = gpsState,
            attachedTrip = gpsTrip,
            onStartTracking = onStartTracking,
            onStopTracking = onStopTracking,
            onCancelTracking = onCancelTracking,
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

        // 거래처 (선택, 한 줄)
        OutlinedTextField(
            value = clientName,
            onValueChange = { clientName = it.take(30) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("거래처 (선택)") },
            placeholder = { Text("예: 한빛물류") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
        )

        // v1.3: 자주 쓰는 거래처 칩 — 입력 중이면 포함 검색, 비어 있으면 자주 쓴 상위 거래처
        val clientQuery = clientName.trim()
        val chipClients = if (clientQuery.isEmpty()) {
            savedClients.take(8)
        } else {
            savedClients.filter { it.name.contains(clientQuery, ignoreCase = true) }
        }
        if (chipClients.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (clientQuery.isEmpty()) {
                    "자주 쓰는 거래처"
                } else {
                    "자주 쓰는 거래처 · 검색 ${chipClients.size}곳"
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                chipClients.forEach { client ->
                    SavedClientChip(
                        client = client,
                        selected = clientQuery == client.name,
                        onClick = { applySavedClient(client, force = false) },
                        onDelete = { clientToDelete = client.name },
                    )
                }
            }
            val pending = pendingClient
            if (pending != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${pending.name}의 최근 구간·운임은 이미 적은 값이 있어 그대로 뒀어요.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { applySavedClient(pending, force = true) }) {
                            Text(
                                text = "최근 조건 적용",
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }
                }
            }
        }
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

        // 주행거리: 시작/종료 km 자동 계산, 직접 입력, 또는 계기판 사진 인식(v1.3)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "주행거리",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
            )
            OutlinedButton(
                onClick = { showOcrSourceDialog = true },
                enabled = !ocrLoading,
                modifier = Modifier.height(36.dp),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
            ) {
                Text(
                    text = "📷 계기판 사진 인식",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        // OCR 진행 중 / 결과 요약 / 실패 안내
        val shownOcr = ocrResult
        when {
            ocrLoading -> {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "계기판 사진을 읽는 중…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }
            ocrError != null -> {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                ) {
                    Text(
                        text = ocrError ?: "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
            }
            shownOcr != null && shownOcr.hasNumbers -> {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Text(
                            text = "계기판 인식 결과",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                        )
                        Text(
                            text = buildDashboardSummary(shownOcr),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = buildDashboardAppliedNote(shownOcr) + " 필요 없으면 직접 고치세요.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                        )
                    }
                }
            }
        }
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
                ocrDistanceSource = null
            },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("주행거리 (km)") },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
            supportingText = {
                Text(
                    when {
                        autoCalculated -> "시작·종료 km에서 자동 계산됨"
                        ocrDistanceSource != null ->
                            "계기판 사진 인식 ${ocrDistanceSource} km을 반올림 (직접 수정 가능)"
                        gpsTrip != null && distanceText == gpsRoundedKmText ->
                            "GPS 측정 ${Formats.gpsKm(gpsTrip.distanceMeters)}에서 반올림 (직접 수정 가능)"
                        gpsTrip != null -> "GPS 측정값을 직접 수정함"
                        else -> "직접 입력하거나 시작·종료 km를 넣으면 자동 계산"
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

        // v1.2: 운임 (원) + 부가세 구분 칩 + 실시간 미리보기
        Text(
            text = "운임",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.height(6.dp))
        MoneyField(
            label = when (vatMode) {
                VatMode.INCLUDED -> "운임 (원) · 부가세 포함 금액"
                else -> "운임 (원)"
            },
            value = fareDigits,
            onValueChange = { fareDigits = it },
            modifier = Modifier.fillMaxWidth(),
            imeAction = ImeAction.Done,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "부가세",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            VatMode.entries.forEach { mode ->
                FilterChip(
                    selected = vatMode == mode,
                    onClick = {
                        vatModeCode = mode.code
                        vatModeTouched = true
                    },
                    label = { Text(mode.chipLabel) },
                )
            }
        }
        if (fareDigits.isNotEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Text(
                    text = "공급가 ${Formats.won(vatSplit.supplyWon)} · 부가세 ${Formats.won(vatSplit.vatWon)} · 합계 ${Formats.won(vatSplit.totalWon)}",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))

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

/** 예: "GPS 자동측정 11:50~12:35 (포인트 128건)" */
private fun buildGpsMemo(trip: GpsTrip): String {
    return "GPS 자동측정 ${Formats.clockHm(trip.startTimeMillis)}~${Formats.clockHm(trip.endTimeMillis)} " +
        "(포인트 ${trip.points.size}건)"
}

/**
 * v1.3: 계기판 OCR 결과로 자동 입력할 메모 줄.
 * 예: "계기판 인식: 평균연비 4.25 km/l · 평균속도 48 km/h · T 3456.5 km"
 */
private fun buildDashboardMemoLine(result: DashboardOcrResult): String? {
    val parts = ArrayList<String>()
    result.avgFuelKmPerL?.let { parts.add("평균연비 ${DashboardOcrFormat.fuel(it)} km/l") }
    result.avgSpeedKmh?.let { parts.add("평균속도 ${DashboardOcrFormat.number(it)} km/h") }
    result.tripTKm?.let { parts.add("T ${DashboardOcrFormat.number(it)} km") }
    if (parts.isEmpty()) {
        result.totKm?.let { parts.add("TOT ${DashboardOcrFormat.number(it)} km") }
    }
    if (parts.isEmpty()) return null
    return "$DASHBOARD_MEMO_PREFIX: " + parts.joinToString(" · ")
}

/** 인식 결과 요약. 예: "TOT 512.5 km · 평균연비 4.25 km/l · 평균속도 48 km/h · T 3456.5 km · 날짜 2025-03-18" */
private fun buildDashboardSummary(result: DashboardOcrResult): String {
    val parts = ArrayList<String>()
    result.totKm?.let { parts.add("TOT ${DashboardOcrFormat.number(it)} km") }
    result.avgFuelKmPerL?.let { parts.add("평균연비 ${DashboardOcrFormat.fuel(it)} km/l") }
    result.avgSpeedKmh?.let { parts.add("평균속도 ${DashboardOcrFormat.number(it)} km/h") }
    result.tripTKm?.let { parts.add("T ${DashboardOcrFormat.number(it)} km") }
    result.date?.let { parts.add("날짜 $it") }
    return parts.joinToString(" · ")
}

/** 인식 결과가 어디에 반영됐는지 안내. 예: "주행거리 513 km · 날짜 3월 18일 (화) · 메모에 자동 반영했어요." */
private fun buildDashboardAppliedNote(result: DashboardOcrResult): String {
    val parts = ArrayList<String>()
    result.totKm?.let { parts.add("주행거리 ${Math.round(it)} km") }
    result.date?.let { parts.add("날짜 ${Formats.displayDate(it)}") }
    if (buildDashboardMemoLine(result) != null) parts.add("메모")
    if (parts.isEmpty()) return "자동 반영된 항목이 없어요."
    return parts.joinToString(" · ") + "에 자동 반영했어요."
}

/** v1.3: 자주 쓰는 거래처 칩 — 탭하면 불러오기, × 를 누르면 목록에서 삭제 확인. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SavedClientChip(
    client: SavedClient,
    selected: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.secondaryContainer
    }
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSecondaryContainer
    }
    Surface(
        onClick = onClick,
        modifier = Modifier
            .height(36.dp)
            .widthIn(max = 240.dp),
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = client.name,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "${client.name} 주거래처 목록에서 삭제",
                    tint = contentColor.copy(alpha = 0.8f),
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

/**
 * 바텀시트 상단의 GPS 영역.
 * 주행 중이면 실시간 거리·경과 시간과 주행 종료/취소 버튼을, 대기 중이면 주행 시작 버튼을 보여 줍니다.
 */
@Composable
private fun SheetGpsSection(
    gpsState: GpsState,
    attachedTrip: GpsTrip?,
    onStartTracking: () -> Unit,
    onStopTracking: () -> Unit,
    onCancelTracking: () -> Unit,
) {
    val elapsedMillis = rememberGpsElapsedMillis(gpsState.tracking, gpsState.startTimeMillis)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            if (gpsState.tracking) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.GpsFixed,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "GPS 기록 중",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text(
                            text = "${Formats.gpsKm(gpsState.distanceMeters)} · ${Formats.elapsedClock(elapsedMillis)} · ${gpsStatusText(gpsState)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    TextButton(onClick = onCancelTracking) {
                        Text(
                            text = "취소",
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    Spacer(modifier = Modifier.width(2.dp))
                    Button(
                        onClick = onStopTracking,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                    ) {
                        Text(text = "주행 종료", fontWeight = FontWeight.Bold)
                    }
                }
                if (attachedTrip != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "새 측정을 종료하면 아래 입력값이 새 측정값으로 바뀝니다.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.GpsFixed,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (attachedTrip != null) "GPS 측정값 적용됨" else "GPS 자동 주행거리",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text(
                            text = if (attachedTrip != null) {
                                "${Formats.gpsKm(attachedTrip.distanceMeters)} · 포인트 ${attachedTrip.points.size}건 · " +
                                    "${Formats.clockHm(attachedTrip.startTimeMillis)}~${Formats.clockHm(attachedTrip.endTimeMillis)}"
                            } else {
                                "주행 시작을 누르면 GPS로 거리를 자동 기록해요"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = onStartTracking,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = if (attachedTrip != null) "다시 측정" else "주행 시작",
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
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
    imeAction: ImeAction = ImeAction.Next,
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
            imeAction = imeAction,
        ),
        shape = RoundedCornerShape(14.dp),
    )
}
