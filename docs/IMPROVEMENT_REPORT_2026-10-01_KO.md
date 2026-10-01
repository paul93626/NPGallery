# NPGallery 개선 수정 상세 보고서

## 목적과 기준

기준은 기본 브랜치 `dev`의 `5eae543f7529d7d88f4d900ba91f05b97a419cc8`이다. 승인된 기능·UI·모션 감사와 설명형 비교 시안의 구체적 문제를 수정했다. 현재 결과는 검토 브랜치이며, 병합·APK 배포·설치·사용자 사진 조작은 하지 않았다.

핵심 목적은 숨김 인증의 수명을 실제 잠금 의도와 맞추고, 휴지통 이동 중 종료돼도 복구 근거를 남기며, 접근성 입력·긴 작업·되돌리기·미디어 준비 상태를 명확하게 만드는 것이다. 파일 암호화를 추가했다고 설명하지 않는다.

## 전후 변화 및 감사 항목 상태

| 감사 항목 | 이전 | 현재 수정 | 확인/남은 범위 |
|---|---|---|---|
| 숨김 잠금 | `show_hidden=true`를 재실행 시 복원 | PIN이 있으면 새 ViewModel은 잠금 시작, 해제는 메모리만 사용. 백그라운드/3분 만료 시 캐시·선택·뷰어·클립보드를 비우고 홈으로 복귀 | 소스 연결/추가 테스트 작성. Android 실제 생체인증·화면잠금은 미검증 |
| 휴지통 중단 복구 | 파일 이동 뒤 배치 마지막에 manifest 작성 | 파일별 사전 저널을 flush/fsync한 뒤 이동, 준비/완료된 사본 구분, 재실행 시 검증된 대상만 병합. 과거 `trash_journal_*.json`도 읽음 | rename 직후 종료·완료 사본·불완전 사본·손상 메타데이터 fixture 테스트 추가. 양쪽 manifest 모두 손상되면 기존 자료를 덮지 않고 명시적 오류 |
| 접근성 클릭 | pointer gesture만 처리, 60ms 뒤 실행 | Foundation combinedClickable로 클릭/길게 클릭/키보드 의미 제공, 행동 즉시 실행 | 모션이 입력 소유권을 갖지 않음. TalkBack 기기 테스트 필요 |
| Undo | 외부 4초 timeout이 기록도 삭제 | 시스템 권장 시간, 키보드 포커스/호버 동안 timer 정지, 닫기 제공. 배너가 사라져도 다음 파일 작업 전까지 최근 작업 Undo 유지 | 재실행을 넘기는 영속 Undo는 별도 저장/만료 정책이 필요해 구현하지 않음 |
| 단일 대용량 작업 | 5개 미만 진행 UI 없음 | 1개라도 300ms 경과 시 표시. 단일 파일은 바이트 진행 콜백이 없으므로 불확정 막대 | 시안 v2의 보수적 취소 계약 유지. “현재 파일을 마친 뒤 중지” 명시, 가짜 바이트 비율 없음 |
| 영상/슬라이드쇼 | 현재 페이지 여부만 재생 조건 | RESUMED·현재 페이지·사용자의 재생 의도를 분리, pause에서 즉시 정지. 복귀 시 위치 보존, 오디오 포커스와 헤드폰 해제 처리 | 실제 통화·Bluetooth·폴더블 테스트 필요 |
| 뷰어 준비 | 내용 없는 검정 화면 | 300ms 이후 준비 안내, 뒤로, 오류/권한 안내와 재시도. 늦은 준비 결과는 세대+취소 검사 | 실제 사진/영상 디코드 실패도 재시도 UI. 미디어 공급자별 검증 필요 |
| 모션/읽기 화면 | 강한 .92 바운스·뷰어 확대·무한 스켈레톤 | .98 눌림, 뷰어 180ms 진입/120ms 퇴장 페이드, 앱 모션 줄이기+시스템 0x, 정적 skeleton, 160ms 진행 표시, 불투명 읽기 모드 | 상세 픽셀/프레임 측정은 미실시 |
| 배포 서명 | debug 서명 release | 변경하지 않음 | 배포 대상·업데이트 키 선택이 정해져야 함. 기존 앱 삭제나 키 생성 없음 |

## 파일별 변경 이유와 방법

### 인증과 비공개 상태

