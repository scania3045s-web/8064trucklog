package com.byeonghun.vehiclelog.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.byeonghun.vehiclelog.data.SavedClient
import com.byeonghun.vehiclelog.data.VatMode
import com.byeonghun.vehiclelog.data.VehicleLog
import com.byeonghun.vehiclelog.data.VehicleLogRepository
import com.byeonghun.vehiclelog.gps.GpsTracker
import com.byeonghun.vehiclelog.gps.GpsTrackingService
import com.byeonghun.vehiclelog.gps.GpsTrip
import com.byeonghun.vehiclelog.ocr.DashboardOcr
import com.byeonghun.vehiclelog.util.CsvExporter
import com.byeonghun.vehiclelog.util.Formats
import com.byeonghun.vehiclelog.widget.TripWidgetProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.YearMonth

/**
 * 차량일지 간편양식 메인 화면.
 * 월별 목록·요약·검색·기록 추가/수정/삭제·CSV 내보내기·GPS 주행 기록을 한 화면에서 처리합니다.
 *
 * [widgetAction]은 홈 화면 위젯의 주행 시작/종료 버튼을 눌러 앱이 열렸을 때 전달되는 동작입니다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VehicleLogApp(
    widgetAction: String? = null,
    onWidgetActionHandled: () -> Unit = {},
) {
    val context = LocalContext.current
    val repository = remember { VehicleLogRepository(context) }
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val currentMonth = remember { YearMonth.now() }

    var monthText by rememberSaveable { mutableStateOf(currentMonth.toString()) }
    val month = remember(monthText) {
        try {
            YearMonth.parse(monthText)
        } catch (e: Exception) {
            YearMonth.now()
        }
    }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var monthLogs by remember { mutableStateOf<List<VehicleLog>>(emptyList()) }
    var lastVehicleNo by remember { mutableStateOf("") }
    var refreshTick by remember { mutableIntStateOf(0) }

    var showEditor by rememberSaveable { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    var deleteTarget by remember { mutableStateOf<VehicleLog?>(null) }
    var showExportMenu by remember { mutableStateOf(false) }

    // v1.3: 주거래처 목록 (기록을 저장·삭제할 때마다 다시 읽습니다)
    var savedClients by remember { mutableStateOf<List<SavedClient>>(emptyList()) }
    // v1.3: 메인 `📷 계기판` 버튼으로 고른 사진 Uri — 시트가 열리면 바로 OCR을 시작합니다.
    var ocrStartUriText by rememberSaveable { mutableStateOf<String?>(null) }
    var quickCameraUri by remember { mutableStateOf<Uri?>(null) }
    var showQuickOcrDialog by remember { mutableStateOf(false) }

    // GPS 주행 상태 (GpsTrackingService 가 갱신하는 StateFlow)
    val gpsState by GpsTracker.state.collectAsState()
    var pendingTrip by remember { mutableStateOf<GpsTrip?>(null) }
    var showCancelGpsDialog by remember { mutableStateOf(false) }
    var showLocationDeniedDialog by remember { mutableStateOf(false) }
    var showGpsDisabledDialog by remember { mutableStateOf(false) }
    var startRequestedAfterPermission by remember { mutableStateOf(false) }
    var locationPermissionGrantedEvent by remember { mutableStateOf<Boolean?>(null) }
    // 알림 권한은 한 번만 요청하고, 거부되면 다시 묻지 않습니다. (GPS 기록은 알림 권한 없이도 동작)
    var notificationPermissionAsked by rememberSaveable { mutableStateOf(false) }

    // 위치 권한(필수)과 알림 권한(Android 13+, 선택)을 함께 요청합니다.
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val fineGranted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED
        if (startRequestedAfterPermission) {
            startRequestedAfterPermission = false
            if (fineGranted) {
                locationPermissionGrantedEvent = true
            } else {
                showLocationDeniedDialog = true
            }
        }
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        // 알림 권한을 거부해도 GPS 기록은 계속 진행됩니다. (상단 알림만 표시되지 않음)
    }

    /** 메인 화면 `📷 계기판` 버튼으로 고른 사진으로 새 기록 시트를 바로 열고 OCR을 시작합니다. */
    fun openEditorWithOcr(uri: Uri) {
        editingId = null
        pendingTrip = null
        ocrStartUriText = uri.toString()
        showEditor = true
    }

    // v1.3: 메인 화면에서 바로 계기판 사진을 찍거나 골라 새 기록을 시작합니다.
    val quickOcrGalleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) openEditorWithOcr(uri)
    }
    val quickOcrCameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = quickCameraUri
        quickCameraUri = null
        if (success && uri != null) openEditorWithOcr(uri)
    }

    fun launchQuickOcrCamera() {
        try {
            val uri = DashboardOcr.newCameraUri(context)
            quickCameraUri = uri
            quickOcrCameraLauncher.launch(uri)
        } catch (e: Exception) {
            Toast.makeText(context, "카메라를 열 수 없어요. 갤러리에서 사진을 골라 주세요.", Toast.LENGTH_LONG).show()
        }
    }

    fun launchQuickOcrGallery() {
        try {
            quickOcrGalleryLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        } catch (e: Exception) {
            Toast.makeText(context, "사진을 고를 수 없어요. 다시 시도해 주세요.", Toast.LENGTH_LONG).show()
        }
    }

    /** 선택한 달이 바뀌거나 저장·삭제(refreshTick)가 일어나면 목록을 다시 읽습니다. */
    LaunchedEffect(monthText, refreshTick) {
        val (startIso, endIso) = Formats.monthRange(month)
        monthLogs = repository.getLogsBetween(startIso, endIso)
        lastVehicleNo = repository.lastVehicleNo()
        savedClients = repository.getSavedClients()
    }

    fun openAppSettings() {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(context, "앱 설정을 열 수 없습니다.", Toast.LENGTH_SHORT).show()
        }
    }

    /** 위치 권한·GPS 설정을 확인한 뒤 GPS 주행 기록을 시작합니다. */
    fun beginTracking() {
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        val gpsEnabled = try {
            locationManager?.isProviderEnabled(LocationManager.GPS_PROVIDER) == true
        } catch (e: Exception) {
            false
        }
        if (!gpsEnabled) {
            showGpsDisabledDialog = true
            return
        }
        // Android 13+ 알림 권한은 상단 진행 알림 표시용이라 거부해도 기록은 시작합니다.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !notificationPermissionAsked &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionAsked = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        GpsTrackingService.start(context)
    }

    /** 주행 시작 요청: 정확한 위치 권한이 없으면 먼저 권한을 요청합니다. */
    fun requestStartTracking() {
        val fineGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        if (fineGranted) {
            beginTracking()
            return
        }
        startRequestedAfterPermission = true
        val permissions = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
            notificationPermissionAsked = true
        }
        locationPermissionLauncher.launch(permissions.toTypedArray())
    }

    /** 주행 종료 요청: 서비스가 측정 결과(finishedTrip)를 만들면 바텀시트가 자동으로 열립니다. */
    fun requestStopTracking() {
        if (GpsTracker.state.value.tracking) {
            GpsTrackingService.stop(context)
        }
    }

    /** 주행 취소: 측정값을 버리고 대기 상태로 돌아갑니다. */
    fun requestCancelTracking() {
        if (GpsTracker.state.value.tracking) {
            GpsTrackingService.cancel(context)
        }
    }

    // 위치 권한을 허용받은 직후 실제로 기록을 시작합니다.
    LaunchedEffect(locationPermissionGrantedEvent) {
        if (locationPermissionGrantedEvent == true) {
            locationPermissionGrantedEvent = null
            beginTracking()
        }
    }

    // 서비스 시작 실패 같은 GPS 오류를 스낵바로 안내합니다.
    LaunchedEffect(gpsState.errorMessage) {
        val message = gpsState.errorMessage
        if (message != null) {
            GpsTracker.clearError()
            snackbarHostState.showSnackbar(message = message, withDismissAction = true)
        }
    }

    // 주행 종료 → 측정값(거리·출발/도착 시각·포인트 수)을 가진 기록 바텀시트를 자동으로 엽니다.
    LaunchedEffect(gpsState.finishedTrip) {
        val trip = gpsState.finishedTrip
        if (trip != null) {
            pendingTrip = trip
            ocrStartUriText = null
            if (!showEditor) {
                editingId = null
                showEditor = true
            }
            GpsTracker.consumeFinishedTrip()
        }
    }

    // 홈 화면 위젯의 주행 시작/종료 버튼 처리 (앱이 화면에 보일 때 실행되므로 FGS 제한에 걸리지 않음)
    LaunchedEffect(widgetAction) {
        if (widgetAction == null) return@LaunchedEffect
        // 위젯 탭으로 앱이 막 열린 직후에도 액티비티가 완전히 화면에 올라온 뒤 처리되도록 잠깐 기다립니다.
        delay(300L)
        when (widgetAction) {
            TripWidgetProvider.ACTION_START_TRIP -> {
                requestStartTracking()
                onWidgetActionHandled()
            }
            TripWidgetProvider.ACTION_STOP_TRIP -> {
                requestStopTracking()
                onWidgetActionHandled()
            }
            else -> onWidgetActionHandled()
        }
    }

    val visibleLogs = remember(monthLogs, searchQuery) {
        if (searchQuery.isBlank()) monthLogs else monthLogs.filter { it.matches(searchQuery) }
    }

    val editingLog = remember(editingId, monthLogs) {
        editingId?.let { id -> monthLogs.firstOrNull { it.id == id } }
    }

    /** CSV를 만들어 공유 시트를 엽니다. */
    fun exportLogs(logs: List<VehicleLog>, fileLabel: String, title: String, emptyMessage: String) {
        if (logs.isEmpty()) {
            Toast.makeText(context, emptyMessage, Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val file = CsvExporter.exportToCache(context, logs, fileLabel)
            val shareIntent = CsvExporter.buildShareIntent(context, file)
            context.startActivity(Intent.createChooser(shareIntent, "차량일지 CSV 내보내기"))
            Toast.makeText(
                context,
                "${title} 차량일지 ${logs.size}건을 CSV로 만들었습니다.",
                Toast.LENGTH_SHORT,
            ).show()
        } catch (e: Exception) {
            Toast.makeText(
                context,
                "CSV 내보내기에 실패했습니다. (${e.message ?: "원인을 알 수 없음"})",
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    if (showEditor) {
        EditLogSheet(
            initialLog = editingLog,
            defaultVehicleNo = lastVehicleNo,
            gpsTrip = pendingTrip,
            gpsState = gpsState,
            initialOcrUri = ocrStartUriText?.let { Uri.parse(it) },
            savedClients = savedClients,
            onDeleteSavedClient = { name ->
                repository.deleteClient(name)
                savedClients = repository.getSavedClients()
            },
            onStartTracking = { requestStartTracking() },
            onStopTracking = { requestStopTracking() },
            onCancelTracking = { showCancelGpsDialog = true },
            onDismiss = {
                showEditor = false
                editingId = null
                pendingTrip = null
                ocrStartUriText = null
            },
            onSave = { saved, gpsPoints ->
                val message = if (saved.id == 0L) {
                    repository.insert(saved, gpsPoints)
                    if (gpsPoints != null) {
                        "기록을 저장했습니다. (GPS 포인트 ${gpsPoints.size}건 포함)"
                    } else {
                        "기록을 저장했습니다."
                    }
                } else {
                    repository.update(saved, gpsPoints)
                    if (gpsPoints != null) {
                        "기록을 수정했습니다. (GPS 포인트 ${gpsPoints.size}건 포함)"
                    } else {
                        "기록을 수정했습니다."
                    }
                }
                showEditor = false
                editingId = null
                pendingTrip = null
                ocrStartUriText = null
                // 저장한 기록의 날짜가 있는 달로 이동해 목록에서 바로 확인하게 합니다.
                monthText = Formats.yearMonthFromIso(saved.date).toString()
                refreshTick++
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            },
        )
    }

    if (showCancelGpsDialog) {
        AlertDialog(
            onDismissRequest = { showCancelGpsDialog = false },
            title = { Text("주행 기록 취소") },
            text = { Text("지금까지 측정한 주행거리를 저장하지 않고 취소할까요?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showCancelGpsDialog = false
                        requestCancelTracking()
                        Toast.makeText(context, "GPS 주행 기록을 취소했습니다.", Toast.LENGTH_SHORT).show()
                    },
                ) {
                    Text(
                        text = "취소하기",
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showCancelGpsDialog = false }) { Text("계속 기록") }
            },
        )
    }

    if (showLocationDeniedDialog) {
        AlertDialog(
            onDismissRequest = { showLocationDeniedDialog = false },
            title = { Text("위치 권한이 필요해요") },
            text = {
                Text(
                    "GPS 주행거리를 기록하려면 '정확한 위치' 권한이 필요해요.\n" +
                        "설정 > 앱 > 차량일지 > 권한에서 위치를 '허용'으로 바꿔 주세요."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLocationDeniedDialog = false
                        openAppSettings()
                    },
                ) {
                    Text("앱 설정 열기", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLocationDeniedDialog = false }) { Text("닫기") }
            },
        )
    }

    if (showGpsDisabledDialog) {
        AlertDialog(
            onDismissRequest = { showGpsDisabledDialog = false },
            title = { Text("GPS가 꺼져 있어요") },
            text = { Text("위치 서비스(GPS)를 켜야 주행거리를 자동으로 기록할 수 있어요.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showGpsDisabledDialog = false
                        try {
                            context.startActivity(
                                Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        } catch (e: Exception) {
                            Toast.makeText(context, "위치 설정을 열 수 없습니다.", Toast.LENGTH_SHORT).show()
                        }
                    },
                ) {
                    Text("설정 열기", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showGpsDisabledDialog = false }) { Text("닫기") }
            },
        )
    }

    val target = deleteTarget
    if (target != null) {
        val targetLabel = listOf(
            Formats.displayDate(target.date),
            target.route.ifBlank { target.vehicleNo },
        ).filter { it.isNotBlank() }.joinToString(" · ")
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("기록 삭제") },
            text = {
                Text(
                    "${targetLabel} 기록을 삭제할까요?\n" +
                        "삭제한 기록은 되돌릴 수 없습니다."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        repository.delete(target.id)
                        deleteTarget = null
                        refreshTick++
                        Toast.makeText(context, "기록을 삭제했습니다.", Toast.LENGTH_SHORT).show()
                    },
                ) {
                    Text(
                        text = "삭제",
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("취소") }
            },
        )
    }

    // v1.3: 메인 화면 `📷 계기판` 버튼 → 카메라/갤러리 선택 대화상자
    if (showQuickOcrDialog) {
        AlertDialog(
            onDismissRequest = { showQuickOcrDialog = false },
            title = { Text("계기판 사진으로 기록") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "계기판 사진을 찍거나 갤러리에서 고르면 주행거리·연비·속도를 자동으로 읽어 새 기록으로 채워 드려요.\n사진은 휴대폰 안에서만 읽고 어디로도 보내지 않아요.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = {
                            showQuickOcrDialog = false
                            launchQuickOcrCamera()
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
                            showQuickOcrDialog = false
                            launchQuickOcrGallery()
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
                TextButton(onClick = { showQuickOcrDialog = false }) { Text("취소") }
            },
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(text = "차량일지", fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    actionIconContentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                actions = {
                    TextButton(
                        onClick = { showQuickOcrDialog = true },
                        contentPadding = PaddingValues(horizontal = 8.dp),
                    ) {
                        Text(
                            text = "📷 계기판",
                            color = MaterialTheme.colorScheme.onPrimary,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                        )
                    }
                    Box {
                        IconButton(onClick = { showExportMenu = true }) {
                            Icon(
                                imageVector = Icons.Filled.Share,
                                contentDescription = "CSV 내보내기",
                            )
                        }
                        DropdownMenu(
                            expanded = showExportMenu,
                            onDismissRequest = { showExportMenu = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("${Formats.monthTitle(month)} CSV 내보내기") },
                                onClick = {
                                    showExportMenu = false
                                    exportLogs(
                                        logs = monthLogs,
                                        fileLabel = CsvExporter.monthLabel(month),
                                        title = Formats.monthTitle(month),
                                        emptyMessage = "${Formats.monthTitle(month)}에는 내보낼 기록이 없습니다.",
                                    )
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("전체 기간 CSV 내보내기") },
                                onClick = {
                                    showExportMenu = false
                                    exportLogs(
                                        logs = repository.getAllLogs(),
                                        fileLabel = "전체",
                                        title = "전체 기간",
                                        emptyMessage = "내보낼 기록이 없습니다.",
                                    )
                                },
                            )
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    editingId = null
                    pendingTrip = null
                    ocrStartUriText = null
                    showEditor = true
                },
                icon = { Icon(imageVector = Icons.Filled.Add, contentDescription = null) },
                text = { Text(text = "기록 추가", fontWeight = FontWeight.Bold) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
        ) {
            Spacer(modifier = Modifier.height(10.dp))

            MonthSelector(
                month = month,
                isCurrentMonth = month == currentMonth,
                onPrevious = { monthText = month.minusMonths(1).toString() },
                onNext = { monthText = month.plusMonths(1).toString() },
                onToday = { monthText = currentMonth.toString() },
            )

            Spacer(modifier = Modifier.height(10.dp))

            // GPS 주행 카드 (요약 카드 바로 위)
            GpsDriveCard(
                state = gpsState,
                onStart = { requestStartTracking() },
                onStop = { requestStopTracking() },
                onCancel = { showCancelGpsDialog = true },
            )

            Spacer(modifier = Modifier.height(10.dp))

            SummaryCard(logs = monthLogs, month = month)

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("차량번호·거래처·구간·메모 검색") },
                leadingIcon = {
                    Icon(imageVector = Icons.Filled.Search, contentDescription = null)
                },
                trailingIcon = if (searchQuery.isNotEmpty()) {
                    {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "검색어 지우기",
                            )
                        }
                    }
                } else {
                    null
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                textStyle = MaterialTheme.typography.bodyLarge,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            )

            if (searchQuery.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "검색 결과 ${visibleLogs.size}건",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (visibleLogs.isEmpty()) {
                    item(key = "empty") {
                        EmptyState(hasSearch = searchQuery.isNotBlank())
                    }
                } else {
                    items(items = visibleLogs, key = { it.id }) { log ->
                        LogCard(
                            log = log,
                            onClick = {
                                editingId = log.id
                                pendingTrip = null
                                ocrStartUriText = null
                                showEditor = true
                            },
                            onDelete = { deleteTarget = log },
                        )
                    }
                }
            }
        }
    }
}

