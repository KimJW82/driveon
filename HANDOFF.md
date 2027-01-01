# 드라이브온 (drive-on) — 인수인계

차량 연결(충전·블루투스) 감지 → 네비 자동 실행, 연결 해제 → 네비 자동 종료. 경쟁 앱: 「네비 자동 실행종료 ANC」(com.jhj.autonaviclose, AdMob 보상형 + 월 구독). 우리 모델: 무료 + 평생 이용권 3,900원 (기사용 프로 9,900원 검토).

## 빌드·설치
- `JAVA_HOME=C:/Android/jdk-21 ANDROID_HOME=C:/Android/Sdk ./gradlew.bat assembleDebug --no-daemon -q`
- `adb install -r app/build/outputs/apk/debug/app-debug.apk`
- 순수 Kotlin + 플랫폼 View (androidx 없음). AGP 8.13.0, Kotlin 2.2.20, compile/target 36, minSdk 24. 패키지명 `kr.jwstudio.driveon` (이름은 임시).

## 구조
- `DriveService` 상주 서비스(FGS connectedDevice): POWER_CONNECTED/DISCONNECTED, ACL_CONNECTED/DISCONNECTED를 동적 등록
- `Engine` 실행/종료 로직: 해제 후 N초(기본 10) 기다렸다 종료, 그 사이 재연결되면 취소
- `CloseAccessibilityService` 홈 이동 + 최근 앱 '모두 닫기' 누르기(종료 방식 1)
- `BootReceiver` 부팅·업데이트 후 서비스 재시작
- `MainActivity` 설정·권한·테스트·동작 기록 화면

## 1단계 검증 (11/15, LG X4 안드로이드 9)
- 충전 연결 → 앱 실행 ✅ / 해제 10초 뒤 종료 ✅ / 재연결 시 종료 취소 ✅
- 종료 방식 0(홈+백그라운드 종료) ✅, 방식 1(최근 앱 모두 닫기, LG) ✅
- 시험용 앱: Car Scanner (X4에 네비 앱 미설치)
- 충전 시뮬레이션: `adb shell dumpsys battery unplug` / `set ac 1` / `reset`

## 갤럭시 검증 (11/15, S23 Ultra SM-S918N, 안드로이드 16 / One UI 8.5)
- 권한 없이 실행 → 시스템이 차단 (logcat `Background activity launch blocked`, BAL_BLOCK) — '다른 앱 위에 표시' 필수 확인
- 권한 켠 뒤: 충전 연결 → 네이버지도 실행 ✅, 화면 꺼짐·잠금 상태에서도 잠금 화면 뒤에 실행 ✅ (잠금 풀면 바로 보임)
- 기본 종료(홈+백그라운드 종료): 화면은 홈으로 가지만 네이버지도 프로세스는 남음 → 길안내 중이면 계속 돌 수 있음
- '모두 닫기' 종료: One UI 최근 앱 '모두 닫기' 눌러 네이버지도까지 완전히 종료 ✅ (단, 다른 앱도 전부 닫힘)
- 고친 버그: 삼성은 충전 해제 직후 배터리 정보가 잠깐 '충전 중' → 이벤트로 받은 충전 상태(Engine.charging)를 우선
- 고친 화면: 안드로이드 15+ 화면 끝까지 그려짐 → 상태바/내비바 여백, 상태바 아이콘 어둡게
- 테스트 중 다른 작업(tab-deck deck.apk를 같은 폰에 `pm install` 반복)이 Play 프로텍트 차단 창을 띄워 화면을 가림 — 테스트 전 확인

## 남은 것
- 블루투스 트리거 실차 테스트, 실제 네비(네이버지도·티맵·카카오내비) 설치 후 테스트
- 갤럭시 장시간(하루 이상) 대기 후에도 감지되는지 — 삼성 절전에 서비스가 죽는지
- 티맵·카카오내비로 실행/종료 (실행 방식은 같지만 미확인)
- '모두 닫기' 대신 네비만 골라 닫는 방식 (최근 앱에서 해당 카드만 밀기)
- 2단계: 3단계 설정 마법사, 권한 풀림 알림, 초절전 대기, UI 정리
- X4에는 경쟁 앱도 설치돼 있음(접근성 켜져 있음) — 동시 동작 주의