- `app/src/main/java/com/np/gallery/ui/GalleryViewModel.kt`
  - PIN이 있는 경우 저장된 표시 선호를 인증으로 복원하지 않는다
  - `lockHidden()`은 숨김 해제를 취소하고 비공개 캐시·탐색 경로·선택·Undo·클립보드·뷰어 상태를 동기적으로 정리한 후 일반 목록을 다시 읽는다
  - 숨김을 켜면 3분 세션 작업을 시작하며 끄거나 새로 잠그면 이전 작업을 취소한다
  - 뷰어 준비는 증가하는 세대와 coroutine 취소를 확인한 뒤 현재 목록을 갱신한다
- `MainActivity.kt`
  - ON_PAUSE에서 숨김 세션을 잠그고 잠금 세대 변경 시 갤러리로 복귀한다
  - PIN 보호가 설정된 동안 보안 창 플래그로 화면 캡처/최근 앱 썸네일 노출을 막는다
- `util/ExternalMediaHelper.kt`, `ui/screens/ViewerScreen.kt`
  - 외부 파일 경로의 숨김 디렉터리와 `.nomedia`를 식별한다
  - 잠긴 숨김 파일과 경로를 확인할 수 없는 외부 URI는 내용 대신 기존 인증 대화상자를 표시한다. 일반 앱 내 미디어는 불필요하게 전체 잠그지 않는다
- `ui/screens/SettingsSecurityTrashSection.kt`
  - 현재 잠금 상태·3분/백그라운드 만료·즉시 잠금·“파일 암호화 아님”을 표시한다

### 휴지통 안전성

- `data/TrashManager.kt`
  - 이동 전 기존 메타데이터를 읽을 수 있는지 확인하고 실패하면 원본을 이동하지 않는다
  - 대상은 기존 UUID 기반 고유 경로를 그대로 사용한다. `trash_move_<uuid>.json`을 앱 내부에 원자 교체하고 파일 데이터를 sync한 뒤 원본 rename/delete에 들어간다
  - cross-volume/content URI 복사는 완성된 대상 크기를 `ready` 저널로 기록한 후 원본을 지운다
  - 재시작 시 대상이 휴지통 내부인지, 실제 크기가 맞는지, 이미 manifest에 있는 UUID인지 확인한다. 원본 삭제나 원본 덮어쓰기를 복구 과정에서 실행하지 않는다
  - 원본이 남아 있는 완성 사본도 안전하게 보존한다. 이런 경우 중복 사본이 복구 목록에 나타날 수 있으며 원본은 그대로다
  - 휴지통 비우기의 디렉터리 전체 파일 삭제를 제거했다. 등록되지 않은 사본/저널이 유일한 복구 근거일 수 있기 때문이다
  - 양쪽 manifest 손상이나 손상 저널은 정상 빈 목록으로 바꾸지 않는다. 기존 파일을 보존하고 새 이동을 중지한다. 불완전한 사본을 정상 복구본으로 추정하지 않는다
- `ui/components/TrashDialog.kt`
  - 읽기/복구 오류는 빈 휴지통과 다른 안내+재시도로 표시하고 오류 중 파괴적 작업 UI를 숨긴다

### 입력, 진행률, 되돌리기

- `ui/components/BounceClickable.kt`: `combinedClickable`과 `InteractionSource`를 사용한다. 역할·클릭·길게 클릭을 Foundation에 맡기고 화면 scale은 .98의 피드백만 담당한다. 수동 60ms 입력 지연 제거
- `data/OperationControl.kt`: 5개 임계값을 1개로 수정, 300ms 경과 조건과 항목 완료 후 취소 계약 유지
- `ui/components/OperationFeedbackHost.kt`: 접근성 권장 timeout, focus/hover 정지, 직접 닫기, 배너 외 최근 Undo 버튼. 단일 파일은 불확정 진행 표시. 모션을 끄면 이동/페이드 없음
- `GalleryViewModel.kt`: 배너 수명과 최근 Undo 기록 수명 분리. 다음 작업 시작/잠금/Undo 실행 시 이전 기록 무효화. 기존 Undo의 충돌·권한·파일 확인 로직 유지
- `res/values*/strings_core.xml`: 실제 취소 경계에 맞는 “현재 파일을 마친 뒤 중지” 문구

### 미디어와 디자인

