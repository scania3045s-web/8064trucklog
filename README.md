# 차량일지 (VehicleLogSimple) — Android 간편양식

운전자·차주가 한 손으로 빠르게 기록하는 **차량일지 간편양식** Android Studio 프로젝트입니다.
Kotlin + Jetpack Compose + Material 3로 작성했으며, 데이터는 기기 안의 SQLite에 저장됩니다.

- 앱 표시 이름: `차량일지`
- 패키지명(applicationId): `com.byeonghun.vehiclelog`
- 버전: **1.1** (`versionCode = 2`)
- 지원 버전: Android 8.0(API 26) 이상, `compileSdk = 35`, `targetSdk = 35`
- 언어/도구: Kotlin 2.0.21, Android Gradle Plugin 8.7.3, Gradle 8.9, JDK 17

---

## v1.1 변경 사항 (GPS 주행거리 자동 기록 + 홈 화면 위젯)

- **GPS 주행 기록**: 메인 화면 상단의 GPS 주행 카드에서 `주행 시작` → GPS로 주행거리를 자동 누적 → `주행 종료` →
  측정 거리·출발/도착 시각·포인트 수가 채워진 기록 바텀시트가 자동으로 열립니다.
  - Foreground Service(`GpsTrackingService`, `foregroundServiceType="location"`)로 내비게이션을 켜거나 화면이 꺼져도 계속 기록
  - 상단 진행 알림: `차량일지 주행 기록 중 · 12.4 km (00:18)` 형태로 1초마다 갱신 (알림의 `주행 종료` 버튼으로도 종료 가능)
  - GPS 필터(`LocationManager.GPS_PROVIDER`만 사용, Play Services 불필요)
    - 정확도 `<= 35m`인 위치만 사용 (`location.hasAccuracy()`)
    - 이전 채택 지점과의 거리가 `10m` 이상일 때만 누적
    - 경과 시간 대비 속도가 `200 km/h`(≈55.6 m/s)를 넘는 비정상 점프는 무시
  - 측정이 끝나면 날짜(도착일)·차량번호(최근값)·주행거리(반올림 km, 수정 가능)·메모
    (`GPS 자동측정 11:50~12:35 (포인트 128건)`)가 자동 입력됩니다.
  - 저장 시 채택된 모든 GPS 포인트(`gps_points`: log_id, seq, timestamp, lat, lng, accuracy, cumulative_m)를 기록과 함께 SQLite에 저장
  - 기록 카드에 작은 `GPS` 배지 표시, CSV에는 기존 11개 컬럼 뒤에 `GPS측정, GPS출발, GPS도착, GPS거리(m), GPS포인트수` 5개 컬럼 추가
- **홈 화면 위젯 「차량일지 주행 기록」** (3×1, 리사이즈 가능)
  - 대기 중: `차량일지` · `GPS 대기 중` · **`주행 시작`** 버튼
  - 주행 중: `차량일지 · 기록 중` · 실시간 거리(`12.4 km`) · **`주행 종료`** 버튼(빨간색)
  - 버튼을 누르면 앱이 열리면서 주행을 시작/종료합니다. (Android 12~15의 백그라운드 FGS 시작 제한을 피하려고
    위젯은 서비스를 직접 시작하지 않고 `MainActivity`에 `EXTRA_WIDGET_ACTION="start_trip" / "stop_trip"`을 전달합니다.)
  - 위젯의 나머지 영역을 누르면 앱이 열립니다. 서비스가 시작·0.1km 단위 거리 갱신·종료·취소될 때마다 위젯이 갱신됩니다.
- **데이터 호환**: SQLite 버전 1 → 2 마이그레이션은 기존 `vehicle_logs` 데이터를 지우지 않고
  `ALTER TABLE ... ADD COLUMN`(컬럼 존재 확인 후)과 `CREATE TABLE IF NOT EXISTS gps_points`만 사용합니다.
  v1.0 위에 덮어쓰기 설치해도 기존 기록이 유지됩니다.