## UI 기획 (11/15)
- `design/ui-plan-v2.html` (최신, ?theme=dark 지원), 캡처 `design/board-v2-*.png`. v1 보존.
- 확정: 이름 「드라이브온」, 스토어 제목안 「드라이브온 - 네비·앱 자동 실행 종료」, 네비 + 같이 켤 앱(무료 1개 / 평생 이용권 여러 개)
- 스플래시는 안드로이드 기본(SplashScreen API)만, 별도 설명 페이지 없음 → 3단계 설정 + 바로 시험 + 상황별 도움말 시트 + FAQ
- 메인 4상태: 대기(흰) / 운행(초록) / 종료 대기(주황, 카운트다운+취소) / 문제(빨강, 원터치 복구)
- 광고: 대기 화면 하단 배너 1곳, 운행 중 절대 노출 금지
- 글꼴 Pretendard(OFL), 주 색상 #0B8F5F, 다크 모드 시스템 연동

## 0.2.0 (11/15) — 정식 UI 1차
- Compose + Material3, Pretendard(res/font, OFL), 로고 A: `ui/Logo.kt`(Canvas), 아이콘 `drawable/ic_launcher_foreground.xml`·`ic_launcher_monochrome.xml`·`ic_notif.xml`, 스플래시 AVD `drawable/splash_anim.xml`(values-v31 테마, 약 1초, MainActivity가 950ms 유지 후 페이드)
- 화면: 환영 → 1단계 켤 앱(네비+같이 켤 앱) → 2단계 조건(블루투스 기기 차량/이어폰 분류) → 3단계 허용(접근성은 안내 대화상자 후) → 시험 → 메인(대기/운행/곧 꺼짐/문제 4상태) · 설정 · 도움말 · 이용권(결제 미연결) · 동작 기록(설정 맨 아래 버전 누르기)
- 켰던 앱만 끄기: 접근성으로 최근 앱 화면에서 카드(content-desc가 앱 이름 또는 "앱 이름 화면 이름", 높이 30%↑) 찾아 위로 밀기 → 갤럭시 S23U에서 네이버지도+YouTube Music만 닫히고 Chrome·내 파일은 유지 확인
- 실행 순서: 같이 켤 앱 먼저, 네비 마지막(0.7초 간격) → 네비가 맨 앞
- 조사(이/가, 을/를): `Josa.kt` (영문 끝소리 근사)
- APK: `out/driveon-0.2.0-debug.apk`, 테스트 스크립트 `ui.sh`(tapt/texts/shot), 화면 모음 `design/app-0.2-screens.png`
- 남은 것: 결제(Play Billing 평생 3,900원), 광고(AdMob 대기 화면 배너), 무료 제한(같이 켤 앱 1개·차 1대), 실차 블루투스, LG/구형 기종, 릴리스 서명·AAB, 개인정보처리방침·접근성 심사 영상, 폰트 용량(6MB) 줄이기

## 0.3.0 (11/15) — 차별화 기능 3개
- 수익 구조 확정(구현 전): 첫 14일 전부 무료 → 이후 7일마다 보상형 광고 1편으로 연장 → 평생 이용권 3,900원(구독 없음). 경쟁 앱 조사: Coolpisoo 티맵 자동실행(100만+, 광고만), softmnet(10만+, 정기결제+2개월 무료), 렉시b 프로(10만+, 1회 결제), ANC(1만+, 7일+광고/구독, 자동차 매출 5위)
- ③ 정차 이어가기: 끊김 → N초 카운트다운 → 정차(Parked): 홈으로만 보내고 앱은 남김, `resumeMin`(기본 10분) 안에 다시 연결되면 `bringToFront`(RESET 플래그 없이)로 하던 화면 그대로. 지나면 켰던 앱 카드 닫기. 프로세스 재시작 시 `pausedAt`으로 복구
- ② 주차 위치: 정차 순간 `Parking.capture`(LocationManager.getCurrentLocation, 오차 50m↑면 GPS 재시도), 위치 '항상 허용' 필요(명시적 고지 대화상자 → 앱 사용 중 → 항상 허용). 보기: 네이버지도 `nmap://place`, 카카오맵 `kakaomap://look`, Google 지도 `geo:`
- ① 출퇴근 길안내: 평일 4~11시 회사, 15~23시 집. 주소는 기본 Geocoder. 링크: 네이버 `nmap://navigation?dlat&dlng&dname&appname`(확인: 경로 화면 → 3초 뒤 안내 시작), 카카오맵 `kakaomap://route?ep&by=CAR`(경로 화면까지 확인), TMAP `tmap://route?goalname&goalx&goaly`(폰 TMAP이 지도 리소스 갱신 요구로 미확인), Google `google.navigation:`(미확인), 카카오내비는 공식 SDK 키 필요 → 미지원
- 테스트 주의: uiautomator dump 할 때마다 접근성 서비스가 다시 연결됨(로그 '앱 끄기(접근성) 연결됨' 반복, 무해). 테스트 중 한 번 접근성이 꺼져 있었음(원인 미상) → 메인에 노란 안내 추가
- 테스트 흔적: 회사=오산역(시험값, 자동 길안내 토글은 꺼짐), 위치 권한은 adb로 부여