- `ui/components/VideoPlayer.kt`: 미디어 준비와 재생 조건 분리, pause/stop에서 즉시 멈추고 복귀 시 기존 위치 사용. 사용자가 일시정지한 영상은 복귀해도 자동 재생하지 않음. 오디오 포커스, 헤드폰 해제, 디코드 오류 재시도 추가
- `ui/screens/ViewerScreen.kt`: 준비·권한·일반 실패를 구분하고 뒤로/재시도 제공. 이미지 실제 디코드 실패 표시. GIF/WebP drawable은 현재 페이지+RESUMED일 때만 움직임
- `ui/components/UiAccessibility.kt`: 앱 모션 줄이기와 Android 애니메이터 0x를 함께 관찰하는 공통 제공자. 앱 테마/파일을 바꾸지 않는 불투명 화면 옵션
- `SettingsGeneralSection.kt`: 모션 줄이기와 불투명 읽기 설정 추가
- `GalleryChrome.kt`: 축소 모션에서는 skeleton을 정지하고 읽기 모드의 필터/내비 표면을 불투명하게 표시
- `GalleryScreen.kt`, `GalleryAlbumViews.kt`, `FolderExplorerScreen.kt`: 읽기 모드에서만 배경 장식과 카드 투명도를 숨김. 사용자가 저장한 이미지·팔레트·투명도 값은 보존
- `MainActivity.kt`: 과도한 뷰어 확대 대신 짧은 페이드. 축소 모션에서는 전환 없음
- `res/values/review_strings.xml`, `res/values-en/review_strings.xml`: 모든 새 상태/설정을 한영으로 제공

## 검증 결과

실행 완료:

- 전체 materialized Kotlin 파일 tree-sitter 구문 파싱 통과. 타입검사나 Android 컴파일을 대체하지 않는다
- `python tests/check-review-contracts.py` 통과: 인증 연결·저널 작성 순서·복구 경계·접근성 입력·Undo/진행·수명주기/오류·XML 검사
- XML 파싱 및 언어별 중복 리소스 검사 통과
- `git diff --check` 통과

작성한 테스트:

- 휴지통 rename 직후 manifest 전 중단 복구, 완료 사본에서 원본 보존, 불완전 사본 미채택, 본문/백업 손상 시 빈 목록 오인 방지 4개 fixture 테스트
- PIN 보호의 기존 표시 선호 복원 차단, PIN 설정/해제 상태의 메모리 경계 2개 테스트
- 단일 파일/4개 파일 진행 표시 조건으로 기존 테스트 수정
- 처음에는 테스트 소스 총 175개 `@Test`를 작성/확인했으나 실행하지 못했다. 이후 아래 실제 GitHub Actions에서 **175/175 통과**를 확인했다

실제로 시도했으나 차단:

`GRADLE_USER_HOME=<작업폴더> bash gradlew --no-daemon :app:assembleDebug :app:testDebugUnitTest :app:lintDebug`가 Gradle 8.9 다운로드의 `Network is unreachable`로 중단됐다. Android SDK도 없다. 빌드·JUnit·lint는 미통과/미완료 상태다. `.github/workflows/review-verification.yml`에 같은 검사를 추가했으며 검토 PR이 생성되면 정확한 커밋의 결과 확인이 필요하다. 권한 대기 중 CI를 우회 실행하지 않았다.

실기기·설치·실사진 이동·휴지통 삭제·권한 변경·성능 측정은 하지 않았다.

## 남은 결정/검증을 분리한 체크리스트

- [x] 프로세스/백그라운드/시간 제한 숨김 세션, 기존 기능 경계에 보호 연결
- [x] 사전 저널·검증된 중단 복구·손상 오류 표면화
- [x] 접근성 클릭, 입력 지연 제거, 시스템 권장 Undo 시간, 최근 Undo
- [x] 단일 파일 진행과 정확한 취소 문구, 가짜 바이트 진행률 금지
- [x] 영상/GIF/슬라이드쇼 수명주기, 뷰어 상태/실패 복구
- [x] 모션 줄이기, 짧은 상태 모션, 불투명 읽기 옵션, 기존 테마 보존
- [ ] Android 빌드/JUnit/lint 및 실제 TalkBack·키보드·큰 글씨·통화·폴더블 검증
- [ ] 두 manifest가 모두 손상된 경우 전체 자료의 자동 재구성: 기존 미확인 메타데이터를 덮지 않고 중단하도록 했으며, 사용자에게 보여 줄 수동 복구/원본 선택 화면은 별도 설계 필요
- [ ] 영속 Undo: 재시작까지 기록을 보관할 기간·경로 개인정보·파일 변경 검증 정책 선택 필요. 현재는 다음 작업 전까지의 process-only Undo
- [ ] chunk 단위 취소/바이트 callback: 설명형 시안 v2의 현재 파일 완료 후 중지 계약으로 구현. 코어 파일전송·등록 계약을 바꾸는 확장 검증은 남음
- [ ] 정렬/필터의 단일 고급 패널과 위치 연속 shared-element 전환: 기존 기능을 유지했고 이번 안전/상태 변경과 분리해 후속 검토 대상으로 남음
- [ ] 실제 커스텀 팔레트 대비 측정, 성능 프레임 계측, 배포 서명/업데이트 키 선택