/** "< 2026년 12월 >" 형태의 월 이동 선택기. */
@Composable
private fun MonthSelector(
    month: YearMonth,
    isCurrentMonth: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToday: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        shadowElevation = 1.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onPrevious,
                modifier = Modifier.width(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.ChevronLeft,
                    contentDescription = "이전 달",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = Formats.monthTitle(month),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (!isCurrentMonth) {
                    Text(
                        text = "이번 달로",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onToday)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
            IconButton(
                onClick = onNext,
                modifier = Modifier.width(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.ChevronRight,
                    contentDescription = "다음 달",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

/** 선택한 달의 총 청구합계(운임+부가세)·공급가·부가세·총 주유비·총 기타경비·총 주행거리·건수를 보여 주는 요약 카드. */
@Composable
private fun SummaryCard(
    logs: List<VehicleLog>,
    month: YearMonth,
    modifier: Modifier = Modifier,
) {
    val summary = remember(logs) { VehicleLogRepository.summarize(logs) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.primary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Text(
                text = "${Formats.monthTitle(month)} 요약",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "총 청구합계 (운임+부가세)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f),
                maxLines = 1,
            )
            Text(
                text = Formats.won(summary.totalBilledWon),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                SummaryMetric(
                    label = "공급가 (운임)",
                    value = Formats.won(summary.totalFareWon),
                    modifier = Modifier.weight(1f),
                )
                SummaryMetric(
                    label = "부가세 (10%)",
                    value = Formats.won(summary.totalVatWon),
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                SummaryMetric(
                    label = "총 주유비",
                    value = Formats.won(summary.totalFuelWon),
                    modifier = Modifier.weight(1f),
                )
                SummaryMetric(
                    label = "총 기타경비",
                    value = Formats.won(summary.totalOtherWon),
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                SummaryMetric(
                    label = "총 주행거리",
                    value = Formats.km(summary.totalDistanceKm),
                    modifier = Modifier.weight(1f),
                )
                SummaryMetric(
                    label = "건수",
                    value = "${summary.count}건",
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun SummaryMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f),
            maxLines = 1,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 날짜·차량번호·거래처·구간/용도·주행거리·운임(공급가+부가세)·경비 합계를 보여 주는 기록 카드. 탭하면 수정, 휴지통을 누르면 삭제 확인. */
@Composable
private fun LogCard(
    log: VehicleLog,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedCard(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = Formats.displayDate(log.date),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        if (log.vehicleNo.isNotBlank()) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                            ) {
                                Text(
                                    text = log.vehicleNo,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                        if (log.gpsMeasured) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                            ) {
                                Text(
                                    text = "GPS",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }

                    if (log.clientName.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Text(
                                text = "거래처 ${log.clientName}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }

                    if (log.route.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = log.route,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    // v1.2: 운임 합계(공급가+부가세)와 부가세 구분·내역
                    if (log.billedTotalWon > 0L) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(end = 12.dp),
                        ) {
                            Text(
                                text = "운임 ${Formats.won(log.billedTotalWon)}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                            ) {
                                Text(
                                    text = vatTagText(log.vatModeKind),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                        if (log.vatModeKind != VatMode.NONE) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "공급가 ${Formats.won(log.fareWon)} · 부가세 ${Formats.won(log.vatWon)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    if (log.distanceKm > 0L || log.expenseTotal > 0L) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (log.distanceKm > 0L) {
                                Text(
                                    text = "주행 ${Formats.km(log.distanceKm)}",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            if (log.distanceKm > 0L && log.expenseTotal > 0L) {
                                Spacer(modifier = Modifier.width(10.dp))
                            }
                            if (log.expenseTotal > 0L) {
                                Text(
                                    text = "경비 합계 ${Formats.won(log.expenseTotal)}",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }

                    if (log.fuelCost > 0L || log.otherCost > 0L) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = buildExpenseLine(log),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = "삭제",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (log.memo.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = log.memo,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = 12.dp),
                )
            }
        }
    }
}

/** 예: "주유비 50,000원 · 기타경비 12,000원" */
private fun buildExpenseLine(log: VehicleLog): String {
    val parts = ArrayList<String>()
    if (log.fuelCost > 0L) parts.add("주유비 ${Formats.won(log.fuelCost)}")
    if (log.otherCost > 0L) parts.add("기타경비 ${Formats.won(log.otherCost)}")
    return parts.joinToString(separator = " · ")
}

/** 기록 카드의 부가세 구분 배지 문구 */
private fun vatTagText(mode: VatMode): String = when (mode) {
    VatMode.EXCLUDED -> "부가세 별도 10%"
    VatMode.INCLUDED -> "부가세 포함"
    VatMode.NONE -> "부가세 없음"
}

@Composable
private fun EmptyState(hasSearch: Boolean) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 64.dp, start = 16.dp, end = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = if (hasSearch) "검색 결과가 없어요." else "이 달에는 기록이 없어요.",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (hasSearch) {
                "다른 검색어로 찾아보세요."
            } else {
                "아래 '기록 추가' 버튼으로 첫 기록을 남겨 보세요."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