## 0.3.1 (11/15) — 출퇴근 자동 → 「탈 때 목적지 빠른 선택」
- 자동 출발 대신, 네비 실행 1.5초 뒤 QuickPick.kt 오버레이 카드(9초, 남은 시간 막대): 집·회사·즐겨찾기(최대 3)·「그냥 지도만 볼게요」. 평일 시간대에 맞는 곳을 맨 앞 초록 버튼으로. 이어서 안내(정차 복귀) 땐 안 띄움. 자동 출발은 '고급' 옵션
- 설정 「자주 가는 곳」 화면(Places.kt RouteScreen). 즐겨찾기 이름은 사용자가 입력한 글자 그대로
- Geocoder가 시·군 단위로만 잡으면(예: 'Osan E-mart' → '경기도 오산시') 실패 처리
- 검증: 네이버지도 카드 표시 → 「집」 → 경로 화면(오산시청, 15분) ✅. TMAP `tmap://route` 안내 시작 ✅(지도 데이터 갱신 후). 카카오맵 경로 ✅. 카카오내비는 폰에 미설치 + SDK 키 필요. Google 지도는 국내 길안내 품질 문제로 지원 목록에서 뺌
- 주말이라 '시간대 추천(초록 버튼)' 화면은 실기기 미확인
- ui.sh dump(): uiautomator가 'could not get idle state'로 실패하면 이전 u.xml을 읽던 문제 → 매번 rm 후 dump

## 0.3.2 (11/15) — 카카오내비 지원
- 카카오내비(com.locnall.KimGiSa 4.47.2)는 표준 `geo:lat,lng?q=lat,lng(이름)` + setPackage로 경로 화면 → 카운트다운 뒤 자동 안내. SDK 키 불필요(앞서 '키 필요'는 틀린 판단). 카드 → 「집」 → 오산시청옆 13분 경로 ✅
- 업데이트 대비: Engine.startRoute가 resolveActivity로 링크를 받는지 먼저 확인, 못 받으면 그냥 실행. Manifest <queries>에 네비 4종 package 추가(Android 11+ 패키지 가시성)
- 테스트 흔적 주의: 네이버 경로 화면에서 '나중에 출발'을 눌러도 안내가 이어져 있었음(떠 있는 안내 창) → 메뉴 → 안내 종료로 끔. 카카오내비 경로 화면은 뒤로가기로 취소됨