- **권한**: `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_LOCATION`,
  `POST_NOTIFICATIONS`(Android 13+, 선택). 위치 권한 거부 시 앱 설정으로 안내하는 대화상자를 보여 주고,
  GPS가 꺼져 있으면 위치 설정을 열어 줍니다.

---

## 1. 주요 기능

- **월별 조회**: `< 2026년 12월 >` 화살표로 이전/다음 달 이동, 현재 달이 아니면 "이번 달로"로 복귀
- **GPS 주행 카드**: `주행 시작`/`주행 종료`/`취소`, 실시간 거리(소수 첫째 자리 km)·경과 시간(`mm:ss`/`h:mm:ss`)·GPS 수신 상태
- **상단 요약 카드**: 선택한 달의 총 건수 · 총 주행거리(km) · 총 주유비(원) · 총 기타경비(원)
- **검색바**: 선택한 달 안에서 차량번호 · 구간/용도 · 메모 검색
- **운행 기록 카드**: 날짜, 차량번호, (GPS 측정 시 `GPS` 배지), 구간/용도, 주행거리(km), 경비 합계(주유비+기타경비)와 주유비·기타경비 내역, 메모
  - 카드를 탭하면 수정, 휴지통 아이콘을 누르면 삭제 확인 대화상자
- **기록 추가/수정 바텀시트**
  - 상단 GPS 영역에서 주행 시작/종료(또는 적용된 GPS 측정값 확인) 가능
  - 날짜: 기본 오늘, `오늘`/`어제` 빠른 선택 칩 + 날짜 선택 대화상자
  - 차량번호: 최근 입력한 차량번호가 자동 기본값
  - 구간/용도: 예 `인천→평택`, `출고` (한 줄)
  - 주행거리: 시작 km / 종료 km 입력 시 자동 계산(종료 > 시작), 또는 주행거리(km) 직접 입력, GPS 측정 시 자동 입력
  - 주유비(원), 기타경비(원): 선택 입력, 기본 0, 천 단위 콤마 자동 표시
  - 메모: 선택 입력 (GPS 측정 시 `GPS 자동측정 ...` 자동 입력)
- **CSV 내보내기**: 상단 공유 아이콘 → "이번 달 CSV 내보내기" 또는 "전체 기간 CSV 내보내기"
  - UTF-8 BOM 포함 CSV(엑셀에서 한글 안 깨짐)로 `cacheDir/exports/`에 저장 후 공유 시트로 전달
- **홈 화면 위젯**: 바탕화면에서 주행 시작/종료

---

## 2. 프로젝트 구조

