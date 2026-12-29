# 커스텀 패치 보존 및 업스트림 업데이트 가이드

기준: 2026-12-29, upstream impin2rex/Laya v1.10.1 (e3ce57296ad989bea6c058df9f892cf767e2e4f9), 커스텀 기준 7dcc607ba8a7e4d46177ecc9d47c354396c268aa. 파일·커밋 부록은 릴리스 #8 기준이며 P22~P32는 그 이후 추가했다. 이 문서는 향후 업데이트의 필수 검수 목록이다. 원본 기능과 커스텀 변경을 구분하고, 모든 항목을 검증하기 전 배포하지 않는다.

## 패치 목록 및 재적용 방법

| ID | 유지할 변경 | 적용 방법 및 합격 기준 |
|---|---|---|
| P01 | 내장 userspace WireGuard | NativeTunnel.java, AppWireGuard 및 proxy 패키지 유지. Morphe 소스 d03b7439f517eeed13d12edc1f922ee0e640cd13 기반 libmorphewireguard.so를 ARM64/x86_64로 빌드. JNI 및 R8 keep 규칙 유지. 실기기에서 handshake/egress/DNS 확인. |
| P02 | 앱 전용 프록시 설정 | AppProxySettingsActivity, AppProxyRelaunchActivity, AppProxyStore, AndroidSettingsHost, Manifest, 문자열 유지. .conf 가져오기/편집, 직접 연결 선택, 저장 및 프로세스 재시작 검증. 기존 기본값 보존. |
| P03 | 프로필 보안 | WireGuardProfileStore의 Android Keystore AES-256-GCM, 백업 제외 저장, 크기 및 파서 검증 유지. 셸 훅 실행 금지. 로컬 프록시의 동적 포트와 프로세스별 인증 유지. |
| P04 | Fail-closed | AppWireGuard/AppProxyRoute에서 WireGuard 선택 시 초기화 실패를 직접 연결로 대체하지 않도록 유지. 잘못된 프로필, 엔진 누락, 도달 불가 peer 테스트. 시스템 VPN/킬 스위치로 오인하지 말 것. |
| P05 | 네트워크 통합 | Http.kt/AppProxyRoute, LayaApplication, QuickJsExecutor, KizzyRPC, GatewayPlatform 및 AppProxyWebView 유지. OkHttp/Media3/Ktor/Coil/QuickJS/Discord REST·Gateway 및 YouTube·Spotify·Discord·lossless 로그인/Spotify harvest WebView 연동. 프록시 인증은 loopback에만, WebDAV 인증은 외부 모듈에 전달 금지. 검색/재생/다운로드/로그인/이미지 테스트. Cast receiver, Wear OS, 임의 native socket은 보장 범위 밖. |
| P06 | HiRes-Nightly | app/build.gradle.kts와 수동/업그레이드 workflow에서 NIGHTLY_URL, NIGHTLY_TOKEN, NIGHTLY_UA 전달 및 BuildConfig 생성 유지. SourceRegistry의 시드/기존 설정 보존. 소스 표시, 활성화, 인증 FLAC 재생 검증. |
| P07 | InnerTubeX | app/shared/tv 의존성 v0.11.8 기준 유지 또는 호환성이 검증된 상위 버전으로 변경. 원본 병합으로 다운그레이드 금지. YouTube 검색/스트림 추출/재생/다운로드 검증. NewPipe 보조 경로 유지. |
| P08 | 라이브러리 정합성 | Ktor 3.6.0, serialization 1.12.0, coroutines 1.11.0, shared compileSdk 37 기준. 새 upstream 요구사항에 맞춰 세 모듈을 함께 조정하고 빌드/런타임 확인. |
| P09 | 한국어 | Android 및 sharedUi values-ko, 기본 문자열, AppLanguageDialog, locales_config 유지. 새 upstream 키 번역, 중복/이스케이프/포맷 인자 검증. LocalizationTest 및 실제 언어 전환 확인. |
| P10 | 소스 순서 | SourceKind/SourceRegistry/SourcesScreen에서 Qobuz/Tidal/HiRes-Nightly/외부 애드온을 드래그 가능한 그룹으로 유지. JioSaavn/YouTube 고정 순위 유지. 실제 재생 및 다운로드 선택 경로에 반영 확인. |
| P11 | 소스 설정 마이그레이션 | 저장 순서와 활성 상태 보존, 새 애드온 삽입, Nightly 인증 변경 시 순서 유지. SourcesTest 및 기존 설치에서 업데이트 테스트. |
| P12 | 업데이트 알림 토글 | AppSettings, MainActivity, AndroidSettingsHost, SettingsHost/SettingsSheet의 알림 설정 유지. 팝업 및 툴바 아이콘 숨김과 재시작 후 유지 확인. 업데이트 확인 서버 변경과 혼동 금지. |
| P13 | 하단 Preview 제거 | BarParts/GlassNavBar/MainActivity 등 일반/Glass 내비게이션에서 Preview 진입 제거. 나머지 탭과 내부 Preview 구현 보존. |
| P14 | Listen Together UI 제거 | SettingsHost/SettingsSheet, NowPlayingScreen/PlayerControls 및 Android/iOS 호출부에서 설정/플레이어 진입, 인원/파티 표시 제거. 내부 파티 상태, 동기화 및 직접 스트리밍 정책 보존. |
| P15 | 플레이어 레이아웃 | 파티 버튼 제거 후 출력 캡슐 크기/간격 조정 유지. 출력 장치, Hi-Res, 오디오/영상 전환, 가사/대기열 동작 확인. |
| P16 | upstream 전체 병합 | 버전 숫자만 변경하지 말고 새 태그 전체를 병합. 신규 원본 기능을 유지하면서 커스텀 의도만 재적용. 기존 1.10.1 전용 resolver를 새 버전에 무조건 실행하지 말 것. |
| P17 | 미니플레이어 아래 스와이프 | MiniPlayer.kt/MainActivity 및 Glass 호출부 유지. 일반/Glass 모두 충분한 아래 스와이프 시 애니메이션 후 재생 정지 및 큐 비우기, 짧은 스와이프 복귀, 위/좌우/탭 기존 동작 확인. |
| P18 | 홈 Preview 카드 제거 | MainActivity 홈 카드 진입 제거 유지. 홈 나머지 기능 및 내부 Preview 코드 보존. |
| P19 | 고정 APK 서명 | app/build.gradle.kts, workflow, .gitignore 유지. BENCHMARK_KEYSTORE_BASE64/PASSWORD로 기존 JKS 복원, alias laya-benchmark 검증. com.dev.laya.benchmark 유지. 기존 APK와 인증서 SHA-256 일치 및 삭제 없는 업데이트 검증. 새 키 생성 금지. |
| P20 | 빌드/배포 자동화 | laya-wireguard-build.yml에서 pinned native source, NDK, assembleDevBenchmark, R8, ABI 2종+universal, native payload 검사, SHA256SUMS, 라이선스 및 릴리스/아티팩트 경로 유지. 32비트 ARM 제외. upgrade workflow는 새 버전에 맞게 별도 검토. |
| P21 | 버전 자동화 | Gradle 실제 버전을 APK/태그/릴리스/아티팩트 이름에 반영하고 실행 번호/시도 횟수 유지. 하드코딩된 이전 버전 제거. |
| P22 | Android 자동 재생 대기열 | Autoplay.kt의 autoplayRoom과 PlaybackService.kt의 autoplayRoomFor를 유지한다. 현재 곡과 기록을 제외한 다음 곡이 전부 자동 재생이거나 비어 있으면 25곡, 재생 목록이나 수동 추가 곡이 남아 있으면 10곡을 목표로 한다. 공유 파티는 10곡 유지. 요청 전과 응답 후 다시 계산하고 추천 부족 시 단독 재생에서 최대 두 번 더 보충한다. AutoplayFallbackTest 및 실기기에서 단독 재생, 목록 재생, 마지막 곡 전환, 중복 제거를 확인한다. |
| P23 | 홈 추천곡 가수명 | InnertubeParser.parseTwoRowItem에서 재생 가능한 곡은 artistNamesFromRuns로 연결된 아티스트를 우선 사용한다. 링크가 없으면 artistFromSubtitle에서 한국어·영어 유형, 조회수, 재생 시간을 제외한다. HomeScreen에서 곡은 가수명만 표시하고 앨범·재생목록 부제를 보존한다. MainActivity의 shelfSong과 TrackMatcher 검색어까지 같은 가수명을 유지한다. ShelfArtistTest로 검증한다. |
| P24 | 수동 빌드와 태그의 커밋 일치 | 게시 전에 체크아웃한 HEAD와 원격 태그가 모두 빌드 SHA와 일치하는지 확인한다. 불일치 시 게시를 중단한다. |
| P25 | 같은 날 게시한 릴리스 정렬 | Gradle 버전과 6자리로 맞춘 실행 번호·시도 번호로 태그를 생성한다. 자릿수가 바뀌어도 최신 빌드가 위에 표시되는지 확인한다. |
| P26 | Android 재생 장애 진단 | 재생·캐시·서명 설정을 유지하고 곡별 DIAG 기록만 추가한다. 아래 재적용 및 기기 검증 절차를 따른다. |
| P27 | Qobuz·Tidal 세션 갱신 | 서버 만료 시각 연장 확인, 연결 조건부 WorkManager 작업과 기존 알람, 일시 장애 시 재시도 유지. |
| P28 | 소스 인증 관리 | 활성 소스별 만료·최근 갱신 기록과 개별/전체 갱신, 순차 사용자 인증 제공. |
| P29 | 인증 장애 분리 및 통합 알림 | 사용자 인증 필요 상태를 저장하고 스위치 유지. 통합 알림에서 기존 인증 화면으로 이동. |
| P30 | Qobuz·Tidal 중복 요청 방지 | 공급자별·곡별 진행 중 요청을 공유하고 재검색 시 최종 링크를 짧게 재사용한다. 일회용 티켓은 저장하지 않는다. |
| P31 | 인증 상태 분리 | 실제 만료, 세션 무효(401), 추가 인증(428), 통신 및 서버 장애를 구분한다. |
| P32 | 인증 진단 | AUTH에 세션 경과·잔여 시간, 티켓 요청 통계와 네트워크 전환 세대를 기록한다. |

