# Allpick 오토 클릭커 — Google Play Console 등록 & 심사 통과 가이드 (v1.1.0)

아래 문구와 항목을 그대로 복사해 **Google Play Console**에 입력하시면 됩니다.

---

## 1. 기본 스토어 등록정보 (Store Listing)

- **앱 이름 (최대 30자):**
  `Allpick 오토 클릭커 - 5버튼 자동 터치`
- **간단한 설명 (최대 80자):**
  `최대 5개 멀티 타겟(①~⑤) 자유 배치! 버튼별 연타·대기·유지 개별 설정 지원 초경량 자동 터치 도구`
- **자세한 설명 (복사 붙여넣기용):**
```text
Allpick 오토 클릭커는 반복적인 스마트폰 터치 작업, 앱·웹 UI 테스트(QA), 그리고 손가락·손목 피로를 줄이기 위한 접근성 보조 목적의 가볍고 직관적인 자동 터치 유틸리티입니다.

■ 주요 기능
• 최대 5개 멀티 오토 버튼 (① ② ③ ④ ⑤)
  화면의 원하는 위치에 색상으로 구분되는 최대 5개의 타겟 버튼을 손가락으로 드래그해 자유롭게 배치할 수 있습니다.
• 버튼별 세부 개별 설정
  각 버튼마다 ON/OFF, 연속 클릭 횟수(1~50회), 다음 대기 시간(ms), 터치 유지 시간(ms)을 메인 화면 또는 플로팅 버튼 탭으로 간편하게 따로 설정하고 자동 저장합니다.
• Android 14 / 15 최적화 & 터치 관통
  실행 즉시 타겟 버튼이 자동 터치 관통 모드로 전환되어 오클릭 없이 정확한 물리 좌표를 터치하며, 화면이 꺼지면 자동으로 안전 일시정지됩니다.
• 랜덤 오차 & 반복 횟수 제어
  클릭 간격 랜덤 오차(±ms), 위치 오차(±px), 무한 반복 또는 지정 횟수 반복을 자유롭게 조절할 수 있습니다.
• 즉시 테스트 존 내장
  다른 앱으로 이동하기 전 앱 내부 녹색 테스트 버튼 위에서 설정한 속도와 순서를 바로 검증할 수 있습니다.

■ 개인정보 및 접근성 서비스(AccessibilityService API) 안내
• 본 앱은 사용자가 직접 지정한 최대 5개 위치에 자동 클릭 제스처를 실행하고 플로팅 제어 바를 표시하기 위해서만 Android 공식 AccessibilityService API를 사용합니다.
• 화면의 텍스트, 비밀번호, 금융 정보 등 어떤 개인정보도 읽거나 수집·저장·외부 전송하지 않습니다.
• 전화, 문자, 연락처, 카메라, 저장소 등 불필요한 권한을 일절 요구하지 않습니다.

■ 안전한 이용 안내
• 본 앱은 반복 업무 보조, UI 테스트(QA), 접근성 보조 목적의 유틸리티입니다. 자동화 프로그램 사용을 금지하는 온라인 게임·티켓팅·이벤트 등에서는 서비스 약관을 준수해 주세요.

• 공식 웹사이트 및 PC 버전: https://tools.allpick.org/auto-clicker/
• 개인정보처리방침: https://allpick.org/allpick-auto-clicker-privacy-policy/
```

---

## 2. 그래픽 에셋 파일 위치 (`play-store-assets/`)

- **앱 아이콘 (512×512 PNG):** `icon-512x512.png`
- **그래픽 이미지 / Feature Graphic (1024×500 PNG):** `feature-graphic-1024x500.png`
- **휴대폰 스크린샷 (1080×1920 PNG, 3장):**
  1. `screenshot-1-main.png`
  2. `screenshot-2-perbutton.png`
  3. `screenshot-3-overlay.png`

---

## 3. 앱 콘텐츠 (App Content) 필수 입력값

