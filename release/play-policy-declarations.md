# DriveSwitch — Play Console 정책 신고 초안 (2026-11-29)

> 근거: 앱 소스(Manifest, Engine, CloseAccessibilityService, Places, Ads, Billing) 직접 확인.
> 제출 직전에 Play Console 화면의 최신 문항·Google SDK 데이터 공개 문서로 다시 대조할 것(문항이 자주 바뀜).

## 1. 접근성 API (가장 반려 위험 큼)
- `isAccessibilityTool`: **false** (장애인 보조 도구 아님) → 「접근성 API 사용」 신고서 + 시연 영상 필요
- 앱 안 명시적 고지: 있음 (`SetupParts.kt` 「접근성 권한 사용 안내」 → 「동의하고 켜기」/「나중에」). 설정 화면으로 보내기 전에 표시됨 ✅
- 신고서 「이 기능이 필요한 이유」 (한국어/영어):

> DriveSwitch는 사용자가 차에서 내리면(충전기·차량 블루투스 연결 해제) 앱이 직접 켰던 네비게이션 등 앱을 자동으로 닫는 것이 핵심 기능입니다. Android에는 다른 앱의 작업을 닫는 공개 API가 없어, 접근성 서비스로 ① 최근 앱 화면을 열고 ② 앱이 켰던 앱의 카드만 찾아 닫고 ③ 사용자가 켠 경우 화면을 잠급니다. 또 네비가 실제로 맨 앞에 떴는지 확인하려고 맨 앞 창의 패키지 이름만 읽습니다. 화면의 글·입력 내용은 수집·저장·전송하지 않습니다.

> DriveSwitch automatically closes the apps it launched (e.g., navigation) when the user leaves the car (charger or car Bluetooth disconnected). Android has no public API to close another app's task, so the AccessibilityService (1) opens the Recents screen, (2) finds and dismisses only the cards of apps DriveSwitch launched, and (3) optionally locks the screen if the user enabled it. It also reads only the package name of the foreground window to confirm the navigation app came to the front. No on-screen text or user input is collected, stored, or transmitted.

- 서비스 설정(`res/xml`): eventTypes=windowStateChanged, canRetrieveWindowContent, canPerformGestures — 신고 내용과 일치. 필요 이상 플래그 없음.

## 2. 위치 (백그라운드 위치)
- 권한: FINE/COARSE + **ACCESS_BACKGROUND_LOCATION**
- 사용 기능: 「내리면 주차 위치 저장」(이용권 기능, 기본 꺼짐) — 연결이 끊기는 순간 1회 위치
- 앱 안 고지: 있음 (`ui/Places.kt` 안내 → 앱 사용 중 허용 → 「항상 허용」 안내) ✅
- 신고 문구: 「차에서 내려 충전기·블루투스 연결이 끊기는 순간, 앱이 화면에 없어도 한 번 위치를 잡아 주차 위치를 기기에만 저장합니다. 사용자가 켠 경우에만 동작하며 이동 경로를 기록하지 않습니다.」
- ⚠ 판단 필요: 백그라운드 위치는 심사가 가장 까다로운 권한. **1차 출시에서 이 권한을 빼고**(주차 위치 기능 숨김) 출시 후 추가하는 안도 있음 → 수석님 결정

## 3. 포그라운드 서비스
- 유형: `connectedDevice` (충전·블루투스 연결 감지 상주 알림)
- 신고 문구: 「충전기·차량 블루투스 연결/해제를 계속 감지해 네비를 켜고 끄기 위해 상주 알림과 함께 실행됩니다.」
- 시연 영상 필요할 수 있음(아래 영상 3장면에 포함)

## 4. 데이터 보안 양식 (초안)
| 질문 | 답 | 근거 |
|---|---|---|
| 데이터 수집·공유 여부 | 예 (광고 SDK·결제 라이브러리 때문) | 앱 자체 서버 전송 없음 |
| 위치(대략·정확) | **수집 안 함** — 기기에만 저장 | Places/Parking은 SharedPreferences만 |
| 기기 또는 기타 ID | 수집·공유: 예 (AdMob 광고 ID) — 목적: 광고 | Google AdMob 데이터 공개 문서 대조 필요 |
| 앱 활동(앱 상호작용) | 수집: 예 (AdMob) — 광고·분석 | 〃 |
| 앱 정보 및 성능(비정상 종료·진단) | 수집: 예 (AdMob) | 〃 |
| 대략적 위치(IP 기반) | AdMob 문서 기준으로 표시 여부 결정 | 〃 |
| 구매 기록 | Google Play 결제 라이브러리 문서 기준으로 결정 | Billing 8.0.0 |
| 전송 중 암호화 | 예 | |
| 삭제 요청 방법 | 앱 데이터 삭제/앱 삭제(서버 보관 없음) | |
| 계정 생성 | 없음 | |

## 5. 기타 문항
- 광고 포함: 예
- 정부 앱 아님, 금융 기능 없음, 건강 앱 아님
- 뉴스 앱 아님
- 타깃 연령: 18세 이상 → 가족 정책 대상 아님
- 앱 액세스(심사원용): 로그인 없음 — 「모든 기능 이용 가능, 단 충전기 연결로 동작 확인」 안내 문구 기재
- `KILL_BACKGROUND_PROCESSES`, `SYSTEM_ALERT_WINDOW`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`: 별도 신고서 없음. 단 배터리 최적화 예외 요청은 정책상 허용 사례(상주 감지)에 해당하는지 설명 준비
