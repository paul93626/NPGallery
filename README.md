# NP Gallery

[English](#english) | [한국어](#한국어)

## English

An Android gallery app with a built-in folder explorer. You can browse photos and videos in a date-based timeline, in albums (folders), or in the real folder tree (explorer), and manage files inside the app — move, copy, trash, and hide.

- Package: `com.np.gallery` / version 1.0.0 (versionCode 1)
- minSdk 23 (Android 6) · targetSdk 34 · Kotlin 1.9 · Jetpack Compose (BOM 2024.06) · Coil 2.6 · Media3 (ExoPlayer)
- Single module (`app`), about 75 Kotlin source files, 160 unit tests

### Inspiration

NP Gallery is a hobby project inspired by QuickPic Gallery, an Android gallery app that Cheetah Mobile acquired in 2015 and later stopped maintaining. The original app later left Google Play.

It is an independent app and is not affiliated with, endorsed by, or connected to QuickPic or its owners.

### Features

**Viewing**
- Explorer (the default screen): browser and tree views that follow the real folders on storage. Breadcrumb path, subfolder cards, and a "files in this folder" list
- All photos: a timeline grouped by today / yesterday / month. Pinch to adjust between 2 and 6 columns
- Albums: grid or list per folder. Folders that share a name are kept separate by full path
- List view: each file on one row with a thumbnail, name, date, size, and video duration. Videos without a thumbnail can still be found by name. All Photos, Albums, and Explorer each remember their own view settings
- Favorites: stored by file path, so they survive moves and renames

**Viewer**
- Photos: pinch zoom, double-tap zoom, two-finger rotate (snaps to 90°), fit modes, slideshow, EXIF info, set as wallpaper
- Videos
  - Drag horizontally to seek. Position and offset are shown while dragging.
  - Skip to the previous or next file with the ⏮ ⏭ buttons. Photos still advance with a swipe, as before.
  - Double-tap left or right to jump 10 seconds; each extra tap adds another 10 seconds (the overlay shows the running total, 20s, 30s, …).
  - Playback speed, repeat, mute, fit modes, and pinch zoom
- Create GIF: save a video segment as a GIF

**File management**
- Organize with move, copy, paste, rename, and new folders
  - Files are copied to a temporary file, verified, and registered, and only then is the original removed. Stopping in the middle will not make a file disappear.
- Progress, cancel, and a 4-second undo when processing multiple files
- Drag to select a range. The list auto-scrolls when you reach the edge of the screen
- Search: file name plus type (photo/video), date range, and folder filters
- Trash
  - With All-files access, the in-app trash is used (the retention period is configurable).
  - Without that permission, the Android system trash is used (30-day retention).
- Hidden folders: hidden only inside the app with `.nomedia` and a PIN (PBKDF2 hash). The files themselves are not encrypted.

**Other apps**: picker mode for `GET_CONTENT`/`PICK` requests from other apps, and opening images or videos via `VIEW`

**Appearance**: theme palettes, custom palettes, dark/AMOLED mode, an app background photo, and folder-card opacity. Korean and English are supported.

### Permissions

| Permission | Used for |
|---|---|
| `READ_MEDIA_IMAGES` / `READ_MEDIA_VIDEO` (`READ_EXTERNAL_STORAGE` on Android 12 and below) | Photo and video listing |
| `MANAGE_EXTERNAL_STORAGE` | Move, copy, rename, hide, and the in-app trash. Not requested at launch; requested the first time you use one of these features |
| `SET_WALLPAPER` | Set as wallpaper |
| `USE_BIOMETRIC` (`USE_FINGERPRINT` on Android 9 and below) | Unlock hidden folders |

`MANAGE_EXTERNAL_STORAGE` is reviewed if you publish on the Play Store. To ship there, finish the items in [TODO_LIST.md](TODO_LIST.md) first.

### Build

The app is built with the JDK bundled with Android Studio (jbr). If `java` is not on PATH, set `JAVA_HOME`.

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat testDebugUnitTest      # 단위 테스트
.\gradlew.bat assembleRelease        # R8 축소 release APK (약 4.5MB)
adb install -r app\build\outputs\apk\release\app-release.apk
```

- The release build is currently signed with the debug key. That is fine for installing on your own device, but a dedicated key is required for distribution (see the TODO).
- If the Gradle incremental cache gets into a bad state and you see `Unresolved reference` errors on unrelated files, recompile with `.\gradlew.bat compileReleaseKotlin --rerun-tasks`.

### Code structure

```
app/src/main/java/com/np/gallery/
├─ data/        MediaRepository(+ 폴더 인덱스·파일 작업 분리), TrashManager, 썸네일 fetcher, FavoritesStore
├─ model/       MediaItem, Album, ViewMode, ExplorerViewType, SortOrder …
├─ ui/          GalleryViewModel, 테마
│  ├─ screens/  Gallery(타임라인·앨범), FolderExplorer, Viewer, Settings(섹션별 파일), Favorites
│  └─ components/ MediaThumbnailCell, MediaListRow, VideoPlayer, DragSelect, 각종 대화상자
└─ util/        GIF 인코더, 권한·애니메이션 이미지·외부 미디어 헬퍼
```

- Strings are split by area in `res/values*/strings_{gallery,settings,viewer,core}.xml`.
- `"기타"`, `"숨김 폴더"`, and `"외부 미디어"` appear on screen but are also used as data comparison keys, so they are intentionally left untranslated.
- Thumbnails are stored in Coil's disk cache (100 MB cap). The cache key includes modification time and size, so editing a file rebuilds its thumbnail.
- A MediaStore `ContentObserver` automatically reflects changes made outside the app.

### Performance (measured on SM-F971N)

| Item | Result |
|---|---|
| Cold start | debug 481ms → release 109~167ms |
| APK size | debug 24.9MB → release (R8) about 4.5MB |

The first-launch stutter had three causes, all of which have been fixed.
- The filesystem was scanned twice.
- Each thumbnail made multiple `getType` IPC calls.
- Files were read on the main thread.

See [IMPROVEMENT_REPORT_2026-09-26.md](IMPROVEMENT_REPORT_2026-09-26.md) for the full change log.

### Verification status

- Unit tests: 160 passing (last run 2026-09-28)
- Confirmed on a device
  - Explorer, timeline, and settings screens
  - Favorites persistence
  - System trash when the permission is off
  - English UI
  - Single-line selection title, sorting, and header sorting (confirmed by the user)
- Installed on a device but not visually checked (changes from 2026-09-28)
  - Horizontal drag-to-seek and the ⏮ ⏭ buttons
  - Cumulative double-tap seeking
  - List view
- Not yet verified: migrating an existing hidden-folder PIN to the new format (it converts automatically the first time the lock is unlocked)

Remaining work is listed in [TODO_LIST.md](TODO_LIST.md).

## 한국어

폴더 탐색기가 들어 있는 Android 갤러리 앱입니다. 사진과 동영상을 날짜별 타임라인, 앨범(폴더), 실제 폴더 구조(탐색기)로 볼 수 있고, 이동·복사·휴지통·숨김 같은 파일 관리를 앱 안에서 할 수 있습니다.

- 패키지: `com.np.gallery` / 버전 1.0.0 (versionCode 1)
- minSdk 23 (Android 6) · targetSdk 34 · Kotlin 1.9 · Jetpack Compose (BOM 2024.06) · Coil 2.6 · Media3(ExoPlayer)
- 모듈 1개(`app`), Kotlin 소스 약 75개, 단위 테스트 160개

### 오마주

NP Gallery는 QuickPic Gallery를 오마주한 취미 프로젝트입니다. QuickPic은 2015년 Cheetah Mobile에 인수된 뒤 유지보수가 중단된 Android 갤러리 앱이며, 이후 Google Play에서도 내려갔습니다.

QuickPic이나 그 권리자와는 제휴·후원·협력 관계가 없습니다.

### 주요 기능

**보기**
- 탐색기(기본 화면): 실제 저장소 폴더를 따라 들어가는 브라우저 보기와 트리 보기. 경로 표시(브레드크럼), 하위 폴더 카드, "이 폴더의 파일" 목록
- 모든 사진: 오늘/어제/월별로 묶인 타임라인. 핀치로 2~6열 조절
- 앨범: 폴더별 그리드·목록. 전체 경로로 구분해서 이름이 같은 다른 폴더가 섞이지 않음
- 목록 보기: 파일마다 한 줄에 썸네일, 이름, 날짜·크기·영상 길이 표시. 썸네일이 없는 영상도 이름으로 찾을 수 있음. 모든 사진·앨범·탐색기가 각자 설정을 기억함
- 즐겨찾기: 파일 경로로 저장해서 이동하거나 이름을 바꿔도 유지됨

**뷰어**
- 사진: 핀치 줌, 더블탭 확대, 두 손가락 회전(90도 단위로 맞춤), 화면 맞춤 모드, 슬라이드쇼, EXIF 정보, 배경화면 지정
- 동영상
  - 좌우로 끌면 재생 위치를 탐색합니다. 끄는 동안 위치와 이동량이 표시됩니다.
  - 파일 넘김은 ⏮ ⏭ 버튼으로 합니다. 사진은 기존처럼 스와이프로 넘깁니다.
  - 좌·우 더블탭으로 10초 이동하고, 이어서 탭할 때마다 10초씩 더해집니다(20초, 30초로 누적 표시).
  - 배속, 반복 재생, 음소거, 화면 맞춤, 핀치 줌을 지원합니다.
- GIF 만들기: 동영상 구간을 GIF로 저장

**파일 관리**
- 이동·복사·붙여넣기·이름 변경·새 폴더로 정리
  - 임시 파일에 복사하고 검증한 뒤 등록하고, 그다음에 원본을 지웁니다. 도중에 멈춰도 파일이 사라지지 않습니다.
- 여러 파일을 처리할 때 진행률 표시, 취소, 4초 동안 되돌리기
- 드래그로 연속 선택. 화면 끝에 닿으면 자동으로 스크롤
- 검색: 파일명과 함께 종류(사진/동영상), 기간, 폴더 필터
- 휴지통
  - '모든 파일 접근' 권한이 있으면 앱 휴지통을 씁니다(보관 기간 설정 가능).
  - 권한이 없으면 Android 시스템 휴지통을 씁니다(30일 보관).
- 숨김 폴더: `.nomedia`와 PIN(PBKDF2 해시)으로 앱 안에서만 가립니다. 파일 자체는 암호화하지 않습니다.

**외부 앱 연동**: 다른 앱의 사진 선택(`GET_CONTENT`/`PICK`) 요청을 받는 선택 모드, 이미지·동영상 열기(`VIEW`)

**꾸미기**: 테마 팔레트, 직접 만드는 팔레트, 다크/AMOLED 모드, 앱 배경 사진, 폴더 카드 투명도. 한국어·영어를 지원합니다.

### 권한

| 권한 | 쓰는 곳 |
|---|---|
| `READ_MEDIA_IMAGES` / `READ_MEDIA_VIDEO` (Android 12 이하는 `READ_EXTERNAL_STORAGE`) | 사진·동영상 목록 |
| `MANAGE_EXTERNAL_STORAGE` | 이동·복사·이름 변경·숨김·앱 휴지통. 앱을 켤 때 요청하지 않고, 이 기능들을 처음 쓸 때만 요청합니다 |
| `SET_WALLPAPER` | 배경화면 지정 |
| `USE_BIOMETRIC` (Android 9 이하는 `USE_FINGERPRINT`) | 숨김 폴더 잠금 해제 |

`MANAGE_EXTERNAL_STORAGE`는 Play 스토어 심사 대상입니다. 스토어에 올리려면 [TODO_LIST.md](TODO_LIST.md)의 항목을 먼저 처리해야 합니다.

### 빌드

Android Studio 번들 JDK(jbr)를 씁니다. PATH에 java가 없으면 `JAVA_HOME`을 지정합니다.

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat testDebugUnitTest      # 단위 테스트
.\gradlew.bat assembleRelease        # R8 축소 release APK (약 4.5MB)
adb install -r app\build\outputs\apk\release\app-release.apk
```

- release 빌드는 현재 디버그 키로 서명됩니다. 개인 기기에 설치하는 데는 문제없지만, 배포하려면 전용 키가 필요합니다(TODO 참고).
- Gradle 증분 캐시가 꼬여서 관계없는 파일에 `Unresolved reference` 오류가 나면 `.\gradlew.bat compileReleaseKotlin --rerun-tasks`로 다시 컴파일합니다.

### 코드 구조

```
app/src/main/java/com/np/gallery/
├─ data/        MediaRepository(+ 폴더 인덱스·파일 작업 분리), TrashManager, 썸네일 fetcher, FavoritesStore
├─ model/       MediaItem, Album, ViewMode, ExplorerViewType, SortOrder …
├─ ui/          GalleryViewModel, 테마
│  ├─ screens/  Gallery(타임라인·앨범), FolderExplorer, Viewer, Settings(섹션별 파일), Favorites
│  └─ components/ MediaThumbnailCell, MediaListRow, VideoPlayer, DragSelect, 각종 대화상자
└─ util/        GIF 인코더, 권한·애니메이션 이미지·외부 미디어 헬퍼
```

- 문자열은 `res/values*/strings_{gallery,settings,viewer,core}.xml`에 영역별로 나눠 두었습니다.
- `"기타"`, `"숨김 폴더"`, `"외부 미디어"`는 화면에도 보이지만 데이터 비교 키로도 쓰여서 일부러 번역하지 않았습니다.
- 썸네일은 Coil 디스크 캐시(100MB 제한)에 저장합니다. 캐시 키에 수정 시각과 크기가 들어 있어 파일을 편집하면 썸네일이 새로 만들어집니다.
- MediaStore `ContentObserver`로 앱 밖에서 생긴 변경을 자동으로 반영합니다.

### 성능 (실기기 SM-F971N 기준)

| 항목 | 결과 |
|---|---|
| 콜드 스타트 | debug 481ms → release 109~167ms |
| APK 크기 | debug 24.9MB → release(R8) 약 4.5MB |

첫 구동이 버벅이던 원인은 세 가지였고 모두 고쳤습니다.
- 파일시스템을 두 번 스캔했습니다.
- 썸네일마다 `getType` IPC를 여러 번 호출했습니다.
- 메인 스레드에서 파일을 읽었습니다.

자세한 변경 내역은 [IMPROVEMENT_REPORT_2026-09-26.md](IMPROVEMENT_REPORT_2026-09-26.md)에 있습니다.

### 검증 상태

- 단위 테스트: 160개 통과(마지막 실행 2026-09-28)
- 기기에서 확인함
  - 탐색기, 타임라인, 설정 화면
  - 즐겨찾기 유지
  - 권한을 끈 상태의 시스템 휴지통
  - 영어 화면
  - 선택 제목 한 줄 표시, 정렬, 헤더 정렬(사용자 확인)
- 기기 설치까지만 하고 화면 확인은 못 함(2026-09-28 변경분)
  - 영상 가로 드래그 탐색과 ⏮ ⏭ 버튼
  - 더블탭 누적 탐색
  - 목록 보기
- 확인 못 함: 기존 숨김 PIN의 새 형식 전환(한 번 잠금을 풀면 자동으로 바뀜)

남은 일은 [TODO_LIST.md](TODO_LIST.md)에 정리되어 있습니다.