- **개인정보처리방침 URL:** `https://allpick.org/allpick-auto-clicker-privacy-policy/`
- **광고 (Ads):** **`예, 앱에 광고가 포함되어 있습니다`** 선택 (Google AdMob 배너 + 세션 종료 후 전면 광고)
- **앱 액세스 권한:** 모든 기능을 특별한 로그인 없이 사용 가능 (`제한 없이 모든 기능 사용 가능`)
- **타겟 연령층:** **만 18세 이상** 권장 (아동 대상 아님 선택 시 심사 간편)
- **뉴스 앱 / COVID-19 / 정부 앱:** 모두 **`아니요`**
- **광고 ID 선언 (Advertising ID):** **`예`** → 용도: **`광고 또는 마케팅`**, **`사기 방지, 보안 및 규정 준수`** 체크

### 데이터 보안 (Data Safety)
- 앱이 필수 사용자 데이터 유형을 수집하거나 공유하나요? → **`예`** (Google AdMob SDK 때문)
- 수집/공유 데이터 체크:
  - **기기 또는 기타 ID** (광고 ID) — 수집: 예, 공유: 예, 선택 사항(광고 ID 재설정 가능), 용도: **광고 또는 마케팅**
  - **앱 활동** (앱 상호작용 — 광고 노출/클릭) — 수집: 예, 공유: 예, 용도: **광고 또는 마케팅**
- 전송 중 데이터 암호화: **`예`**
- 계정 생성 지원 여부: **`아니요`** (회원가입 없음)

---

## 4. 접근성 서비스(AccessibilityService) 권한 선언서 답변 (매우 중요!)

Play Console에서 `.aab` 업로드 후 **접근성 API 권한 선언서**를 작성할 때 아래 내용을 사용하세요:

- **AccessibilityService API 사용 목적 (영문/국문 병기 권장):**
```text
Allpick Auto Clicker uses the AccessibilityService API strictly to perform user-configured tap gestures (dispatchGesture) at up to 5 on-screen target locations (①–⑤) and to display a trusted floating control overlay (TYPE_ACCESSIBILITY_OVERLAY) so users who have difficulty performing repetitive tapping or need touch assistance can automate repetitive taps safely.

1. Prominent Disclosure: Before directing users to Android Accessibility Settings, the app displays an explicit consent dialog explaining why AccessibilityService is needed and confirming that no screen text, passwords, financial data, or personal information is read, collected, or transmitted.
2. Zero Screen Inspection: onAccessibilityEvent() is intentionally empty and canRetrieveWindowContent is false.
3. User Control: Clicking starts only when the user manually taps the Play (▶) button and stops immediately on Pause (⏸) or screen-off.
```

- **심사 제출용 유튜브(일부 공개) 30초 데모 영상 촬영 순서:**
  1. 앱 실행 → `[접근성 권한 설정 열기]` 클릭 → **눈에 띄는 동의 팝업(Prominent Disclosure)**이 화면에 뜨는 모습 3초 보여주기
  2. `[동의하고 설정 열기]` 클릭 → 접근성 설정에서 `Allpick 오토 클릭커` 사용(ON) 켜기
  3. 앱으로 돌아와 `2개` 선택 → `[▶ 플로팅 오토 클릭 바 켜기]` → 녹색 테스트 버튼 위에 타겟 올리고 `▶` 눌러 숫자가 올라가는 모습 → `⏸` 정지!
  4. YouTube에 **일부 공개(Unlisted)**로 올리고 링크를 Play Console 권한 선언서에 붙여넣기.

---

## 5. 개인 개발자 계정 출시 절차 (2023.11 이후 신규 개인 계정)

1. **비공개 테스트(Closed Testing)** 트랙에 `AllpickAutoClicker-v1.1.0.aab` 업로드 → 심사 통과
2. 테스터 **최소 12명**이 옵트인 링크를 눌러 실제 안드로이드 기기에 설치 후 **14일 연속** 참여
3. 14일 완료 후 **프로덕션 액세스 신청** → 정식 Play 스토어 공개!
*(※ 사업자/법인 조직 계정은 12명/14일 테스트 없이 바로 프로덕션 제출 가능)*
