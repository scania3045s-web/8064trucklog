package com.byeonghun.vehiclelog.ui

import android.content.Intent
import android.widget.Toast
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
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.byeonghun.vehiclelog.data.VehicleLog
import com.byeonghun.vehiclelog.data.VehicleLogRepository
import com.byeonghun.vehiclelog.util.CsvExporter
import com.byeonghun.vehiclelog.util.Formats
import java.time.YearMonth

/**
 * 차량일지 간편양식 메인 화면.
 * 월별 목록·요약·검색·기록 추가/수정/삭제·CSV 내보내기를 한 화면에서 처리합니다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VehicleLogApp() {
    val context = LocalContext.current
    val repository = remember { VehicleLogRepository(context) }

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

    // 선택한 달이 바뀌거나 저장·삭제(refreshTick)가 일어나면 목록을 다시 읽습니다.
    LaunchedEffect(monthText, refreshTick) {
        val (startIso, endIso) = Formats.monthRange(month)
        monthLogs = repository.getLogsBetween(startIso, endIso)
        lastVehicleNo = repository.lastVehicleNo()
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
            onDismiss = {
                showEditor = false
                editingId = null
            },
            onSave = { saved ->
                val message = if (saved.id == 0L) {
                    repository.insert(saved)
                    "기록을 저장했습니다."
                } else {
                    repository.update(saved)
                    "기록을 수정했습니다."
                }
                showEditor = false
                editingId = null
                // 저장한 기록의 날짜가 있는 달로 이동해 목록에서 바로 확인하게 합니다.
                monthText = Formats.yearMonthFromIso(saved.date).toString()
                refreshTick++
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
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

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(text = "차량일지", fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    actionIconContentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                actions = {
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

            SummaryCard(logs = monthLogs, month = month)

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("차량번호·구간·메모 검색") },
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

/** 선택한 달의 총 건수·총 주행거리·총 주유비·총 기타경비를 보여 주는 요약 카드. */
@Composable
private fun SummaryCard(
    logs: List<VehicleLog>,
    month: YearMonth,
    modifier: Modifier = Modifier,
) {
    val totalDistance = logs.sumOf { it.distanceKm }
    val totalFuel = logs.sumOf { it.fuelCost }
    val totalOther = logs.sumOf { it.otherCost }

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
            Spacer(modifier = Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                SummaryMetric(
                    label = "총 건수",
                    value = "${logs.size}건",
                    modifier = Modifier.weight(1f),
                )
                SummaryMetric(
                    label = "총 주행거리",
                    value = Formats.km(totalDistance),
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                SummaryMetric(
                    label = "총 주유비",
                    value = Formats.won(totalFuel),
                    modifier = Modifier.weight(1f),
                )
                SummaryMetric(
                    label = "총 기타경비",
                    value = Formats.won(totalOther),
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

/** 날짜·차량번호·구간/용도·주행거리·경비 합계를 보여 주는 기록 카드. 탭하면 수정, 휴지통을 누르면 삭제 확인. */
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
