package com.byeonghun.vehiclelog

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.byeonghun.vehiclelog.ui.VehicleLogApp
import com.byeonghun.vehiclelog.ui.theme.VehicleLogTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 상단 앱바가 항상 짙은 남색이므로 상태 표시줄 아이콘은 밝은 색으로 고정합니다.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        setContent {
            VehicleLogTheme {
                VehicleLogApp()
            }
        }
    }
}
