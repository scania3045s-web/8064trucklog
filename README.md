# 차량일지 (VehicleLogSimple) — Android 간편양식

운전자·차주가 한 손으로 빠르게 기록하는 **차량일지 간편양식** Android Studio 프로젝트입니다.
Kotlin + Jetpack Compose + Material 3로 작성했으며, 데이터는 기기 안의 SQLite에 저장됩니다.

- 앱 표시 이름: `차량일지`
- 패키지명(applicationId): `com.byeonghun.vehiclelog`
- 버전: **1.3** (`versionCode = 4`)
- 지원 버전: Android 8.0(API 26) 이상, `compileSdk = 35`, `targetSdk = 35`
- 언어/도구: Kotlin 2.0.21, Android Gradle Plugin 8.7.3, Gradle 8.9, JDK 17

---

## v1.3 변경 사항 (📷 계기판 사진 자동 인식 + 주거래처 자동저장·불러오기)

### 계기판 사진 OCR (오프라인 온디바이스)
- **어디서 누르나**
  - 메인 화면 상단 앱바의 **`📷 계기판`** 버튼: 카메라로 찍기 / 갤러리에서 고르기 → 사진을 읽어 **새 기록 바텀시트**가 결과와 함께 바로 열립니다.
  - 추가/수정 바텀시트의 **주행거리** 제목 옆 **`📷 계기판 사진 인식`** 버튼: 같은 흐름으로 현재 입력칸에 채워 넣습니다.
- **무엇을 읽나** (스카니아 트럭 계기판 LCD, 아래는 가짜 예시)
  - `TOT 512.5 km` → **주행거리(km)** 칸을 반올림해 자동 입력 (`513`, 지원 문구 "계기판 사진 인식 512.5 km을 반올림")
  - `AVE 48 km/h` → 메모에 `평균속도 48 km/h`
  - `AVE 4.25 km/l` → 메모에 `평균연비 4.25 km/l` (상단 순간연비 `1.8 km/l` 는 AVE 라벨이 없어 제외)
  - `T 3456.5km` → 메모에 `T 3456.5 km` (TOT 와 구분)
  - 사진 워터마크의 날짜(`YYYY. MM. DD.`) → **날짜** 칸 (없으면 오늘 유지)
  - 자동 입력 메모 줄: `계기판 인식: 평균연비 4.25 km/l · 평균속도 48 km/h · T 3456.5 km` (다시 인식하면 이 줄만 새 값으로 교체)
- **결과 안내**: 인식된 항목만 요약 박스로 보여 주고(예: `TOT 512.5 km · 평균연비 4.25 km/l · 평균속도 48 km/h · T 3456.5 km`),
  읽지 못하면 "숫자를 못 읽었어요. 계기판 화면이 크게, 빛 반사 덜하게 다시 찍어 주세요." 안내를 보여 줍니다. 모든 입력값은 사용자가 언제든 직접 고칠 수 있습니다.
- **구현**: `com.google.mlkit:text-recognition:16.0.1` (번들 Latin 모델) — 인터넷·API 키 없이 100% 기기 안에서만 동작.
  `ocr/DashboardOcrParser.kt` 가 ML Kit 줄 텍스트와 **좌표(`boundingBox`)** 로 `TOT`/`AVE`/`T` 라벨과 숫자를 이어 붙입니다.
- **사진 처리**: `ActivityResultContracts.PickVisualMedia`(갤러리, 저장소 권한 불필요) 와 `TakePicture` + `FileProvider`(`cacheDir/ocr/`, `CAMERA` 권한 불필요).
  디코딩 시 EXIF 회전 보정 + 긴 변 최대 1600px 리사이즈로 OOM 방지.
- **네트워크 권한 없음**: ML Kit 이 함께 끌어오는 Google datatransport(사용 통계 업로더)가 합치려는 `INTERNET`/`ACCESS_NETWORK_STATE` 권한과
  업로드 컴포넌트를 매니페스트 병합에서 제거(`tools:node="remove"`)해, 앱에는 네트워크 권한 자체가 없습니다. 사진·기록은 어디로도 전송되지 않습니다.
- **APK 크기**: ML Kit OCR 네이티브 라이브러리(ABI당 약 11MB)는 실제 휴대폰용 `arm64-v8a`·`armeabi-v7a` 두 종류만 담도록 `abiFilters` 를 지정했습니다.