## 0.4.0 (11/15) — 결제·광고·원격 스위치·실패 감지
- License.kt: 14일 체험(전 기능) → 보상형 광고 1편 = 7일(최대 30일 앞까지) → 평생(lifetime). 체험 중 광고로 연장해도 체험 혜택 유지(Trial.total). pro = 체험/평생: 주차 위치·목적지 카드·같이 켤 앱 여러 개·화면 끄기. 기간 끝나면 충전 연결 때 실행 안 하고 알림, 메인은 주황 '기간 끝남' 화면
- Billing.kt: billing-ktx 8.0.0, 상품 ID `lifetime`(INAPP). 스토어 등록 전이라 '결제 상품 없음' → 토스트 '결제를 준비 중'. 서버 검증 없음(acknowledge만)
- Ads.kt + ui/Plan.kt: play-services-ads 24.4.0, 지금은 구글 **테스트 ID**(build.gradle). 배너 = 체험 끝난 무료 사용자의 대기/기간끝 화면만. 보상형 = 사용자가 눌렀을 때만, 운행 중 금지
- Remote.kt: 원격 JSON(routeOff/closeCardsOff/quickPickOff/parkingOff/adsOff/notice), 앱 열 때·운행 끝날 때 3시간마다. 못 받으면 마지막 값. 시험판 URL = http://127.0.0.1:18765/driveon.json (PC에서 `python -m http.server 18765 --bind 127.0.0.1` in remote/ + `adb reverse tcp:18765 tcp:18765`). 정식 URL은 build.gradle CONFIG_URL(GitHub raw 예정, 저장소 미생성). 8765 포트는 PC의 다른 프로그램이 POST /state 로 쓰고 있어 피함
- Health.kt: 카드 못 찾음·접근성 꺼짐 → '이번엔 ○○를 끄지 못했어요' 알림, 네비가 4초 뒤 맨 앞이 아니면 '앞에 안 떴어요' 알림(잠금 화면이면 검사 안 함). 2번 연속 실패 시 메인 노란 안내
- 동작 기록 화면 위 '시험판 도구'(DEBUG만): 체험 끝/광고기간 끝/평생 켜기/원격 새로고침/처음 상태로
- 고친 버그: Cta ghost가 Color.Transparent.copy(alpha=1) = 검정 → 도움말 '문의하기' 버튼도 같이 고쳐짐
- 출시 전 할 일: Play Console 개발자 등록(25달러, 1회), 상품 `lifetime` 3,900원 등록, AdMob 계정·앱 ID·광고 단위 ID 교체, 원격 설정 저장소 생성, 개인정보처리방침에 AdMob·위치 명시

## 시장 메모 (11/15, Play 스토어 직접 확인)
- 무료 1위: 티맵(내비) 자동실행 soo.project.navimode_olleh (Coolpisoo, 경기 광주 개인사업자) — 100만+, 4.0(997), 광고만·인앱 없음. 네비 7종, 네비 음성은 폰·라디오는 차 스피커, 음악 자동 재생, 접근성 자동 종료. 불만: 업데이트 후 안 꺼짐, 티맵 안내 멘트 안 나옴 → 우리 차별점(켰던 앱만 끄기·실패 감지·원격 스위치)으로 공략. 검토: '네비 음성 폰 / 라디오 차' 기능
- 기사 프로 참고: 오토내비 com.autonavi.app (인천 개인 개발자) — 배민커넥트·쿠팡이츠 주문 주소를 접근성으로 읽어 네비 안내 자동 시작, Starter 100회 무료 → Pro 월 9,900 / 연 99,000, 5천+, 4.6(97), 2026-08경 출시. 폰 2대 연결, BT 리모컨(수락·거절). 불만: 엉뚱한 주소·불안정
- 결정: 드라이브온 먼저 출시·반응 확인 → 그다음 프로 타깃(배달/택시·대리/화물) 기획
- 출시 준비: 조직 계정으로 결정. 개인사업자(간이, 722000 응용SW + 921505 미디어콘텐츠 창작, 유튜브와 하나로) → 통신판매업 신고 → D-U-N-S → Play Console(25달러)