```
VehicleLogSimple/
├─ .github/workflows/build-apk.yml     GitHub Actions 클라우드 빌드 (APK 자동 생성)
├─ settings.gradle.kts / build.gradle.kts / gradle.properties
├─ gradle/libs.versions.toml           버전 카탈로그 (AGP 8.7.3, Kotlin 2.0.21 ...)
├─ gradle/wrapper/ , gradlew , gradlew.bat
└─ app/
   ├─ build.gradle.kts                 모듈 설정 (namespace com.byeonghun.vehiclelog, versionCode 2 / 1.1)
   └─ src/main/
      ├─ AndroidManifest.xml           권한, MainActivity, GpsTrackingService, TripWidgetProvider, FileProvider
      ├─ java/com/byeonghun/vehiclelog/
      │  ├─ MainActivity.kt                  액티비티 (위젯 동작 Extra 전달)
      │  ├─ data/VehicleLog.kt               데이터 모델 (v1.1 GPS 필드 포함)
      │  ├─ data/GpsPoint.kt                 GPS 포인트 1건 모델
      │  ├─ data/VehicleLogDbHelper.kt       SQLiteOpenHelper v2 (비파괴 마이그레이션)
      │  ├─ data/VehicleLogRepository.kt     SQLite 읽기/쓰기 (기록 + gps_points 트랜잭션 저장)
      │  ├─ gps/GpsTracker.kt                GPS 필터·누적기 + StateFlow 상태
      │  ├─ gps/GpsTrackingService.kt        Foreground Service + 진행 알림
      │  ├─ widget/TripWidgetProvider.kt     홈 화면 위젯 (AppWidgetProvider)
      │  ├─ ui/VehicleLogApp.kt              메인 화면 (월 이동·GPS 카드·요약·검색·목록·권한)
      │  ├─ ui/GpsDriveCard.kt               GPS 주행 카드
      │  ├─ ui/EditLogSheet.kt               추가/수정 바텀시트 (GPS 측정값 자동 채움)
      │  ├─ ui/theme/Theme.kt                색·글꼴·테마
      │  ├─ util/Formats.kt                  금액·거리·날짜·GPS 시간 표시 형식
      │  └─ util/CsvExporter.kt              UTF-8 BOM CSV + FileProvider 공유 (GPS 컬럼 추가)
      └─ res/
         ├─ drawable/ic_launcher_background.xml , ic_launcher_foreground.xml , ic_stat_gps.xml
         ├─ drawable/widget_bg.xml , widget_btn_start.xml , widget_btn_stop.xml
         ├─ layout/widget_trip.xml           위젯 레이아웃
         ├─ mipmap-anydpi-v26/ic_launcher.xml , ic_launcher_round.xml
         ├─ values/ (strings, colors, themes) , values-night/ (colors, themes)
         └─ xml/file_paths.xml , xml/trip_widget_info.xml
```

---

## 3. GitHub에 올려 APK 받기

1. GitHub에 새 저장소(예: `vehicle-log`)를 만들고 이 폴더의 내용을 push합니다. (`main` 또는 `master` 브랜치)
   ```bash
   cd VehicleLogSimple
   git init -b main
   git add .
   git commit -m "차량일지 간편양식 Android 프로젝트"
   git remote add origin https://github.com/<계정>/<저장소>.git
   git push -u origin main
   ```
2. push하면 `.github/workflows/build-apk.yml`이 자동으로 실행됩니다. (GitHub 저장소 **Actions** 탭 → `Build Debug APK`, 또는 **Actions → Build Debug APK → Run workflow** 로 수동 실행)
3. 빌드가 끝나면 해당 실행 화면 아래 **Artifacts**에서 `vehicle-log-debug-apk`를 내려받습니다.
4. zip 안의 `app-debug.apk`를 안드로이드 휴대폰에서 열어 설치합니다. (출처를 알 수 없는 앱 설치 허용 필요)

빌드 결과 파일 경로: `app/build/outputs/apk/debug/app-debug.apk` (artifact 이름 `vehicle-log-debug-apk`, 보관 30일)

---

## 4. 로컬에서 빌드하기 (선택)

- Android Studio(Ladybug 이상, JDK 17)에서 이 폴더를 열고 **Build > Build Bundle(s) / APK(s) > Build APK(s)**
- 또는 터미널에서 `./gradlew assembleDebug` (Windows는 `gradlew.bat assembleDebug`)

---

## 5. 참고

- `main` 브랜치에 push하면 GitHub Actions(`Build Debug APK`)가 자동으로 실행되어 `vehicle-log-debug-apk` 아티팩트를 만듭니다.
- 앱에는 개인정보나 실제 운행 데이터가 들어 있지 않으며, 기록과 GPS 포인트 로그는 설치한 기기 안의 SQLite에만 저장됩니다.
  (GPS 좌표는 서버로 전송하지 않습니다.)
- 위젯 사용: 홈 화면 빈 곳을 길게 누르기 → 위젯 → `차량일지` → `차량일지 주행 기록`을 바탕화면에 끌어다 놓습니다.
- v1.0 APK 위에 새 APK를 설치하면 기존 기록이 유지됩니다. (같은 디버그 서명 키 사용)