기능이나 안전성이 완료되지 않은 항목을 “앱 전체 개선 완료”로 표시하지 않는다. 기존 SafeFileTransfer 검증/등록 후 삭제 순서, MediaStore 시스템 승인, 드래그 탐색·누적 더블탭, 각 화면 보기 설정, 즐겨찾기, 10종/사용자 팔레트는 보존한다.

## 독립 안전성 검토 후 추가 보완

탐색기 TREE의 선택된 비공개 폴더와 표시 캐시가 기존 잠금 정리에서 빠져 있어, 잠금 이후 다시 읽힐 수 있는 경로를 발견했다. `selectedTreeFolder`·`explorerDisplayed`도 즉시 지우고, 물리 디렉터리 읽기를 잠금 시 fail-closed로 바꿨다. 생성된 미디어에도 정확한 숨김 플래그를 붙인다. 폴더의 별칭/심볼릭 링크는 canonical 경로도 검사한다. IO 시작 시 세대를 캡처하고 캐시/화면 반영 시 재검사하며, 잠금 정리와 캐시 게시는 같은 짧은 동기화 구간을 사용한다. 기존 stateIn 목록의 늦은 항목도 공개 화면에서 다시 필터링한다. 탐색기 접근·숨김 플래그·이전 세대 거부 회귀 테스트를 추가했다.

잠금 시 앨범 제목·검색어·폴더 필터도 함께 초기화한다. 갤러리/앨범/즐겨찾기/검색/타임라인은 느린 파생 StateFlow가 이전 목록을 잠시 유지하더라도 렌더 시 현재 숨김 상태로 다시 걸러낸다. 디렉터리의 로컬 화면 캐시도 경로와 잠금 세대에 묶어 이전 비공개 미디어를 잠깐 보여주는 중간 프레임을 줄였다. 이들은 소스/fixture 수준 검증이며 프레임 단위 기기 검증은 별도다.

기존 휴지통 기록에는 숨김 출처 표시가 없어, 잠금 뒤에도 숨김 사진의 복원 미리보기가 열리는 기존 경로를 함께 막았다. PIN을 사용하는 경우 휴지통 열람/복원/삭제/비우기는 같은 유효 숨김 세션이 필요하다. 잠금 시 휴지통 목록도 비우고 늦은 읽기 결과를 폐기한다. 보호된 전체 비우기에서 먼저 인증한 경우에는 목록을 다시 읽은 뒤 사용자가 개수 기반 확인창을 다시 열도록 하여 이전 개수로 삭제를 확정하지 않는다. 파일 자체 암호화나 별도 PIN을 만들지 않는다.

## 실제 순수 JVM 회귀 실행 추가

공식 Maven Central의 Kotlin compiler 2.2.10/JUnit 4.13.2를 작업 환경에서 사용해 `PublicationGuardTest` 4개와 `OperationControlTest` 8개를 **실제 컴파일·실행하여 총 12개 통과**했다. 새 publication guard는 목록/앨범/트리 계산이 끝난 뒤 잠금 정리와 동일한 동기화 구간에서 요청 세대·보안 세대·숨김 상태·코루틴 활성 상태를 모두 확인하는 데 사용한다. 옛 IO가 잠금 이후 돌아와도 private 결과를 다시 게시할 수 없게 했다. 선택/전체선택/Undo의 실제 action source도 잠금 조건으로 검사한다. 이 12개 성공은 Android 의존 테스트 163개나 Compose 타입/기기 검증 성공을 뜻하지 않는다. 프로젝트의 Kotlin 1.9.24/Android 전체 빌드는 여전히 CI 확인이 필요하다.

