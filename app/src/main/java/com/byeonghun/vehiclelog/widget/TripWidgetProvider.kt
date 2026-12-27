package com.byeonghun.vehiclelog.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.byeonghun.vehiclelog.MainActivity
import com.byeonghun.vehiclelog.R
import com.byeonghun.vehiclelog.gps.GpsTracker
import com.byeonghun.vehiclelog.util.Formats

/**
 * 홈 화면 위젯 「차량일지 주행 기록」.
 *
 * - 대기 중:  차량일지 / GPS 대기 중 / [주행 시작]
 * - 주행 중:  차량일지 · 기록 중 / 12.4 km / [주행 종료]
 *
 * 버튼은 백그라운드 서비스 시작을 직접 하지 않고 MainActivity 에 동작(EXTRA_WIDGET_ACTION)을 전달합니다.
 * 앱이 화면에 보이는 상태에서 권한 확인·서비스 시작을 처리하므로 Android 12~15 의
 * 백그라운드/포그라운드 서비스 시작 제한(ForegroundServiceStartNotAllowedException)에 걸리지 않습니다.
 */
class TripWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        if (appWidgetIds.isEmpty()) return
        val views = buildRemoteViews(context)
        appWidgetIds.forEach { appWidgetManager.updateAppWidget(it, views) }
    }

    companion object {
        /** MainActivity 로 전달하는 위젯 동작 Extra 키 */
        const val EXTRA_WIDGET_ACTION = "com.byeonghun.vehiclelog.extra.WIDGET_ACTION"
        const val ACTION_START_TRIP = "start_trip"
        const val ACTION_STOP_TRIP = "stop_trip"

        private const val REQ_OPEN = 100
        private const val REQ_START = 101
        private const val REQ_STOP = 102

        /** 설치된 모든 「차량일지 주행 기록」 위젯을 현재 GPS 상태로 갱신합니다. */
        fun updateAllWidgets(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, TripWidgetProvider::class.java))
            if (ids.isEmpty()) return
            val views = buildRemoteViews(context)
            ids.forEach { manager.updateAppWidget(it, views) }
        }

        /** 현재 GPS 상태에 맞는 위젯 화면을 만듭니다. */
        fun buildRemoteViews(context: Context): RemoteViews {
            val state = GpsTracker.state.value
            val views = RemoteViews(context.packageName, R.layout.widget_trip)

            if (state.tracking) {
                views.setTextViewText(R.id.widget_title, context.getString(R.string.widget_title_tracking))
                views.setTextViewText(R.id.widget_status, Formats.gpsKm(state.distanceMeters))
                views.setTextViewTextSize(R.id.widget_status, TypedValue.COMPLEX_UNIT_SP, 24f)
                views.setTextColor(R.id.widget_status, context.getColor(R.color.widget_status_tracking))
                views.setViewVisibility(R.id.widget_btn_start, View.GONE)
                views.setViewVisibility(R.id.widget_btn_stop, View.VISIBLE)
            } else {
                views.setTextViewText(R.id.widget_title, context.getString(R.string.widget_title_idle))
                views.setTextViewText(R.id.widget_status, context.getString(R.string.widget_status_idle))
                views.setTextViewTextSize(R.id.widget_status, TypedValue.COMPLEX_UNIT_SP, 15f)
                views.setTextColor(R.id.widget_status, context.getColor(R.color.widget_status_idle))
                views.setViewVisibility(R.id.widget_btn_start, View.VISIBLE)
                views.setViewVisibility(R.id.widget_btn_stop, View.GONE)
            }

            views.setOnClickPendingIntent(R.id.widget_root, openAppIntent(context, REQ_OPEN, null))
            views.setOnClickPendingIntent(
                R.id.widget_btn_start,
                openAppIntent(context, REQ_START, ACTION_START_TRIP),
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_stop,
                openAppIntent(context, REQ_STOP, ACTION_STOP_TRIP),
            )
            return views
        }

        private fun openAppIntent(
            context: Context,
            requestCode: Int,
            widgetAction: String?,
        ): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
                if (widgetAction != null) {
                    putExtra(EXTRA_WIDGET_ACTION, widgetAction)
                    data = Uri.parse("vehiclelog://widget/$widgetAction")
                }
            }
            return PendingIntent.getActivity(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
    }
}