### 주거래처 자동저장·불러오기
- **자동 저장**: 기록을 저장(추가/수정)할 때 `거래처`가 비어 있지 않으면 `saved_clients` 테이블에 자동 저장(없으면 추가, 있으면 `use_count` 증가 + 최근 구간·공급가·부가세 구분·사용 시각 갱신)
- **바텀시트 거래처 칸 아래 `자주 쓰는 거래처` 가로 스크롤 칩**
  - 입력칸이 비어 있으면 자주 쓴 상위 8곳, 글자를 치는 중이면 포함 검색으로 실시간 필터
  - 칩을 탭하면 `거래처` 입력 + **비어 있는** `구간/용도`·`운임`·`부가세 구분`을 최근 값으로 불러옴 (부가세 `포함` 기록은 공급가×1.1 반올림으로 입력칸 금액 복원)
  - 이미 다른 값이 적혀 있으면 덮어쓰지 않고 `OO의 최근 구간·운임은 이미 적은 값이 있어 그대로 뒀어요.` + **`최근 조건 적용`** 버튼을 보여 줍니다 (실수 방지)
  - 칩의 `×` → 확인 대화상자 → 목록에서만 삭제 (이미 저장한 운행 기록의 거래처 이름은 유지)
  - 정렬: `use_count` 내림차순 → `last_used_at` 내림차순 → 이름 오름차순
- **데이터 호환**: SQLite 버전 3 → 4. `saved_clients(name PK, last_route, last_fare_won, last_vat_mode, use_count, last_used_at)` 테이블을 새로 만들고,
  기존 `vehicle_logs` 의 거래처들을 자동 시드합니다(가장 최근 기록의 구간·공급가·부가세 구분, 기록 수, 최근 사용 시각). 기존 기록은 읽기만 하고 그대로 보존합니다.
  `vehicle_logs` 스키마는 v3 그대로입니다.

---

## v1.2 변경 사항 (운임·부가세·거래처)

- **거래처 (선택)**: 기록 추가/수정 시 한 줄 입력, 기록 카드에 거래처 배지 표시, 검색에도 포함
- **운임 (원) + 부가세 구분**: 운임 입력 칸 아래 `부가세 별도 10%` / `포함` / `없음` 칩으로 부가세를 자동 계산 (원 단위 반올림)
  - `별도 10%` (기본): 공급가 = 입력액, 부가세 = round(입력액 × 0.1), 합계 = 공급가 + 부가세
  - `포함`: 공급가 = round(입력액 ÷ 1.1), 부가세 = 입력액 − 공급가, 합계 = 입력액
  - `없음`: 공급가 = 입력액, 부가세 = 0, 합계 = 입력액
  - 입력하는 동안 `공급가 OOO원 · 부가세 OO원 · 합계 OOO원` 미리보기를 표시
  - DB에는 항상 **공급가액(`fare_won`)** 과 **부가세(`vat_won`)** 를 나누어 저장하며, `포함` 기록을 다시 열면 입력 칸에 합계(공급가+부가세)가 복원됩니다.
- **한 달 요약 카드**: 총 청구합계(운임+부가세)를 크게 강조, 공급가(운임) · 부가세(10%) · 총 주유비 · 총 기타경비 · 총 주행거리 · 건수
- **기록 카드**: 운임 합계(공급가+부가세)와 `부가세 별도 10%` / `부가세 포함` / `부가세 없음` 배지, 공급가·부가세 내역
- **CSV 내보내기**: 기존 16개 컬럼은 그대로 두고 `거래처`, `운임(공급가)`, `부가세구분`, `부가세(원)`, `청구합계(원)` 5개 컬럼 추가 (총 21열)
- **데이터 호환**: SQLite 버전 2 → 3. `PRAGMA table_info(vehicle_logs)`로 컬럼 존재를 확인한 뒤 `ALTER TABLE ... ADD COLUMN`만 사용하며, `vat_mode` 기본값은 `'NONE'`이라 기존 v1.0/v1.1 기록에 부가세가 붙지 않고 그대로 보존됩니다. (v1.0 → v3 바로 올라가는 경로도 동작)
- 기존 v1.1의 GPS 자동 주행거리 기록·Foreground Service·홈 화면 위젯은 그대로 유지됩니다.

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
- **상단 요약 카드**: 선택한 달의 총 청구합계(운임+부가세) · 공급가(운임) · 부가세(10%) · 총 주유비(원) · 총 기타경비(원) · 총 주행거리(km) · 건수
- **검색바**: 선택한 달 안에서 차량번호 · 거래처 · 구간/용도 · 메모 검색
- **운행 기록 카드**: 날짜, 차량번호, (GPS 측정 시 `GPS` 배지), 거래처 배지(있을 때), 구간/용도, 주행거리(km),
  운임 합계(공급가+부가세)와 부가세 구분·내역, 경비 합계(주유비+기타경비)와 주유비·기타경비 내역, 메모
  - 카드를 탭하면 수정, 휴지통 아이콘을 누르면 삭제 확인 대화상자