## 다중 화면의 휴지통 직렬화

최종 검토에서 서로 다른 Activity/ViewModel의 TrashManager가 같은 manifest를 사용하면서 인스턴스별 Mutex만 보유하는 기존 경합을 확인했다. 저널을 안전하게 작성해도 두 manager가 같은 이전 manifest를 읽고 마지막 저장으로 서로의 항목을 덮을 수 있으므로, 모든 manager가 공유하는 companion Mutex로 이동했다. 한 manager를 임시 스트림에서 보류하고 두 번째가 진입하지 않는지, 해제 후 양쪽 항목이 모두 남는지 검사하는 fixture를 추가했다. 이 fixture는 작성/구문 확인 상태이며 Android 실행 게이트가 남아 있다. 현재 단일 프로세스 앱의 동시 manager를 보호하며, 별도 프로세스 간 파일 잠금까지 제공한다고 주장하지 않는다.

## 실제 APK 빌드·테스트 결과 (2026-10-01 UTC)

- 검증 커밋: `45059a4632a73c9f8b90db4a3405407ee82a1f8e`, 브랜치 `dot/privacy-recovery-feedback-20261001`
- [실제 CI 실행](https://github.com/paul93626/NPGallery/actions/runs/36816919936): **성공**
- 실행 명령: `bash gradlew --no-daemon --continue :app:assembleDebug :app:testDebugUnitTest :app:lintDebug`
- **APK 빌드 성공, JUnit 175/175 통과(실패/무시 0), lintDebug 통과**. 소스 연결 계약 검사도 통과
- [APK·시험·lint·공개 인증서 보고서 artifact](https://github.com/paul93626/NPGallery/actions/runs/36816919936/artifacts/11141827078), 만료 예정 2026-12-30
- 생성 APK: `app/build/outputs/apk/debug/app-debug.apk`, **debug**, 24,044,275 bytes, `com.np.gallery`, **1.0.0 / 1**, min SDK 23 / target 34. 버전·배포 서명 정책은 변경하지 않았다
- APK SHA-256: `76450cbd138e96b0c06859a780462e85fb9b6daca97df791fad117805e2f0322`
- Android Debug 공개 인증서 SHA-256: `a63d4df5548296e0eb97799a9950c75eb6da102905946777df5a8f0cfb58be9a`. 개인 서명키는 읽거나 전송하지 않았다
- CI debug 서명이 현재 설치와 다를 수 있다. 업데이트에는 같은 서명이 필요하며, 서명 불일치를 기존 앱 삭제로 해결하면 자료가 손실될 수 있으므로 삭제·재설치를 안내하지 않는다
- 초기 로컬 시도는 Gradle8.9 배포 다운로드에서 `Network is unreachable`로 실패해 컴파일에 도달하지 못했다. 최종 성공은 Android SDK34가 있는 GitHub runner에서 확인한 결과다
- 최초 CI36816813777은 `setup-android@v3`의 기본 `tools` 패키지가 없어 준비 단계에서 실패했다. 이 action의 기본값이 예상치 않게 6개 SDK 부가 라이선스를 자동 수락한 사실을 확인했다(`android-googletv-license`, `android-googlexr-license`, `android-sdk-arm-dbt-license`, `android-sdk-preview-license`, `google-gdk-license`, `mips-android-sysimage-license`). [당시 전체 약관·실행 로그](https://github.com/paul93626/NPGallery/actions/runs/36816813777/job/110223565888)
- 이를 반복하지 않도록 SDK 설치 action을 제거했다. 성공한 실행은 이미 설치된 `android-34` 존재만 확인하고 `sdkmanager --licenses` 또는 추가 라이선스 자동 수락을 실행하지 않았다
- CI 변경 목적은 사용자가 요청한 빌드 확인이며 해당 검토 브랜치의 push만 추가했다. `contents: read`, secret·배포·기기 설치·병합 없음
- **남은 검증**: 실제 사진 공급자, PIN/백그라운드 화면 노출, TalkBack, 큰 글씨/폴더블, 파일 복구의 기기별 동작. 자동 시험 성공은 이 실기기 검증을 대체하지 않는다. 고급 필터 통합/전체 shared-element 시안과 영속 Undo·수동 복구 정책은 여전히 후속 범위다
