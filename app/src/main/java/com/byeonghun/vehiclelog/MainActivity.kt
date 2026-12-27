package com.byeonghun.vehiclelog

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.byeonghun.vehiclelog.ui.VehicleLogApp
import com.byeonghun.vehiclelog.ui.theme.VehicleLogTheme
import com.byeonghun.vehiclelog.widget.TripWidgetProvider

class MainActivity : ComponentActivity() {

    /**
     * 홈 화면 위젯의 [주행 시작]/[주행 종료] 버튼을 눌러 앱이 열렸을 때 전달받은 동작.
     * VehicleLogApp 이 읽어서 권한 확인·GPS 서비스 시작/종료를 처리한 뒤 null 로 비웁니다.
     */
    private var pendingWidgetAction by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleWidgetIntent(intent)
        // 상단 앱바가 항상 짙은 남색이므로 상태 표시줄 아이콘은 밝은 색으로 고정합니다.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        setContent {
            VehicleLogTheme {
                VehicleLogApp(
                    widgetAction = pendingWidgetAction,
                    onWidgetActionHandled = { pendingWidgetAction = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWidgetIntent(intent)
    }

    private fun handleWidgetIntent(intent: Intent?) {
        val action = intent?.getStringExtra(TripWidgetProvider.EXTRA_WIDGET_ACTION) ?: return
        intent.removeExtra(TripWidgetProvider.EXTRA_WIDGET_ACTION)
        pendingWidgetAction = action
    }
}
