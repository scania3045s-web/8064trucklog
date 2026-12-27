# 차량일지 (VehicleLogSimple) — Android 간편양식

운전자·차주가 한 손으로 빠르게 기록하는 **차량일지 간편양식** Android Studio 프로젝트입니다.
Kotlin + Jetpack Compose + Material 3로 작성했으며, 데이터는 기기 안의 SQLite에 저장됩니다.

- 앱 표시 이름: `차량일지`
- 패키지명(applicationId): `com.byeonghun.vehiclelog`
- 지원 버전: Android 8.0(API 26) 이상, `compileSdk = 35`, `targetSdk = 35`
- 언어/도구: Kotlin 2.0.21, Android Gradle Plugin 8.7.3, Gradle 8.9, JDK 17

---

## 1. 주요 기능

- **월별 조회**: `< 2026년 12월 >` 화살표로 이전/다음 달 이동, 현재 달이 아니면 "이번 달로"로 복귀
- **상단 요약 카드**: 선택한 달의 총 건수 · 총 주행거리(km) · 총 주유비(원) · 총 기타경비(원)
- **검색바**: 선택한 달 안에서 차량번호 · 구간/용도 · 메모 검색
- **운행 기록 카드**: 날짜, 차량번호, 구간/용도, 주행거리(km), 경비 합계(주유비+기타경비)와 주유비·기타경비 내역, 메모
  - 카드를 탭하면 수정, 휴지통 아이콘을 누르면 삭제 확인 대화상자
- **기록 추가/수정 바텀시트**
  - 날짜: 기본 오늘, `오늘`/`어제` 빠른 선택 칩 + 날짜 선택 대화상자
  - 차량번호: 최근 입력한 차량번호가 자동 기본값
  - 구간/용도: 예 `인천→평택`, `출고` (한 줄)
  - 주행거리: 시작 km / 종료 km 입력 시 자동 계산(종료 > 시작), 또는 주행거리(km) 직접 입력
  - 주유비(원), 기타경비(원): 선택 입력, 기본 0, 천 단위 콤마 자동 표시
  - 메모: 선택 입력
- **CSV 내보내기**: 상단 공유 아이콘 → "이번 달 CSV 내보내기" 또는 "전체 기간 CSV 내보내기"
  - UTF-8 BOM 포함 CSV(엑셀에서 한글 안 깨짐)로 `cacheDir/exports/`에 저장 후 공유 시트로 전달

---

## 2. 프로젝트 구조

```
VehicleLogSimple/
├─ .github/workflows/build-apk.yml     GitHub Actions 클라우드 빌드 (APK 자동 생성)
├─ settings.gradle.kts / build.gradle.kts / gradle.properties
├─ gradle/libs.versions.toml           버전 카탈로그 (AGP 8.7.3, Kotlin 2.0.21 ...)
├─ gradle/wrapper/ , gradlew , gradlew.bat
└─ app/
   ├─ build.gradle.kts                 모듈 설정 (namespace com.byeonghun.vehiclelog)
   └─ src/main/
      ├─ AndroidManifest.xml           액티비티 + FileProvider 선언
      ├─ java/com/byeonghun/vehiclelog/
      │  ├─ MainActivity.kt
      │  ├─ data/VehicleLog.kt             데이터 모델
      │  ├─ data/VehicleLogDbHelper.kt     SQLiteOpenHelper (Room/kapt 없음)
      │  ├─ data/VehicleLogRepository.kt   SQLite 읽기/쓰기
      │  ├─ ui/VehicleLogApp.kt            메인 화면 (월 이동·요약·검색·목록·삭제)
      │  ├─ ui/EditLogSheet.kt             추가/수정 바텀시트
      │  ├─ ui/theme/Theme.kt              색·글꼴·테마
      │  ├─ util/Formats.kt                금액·거리·날짜 표시 형식
      │  └─ util/CsvExporter.kt            UTF-8 BOM CSV + FileProvider 공유
      └─ res/
         ├─ drawable/ic_launcher_background.xml , ic_launcher_foreground.xml
         ├─ mipmap-anydpi-v26/ic_launcher.xml , ic_launcher_round.xml
         ├─ values/ (strings, colors, themes) , values-night/ (colors, themes)
         └─ xml/file_paths.xml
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
- 앱에는 개인정보나 실제 운행 데이터가 들어 있지 않으며, 기록은 설치한 기기 안의 SQLite에만 저장됩니다.