- **기록 추가/수정 바텀시트**
  - 상단 GPS 영역에서 주행 시작/종료(또는 적용된 GPS 측정값 확인) 가능
  - 날짜: 기본 오늘, `오늘`/`어제` 빠른 선택 칩 + 날짜 선택 대화상자
  - 차량번호: 최근 입력한 차량번호가 자동 기본값
  - 거래처(선택): 예 `한빛물류` (한 줄) + 바로 아래 `자주 쓰는 거래처` 칩(자동 저장·불러오기, 검색, 삭제)
  - 구간/용도: 예 `인천→평택`, `출고` (한 줄)
  - 주행거리: `📷 계기판 사진 인식`(카메라/갤러리 → TOT 자동 입력) · 시작 km / 종료 km 입력 시 자동 계산(종료 > 시작) · 주행거리(km) 직접 입력 · GPS 측정 시 자동 입력
  - 운임(원): 부가세 칩(`별도 10%` / `포함` / `없음`)으로 공급가·부가세·합계 자동 계산 + 미리보기
  - 주유비(원), 기타경비(원): 선택 입력, 기본 0, 천 단위 콤마 자동 표시
  - 메모: 선택 입력 (GPS 측정 시 `GPS 자동측정 ...`, 계기판 인식 시 `계기판 인식: ...` 자동 입력)
- **📷 계기판 사진 인식**: 메인 상단 `📷 계기판` 또는 바텀시트 `📷 계기판 사진 인식` → 사진 촬영/선택 → 온디바이스 OCR(오프라인)로 주행거리·날짜·메모(평균연비·평균속도·T) 자동 입력
- **주거래처 자동저장·불러오기**: 거래처를 저장하면 자동 기록, 칩 한 번으로 최근 구간·운임·부가세 불러오기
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
   ├─ build.gradle.kts                 모듈 설정 (namespace com.byeonghun.vehiclelog, versionCode 4 / 1.3)
   └─ src/main/
      ├─ AndroidManifest.xml           권한, MainActivity, GpsTrackingService, TripWidgetProvider, FileProvider
      ├─ java/com/byeonghun/vehiclelog/
      │  ├─ MainActivity.kt                  액티비티 (위젯 동작 Extra 전달)
      │  ├─ data/VehicleLog.kt               데이터 모델 (v1.2 운임·부가세·거래처 필드 포함)
      │  ├─ data/VatCalc.kt                  v1.2 부가세 구분·계산 (별도 10% / 포함 / 없음, v1.3 공급가→입력값 복원)
      │  ├─ data/SavedClient.kt              v1.3 주거래처 모델 (최근 구간·공급가·부가세·사용 횟수)
      │  ├─ data/GpsPoint.kt                 GPS 포인트 1건 모델
      │  ├─ data/VehicleLogDbHelper.kt       SQLiteOpenHelper v4 (비파괴 마이그레이션 + 거래처 시드)
      │  ├─ data/VehicleLogRepository.kt     SQLite 읽기/쓰기 (기록 + gps_points 트랜잭션, 요약, 주거래처 upsert/delete)
      │  ├─ ocr/DashboardOcrParser.kt        v1.3 스카니아 계기판 LCD 파서 (TOT·AVE·T·날짜, 좌표 기반)
      │  ├─ ocr/DashboardOcr.kt              v1.3 ML Kit 온디바이스 OCR + 사진 디코딩/EXIF 회전/리사이즈 + 카메라 임시 Uri
      │  ├─ gps/GpsTracker.kt                GPS 필터·누적기 + StateFlow 상태
      │  ├─ gps/GpsTrackingService.kt        Foreground Service + 진행 알림
      │  ├─ widget/TripWidgetProvider.kt     홈 화면 위젯 (AppWidgetProvider)
      │  ├─ ui/VehicleLogApp.kt              메인 화면 (월 이동·GPS 카드·요약·검색·목록·권한·📷 계기판)
      │  ├─ ui/GpsDriveCard.kt               GPS 주행 카드
      │  ├─ ui/EditLogSheet.kt               추가/수정 바텀시트 (GPS·계기판 OCR 자동 채움, 주거래처 칩)
      │  ├─ ui/theme/Theme.kt                색·글꼴·테마
      │  ├─ util/Formats.kt                  금액·거리·날짜·GPS 시간 표시 형식
      │  └─ util/CsvExporter.kt              UTF-8 BOM CSV + FileProvider 공유 (v1.2 거래처·운임·부가세 컬럼 추가)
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
- v1.0/v1.1/v1.2 APK 위에 새 APK를 설치하면 기존 기록이 유지됩니다. (같은 디버그 서명 키 사용, v1.3은 SQLite v3→v4 로 기존 거래처를 주거래처 목록에 자동 시드)
- v1.3의 계기판 OCR은 기기 안에서만 동작하며 앱에는 `INTERNET` 권한이 없습니다. 계기판 사진·인식 결과는 어디로도 전송되지 않습니다.
