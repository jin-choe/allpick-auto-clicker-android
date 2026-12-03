# Allpick 오토 클릭커 Android (최대 5개 멀티 버튼 · AdMob 연동)

Android 7.0 ~ Android 15(API 24~35)에서 안정적으로 동작하는 **네이티브 Kotlin 멀티 타겟 오토 클릭커**입니다.

- 🌐 **공식 페이지 (PC·모바일 통합):** https://tools.allpick.org/auto-clicker/
- 🏠 **Allpick 포털:** https://allpick.org/

## 핵심 기능
1. **최대 5개 오토 버튼 (`① ② ③ ④ ⑤`):** 플로팅 컨트롤 바 `+` / `−` 또는 메인 화면에서 1~5개 자유 설정
2. **개별 타겟 세부 설정:** 각 타겟 원을 짧게 탭해 해당 버튼의 대기 시간(ms)과 터치 유지 시간(ms)을 개별 지정
3. **Android 14/15 무결점 설계:**
   - `TYPE_ACCESSIBILITY_OVERLAY` 사용으로 별도 오버레이/포그라운드 서비스 충돌 제거
   - 실행 즉시 `FLAG_NOT_TOUCHABLE` 전환으로 타겟 원이 클릭을 가로채는 버그 원천 차단
   - `getLocationOnScreen()` 기반 물리 좌표 계산으로 펀치홀/노치/상단바 밀림 해결
   - `GestureResultCallback` 순차 완료 대기 + 화면 잠금(`ACTION_SCREEN_OFF`) 자동 중지
4. **Google AdMob 수익화 내장 (정책 안전 설계):**
   - 메인 화면 하단 배너 광고 (`AdView`)
   - 오토 클릭 **1회 사용 후 완전히 중지된 시점**에만 전면 광고(`InterstitialAd`) 노출 (실행 중 오클릭 원천 차단 + 45초 쿨다운)

## 실제 본인 AdMob ID로 전환하는 방법 (코드 수정 없이 1분 완료)
기본 빌드에는 Google 공식 테스트 광고 ID가 들어 있어 바로 테스트할 수 있습니다.
실제 수익화를 시작할 때는 GitHub 저장소 **Settings → Secrets and variables → Actions**에 아래 시크릿을 등록한 뒤 새 태그(예: `v1.0.1`)를 푸시하거나 Actions를 재실행하세요:
- `ADMOB_APP_ID` (예: `ca-app-pub-XXXXXXXXXXXXXXXX~YYYYYYYYYY`)
- `ADMOB_BANNER_ID` (예: `ca-app-pub-XXXXXXXXXXXXXXXX/ZZZZZZZZZZ`)
- `ADMOB_INTERSTITIAL_ID` (예: `ca-app-pub-XXXXXXXXXXXXXXXX/WWWWWWWWWW`)
- *(Play 스토어 출시 시)* `RELEASE_KEYSTORE_BASE64`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`