## 0.4.1 (2026-11-15) — 샤오미 대응 · 네비 없이 쓰기 · 정차 타이머
- POCO(HyperOS 2, Android 15) 실주행 실패 원인: MIUIOP 10021(백그라운드 새 창 표시)=ignore → 실행 조용히 막힘, 10008(자동 시작)=ignore → 접근성 인스턴스 죽어 끄기 실패, 화면 꺼짐 시 Handler 타이머 정지(10분 정차가 13분 지나도 안 꺼짐).
- Perms: MIUI_BG/MIUI_AUTO 필수 허용(샤오미·레드미·POCO만), AppOpsManager.checkOpNoThrow 리플렉션으로 상태 읽음(POCO에서 동작 확인). 누르면 단계 안내 다이얼로그 → BG=PermissionsEditorActivity, AUTO=AutoStartManagementActivity(앱 정보에는 자동 시작 스위치 없음).
- Engine: 닫기 대기 중 PARTIAL wakelock, 정차 종료는 AlarmManager(ActionReceiver.PARK_END)+Handler 이중, resume 시 killAt 지났으면 정리 후 새 출발.
- '네비 없이 쓰기'(Prefs.no_nav): 고른 앱만 켜고 마지막 앱이 맨 앞. appsReady()로 1단계 진행 조건.
- 테스트: POCO는 adb input 불가(INJECT_EVENTS) → 탭은 사용자. adb로 `appops set kr.jwstudio.driveon 10021 allow` 가능.
- 설치: 갤럭시(USB R3CTC06S7CJ, Wi-Fi가 192.168.219.x로 바뀌어 무선 adb 불가)·POCO 0.4.1, LG는 0.4.0.
- 원격 스위치 저장소 생성: https://github.com/KimJW82/driveon-config (public, main/driveon.json, raw URL 200 확인 — release CONFIG_URL과 일치). 값 바꿀 때는 이 저장소만 커밋.
- AdMob(2026-11-15): 앱 ca-app-pub-2642063924524064~6514053328, 배너 /8019861639(driveon_banner_idle), 보상형 /2055933560(driveon_reward_7days, 리워드 7 days). build.gradle: defaultConfig=실제 ID(release), debug=구글 테스트 ID. 빌드 확인 완료. AdMob 계정 승인 메일 수신(2026-11-16). 앱 검토는 Play 출시 후 스토어 연결 필요. 지급 정보는 수석님 입력.
- 출시 체크리스트(AdMob 지급): AdSense 계정 pub-2642063924524064(김지원, 오산 주소)에 연결됨 — 아직 수익 이력 없음. 출시 직전 미국 세금정보(W-8BEN, 조세조약) 입력, 사업자등록증 후 한국 세금정보, $10 도달 시 PIN 우편 → 계좌 등록. 유튜브 수익창출도 이 계정에 연결(1인 1계정).

## 출시 서류 진행 (2026-11-16)
- 사업자등록: 첫 신청(11-15)은 개업일 누락으로 동화성세무서가 삭제 → 11-16 재신청(개업일 2026-11-16), 당일 등록증 발급 문자. 상호 제이더블유스튜디오(JW STUDIO), 등록번호 678-03-03854, 일반과세, 주 921505/부 722000.
- 통신판매업 신고: 정부24 접수 20260921-86352232 (2026-11-16 18:21, 처리중). 판매방식 인터넷/도메인 「구글플레이(Google Play)」/품목 기타-모바일 애플리케이션(디지털 콘텐츠). 구매안전서비스 비적용 소명서 jpg 첨부(D:\★FILE\Code\04 드라이브온). 다음: 등록면허세(오산 제3종 22,500원, 매년 1월) 문자 오면 위택스 빠른납부 → 처리완료 문자 → 정부24 나의서비스에서 신고증 출력(7일 내).
- 통신판매업: 등록 완료·등록면허세 납부 완료(수석님 확인). 신고번호·신고증 PDF 아직 미기록 → 정부24 나의서비스에서 출력·저장.
- D-U-N-S: 2026-11-16 Apple 개발자 무료 경로(developer.apple.com/enroll/duns-lookup, Apple ID lunasea4u@gmail.com)로 신청 완료 → "being processed", D&B 확인 메일 대기(최대 30일). 입력값: JW STUDIO / 804-ho, 1001-dong, 142 Sucheong-ro, Osan-si, Gyeonggi-do 18108 / +82 1026756871 / JIWON KIM / lunasea4u@gmail.com — Play 결제 프로필도 글자 그대로 맞출 것.
  - 11-23 반려(Case 11291405, "Required documents not provided" — 영문 사업자등록증명 요구). 같은 날 support.dnb.com/?CUST=APPLEDEV → Create New DUNS로 재신청, 영문 사업자등록증명(홈택스 발급번호 9070-362-5897-979, D:\★FILE\Code\04 드라이브온\영문사업자등록증명_JWSTUDIO_261123.pdf) 첨부 → **Case #35034075** 접수(7~14영업일). 주소는 증명서 표기 따라 Street "142 Sucheong-ro" / Line2 "804-ho, 1001-dong". 진행 확인은 같은 사이트 Case Status Report.
