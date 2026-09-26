# NP Gallery 개선 보고서 (2026-09-26)

## 요약

| 구분 | 내용 |
|---|---|
| 목표 | ① 첫 구동 버벅임 해소 ② 발견된 버그 수정 ③ 권한 최소화 |
| 결과 | 빌드 성공, 단위 테스트 **77/77 통과**(기존 75 + 신규 2), 실기기(SM-F971N, Android 17) 설치 및 실행 확인 |
| 콜드 스타트 | `am start -W` 기준 첫 프레임 **481ms**, 크래시 없음 (변경 전 수치는 측정하지 않아 비교값 없음) |
| 권한 | '모든 파일 접근'을 **시작 시 요구하지 않음**. 이동·복사·이름변경·숨김 등 실제로 필요한 기능을 누를 때만 요청. 삭제·휴지통은 이 권한 없이 동작 |
| 설치 상태 | 기기에는 **release 빌드**(디버그 키 서명) 설치됨, 콜드 스타트 약 120ms. 정식 서명·코드 축소는 [6장](#6-release-빌드-설치-2026-09-26-1122) 참고 |
| 5장 B~E | 적용 완료(2026-09-26 저녁) → [8장](#8-5장-be-적용-결과-2026-09-26-저녁). 단위 테스트 100/100, lint 통과, 기기 설치 |
| 남은 일 | Play 스토어 배포 전 `MANAGE_EXTERNAL_STORAGE` 제거 등 → [5장 나중에 정리할 목록](#5-나중에-정리할-목록-2026-09-26-기준) |
| 백업 | 변경 전 소스: `%USERPROFILE%\Documents\Coding\NP_Gallery_backup_20260926_1040.zip` (프로젝트에 git이 없어 zip으로 보관) |

---

## 1. 첫 구동 성능

### 1-1. 시작 직후 저장소 폴더를 두 번 스캔하던 문제

- **증상**: 앱을 켜면 스켈레톤 → 잠깐 멈춤 → 그리드 순서로 두 번 기다림.
- **원인**: 탐색기(`DirectoryBrowserView`)의 `LaunchedEffect`가 `items`에 묶여 있어서
  1) MediaStore 조회가 끝나기 전 **빈 목록**으로 한 번,
  2) 조회가 끝난 뒤 한 번 더 — 저장소 루트 아래 모든 폴더와 그 하위 폴더를 `listFiles()` + 파일마다 `stat`으로 훑었다.
  블로킹 IO라 취소도 되지 않아 첫 번째 스캔이 두 번째와 겹쳐 돌았다.
- **수정**
  - 첫 로드 중(`isLoading && items.isEmpty()`)에는 스캔하지 않음.
  - 폴더 스캔 결과 사이에 `ensureActive()`를 넣어 필요 없어진 작업은 중간에 끊음.
  - 파일: `ui/screens/FolderExplorerScreen.kt`

### 1-2. 폴더를 열 때마다 전체 미디어 목록을 다시 훑던 문제

- **원인**: `getPhysicalSubFolders()` / `getMediaInPhysicalDir()`가 호출될 때마다 수천 건의 목록으로 `디렉토리 → 미디어` 인덱스를 새로 만들었다(트리 모드는 펼친 폴더 수만큼 반복).
- **수정**: `FolderIndex`(디렉토리별 미디어, 미디어를 품은 조상 디렉토리 집합)를 만들고 **같은 목록 인스턴스면 재사용**. 목록이 바뀌면(load 이후) 자동으로 새로 만든다.
- 파일: `data/MediaRepository.kt` (`folderIndexFor`)

### 1-3. 파일마다 stat(isFile) 하던 문제

- **원인**: 폴더에 사진이 있는지 볼 때 모든 파일에 `isFile`(FUSE 경유 stat)을 먼저 호출했다. 사진이 아닌 파일이 많은 폴더(Documents, Download 등)에서 비쌌다.
- **수정**: 확장자를 먼저 확인하고, **미디어 확장자일 때만** stat. `hasMediaShallow`는 `File` 객체 대신 `dir.list()`(이름만)를 사용. 폴더 필터도 이름 비교를 `isDirectory`보다 먼저 수행.
- 파일: `data/MediaRepository.kt`

### 1-4. 썸네일마다 시스템 IPC 2~3회

- **원인**: Coil에 붙인 커스텀 fetcher가 **모든 이미지 요청마다** `contentResolver.getType(uri)`를 호출했다(비디오 판별에서 한 번, 이미지 썸네일 판별에서 또 한 번). 화면에 보이는 수십 장이 동시에 요청되면 MediaProvider IPC가 몰렸다.
- **수정**
  - 그리드 썸네일 요청에 `mimeType` / `isVideo`를 Coil 파라미터로 전달 (`ThumbnailParams`).
  - 파라미터가 없으면 MediaStore URI 경로(`.../video/media/…`, `.../images/media/…`) → 확장자 순으로 판별하고, **모두 모를 때만** `getType` 호출.
- 파일: `data/ThumbnailSupport.kt`(신규), `data/ImageThumbnailFetcher.kt`, `data/VideoThumbnailFetcher.kt`, `ui/screens/GalleryScreen.kt`, `ui/screens/FolderExplorerScreen.kt`

### 1-5. 썸네일 캐시가 상한 없이 커지던 문제

- **원인**: 앱이 만든 썸네일 JPEG를 `cacheDir/image_thumbnails`, `video_thumbnails`에 용량 제한·정리 없이 저장했다.
- **수정**: Coil의 `DiskCache`(이미 설정된 100MB, LRU)에 저장(`openSnapshot` / `openEditor`). 기존 두 폴더는 앱 시작 시 백그라운드 스레드에서 한 번 삭제.
- 파일: `data/ThumbnailSupport.kt`, 두 fetcher, `NPGalleryApplication.kt`
- 참고: 첫 실행 한 번은 캐시가 비어 썸네일을 다시 만든다.

### 1-6. 메인 스레드 디스크 IO

| 위치 | 이전 | 이후 |
|---|---|---|
| 뷰어 진입 (`ViewerScreen`) | 컴포지션 중 `getMediaInPhysicalDir()`(폴더 전체 listFiles) | `prepareViewer()`를 `suspend` + `Dispatchers.IO`로. 준비되는 동안 검은 화면 한 프레임 |
| `getCurrentlyDisplayedItems()` (전체 선택, 뷰어 범위) | 탐색기 모드에서 메인 스레드로 폴더 재조회 | 탐색기 화면이 IO에서 읽은 목록을 ViewModel에 공유(`publishExplorerMedia`)해 재사용 |
| 폴더 커버·뷰어의 움직이는 이미지 판별 | `remember { isAnimated(...) }` — WebP면 메인 스레드에서 파일 열기 | `rememberIsAnimated()`: 첫 프레임은 디스크를 읽지 않는 판별값, WebP 헤더는 IO에서 확인 후 반영 |

- 파일: `ui/GalleryViewModel.kt`, `ui/screens/ViewerScreen.kt`, `ui/components/AnimatedImageState.kt`(신규), `GalleryScreen.kt`, `FolderExplorerScreen.kt`

### 1-7. 보이지 않는 화면의 계산 / 불필요한 재구성

- 타임라인 날짜 그룹핑(`timelineItems`)을 탐색기 모드에서도 구독하던 것을 **타임라인 화면에서만** 구독하도록 이동. 시작 시 수천 건의 Calendar 계산이 사라짐.
- `MediaItem`, `Album`에 `@Immutable` 표시. `Uri` 필드 때문에 Compose가 불안정 타입으로 봐서 선택 하나만 바뀌어도 그리드 셀이 전부 재구성되던 것을 줄임.

---

## 2. 버그 수정

### 2-1. 공유 버튼이 탐색기에서 고른 항목을 빠뜨림 / 동영상 MIME 오류
- **원인**: `visibleItems`(타임라인 목록)에서만 선택 항목을 찾았고, MIME을 `image/*`로 고정.
- **수정**: `getSelectedMediaItems()`로 모든 화면의 선택 항목을 모으고, 사진만 `image/*` · 동영상만 `video/*` · 섞이면 `*/*`.
- 파일: `GalleryScreen.kt`

### 2-2. 이름이 같은 다른 폴더가 한 앨범으로 합쳐짐
- **원인**: `albumsOf()`가 폴더 이름(`bucketName`)으로 묶었다. `DCIM/Camera`와 `Pictures/Camera`가 하나로 보였다.
- **수정**: **디렉토리 경로**로 묶음. `Album.key`(경로, 없으면 이름)를 추가해 앨범 필터와 목록 key에 사용하고, 제목은 `albumTitle()`로 폴더 이름만 표시. 이름 변경 시 필터도 새 경로로 갱신.
- 파일: `model/Album.kt`, `data/MediaRepository.kt`, `ui/GalleryViewModel.kt`, `GalleryScreen.kt`, `AlbumsScreen.kt`
- 테스트: `albumsOf_sameNameDifferentFolders_areSeparateAlbums`

### 2-3. 이동·이름변경 후 즐겨찾기가 사라짐
- **원인**: 즐겨찾기가 MediaStore ID로 저장되는데, 파일을 옮기면 새 ID가 발급된다.
- **수정**: 이동·폴더 이동·폴더 이름변경 직전에 즐겨찾기 파일의 **새 경로**를 기억해 두고, 다음 `load()`에서 그 경로의 새 ID로 다시 등록.
- 파일: `ui/GalleryViewModel.kt` (`rememberMovedFavorites`, `remapFavoritePaths`, `applyPendingFavorites`)
- 한계: 메모리에만 기억하므로, 이동 직후 MediaStore 등록 전에 앱이 종료되면 그 항목은 복구되지 않는다.

### 2-4. 숨김 판정이 저장소 밖 상위 폴더까지 올라감
- **원인**: `isFolderHidden()`이 파일시스템 루트까지 올라가며 `.`으로 시작하는 폴더를 찾았다. 테스트가 `C:\Users\…\.config\…` 아래에서 돌면 실패했다(실행 환경에 따라 결과가 달라짐).
- **수정**: 저장소 볼륨 루트(`/storage/emulated/0`, `/storage/XXXX-XXXX`)에서 멈추고, 저장소 밖 경로는 자기 자신만 검사.
- 테스트: `isFolderHidden_doesNotWalkAboveStorageRoot`, 기존 `isFolderHidden_folderWithDotInName_notTreatedAsFile`가 이제 어떤 TEMP 경로에서도 통과.

### 2-5. 쓰이지 않던 즐겨찾기 저장소 제거
- `MediaRepository`의 `np_gallery_favorites` 관련 코드(`getFavorites`/`toggleFavorite`/`isFavorite`)는 어디서도 쓰이지 않아 삭제. 실제 즐겨찾기는 ViewModel이 관리.

---

## 3. 권한 최소화

### 조사 결과
처음에 '모든 파일 접근'(MANAGE_EXTERNAL_STORAGE)이 필요하다고 한 이유는 **앱 자체 휴지통**(`.np_gallery_trash`로 원본 파일을 직접 옮기는 방식) 때문이었다. 그러나:

- **삭제**는 Android 11+에서 `MediaStore.createDeleteRequest`로 권한 없이 가능 (사용자 확인 창 1회).
- **휴지통**도 Android 11+ 시스템 휴지통(`MediaStore.createTrashRequest`)으로 권한 없이 가능. 30일 뒤 시스템이 자동 삭제.
- 반면 **파일/폴더 이동·복사·붙여넣기, 폴더 이름 변경, 폴더 숨기기(.nomedia 생성), 새 폴더로 정리**는 원본을 직접 옮기거나 만들기 때문에 Android 11+에서 이 권한 없이는 동작하지 않는다. 기존 코드는 권한이 없으면 복사만 되고 원본이 남는 식으로 **조용히 실패**할 수 있었다.

### 적용한 변경
1. **앱 시작 시 '모든 파일 접근' 다이얼로그 제거.** 기존에는 권한이 없으면 실행할 때마다 떴다.
2. **필요할 때만 요청**: `requireAllFilesAccess(기능명)` 게이트를 이동·복사·붙여넣기·이름변경·숨김/해제·새 폴더에 적용. 권한이 없으면 "'파일 이동' 기능은 … 권한이 필요합니다. 보기·공유·삭제·휴지통은 이 권한 없이 사용할 수 있습니다." 안내 후 설정으로 이동.
3. **권한 없는 Android 11+에서 휴지통 = 시스템 휴지통**
   - 삭제(휴지통 켜짐) → `createTrashRequest` 확인 창 → 시스템 휴지통.
   - 앱의 휴지통 화면에 시스템 휴지통 항목도 함께 표시(`QUERY_ARG_MATCH_TRASHED`). 남은 일수는 시스템 만료일(`DATE_EXPIRES`) 기준.
   - 복원: `createTrashRequest(false)`, 영구 삭제·비우기: `createDeleteRequest` — 모두 기존 삭제 승인 흐름(`pendingDeleteOp`)을 재사용.
   - 권한이 있으면 기존 앱 휴지통(보관 기간 설정 가능)을 그대로 사용.
4. 매니페스트의 `MANAGE_EXTERNAL_STORAGE` 선언은 **유지**(선택 기능용). 설정 화면의 '모든 파일 접근' 항목도 그대로.

- 파일: `MainActivity.kt`, `ui/GalleryViewModel.kt`, `data/MediaRepository.kt`(`createTrashRequest`), `data/TrashManager.kt`(`querySystemTrash`, `TrashItem.isSystem/expiresAt`), `ui/components/TrashDialog.kt`

### 권한을 완전히 없애려면
매니페스트에서 `MANAGE_EXTERNAL_STORAGE`를 빼면 위 2번 목록의 기능(이동·복사·이름변경·숨김·새 폴더로 정리)을 없애거나 MediaStore 방식으로 새로 만들어야 한다(파일마다 사용자 확인 창, `.nomedia` 숨김은 불가). 기능을 줄이는 결정이라 이번에는 하지 않았다.

---

## 4. 검증

| 항목 | 결과 |
|---|---|
| `gradlew testDebugUnitTest` | 77/77 통과. 점(.)이 들어간 TEMP 경로에서도 통과(이전에는 1건 실패) |
| `gradlew assembleDebug` | 성공 |
| 독립 코드 리뷰(백업과 diff 비교) | 막는 문제 없음. 지적 3건 반영: ① Android 10+ 시스템 썸네일이 null일 때 수동 디코딩 폴백 복구 ② 시스템 휴지통 작업이 실행되지 않을 때 토스트 안내 ③ 안 쓰는 import 정리 |
| 실기기 설치 | `adb install -r` 성공 (R5KL70BD2TR, SM-F971N, Android 17) |
| 실행 | 콜드 스타트 첫 프레임 481ms, 크래시 로그 없음, 탐색기 첫 화면 정상 표시(폴더 5개 · 3,243장) |

### 확인하지 못한 것
- 이 기기에는 '모든 파일 접근'이 이미 허용되어 있어서 **권한이 없을 때의 경로(시스템 휴지통, 권한 안내 다이얼로그)는 기기에서 실행해 보지 않았다.** 확인 방법: 설정 → 앱 → NP Gallery → 모든 파일 접근 끄기 → 사진 삭제 / 이동 시도.
- 다른 앱이 휴지통에 넣은 항목이 목록에 보이는지는 기기와 OS 정책에 따라 다를 수 있다(코드는 조회 실패 시 빈 목록 처리).
- 변경 전 시작 시간을 측정하지 않아 수치 비교는 없다. 정확히 비교하려면 백업 APK와 현재 APK를 같은 조건에서 `am start -W` 또는 Macrobenchmark로 측정해야 한다.
- 디버그 빌드 기준이다. 체감 속도는 release 빌드가 더 빠르다(Compose 라이브러리의 Baseline Profile은 release에서 적용).

---

## 5. 나중에 정리할 목록 (2026-09-26 기준)

아직 손대지 않은 항목을 한곳에 모았다. 이어서 작업할 때 A → B → C 순서를 권장한다. 개인 기기에서만 쓴다면 A는 건너뛰어도 된다.

### A. Play 스토어에 올리기 전에 반드시 할 것

1. **`MANAGE_EXTERNAL_STORAGE` 제거** — 가장 큰 작업
   - 현재 `app/src/main/AndroidManifest.xml` 15번째 줄에 선언돼 있다. Play는 **요청 여부가 아니라 선언 여부**로 심사하므로, 3장에서 "필요할 때만 요청"으로 바꾼 것만으로는 해결되지 않는다.
   - 이 권한이 허용되는 앱 유형은 파일 관리자·백업·백신·문서 관리 등이고, 갤러리 앱은 "MediaStore로 충분"을 이유로 거절될 가능성이 높다.
   - 권한을 빼려면 아래 기능을 MediaStore 방식으로 바꿔야 한다(Android 11+ API 기준 조사, 기기 검증 전):

     | 기능 | 대체 방법 |
     |---|---|
     | 이동 | `createWriteRequest`로 동의 1회 → `RELATIVE_PATH` 변경 |
     | 복사 | MediaStore에 새 항목 insert 후 내용 쓰기 |
     | 폴더 이름 변경 | 폴더 안 파일들의 `RELATIVE_PATH`를 새 경로로 변경(빈 폴더는 남을 수 있음) |
     | 숨기기(`.nomedia`) | 다른 폴더에 `.nomedia` 생성 불가 → 앱 안에서만 필터링하거나 앱 전용 폴더로 이동 |
     | 앱 자체 휴지통 | 시스템 휴지통으로 통일(30일 자동 삭제, 보관 기간 설정 불가). 설정 화면의 보관 기간 항목 제거 |
   - 함께 할 일: 설정 화면의 '모든 파일 접근' 항목과 `requireAllFilesAccess` 게이트 제거, 파일 경로(`DATA` 컬럼) 직접 접근 코드 정리.
2. **정식 서명 키** — 6장 1번. 키가 바뀌면 재설치가 필요하고 앱 데이터가 초기화된다.
3. **`versionCode` 올리기** — 6장 3번.
4. **Play Console 데이터 보안 양식** 작성(모든 앱 필수). 이 앱은 네트워크 전송이 없어 "수집 안 함"에 가깝지만, 제출 전에 의존 라이브러리까지 확인해야 한다.

### B. 언제든 해도 되는 간단한 정리 — ✅ 적용 완료 (8장)

- 매니페스트: `android:requestLegacyExternalStorage="true"` 삭제(targetSdk 30 이상에서 무시됨), `USE_FINGERPRINT` 삭제(폐기된 권한, `USE_BIOMETRIC`만 있으면 됨).
- `app/build.gradle.kts` 1번째 줄의 안 쓰는 `import org.jetbrains.kotlin.gradle.dsl.JvmTarget` 삭제.
- **git 초기화 + 첫 커밋.** 그 전에 정리할 것:
  - 루트의 테스트 스크린샷 `screen_*.png` 8개(약 15MB)를 지우거나 `.gitignore`에 추가.
  - 도구 출력 폴더를 추적할지 결정(보통 제외).
  - 커밋 후에는 `NP_Gallery_backup_20260926_1040.zip`을 지워도 된다.

### C. 버그·위험 (기능 변경 없음) — ✅ 적용 완료 (8장)

- **썸네일 캐시 키에 수정 시각 없음**: 같은 URI의 파일을 편집·교체하면 옛 썸네일이 보일 수 있다. 이미지 fetcher 키에 `DATE_MODIFIED`를 넣어 동영상 fetcher와 맞출 것.
- **숨김 폴더 비밀번호**: salt 없는 SHA-256이라 4자리 PIN은 즉시 풀린다 → PBKDF2 등으로 교체. `allowBackup="true"`라 백업에도 포함된다. 또한 실제 파일은 `.nomedia`만 붙어 다른 앱에서 보일 수 있으므로, UI 문구를 "잠금"이 아니라 "가림"으로 명확히 할 것.
- **MediaStore에 없는 파일의 ID**: `absolutePath.hashCode()`(32비트)를 ID로 써서 충돌 가능(`MediaRepository.kt` 745·1076줄, `GalleryViewModel.kt` 1009줄). 64비트 해시로 교체.
- **즐겨찾기 재매핑 한계**(2-3): 이동 직후 앱이 종료되면 복구되지 않는다. 근본 해결은 즐겨찾기를 경로 기준으로 저장하는 것. 토글마다 Set 전체를 SharedPreferences에 다시 쓰는 방식도 개수가 늘면 비효율적 → DataStore/Room 검토.
- **권한 없는 상태 기기 검증**(4장 "확인하지 못한 것"): 모든 파일 접근을 끄고 삭제·휴지통·이동 안내 창을 실제로 확인할 것. A-1을 진행하면 어차피 필요하다.

### D. 성능 (남은 것) — ✅ 적용 완료, Baseline Profile만 보류 (8장)

- **코드 축소(R8)** — 6장 2번.
- **시작 시 색 번쩍임**: 창 테마가 기본 `Material3.DayNight`라 시스템 배경색 → 앱 팔레트로 바뀐다. SplashScreen API + 앱 배경색으로 창 배경 지정.
- **썸네일 디코딩 크기**: 열 수와 무관하게 512px 고정(`ImageThumbnailFetcher.THUMB_SIZE`, `VideoThumbnailFetcher`). Coil `options.size`를 따르면 5~6열에서 메모리·CPU 절약.
- **쿼리/정렬 중복**: 사진·동영상을 쿼리 두 번으로 가져오고(`MediaStore.Files` 하나로 가능), 정렬도 `queryMedia`와 `visibleItems`에서 두 번 한다.
- **Baseline Profile** — 6장 4번(우선순위 낮음).
- 외부 변경 자동 반영: MediaStore `ContentObserver`로 바꾸고 "600ms 뒤 두 번째 `load()`" 임시방편 제거.

### E. 코드 구조 — ✅ 적용 완료 (8장)

- 큰 파일 분리: `SettingsScreen`(약 2,100줄), `GalleryScreen`(약 2,000줄), `MediaRepository`(약 1,850줄), `GalleryViewModel`(약 1,350줄). 예: `FolderIndex`, `FileOps`(이동·복사·이름변경), `FavoritesStore`, 설정 ViewModel.
- 이동/폴더 이동/이름변경의 "partial 복사 → 검증 → rename" 로직 4벌을 함수 하나로 통합(약 300줄 감소 예상). A-1을 하면 이 코드 대부분이 바뀌므로 **A-1과 함께 하거나 그 뒤에** 할 것.
- 썸네일 셀 중복(`GalleryScreen` / `FolderExplorerScreen`) 통합.
- 하드코딩된 한국어 문자열(`"기타"`, Toast 등)을 `strings.xml`로 옮겨 `values-en` 번역 적용.
- 탐색기 보기 종류 `"tree"` / `"browser"` 문자열 → enum.
- 화면 상태를 UiState 하나로 묶어 `GalleryScreen` 최상단의 상태 구독(약 40개) 정리.

### F. 기능·UI 제안 (선택) — 시안 검토 중

- 기능: 이동·복사 후 되돌리기(Snackbar undo), 긴 작업의 진행률·취소, 검색 범위 확장(날짜·폴더·사진/동영상), 드래그 다중 선택.
- UI: 폴더 카드 라벨이 썸네일의 약 40%를 가림 → 그라데이션 한 줄 또는 카드 아래로. 4열에서 폴더 이름 잘림("Screen recordin"). 배경 사진 위 반투명 덮개의 대비 부족. 개수 단위 "장" 고정 → "123개" 또는 "사진 120 · 동영상 3". 섹션 헤더 문구 축약. 피커 모드는 선택 개수 + "완료" 버튼을 하단 고정.

---

## 6. Release 빌드 설치 (2026-09-26 11:22)

- `gradlew assembleRelease` → `app/build/outputs/apk/release/app-release.apk` (17.2MB, debug 24.9MB)
- `adb install -r`로 기존 debug 설치 위에 덮어씀 (같은 디버그 키 서명이라 데이터 유지). 설치 후 `pkgFlags`에 `DEBUGGABLE` 없음 확인.
- 콜드 스타트(`am start -W`, 앱 강제 종료 후): **117 / 119 / 125ms** (debug 빌드 1회 측정 481ms)
- 실행 후 크래시 로그 없음

### 다음에 이어서 할 것 (release 관련)

1. **정식 서명 키 적용**
   - 현재 `app/build.gradle.kts`의 `release` 블록이 `signingConfig = signingConfigs.getByName("debug")` — 디버그 키로 서명됨.
   - 할 일: `keytool -genkeypair -v -keystore np-gallery-release.jks -alias np-gallery -keyalg RSA -keysize 2048 -validity 10000`로 키스토어 생성 → `signingConfigs { create("release") { ... } }` 추가.
   - 비밀번호는 `build.gradle.kts`에 직접 쓰지 말고 `local.properties`(이미 gitignore) 또는 환경변수에서 읽기. `.jks`는 `.gitignore`에 이미 제외돼 있음. **키스토어와 비밀번호는 별도로 백업**(잃어버리면 같은 앱으로 업데이트 불가).
   - 주의: 서명 키가 바뀌면 기기에 설치된 앱과 서명이 달라 `install -r`이 실패한다. **기존 앱을 삭제 후 설치해야 하고, 이때 즐겨찾기·설정·앱 휴지통 목록(앱 내부 데이터)이 사라진다.** 앱 휴지통 파일(`/sdcard/.np_gallery_trash`)은 남지만 목록(manifest)이 없어져 앱에서 안 보인다 → 전환 전에 휴지통을 비우거나 복원해 둘 것.

2. **코드 축소(R8) 켜기**
   - 현재 `isMinifyEnabled = false`, `isShrinkResources = false`, 그리고 참조 중인 `proguard-rules.pro` 파일이 **없음**.
   - 할 일: `app/proguard-rules.pro` 생성 → `isMinifyEnabled = true`, `isShrinkResources = true` → release 빌드 후 기기에서 주요 기능 점검(썸네일/GIF/동영상 재생, 휴지통 manifest JSON 저장·복원, 커스텀 팔레트 JSON, 외부 앱 공유·선택 인텐트, 배경화면 설정, GIF 추출).
   - 예상: Coil·Media3·Compose는 자체 규칙이 포함돼 있어 대부분 규칙 없이 동작. 앱 코드는 `org.json`을 직접 쓰고 리플렉션이 없어서 위험은 낮지만 기기 점검은 필수.
   - 기대 효과: APK 크기 추가 감소(특히 `material-icons-extended`), 시작 속도 소폭 개선.

3. **버전 관리**
   - `versionCode = 1`, `versionName = "1.0.0"` 그대로. 배포할 때마다 `versionCode`를 올려야 업데이트 설치가 정상 동작.

4. **Baseline Profile (선택)**
   - Compose 라이브러리 기본 프로파일은 release에서 이미 적용됨. 앱 전용 프로파일은 Macrobenchmark 모듈로 생성해야 하며 이번 측정(약 120ms)으로 보아 우선순위 낮음.

---

## 7. 변경 파일 목록

| 파일 | 변경 |
|---|---|
| `app/src/main/java/com/np/gallery/data/MediaRepository.kt` | 폴더 인덱스 캐시, stat 최소화, 앨범 경로 기준 그룹핑, 숨김 판정 범위, `createTrashRequest`, 죽은 코드 제거 |
| `app/src/main/java/com/np/gallery/data/ThumbnailSupport.kt` | **신규** — 썸네일 파라미터, IPC 없는 타입 판별, Coil DiskCache 읽기/쓰기, 옛 캐시 정리 |
| `app/src/main/java/com/np/gallery/data/ImageThumbnailFetcher.kt` | DiskCache 사용, getType 제거(파라미터 우선), null 폴백 유지 |
| `app/src/main/java/com/np/gallery/data/VideoThumbnailFetcher.kt` | DiskCache 사용, 판별을 `ThumbnailSupport.isVideo`로 |
| `app/src/main/java/com/np/gallery/data/TrashManager.kt` | 시스템 휴지통 항목 조회, `TrashItem.isSystem/expiresAt` |
| `app/src/main/java/com/np/gallery/model/Album.kt` | `key`, `@Immutable` |
| `app/src/main/java/com/np/gallery/model/MediaItem.kt` | `@Immutable` |
| `app/src/main/java/com/np/gallery/ui/GalleryViewModel.kt` | 앨범 필터 경로화, 즐겨찾기 재매핑, `prepareViewer` IO화, 탐색기 목록 공유, 권한 게이트, 시스템 휴지통 흐름 |
| `app/src/main/java/com/np/gallery/ui/components/AnimatedImageState.kt` | **신규** — `rememberIsAnimated()` |
| `app/src/main/java/com/np/gallery/ui/components/TrashDialog.kt` | 시스템 휴지통 항목 표시·남은 일수 |
| `app/src/main/java/com/np/gallery/ui/screens/GalleryScreen.kt` | 공유 수정, 앨범 key/제목, 썸네일 파라미터, 타임라인 구독 위치, 이동/복사 토스트 조건 |
| `app/src/main/java/com/np/gallery/ui/screens/FolderExplorerScreen.kt` | 시작 시 중복 스캔 제거, 목록 공유, 썸네일 파라미터, 커버 판별 비동기화 |
| `app/src/main/java/com/np/gallery/ui/screens/ViewerScreen.kt` | 스와이프 목록을 IO에서 준비, 움직이는 이미지 판별 비동기화 |
| `app/src/main/java/com/np/gallery/ui/screens/AlbumsScreen.kt` | 앨범 key 사용 |
| `app/src/main/java/com/np/gallery/MainActivity.kt` | 시작 시 권한 다이얼로그 제거, 기능별 권한 안내 다이얼로그 |
| `app/src/main/java/com/np/gallery/NPGalleryApplication.kt` | 옛 썸네일 폴더 백그라운드 정리 |
| `app/src/test/java/com/np/gallery/data/MediaRepositoryTest.kt` | 테스트 2개 추가 |

### 되돌리기
프로젝트에 git이 없으므로, 필요하면 백업 zip의 `src`를 `app/src`로 덮어쓰면 변경 전 상태로 돌아간다. **앞으로를 위해 `git init` 후 커밋해 두기를 권장한다.**


---

## 8. 5장 B~E 적용 결과 (2026-09-26 저녁)

이제 프로젝트는 git으로 관리한다(`main`). 커밋 단위로 되돌릴 수 있다.

| 커밋 | 내용 |
|---|---|
| `a650632` | 기준점(오전 작업 상태) |
| `6a01247` | B |
| `8a2f3dd` | C |
| `7562799` | D |
| `db4ef81` | E-1 파일 분리 병합 |
| `d99b20a` | 간헐 실패 테스트 수정 |
| `6ba278e` | E-2 문자열 리소스화 병합 |
| `faf3f74` | enum 표시명 리소스화, `ExplorerViewType`, lint 정리 |

검증: 단위 테스트 **100/100**(77 → 100), `lintRelease` 오류 0, R8 release 빌드 기기 설치, 콜드 스타트 109~167ms(3회), 크래시 없음.

### B. 간단한 정리
- git 초기화. 스크린샷·도구 출력 폴더는 `.gitignore`.
- 쓰지 않는 `JvmTarget` import 삭제.
- **정정 1**: `requestLegacyExternalStorage`는 **유지**. minSdk 23이라 Android 10 기기에도 설치되고, Android 10에서는 targetSdk와 무관하게 이 값이 적용된다. 지우면 그 기기에서 파일 경로 기반 이동·복사가 깨진다.
- **정정 2**: `USE_FINGERPRINT`는 지웠다가 `maxSdkVersion="28"`로 되살렸다. Android 9의 지문 확인(`FingerprintManager.hasEnrolledFingerprints`)이 이 권한을 요구한다(lint `MissingPermission`으로 확인).

### C. 버그·위험
- **썸네일 캐시 키** = URI + `수정시각_크기` + 해상도. 편집된 파일은 새 썸네일을 만든다. 동영상 fetcher는 content URI를 파일로 오인해 버전 키가 항상 비어 있었고, 캐시 적중 때도 요청마다 IPC를 했다. 둘 다 수정.
- **숨김 PIN**: 무작위 salt + PBKDF2(API 26+ HmacSHA256, 그 이전 HmacSHA1). 예전 SHA-256 해시도 받아 주고, 확인 성공 시 새 형식으로 다시 저장한다. PIN은 `np_gallery_secure` 파일로 옮기고 백업 규칙(`res/xml/backup_rules.xml`, `data_extraction_rules.xml`)에서 제외. 설정 문구를 "앱 안에서만 가림, 파일은 암호화하지 않음"으로 수정.
- **MediaStore에 없는 파일의 ID**: 64비트 FNV-1a, 2^62 이상 양수(`syntheticMediaId`). 예전 32비트 해시는 절반이 음수라 뷰어가 "외부 미디어"로 보고 삭제를 막았다.
- **즐겨찾기**: 파일 경로 기반(`favorite_paths`)으로 바꾸고 `data/FavoritesStore.kt`로 분리. 이동·이름변경은 경로만 고쳐 즉시 저장한다. 예전 ID 기반 즐겨찾기는 첫 로드 때 1회 변환한다. 한계: 숨김 보기가 꺼진 상태에서 변환되면 숨김 파일 즐겨찾기는 옮겨지지 않는다.

### D. 성능
- **R8 + 리소스 축소**: `app/proguard-rules.pro`. release APK 17.2MB → 약 3.9MB.
- **시작 화면 색**: 창 배경을 기본 팔레트 색으로(`values/`, `values-night/themes.xml`). 사용 중인 테마 배경색을 저장해 다음 실행 때 첫 프레임 전에 칠한다.
- **썸네일 크기**: 표시 크기에 따라 256/512px.
- **조회·정렬 중복 제거**: Android 10+는 MediaStore를 `Files` 한 번으로 조회(9 이하는 기존 2회). `visibleItems`는 이미 같은 순서면 다시 정렬하지 않는다.
- **외부 변경 감지**: `ContentObserver`(700ms 디바운스)로 외부 변경을 반영하고, "600ms 뒤 두 번째 load()"를 제거.
- **보류**: Baseline Profile. 벤치마크 모듈이 필요한데 현재 시작 시간(~120ms)에 비해 이득이 작다.

### E. 코드 구조
- **파일 분리**:
  - `SettingsScreen`(2,214줄) → 7개 파일
  - `GalleryScreen`(2,035줄) → 6개 파일
  - `MediaRepository`(1,987줄) → `MediaStoreSync`, `PhysicalFolderBrowser`, `MediaFileOperations`, `SafeFileTransfer` 분리

  분리된 파일은 모두 600줄 이하.
- **안전 이동 로직 통합**: `safeTransferFile` 하나로 통일. 절차는 임시 파일 → 크기/SHA-256 검증 → rename → MediaStore 등록 → 원본 삭제이고, 등록 없이 원본을 지우는 조합은 코드에서 막는다. 테스트 9개 추가. `copyFolders`는 동작이 달라 그대로 두었다.
- **썸네일 셀**: 갤러리·탐색기가 `ui/components/MediaThumbnailCell.kt` 하나를 같이 쓴다. 두 화면의 차이는 인자로 넘긴다.
- **재구성 범위 축소**: `GalleryScreen` 최상단의 상태 구독 대부분을 실제로 쓰는 하위 컴포저블로 옮겼다. 메뉴나 대화상자를 열어도 화면 전체가 다시 그려지지 않는다.
- **문자열 리소스화**: 한국어 문자열 약 600개를 `strings_gallery/settings/viewer/core.xml`로 옮기고, `values-en`에 영어 번역을 넣었다. 한국어 표시는 그대로다. `"기타"`, `"숨김 폴더"`, `"외부 미디어"`는 폴더 묶기·비교에 쓰는 데이터 키라서 한국어로 남겼다.
- **enum 전환**: 정렬·보기 모드 이름은 `labelRes`로, 탐색기 보기 종류는 `ExplorerViewType` enum으로. 저장값 `"browser"`/`"tree"`는 호환된다.
- **테스트**: `GalleryViewModelTest`가 가끔 실패하던 원인을 고쳤다. 앞 테스트의 viewModelScope 작업이 `resetMain` 뒤에 Main으로 돌아오던 문제다.

### 기기 확인 결과 (2026-09-26 21:10~21:25, R8 release, SM-F971N)
- **기본 화면**: 탐색기, 모든 사진(오늘/어제/월 헤더), 설정 정상. 크래시 없음. 콜드 스타트 109~167ms.
- **즐겨찾기**: 추가 → 앱 강제 종료 후 재실행해도 유지 → 해제까지 정상. 기존 즐겨찾기는 원래 없어서 변환 동작은 확인하지 못했다.
- **외부 변경 반영**: 앱 밖에서 MediaStore를 바꾸면 재시작 없이 목록에 나타남(ContentObserver).
- **'모든 파일 접근'을 끈 상태**(`appops ... ignore`, 확인 후 `allow`로 복구):
  - 시작 시 권한 창이 뜨지 않는다.
  - 이동을 누르면 "'파일 이동' 기능은 … 권한 필요" 안내가 뜬다.
  - 삭제는 시스템 휴지통 확인 창("갤러리에서 이 사진을 휴지통으로 이동하도록 허용…")을 거쳐 처리된다. 앱 휴지통 목록에 "29일 남음"으로 표시되고, 복원도 시스템 확인 창을 거쳐 정상 동작했다.
  - 테스트용 파일은 `Pictures/NPG_Test`에 만들었다가 지웠다.
- **이번 확인에서 고친 것** (`f8d0ed0`):
  - 권한이 없을 때 삭제 확인 창이 "7일 보관"이라고 잘못 안내 → 시스템 휴지통 기준 30일로 표시.
  - MediaStore에 등록되지 않은 파일(탐색기에서 `file://`로 보이는 항목)은 권한 없이 휴지통으로 보낼 수 없는데, 아무 말 없이 목록에 되살아났다 → 건너뛴다는 토스트 표시.
- **영어**: 앱별 언어를 en-US로 바꿔 확인. 레이아웃 넘침은 없었다. "1 items"처럼 개수 단수형이 어색한 곳은 `<plurals>`로 바꾸는 게 남았다.
- **확인 못 함**: 숨김 PIN의 새 형식 변환(PIN을 몰라 해제 시도를 하지 않음). 숨김 모드를 한 번 해제하면 자동으로 변환된다.

### 남은 확인 (기기)
- **숨김 PIN**: 숨김 모드를 한 번 해제해 PIN이 새 형식으로 변환되는지.
- **영어 개수 표현**: 단수형 문구를 `<plurals>`로 정리.