### P30 보완, P39 및 P53~P59 재적용 · 2026-12-30

| 번호 | 동작 | 적용 위치와 보존 조건 |
|---|---|---|
| P30 보완 | 완료한 링크를 35초 동안 공유 | SharedCalls.getTimed의 완료 기준은 BrokerStreams만 사용한다. 세션 변경 및 URL 만료 여유 검사를 유지한다. |
| P39 | 직접 탐색 중 매칭된 무손실 후보 보존 | SourceResolver.directStream에서 12초 시점에 즉시 쓸 수 있는 결과가 없으면 이미 길이 검증 중인 무손실 후보에만 최대 2초를 더 준다. 호출자의 제한, 취소, 순위, 길이 검사를 유지한다. |
| P53 | 인증 요청 통합 | SessionControls.VerificationQueue에서 소스 설정, 플레이어, 알림 요청을 공급자별로 합쳐 한 번에 한 창만 표시한다. |
| P54 | 인증 후 현재 곡 복구 | MainActivity에서 재생 중인 동일 YouTube 곡에 한해 upgradeQuality를 호출한다. 원본 고정, 로컬 곡, 음질 제한, 이미 업그레이드 중인 곡은 제외한다. |
| P55 | 인증 바로가기 | 미니 및 전체 플레이어, LosslessReminderAlarms 알림에 버튼을 추가한다. 기존 LosslessVerifyDialog와 WireGuard 경로를 사용한다. |
| P56 | 결과 대기 및 취소 | 인증 대기는 최대 180초이며 재생은 중단하지 않는다. 취소·시간 초과 시 복구하지 않고 신규 등록은 스위치를 원복한다. |
| P57 | 중복 복구 방지 | 대기열 맨 앞의 동일 요청만 한 번 완료한다. 오래된 콜백은 무시하고 실패 시 인증 창을 자동 반복하지 않는다. |
| P58 | 공급자별 429 대기 | ZarzSession의 서명된 요청에서 Retry-After 초 또는 GMT 날짜를 반영한다. LosslessSource는 다음 검색 전에 대기를 확인한다. 공개 검색에서 상태 코드만 전달되면 기본값을 적용한다. 누락·오류 시 60초 대기한다. 인증은 보존하고 다른 공급자와 YouTube는 계속 사용한다. |
| P59 | 오류와 음원 없음 구분 | LosslessSource와 SourceResolver에서 미인증·검색 오류를 무매칭과 구별한다. SessionControls에서 인증 사유, 제한 시각, 서버·검색 오류와 무매칭 내역을 표시한다. |