- 11-29 결정: **차곡과 같이 출시**(같은 조직 계정·결제 프로필). 드라이브온은 Kotlin 0.4.x로 출시, Flutter 이전은 출시 뒤(PRD 방침). 0.4.2: 앱 실행을 접근성 컨텍스트로 + 앞에 안 뜨면 1회 재시도(POCO 유선충전 시 시스템UI/런처가 앞 가로챔). POCO 테스트폰은 아직 옛 ID com.jw.driveon(체험기간 11-29 재설정).
- 11-30 **앱 이름 변경: 「드라이브온」→「DriveSwitch」**(한때 주행스위치 검토, 수석님이 영문으로 확정; 한글 읽기 「드라이브스위치」 KIPRIS 0건)(동명 대리운전 앱 + 'Drive on' 09류 상표 출원 40-2025-0164646 때문, docs/name-check-2026-11-29.md). 홈 화면 이름 `app_name`=DriveSwitch, 스토어 제목 「DriveSwitch - 네비 자동실행·종료」, 설명에 「드라이브스위치」 병기(검색용), 워드마크 Drive(검정)+Switch(초록). 패키지명·코드 클래스명은 그대로. 변리사 09류 유사조사·출원 상담 권장(DriveSwitch·드라이브스위치, 주행노트와 함께).
- 12-01 **D-U-N-S 발급: 697354200, Legal Business Name 「JW STUDIO」**(Case #35034075). 다른 곳 등록 시 번호·상호를 메일 표기 그대로. Apple 쪽 인식은 24~48시간 뒤. Play 조직 계정 가입 가능.
- 남은 것: 홈택스 사업자등록증 PDF 저장, AdSense 한국 세금정보, Play Console 조직 계정, 출시 서명키·AAB.

## 0.4.3 ~ 0.4.4 (2026-12-13 ~ 12-26) — 충전 신호 누락 보정 · 내 폰 전용 빌드
- 0.4.3: 정차 후 재탑승 시 운행을 나눠 기록, 충전 방송 누락 시 배터리 변화·화면 켜짐·운행 중 30초마다 실제 상태 확인. **POCO 설치는 못 했음**(12-13 무선 디버깅 끊김, 시험용 「충전 중」 강제값이 남았을 수 있어 재시작 요청함 → 연결되면 `dumpsys battery`에 UPDATES STOPPED 있는지 확인 후 `dumpsys battery reset`).
- 0.4.4: 앱이 죽은 사이 충전기를 빼면 계속 '운행 중'으로 남던 버그 수정(DriveService.onCreate). 놓친 해제의 운행 끝 시각은 마지막으로 충전을 확인한 시각(`last_plugged`)으로 기록. 에뮬레이터(API 36)에서 0.4.3 재현 → 0.4.4 해결 확인.
- **owner 빌드 = 수석님 POCO·LG 전용**: `./gradlew.bat assembleOwner` → `app/build/outputs/apk/owner/app-owner.apk`. BuildConfig.OWNER=true → 결제·광고 없이 항상 평생 이용, 시험판 도구 숨김. ID는 옛 `com.jw.driveon`(두 폰에 깔린 앱 위에 설정 유지한 채 `install -r`), 서명은 이 PC debug 키. 스토어(release)·debug는 OWNER=false. 스토어에 올리지 말 것.
- 설치 뒤 접근성이 꺼질 수 있음 → 폰에서 다시 켜야 함.
- 12-26 현재: `out/driveon-0.4.4-owner.apk` 준비됨, POCO·LG가 PC에서 안 보여 설치·실제 기록 확인은 대기.
- 0.4.5: 앱·폰이 10분 넘게 꺼졌다 살아나면 지난 운행을 마지막 충전 확인 시각에 마감(Engine.restore). 재부팅 뒤에도 며칠짜리 운행이 이어지던 문제 해결.
- **POCO 점검(12-26, 무선 디버깅)**: 0.4.2였음. 체험이 12-13 21:21에 끝나 이후 충전 감지는 정상인데 네비 실행만 막힘. 접근성 꺼짐 → 네비 끄기 실패. 12/13 15:35~12/19 12:55 운행(5.9일)은 잘못된 기록(12-13 시험 때 남은 가짜 「충전 중」 + 재부팅 뒤 이어짐). 밤새 걸친 운행 3건(11/21, 12/04, 12/05)은 로그가 지워져 원인 미확인(집 충전 또는 해제 누락). 폰 기록 백업 out/poco-backup-1226.
- POCO에 0.4.5-owner 설치 완료(설정·기록 유지), 충전 시뮬레이션으로 잠금 상태에서 네이버 지도 실행 확인. 접근성은 수석님이 켜야 함. LG는 PC USB에 안 잡혀 미설치.
- 충전 시뮬레이션은 폰 안에서 `nohup sh -c '...; dumpsys battery reset' &`로 돌릴 것(무선이 끊겨도 원상 복구).

## 0.4.6 ~ 0.4.8 (2026-12-26) — 끄기 수정 · 충전 중 부팅
- POCO 끄기 실패 원인: HyperOS 최근 앱 카드 이름이 「앱 이름,잠금 해제됨」(쉼표) → findCard에 추가. 위로 밀어 안 없어지면 옆으로(세로 배열). 민 뒤 카드가 정말 없어졌는지 확인하고 '닫음' 기록.
- LG X4(안드로이드 9): 카드 제목(id title) 옆 ✕(id dismiss_task)를 누르는 방식(findDismissButton). 실기기에서 지도+Car Scanner만 닫힘 확인.
- 샤오미·안드로이드 9 이하는 카드 찾을 때 옆으로 밀지 않음(다른 앱이 닫힐 위험) → ACTION_SCROLL_FORWARD만.
- 끌 때 폰이 잠겨 있으면 `pending_close` 저장 → 잠금 풀 때(USER_PRESENT) 끔. 다시 타면 취소.
- 충전 중에 폰이 켜지면 연결 방송이 안 옴(LG가 매일 이 경우) → 부팅 10분 안에 한 번 '충전 연결'로 처리(접근성 연결 또는 BOOT_COMPLETED 중 빠른 쪽). 에뮬레이터 재부팅으로 확인.
- 설치: POCO·LG 모두 0.4.10-owner. LG는 옛 0.4.0에서 올라와 접근성 구성요소 이름이 바뀌어 adb로 다시 켬(LG는 `settings put secure` 가능). LG는 광고 연장이 12/16에 끝나 있었음. 백업 out/lg-backup-1226.
- 끄기 시험은 `run-as com.jw.driveon am broadcast --user 0 -n com.jw.driveon/kr.jwstudio.driveon.ActionReceiver -a kr.jwstudio.driveon.CLOSE` (debuggable 빌드에서 adb로 바로 가능).
- 미확인: 갤럭시에서 바뀐 끄기 코드. 픽셀 에뮬레이터는 카드가 안 밀려 백그라운드 종료로 대신함.
- adb가 LG를 못 잡을 때: 듣는 포트 없는 adb.exe가 남아 USB를 붙잡고 있는지 확인(ADB_TRACE=usb에서 Error 5).
- 0.4.10: 접근성 노드 캐시 때문에 닫힌 카드가 계속 보이고 위치도 옛 값이던 문제 → 매번 clearCache()+refresh(freshRoot). 카드 폭이 화면 절반보다 좁으면(샤오미 두 줄 배열) 처음부터 옆으로 밀기. **POCO 실기기: 잠긴 채 끄기 예약 → 잠금 해제 → 네이버 지도만 한 번에 닫힘·프로세스 종료 확인.** LG도 0.4.10으로 켜기·끄기 재확인.
- LG 설정은 네비=Google 지도, 같이 켤 앱=Car Scanner (0.4.0 때는 네비를 꼭 골라야 했음, 0.4.1부터 '네비 없이 쓰기' 가능).

## 첫 손님·처음 알릴 곳 (2027-01-02)
- `docs/research/01-리뷰와-첫채널.md`: 첫 손님 = 안 쓰는 폰·태블릿을 차에 두고 네비로 쓰는 사람, 첫 채널 = 네이버 카페 「안드로이드 올인원 사용자 카페」 무료 베타(홍보 금지 규칙 있음), 기능 1순위 = 안심주행 자동 진입(가능 여부 미확인). 수석님 결정 대기.
