package com.byeonghun.vehiclelog.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.byeonghun.vehiclelog.gps.GpsState
import com.byeonghun.vehiclelog.util.Formats
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * 주행 중 경과 시간을 0.5초마다 다시 계산해 밀리초 단위로 반환합니다.
 * (주행 중이 아니면 0)
 */
@Composable
fun rememberGpsElapsedMillis(tracking: Boolean, startTimeMillis: Long): Long {
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(tracking, startTimeMillis) {
        if (tracking) {
            while (true) {
                nowMillis = System.currentTimeMillis()
                delay(500L)
            }
        } else {
            nowMillis = System.currentTimeMillis()
        }
    }
    return if (tracking && startTimeMillis > 0L) (nowMillis - startTimeMillis).coerceAtLeast(0L) else 0L
}

/** GPS 수신 상태 문구: "GPS 수신 대기 중…" / "GPS 양호 · 정확도 ±8m" 등 */
fun gpsStatusText(state: GpsState): String {
    return when {
        state.pointCount == 0 && state.latestFixAccuracyMeters == null -> "GPS 수신 대기 중…"
        state.pointCount == 0 -> {
            val acc = (state.latestFixAccuracyMeters ?: 0f).roundToInt()
            if (state.latestFixRejected) {
                "정확도 낮음(±${acc}m) · 좋은 신호 대기 중"
            } else {
                "GPS 위치 확인 중… (±${acc}m)"
            }
        }
        else -> {
            val acc = (state.lastAccuracyMeters ?: 0f).roundToInt()
            "GPS 양호 · 정확도 ±${acc}m"
        }
    }
}

/**
 * 메인 화면 상단의 GPS 주행 카드.
 * - 대기 상태: "주행 시작" 버튼 + "GPS로 주행거리를 자동 기록해요"
 * - 주행 중: 실시간 거리(km, 소수 첫째 자리)·경과 시간·GPS 수신 상태 + "주행 종료"/"취소"
 */
@Composable
fun GpsDriveCard(
    state: GpsState,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val elapsedMillis = rememberGpsElapsedMillis(state.tracking, state.startTimeMillis)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (state.tracking) 2.dp else 1.dp,
            color = if (state.tracking) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant,
        ),
        shadowElevation = 1.dp,
    ) {
        if (!state.tracking) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "GPS 주행 기록",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "GPS로 주행거리를 자동 기록해요",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = onStart,
                    modifier = Modifier.height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(text = "주행 시작", fontWeight = FontWeight.Bold)
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.error),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "주행 기록 중",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = gpsStatusText(state),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (state.pointCount > 0) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = Formats.gpsKm(state.distanceMeters),
                        style = MaterialTheme.typography.headlineSmall.copy(fontSize = 30.sp),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = Formats.elapsedClock(elapsedMillis),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier.height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp),
                    ) {
                        Text(text = "취소", style = MaterialTheme.typography.titleSmall)
                    }
                    Button(
                        onClick = onStop,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Stop,
                            contentDescription = null,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "주행 종료",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}