서버의 추가 인증 요구와 일회용 티켓 정책을 유지한다. 앱의 누적 티켓 수는 진단용이며 서버의 잔여 할당량으로 해석하지 않는다.

### P30~P32 재적용 및 검증

1. 공유 모듈의 `BrokerStreams.kt`, `LosslessProviders.kt`, `ZarzSession.kt`에서 동일 세션의 같은 곡 조회를 공유한다. 완료 링크 보관은 응답 완료 후 최대 35초다. 세션 변경, 재생 주소 거절(`StreamResolver.kt`), 길이 검사 거절(`SourceResolver.kt`) 시 재사용을 막는다. 인증 세션과 티켓의 서버 정책을 유지한다.
2. `SourcesScreen.kt`, `SessionControls.kt`, 기본·한국어 `lossless_sessions.xml`에서 인증 사유를 구분한다. 428로 재인증이 확정되면 기존 사용자 확인 절차를 따른다. `ZarzRegrantTest`로 동시 요청, 재사용 만료, 428 복원을 검사한다.
3. `LayaApplication.kt`의 네트워크 변경 카운터와 WireGuard 상태, `LosslessSource.kt`의 주소 생략을 유지한다. 티켓 수와 마지막 성공은 앱 프로세스 기준이다. 발급 시각이 없는 기존 세션의 경과 시간은 null이다. AUTH 로그에 IP·URL·티켓·비밀값을 남기지 않는다.
4. 실기기에서 동일 곡 사전 탐색과 재검색 시 AUTH CACHE HIT 또는 ALREADY RUNNING, 티켓 요청 횟수, 시간 제한과 길이 거절 사유를 비교한다.

### P27~P29 재적용 및 검증

1. 공유 모듈의 `ZarzSession.kt`에서 서버 만료 시각이 실제로 늘었을 때만 연장 성공으로 처리한다. 갱신된 자격 정보는 보존하고 통신 장애와 사용자 확인 요구를 구분한다. `ZarzRegrantTest.kt`의 로컬 서버 테스트를 유지한다.
2. 공통 Android 코드를 빌드하는 `app/build.gradle.kts`와 `tv/build.gradle.kts` 양쪽의 WorkManager 의존성과 `LayaApplication.kt`, `LosslessReminderAlarms.kt`의 초기화를 함께 이식한다. 앱 실행 중 5분 확인, 만료 60분·30분 전 알람, 연결 시 15분 주기 보완 작업을 사용한다. 알람 작업은 최대 2회 추가 재시도한다. Android가 실행을 지연할 수 있다. WireGuard 차단 중 직접 연결하지 않는다.
3. `SourcesScreen.kt`의 인증 관리와 `MainActivity.kt`의 알림 처리를 `SessionControls.kt`, 기본·한국어 `lossless_sessions.xml`과 함께 유지한다. 인증이 필요한 소스는 스위치를 유지하되 재인증 전에는 음원 요청을 허용하지 않는다. 사용자가 직접 끄면 세션과 재인증 표시를 지운다.
4. 소스 화면에서 활성 소스 한 개와 두 개를 각각 시험한다. 만료 전후 비행기 모드, 재연결, 재부팅, 알림 권한 거부, 알림 탭, 인증 취소와 재시도, 두 소스 순차 확인을 검증한다. 최근 5개 인증 이벤트는 메모리에만 보관한다. AUTH 기록에 비밀값을 넣지 않는다. 서버에서 요구하는 사용자 확인 절차를 유지한다.

### P26 무음과 재생 위치 보정 진단

- Android `app/src/main/java/com/music/laya/playback/` 아래 `PlaybackDiagnostics.kt`와 `PlaybackService.kt`의 1초 관측, 로컬 재생용 데이터 소스 관찰, Media3 underrun·sink 오류·위치 변경 이벤트를 함께 유지한다. `PlayerConnection.kt`에서 화면에 전달한 위치를 기록한다. `audio/PrecisionAudioSink.kt`에서 DSP 전후 신호를 표본 검사하고 일반 PCM16 경로에서는 소비된 구간만 읽는다. 출력·볼륨·버퍼·재시도 동작은 변경하지 않는다.
- 공유 모듈 `TrackLog.kt`에서 기존 곡별 로그를 내보내면 끝에 `DIAG recent`가 붙는다. 최근 4곡 각각 최대 10개 표본을 메모리에 유지한다. 이상 징후가 있으면 직전 표본을 포함한 요약을 기존 로그에 남긴다. 새 진단에는 URL·헤더·토큰·원본 오디오를 저장하지 않는다.
- `t`는 기기 부팅 후 경과 시간, `pos/ui/age`는 플레이어 위치·화면 추정치·화면 표본 나이, `buf`는 전체 버퍼 잔량이다(단위 ms). 화면이 백그라운드이면 ui가 비어 있을 수 있다. `openMs/readMs`는 진행 중인 열기·읽기 시간이다. `activeBytes`는 같은 곡의 사전 로딩을 포함한 활성 소스의 누적 바이트 합으로, 연결 종료 시 감소할 수 있다. 소스가 없으면 캐시 재생 중일 수도 있다.
- `sinkUs`는 오디오 싱크 위치(µs), `frames`는 표본 간 처리 프레임 수, `peak`는 마지막 블록의 처리 전/후 진폭 표본, `vol/gain`은 플레이어 음량과 앱 배율이다. DSP 우회 PCM16에서는 같은 값을 두 번 표시한다. 전용 DAC 등 관찰하지 못한 경로의 값은 실제 스피커 출력이나 무음의 증거로 사용하지 않는다.
- `quiet-input`, `quiet-after-dsp`, `no-observed-pcm`은 3회 연속 조용하거나 프레임이 관측되지 않았다는 단서다. 곡 자체의 정적, 탐색, 크로스페이드도 확인한다. `position-back/ui-back`은 250ms 초과 역행이며 `discontinuity`와 대조한다. `read-wait`는 3초 이상 읽기 대기다. 서버 장애로 단정하지 않는다.
- `./gradlew :app:testDevDebugUnitTest --tests '*PlaybackDiagnosticsTest'` 실행 후 동일 곡을 정상·문제 소스에서 재생한다. 무음 직후 곡별 로그를 복사하고 상태·버퍼·신호를 비교한다. 탐색, 일시정지, 곡 변경, 화면 꺼짐에서도 재생 동작과 곡별 기록 분리를 확인한다.

### P24·P25 재적용 및 검증

[수동 빌드 워크플로](../.github/workflows/laya-wireguard-build.yml)의 `Publish GitHub pre-release` 단계에 적용한다. `publish_prerelease=false`인 아티팩트 전용 실행에서는 태그를 만들지 않는다.

1. **P24** — [9cc71101](https://github.com/Plant734/Laya-WireGuard/commit/9cc7110141fda9924cee9d63b4839eba50a88f52)의 `contents: write` 권한과 체크아웃 인증을 유지한다. `set -euo pipefail`을 적용하고 `git rev-parse HEAD`가 `$GITHUB_SHA`와 일치하는지 검사한다.
2. **P25** — [66999582](https://github.com/Plant734/Laya-WireGuard/commit/6699958248d5faa52fd695646163a6a876c73b13)의 다음 명령으로 태그를 만든다. 릴리스 제목에는 기존처럼 실행 번호와 시도 번호를 그대로 표시한다.

   ```bash
   printf -v tag 'v%s-wireguard-test.build%06d.try%06d' "$APP_VERSION_NAME" "$GITHUB_RUN_NUMBER" "$GITHUB_RUN_ATTEMPT"
   ```

3. `ref="refs/tags/$tag"`를 설정하고 `git push origin "$GITHUB_SHA:$ref"`로 태그를 먼저 등록한다. `git ls-remote --exit-code origin "$ref"`의 첫 열이 빌드 SHA와 일치할 때만 `gh release create "$tag" distribution/* --verify-tag --target "$GITHUB_SHA" --prerelease`로 게시한다. 기존 제목과 설명 옵션도 유지한다. 이미 다른 커밋을 가리키는 태그는 강제로 덮어쓰지 않는다. `--target`만으로는 기존 태그가 이동하지 않는다.
4. **회귀 검증** — 같은 버전에서 실행 번호 9→10, 99→100과 재시도 9→10의 태그 순서를 검사한다. 게시 후 Actions 실행 SHA와 원격 태그 SHA를 대조하고 Releases에서 최신 빌드가 위에 있는지 확인한다. 태그를 변경하면 릴리스와 APK 직접 링크도 갱신한다.

[빌드 #10](https://github.com/Plant734/Laya-WireGuard/actions/runs/52465997568)은 태그를 올바른 커밋 `245bda33`으로 옮긴 뒤에도 #9 아래에 표시됐다. [#10 릴리스](https://github.com/Plant734/Laya-WireGuard/releases/tag/v1.10.1-wireguard-test.build000010.try000001)에 새 형식의 태그를 연결한 뒤 #9 위에 표시되는 것을 확인했다. 당시 일회성 교정 작업은 재적용 대상에서 제외한다.

## 업데이트 절차

1. 작업 트리가 깨끗한지 확인하고 기존 main SHA, 릴리스 태그, APK 인증서 지문 및 기존 upstream SHA를 기록한다. 기존 릴리스와 서명 키는 보존한다.
2. upstream remote를 확인한다. 없으면 `git remote add upstream https://github.com/impin2rex/Laya.git`. `git fetch upstream --tags` 후 새 태그와 커밋을 확인한다.
3. `git switch main`, `git pull --ff-only`, `git switch -c upgrade/laya-NEW_VERSION`. 기존 기준과 커스텀 기준의 차이를 `git diff OLD_UPSTREAM OLD_CUSTOM` 및 `git log OLD_UPSTREAM..OLD_CUSTOM`로 확보한다.
4. `git merge --no-commit --no-ff NEW_UPSTREAM_TAG`. 충돌 시 새 upstream 구현을 이해한 후 P01~P32, P39, P53~P59의 동작을 재적용한다. ours/theirs 일괄 선택, 전체 파일 덮어쓰기, 기존 커밋 전체 무조건 cherry-pick 금지. 기존 커밋은 참고용이며 이미 병합된 변경은 중복 적용하지 않는다.
5. `git diff --check`, `git status`, 새 upstream 대비 diff 및 아래 파일 목록을 검토한다. 파일 이동/삭제 시 대체 구현을 기록한다. 새 문자열과 의존성/API 변경을 검토한다.
6. `./gradlew :app:testDevDebugUnitTest` 및 저장소의 일반 Check/TV CI를 실행한다. 새 버전에서 task 이름이 바뀌면 대응 task 사용. WireGuard 수동 workflow로 실제 서명된 DevBenchmark 빌드를 수행한다. PR CI 성공만으로 서명/네이티브 동작을 보장하지 않는다.
7. APK마다 aapt/apkanalyzer로 package/version 확인, unzip -l로 ABI별 libmorphewireguard.so 확인, apksigner verify --print-certs로 이전 APK와 인증서 비교, SHA256SUMS 검증.
8. 실기기에서 아래 체크리스트를 완료하고 PR에 증거(로그/스크린샷/빌드 링크, 비밀값 제외)를 남긴다. 실패 시 수정 후 재검증. 미검증 항목을 성공으로 표시하지 않는다.
9. PR 리뷰 후 main 병합 및 동일한 커밋에서 배포용 빌드. 토큰 포함 APK는 공개 배포하지 않는다. 기존 버전으로 복구할 수 있도록 릴리스와 데이터를 보존한다.
10. 이 문서의 기준 SHA/버전, 파일 목록, 패치 ID 및 검증 결과를 갱신한다. 신규 패치마다 ID, 커밋, 파일, 적용법, 테스트를 추가한다.

## 매 업데이트 필수 체크리스트 (PR에 복사)

- [ ] P01 적용 및 해당 합격 기준 확인
- [ ] P02 적용 및 해당 합격 기준 확인
- [ ] P03 적용 및 해당 합격 기준 확인
- [ ] P04 적용 및 해당 합격 기준 확인
- [ ] P05 적용 및 해당 합격 기준 확인
- [ ] P06 적용 및 해당 합격 기준 확인
- [ ] P07 적용 및 해당 합격 기준 확인
- [ ] P08 적용 및 해당 합격 기준 확인
- [ ] P09 적용 및 해당 합격 기준 확인
- [ ] P10 적용 및 해당 합격 기준 확인
- [ ] P11 적용 및 해당 합격 기준 확인
- [ ] P12 적용 및 해당 합격 기준 확인
- [ ] P13 적용 및 해당 합격 기준 확인
- [ ] P14 적용 및 해당 합격 기준 확인
- [ ] P15 적용 및 해당 합격 기준 확인
- [ ] P16 적용 및 해당 합격 기준 확인
- [ ] P17 적용 및 해당 합격 기준 확인
- [ ] P18 적용 및 해당 합격 기준 확인
- [ ] P19 적용 및 해당 합격 기준 확인
- [ ] P20 적용 및 해당 합격 기준 확인
- [ ] P21 적용 및 해당 합격 기준 확인
- [ ] P22 단독 재생 25곡, 목록 아래 10곡 및 다음 곡 보충 확인
- [ ] P23 다시 듣기·잊고 있던 좋은 음악에서 가수명만 표시되는지, 플레이어와 검색형 애드온의 가수명이 일치하는지 확인
- [ ] P24 빌드 SHA와 원격 태그 SHA 일치, 충돌 시 게시 중단 확인
- [ ] P25 실행·시도 번호 6자리 형식 및 같은 날 게시한 릴리스의 최신순 표시 확인
- [ ] P26 정상·무음 곡별 DIAG 비교, 위치·버퍼·신호 관측 및 재생 동작 유지 확인
- [ ] P27 실제 만료 연장·오프라인 복구·재부팅 후 작업 확인
- [ ] P28 남은 시간·개별/전체 갱신·최근 기록 확인
- [ ] P29 통합 알림·사용자 재인증·소스 스위치 보존 확인
- [ ] P30 동일 곡 중복 요청·세션 변경·만료·재생 거절 시 캐시 확인
- [ ] P31 만료와 401/428 구분, 일시 장애 시 인증 보존 확인
- [ ] P32 AUTH 통계·네트워크 전환·민감 정보 제외 확인
- [ ] P30·P39 ZarzRegrantTest와 실기기 로그에서 느린 링크의 재사용 및 길이 거절, 탐색 취소 확인
- [ ] P53~P57 428 후 알림과 플레이어 버튼 중복 탭, 인증 성공·취소·180초 대기, 곡 변경, 원본 고정, WireGuard 차단 및 두 공급자 순차 인증 확인
- [ ] P58·P59 429 대기 중 반복 호출 억제, 다른 공급자 독립성, 5xx·검색 실패·무매칭 구분 확인
- [ ] 기존 APK 위에 설치, 설정/계정/소스 순서/기록 유지 확인
- [ ] Wi-Fi/모바일 전환, WireGuard egress/DNS 및 실패 시 직접 연결 방지
- [ ] YouTube, HiRes-Nightly FLAC, Tidal/Qobuz, 다운로드, Spotify/Discord 로그인
- [ ] 로컬 음악/플레이리스트/가사/DAC 및 새 upstream 기능 회귀 확인
- [ ] 일반/Glass UI, 한국어, 업데이트 알림, Preview/Listen Together 숨김 확인
- [ ] Android/TV/공용 모듈 CI 및 실제 APK 검사
- [ ] 비밀값 노출 없음, 릴리스 접근 제한 확인

## 보안 및 알려진 한계

NIGHTLY_TOKEN은 BuildConfig에 포함되어 APK에서 추출 가능하다. draft/private 배포를 사용하고 공개된 적이 있다면 토큰을 교체한다. Secret 값이나 JKS를 문서/로그/커밋에 넣지 않는다. Benchmark 키와 production 키는 별개이며 production 서명 오류가 해결됐다고 가정하지 않는다. 기존 임시 서명에서 고정 서명으로 최초 이전 시만 데이터 내보내기/삭제/설치/가져오기 필요(로그인 및 캐시는 별도). 이 문서는 검수 기준이지 자동 강제 CI는 아니다.

## 근거 및 관련 문서

- [원본 대비 기준 diff](https://github.com/Plant734/Laya-WireGuard/compare/e3ce57296ad989bea6c058df9f892cf767e2e4f9...7dcc607ba8a7e4d46177ecc9d47c354396c268aa)
- [릴리스 #8](https://github.com/Plant734/Laya-WireGuard/releases/tag/laya-1.10.1-wireguard-8-1)
- [PR #1](https://github.com/Plant734/Laya-WireGuard/pull/1)
- [PR #2](https://github.com/Plant734/Laya-WireGuard/pull/2)
- [PR #3](https://github.com/Plant734/Laya-WireGuard/pull/3)
- [PR #4](https://github.com/Plant734/Laya-WireGuard/pull/4)
- [PR #5](https://github.com/Plant734/Laya-WireGuard/pull/5)
- [네트워크 통합](WIREGUARD_NETWORK_INTEGRATION.md)
- [서명 관리](BENCHMARK_SIGNING.md)
- [기존 패치 README](../WIREGUARD_PATCH_README.md)

## 기준 변경 파일 전체 (55개)

- `.github/scripts/resolve-laya-1.10.1-merge.py`
- `.github/workflows/laya-wireguard-build.yml`
- `.github/workflows/upgrade-laya-1.10.1.yml`
- `.gitignore`
- `WIREGUARD_BUILD_NOT_RUN.txt`
- `WIREGUARD_PATCH_README.md`
- `WIREGUARD_PATCH_STATUS.json`
- `app/build.gradle.kts`
- `app/proguard-rules.pro`
- `app/src/main/AndroidManifest.xml`
- `app/src/main/java/app/morphe/extension/shared/wireguard/NativeTunnel.java`
- `app/src/main/java/com/music/laya/LayaApplication.kt`
- `app/src/main/java/com/music/laya/MainActivity.kt`
- `app/src/main/java/com/music/laya/auth/DiscordLoginScreen.kt`
- `app/src/main/java/com/music/laya/auth/LosslessVerifyDialog.kt`
- `app/src/main/java/com/music/laya/auth/SpotifyLoginScreen.kt`
- `app/src/main/java/com/music/laya/auth/YtMusicLoginScreen.kt`
- `app/src/main/java/com/music/laya/data/canvas/AndroidSpotifyHarvest.kt`
- `app/src/main/java/com/music/laya/data/sources/module/QuickJsExecutor.kt`
- `app/src/main/java/com/music/laya/proxy/AppProxyRelaunchActivity.kt`
- `app/src/main/java/com/music/laya/proxy/AppProxySettingsActivity.kt`
- `app/src/main/java/com/music/laya/proxy/AppProxyStore.kt`
- `app/src/main/java/com/music/laya/proxy/AppProxyWebView.kt`
- `app/src/main/java/com/music/laya/proxy/AppWireGuard.kt`
- `app/src/main/java/com/music/laya/proxy/WireGuardProfileStore.kt`
- `app/src/main/java/com/music/laya/ui/AndroidSettingsHost.kt`
- `app/src/main/java/com/music/laya/ui/components/AppLanguageDialog.kt`
- `app/src/main/java/com/music/laya/ui/components/MiniPlayer.kt`
- `app/src/main/java/com/music/laya/ui/screens/SourcesScreen.kt`
- `app/src/main/res/values-ko/strings.xml`
- `app/src/main/res/values/strings.xml`
- `app/src/main/res/xml/locales_config.xml`
- `app/src/test/java/com/music/laya/LocalizationTest.kt`
- `app/src/test/java/com/music/laya/SourcesTest.kt`
- `docs/BENCHMARK_SIGNING.md`
- `docs/WIREGUARD_NETWORK_INTEGRATION.md`
- `licenses/WIREGUARD_THIRD_PARTY.md`
- `shared/build.gradle.kts`
- `shared/src/commonMain/kotlin/com/music/laya/data/settings/AppSettings.kt`
- `shared/src/commonMain/kotlin/com/music/laya/data/sources/SourceKind.kt`
- `shared/src/commonMain/kotlin/com/music/laya/data/sources/SourceRegistry.kt`
- `shared/src/commonMain/kotlin/com/my/kizzy/rpc/KizzyRPC.kt`
- `shared/src/jvmSharedMain/kotlin/com/music/laya/data/AppProxyRoute.kt`
- `shared/src/jvmSharedMain/kotlin/com/music/laya/data/Http.kt`
- `shared/src/jvmSharedMain/kotlin/com/my/kizzy/gateway/GatewayPlatform.jvm.kt`
- `sharedUi/src/commonMain/composeResources/values-ko/strings.xml`
- `sharedUi/src/commonMain/composeResources/values/strings.xml`
- `sharedUi/src/commonMain/kotlin/com/music/laya/ui/components/BarParts.kt`
- `sharedUi/src/commonMain/kotlin/com/music/laya/ui/components/GlassNavBar.kt`
- `sharedUi/src/commonMain/kotlin/com/music/laya/ui/player/NowPlayingScreen.kt`
- `sharedUi/src/commonMain/kotlin/com/music/laya/ui/player/PlayerControls.kt`
- `sharedUi/src/commonMain/kotlin/com/music/laya/ui/screens/SettingsHost.kt`
- `sharedUi/src/commonMain/kotlin/com/music/laya/ui/screens/SettingsSheet.kt`
- `sharedUi/src/iosMain/kotlin/com/music/laya/ios/LayaIosApp.kt`
- `tv/build.gradle.kts`

## 기준 커밋 전체 (77개, 병합/문서/임시 probe 포함)

- [a230ac87](https://github.com/Plant734/Laya-WireGuard/commit/a230ac87afbaf0dfa5b8146f21d0d7a62c64bdae) — Add Laya 1.9.9 WireGuard patch
- [ead3ac32](https://github.com/Plant734/Laya-WireGuard/commit/ead3ac321af520eaba987c0588fe47d600cbda05) — Publish WireGuard APKs through GitHub Releases
- [804794a7](https://github.com/Plant734/Laya-WireGuard/commit/804794a755e86c238174056dd123e75ea3ff64ff) — Pass HiRes Nightly build secrets to Android configuration
- [004d4449](https://github.com/Plant734/Laya-WireGuard/commit/004d44496e7f4e51911d144460b57dd61ab1c24d) — fix: update InnerTubeX cipher backend for YouTube playback
- [bd9f4247](https://github.com/Plant734/Laya-WireGuard/commit/bd9f42476712725a311d07d3ffffd8643d2c01f6) — fix: align shared playback dependencies with InnerTubeX
- [56ec9dd0](https://github.com/Plant734/Laya-WireGuard/commit/56ec9dd07601adeace966c3e7643c527ee22bf3a) — fix: align TV playback dependencies with InnerTubeX
- [8fb6ad36](https://github.com/Plant734/Laya-WireGuard/commit/8fb6ad36124fb0282df6d7bcad73f958a83daa66) — feat: include built-in lossless sources in reorderable priority
- [543b936b](https://github.com/Plant734/Laya-WireGuard/commit/543b936be0d5435376fb6227d6a7a13a02d034d1) — feat: show lossless providers in draggable source priority list
- [252f7d31](https://github.com/Plant734/Laya-WireGuard/commit/252f7d31973fb8994424d2c37b16dab926d48340) — feat: add Korean to app language selector
- [9adc2add](https://github.com/Plant734/Laya-WireGuard/commit/9adc2addc3b08578f22514144b2a88e8952ff350) — feat: add Korean display label for app language
- [5a8fa392](https://github.com/Plant734/Laya-WireGuard/commit/5a8fa392c0e2e94ed2940ecb6fe65819a4cde6a5) — feat: register Korean Android app locale
- [90d4af3b](https://github.com/Plant734/Laya-WireGuard/commit/90d4af3bf92eae97e6b3cbc30ede3f0da375fb33) — test: verify Korean locale is offered
- [097fa9a6](https://github.com/Plant734/Laya-WireGuard/commit/097fa9a6dbf4063d455f34642fad9bece6b20ae6) — test: verify built-in sources can be prioritized
- [600e64d4](https://github.com/Plant734/Laya-WireGuard/commit/600e64d40398d24849080b1d489d4b5524feb88b) — feat: add Korean Android string resources
- [41f3cfd4](https://github.com/Plant734/Laya-WireGuard/commit/41f3cfd42c7bf39231604e986a8d720be35886f4) — feat: add Korean shared Compose UI resources
- [db25c9b3](https://github.com/Plant734/Laya-WireGuard/commit/db25c9b35f34221f57e77a1881790bda34adc2a3) — fix: preserve listener count placeholder in Korean strings
- [244bbbd2](https://github.com/Plant734/Laya-WireGuard/commit/244bbbd24408778855161b30e699588e2d43b137) — docs: clarify HiRes-Nightly priority seeding
- [df377c22](https://github.com/Plant734/Laya-WireGuard/commit/df377c2261efba7af9d578a848c8de8880f68db1) — test: assert the requested built-in source order
- [b2b61980](https://github.com/Plant734/Laya-WireGuard/commit/b2b6198034e52ceee8a23cbb3a43cb908b4dbf1f) — docs: describe user-controlled source priority
- [36aeff20](https://github.com/Plant734/Laya-WireGuard/commit/36aeff20adb3756127d3eff4dd8e3ec5ec56a797) — refactor: remove obsolete lossless grouping
- [cb53fd7a](https://github.com/Plant734/Laya-WireGuard/commit/cb53fd7aa27826ed6e8f94057ef14ba39242b89a) — test: preserve a saved built-in source priority
- [8a96fa8d](https://github.com/Plant734/Laya-WireGuard/commit/8a96fa8dd566201a4890a1e008aab24b7b700d8e) — docs: clarify fixed and user-controlled source ordering
- [47f5662f](https://github.com/Plant734/Laya-WireGuard/commit/47f5662fa87fbc88ee751d5c7a65596e86d3840e) — fix: return migrated source priority list
- [b47a75fd](https://github.com/Plant734/Laya-WireGuard/commit/b47a75fd55084f66377cf2e81c2b6c56a523d172) — Merge pull request #1 from Plant734/feature/korean-language-source-priority
- [f5ef0c1b](https://github.com/Plant734/Laya-WireGuard/commit/f5ef0c1b5102a4f723bf3d19d5299b4e84807046) — fix: remove duplicate Korean switch-account resource
- [dd331b50](https://github.com/Plant734/Laya-WireGuard/commit/dd331b50504ea6e49b5ee3df785351664b01b43a) — fix(android): escape quotes in Korean string resources
- [16104db7](https://github.com/Plant734/Laya-WireGuard/commit/16104db7b5e758d8ff4096f0fb6e201a5a2f1f28) — feat(android): refine update and navigation controls
- [250959ad](https://github.com/Plant734/Laya-WireGuard/commit/250959ade9498f02b07b3472d8abd263479ded5b) — feat(android): refine update and navigation controls
- [d7ff00cd](https://github.com/Plant734/Laya-WireGuard/commit/d7ff00cddb71b01ff9b23a0c34198d51933e52c5) — feat(android): refine update and navigation controls
- [6baf39ce](https://github.com/Plant734/Laya-WireGuard/commit/6baf39ceae6802fd852a68bee85e815ef88485cd) — feat(android): refine update and navigation controls
- [b550261f](https://github.com/Plant734/Laya-WireGuard/commit/b550261fb27233f9bc906a2747fb1a8d1c284982) — feat(android): refine update and navigation controls
- [a9003006](https://github.com/Plant734/Laya-WireGuard/commit/a900300633e7bed212d61babd5317a01d1e6e87d) — feat(android): refine update and navigation controls
- [7cfc80fe](https://github.com/Plant734/Laya-WireGuard/commit/7cfc80fe9078857bb7bb029aa92d1d0c77bd2ac5) — feat(android): refine update and navigation controls
- [b925ced6](https://github.com/Plant734/Laya-WireGuard/commit/b925ced6da29bee4979b55a0472fa64b803cbd13) — feat(android): refine update and navigation controls
- [64ea5f97](https://github.com/Plant734/Laya-WireGuard/commit/64ea5f97e0edb3ec98d62056ea1febafc58b6bd1) — fix(player): size output capsule after removing party control
- [1796817b](https://github.com/Plant734/Laya-WireGuard/commit/1796817b335c9e1eca58fe87880a0ebd3996df77) — fix(settings): remove leftover party-row scope
- [5488c731](https://github.com/Plant734/Laya-WireGuard/commit/5488c73102a76795e1293f2984a8c2597a0b4ef2) — style(ios): tidy shared player arguments
- [a4d66ae9](https://github.com/Plant734/Laya-WireGuard/commit/a4d66ae9d8fa6efd51f90cc446fabfc5792bba9b) — fix(settings): retain party state for direct source streaming policy
- [82c70c87](https://github.com/Plant734/Laya-WireGuard/commit/82c70c8770d18a65198c8ed10a48b247bec40cef) — fix(android): keep preview resource import for preview screen
- [ed367f7c](https://github.com/Plant734/Laya-WireGuard/commit/ed367f7c881cd2a9ce82a9732422a78a2691885b) — Merge pull request #2 from Plant734/feature/android-ui-cleanup
- [4eb8bfc9](https://github.com/Plant734/Laya-WireGuard/commit/4eb8bfc9d9eb652af660bb22a1d67f71a0f25c3d) — ci: add isolated Laya 1.10.1 upgrade workflow
- [7b194a7e](https://github.com/Plant734/Laya-WireGuard/commit/7b194a7e0ed768eec72f4e5515b1a9cac82a7f0c) — ci: add semantic resolutions for Laya 1.10.1 port
- [ae3fe39a](https://github.com/Plant734/Laya-WireGuard/commit/ae3fe39a02feb4f6bd8accceea24cc137f713c26) — ci: resolve semantic Laya 1.10.1 merge conflicts
- [12b4675d](https://github.com/Plant734/Laya-WireGuard/commit/12b4675d7fa6245c1aa80f192121d34eaaa6b370) — Merge upstream Laya v1.10.1 [skip ci]
- [53b6877d](https://github.com/Plant734/Laya-WireGuard/commit/53b6877dfc4a4841d5463e5c7a18b3f2c5ace4b8) — fix: keep Listen Together settings entry removed in 1.10.1
- [48433166](https://github.com/Plant734/Laya-WireGuard/commit/48433166fa26222c8893d253bd62e3e8101f1f12) — i18n: add Korean strings for Laya 1.10.1
- [702b6233](https://github.com/Plant734/Laya-WireGuard/commit/702b6233bfef34e411b3a86ebc9f1a551898a82f) — i18n: translate shared Laya 1.10.1 UI strings to Korean
- [6cf3f1f0](https://github.com/Plant734/Laya-WireGuard/commit/6cf3f1f0a6e40d08ed3fad94e15ad93ebbed6fa2) — ci: rebuild latest upgrade branch after upstream merge
- [34c56407](https://github.com/Plant734/Laya-WireGuard/commit/34c56407f2258116641c734981b1a024ba72ed6d) — ci: publish 1.10.1 test APKs via GitHub pre-release
- [8e9d138e](https://github.com/Plant734/Laya-WireGuard/commit/8e9d138e5497804d3f785eef890c2973b0fb7203) — ci: scope upgrade builds to source and build changes
- [5ac279c1](https://github.com/Plant734/Laya-WireGuard/commit/5ac279c194ebdbd2edf1e09d93877a1646ad47a3) — docs: update WireGuard build notes for Laya 1.10.1
- [52ca2bd1](https://github.com/Plant734/Laya-WireGuard/commit/52ca2bd1113b5a61f0320cfb9cc973389a2005c2) — docs: record Laya 1.10.1 upgrade baseline
- [f96ce6fc](https://github.com/Plant734/Laya-WireGuard/commit/f96ce6fc4217f46b32012516e1b02db8b9303730) — docs: update network integration map to Laya 1.10.1
- [19e6764c](https://github.com/Plant734/Laya-WireGuard/commit/19e6764c84bb494dd04e7bfecd10189882c663b5) — docs: record current Laya 1.10.1 validation status
- [eccaa72d](https://github.com/Plant734/Laya-WireGuard/commit/eccaa72d3d0b0dfec46362b63f9aa4df589f5d42) — docs: replace stale build note with upgrade validation status
- [ad691d9f](https://github.com/Plant734/Laya-WireGuard/commit/ad691d9f3d050eca234696099953f82123284a8e) — fix(ci): publish upgrade release from this repository and merged commit
- [40aee785](https://github.com/Plant734/Laya-WireGuard/commit/40aee785e4f3ddfab3151eaffb6169d956777b85) — fix(android): pass HiRes-Nightly settings into APK build
- [f0472b48](https://github.com/Plant734/Laya-WireGuard/commit/f0472b48ae19807d2bb67af32797a28f9cfcafa7) — ci: add minimal GitHub Actions runner allocation probe
- [d3204855](https://github.com/Plant734/Laya-WireGuard/commit/d3204855495345e1491a24df832801fad3b9060d) — chore(ci): remove temporary runner allocation probe
- [fb5e83e9](https://github.com/Plant734/Laya-WireGuard/commit/fb5e83e9933226bfb33f5aeff557767d36092b04) — security(ci): keep token-bearing test APKs in draft releases
- [18008578](https://github.com/Plant734/Laya-WireGuard/commit/18008578a6773ca20062adbc2d6f24270cca90cd) — Merge pull request #3 from Plant734/upgrade/laya-v1.10.1
- [88df41e4](https://github.com/Plant734/Laya-WireGuard/commit/88df41e4fabc29ec9b5ba6ff39fb814f44c15b6b) — docs: record completed v1.10.1 build and validation
- [b1018c07](https://github.com/Plant734/Laya-WireGuard/commit/b1018c07d1769596a9d3af8d999d435c77ff112c) — docs: replace stale build pending note with actual results
- [18cc2a92](https://github.com/Plant734/Laya-WireGuard/commit/18cc2a924e4d0cafaed05c44628cf4968c4cdf11) — docs: clarify draft-only handling of token-bearing test APKs
- [5654b86e](https://github.com/Plant734/Laya-WireGuard/commit/5654b86e49d6fa0a24946a6394a00db861b78851) — build(android): support stable benchmark signing key
- [951943ff](https://github.com/Plant734/Laya-WireGuard/commit/951943ff0ffeaad77178ff40e14ed14dcd05069c) — ci(android): reuse persistent benchmark keystore
- [fd9527de](https://github.com/Plant734/Laya-WireGuard/commit/fd9527deb4c41b0948314c75ca6a65905654bfb9) — ci(android): fix benchmark signing properties output
- [381d84cf](https://github.com/Plant734/Laya-WireGuard/commit/381d84cfa9064e3f40c48ab82775ba3941cc3a66) — chore: ignore benchmark signing files
- [54f0febf](https://github.com/Plant734/Laya-WireGuard/commit/54f0febf3d729f23876bd2507e549e6f8a6ffe4c) — docs(android): explain persistent benchmark signing setup
- [c1d42c94](https://github.com/Plant734/Laya-WireGuard/commit/c1d42c94a9c65ebcada126ceef03d3b98d510606) — Merge pull request #4 from Plant734/fix/stable-benchmark-apk-signing
- [9fb31d48](https://github.com/Plant734/Laya-WireGuard/commit/9fb31d48f76eab789545966b2ac65d89bbc8c8c5) — fix(actions): derive APK and release labels from app version
- [6197f8e7](https://github.com/Plant734/Laya-WireGuard/commit/6197f8e7a238e6505dc8e10ae085f032cef98584) — fix(actions): use version output in artifact name
- [ea4ffed5](https://github.com/Plant734/Laya-WireGuard/commit/ea4ffed5b778e6c88bde56f327992865715cac96) — feat(player): dismiss mini player with downward swipe
- [6bcc4e10](https://github.com/Plant734/Laya-WireGuard/commit/6bcc4e10fd97b49df395c3cd77ed1f0850d1dfc5) — feat(player): wire swipe-to-dismiss through glass player
- [1994b904](https://github.com/Plant734/Laya-WireGuard/commit/1994b904d15529b621f11bcb979d720ad642f80a) — feat(player): wire swipe-to-dismiss through mini player
- [4b8b9c70](https://github.com/Plant734/Laya-WireGuard/commit/4b8b9c703815749f6b46bec81a9bc12438908b95) — feat(player): stop playback on mini-player dismissal and remove home preview card
- [7dcc607b](https://github.com/Plant734/Laya-WireGuard/commit/7dcc607ba8a7e4d46177ecc9d47c354396c268aa) — Merge pull request #5 from Plant734/feature/mini-player-swipe-dismiss
