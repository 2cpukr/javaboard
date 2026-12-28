# 앱 통계 (App statistics)

관리자 `/admin/app-traffic`(메뉴 `app-traffic`, 이름 "앱 통계", 사용자 결정 2026-12-27 A안). 탭 둘은 주소로 나눕니다: 방문자와 화면(기본, `admin/app-use`), 트래픽(`?view=traffic`, `admin/app-traffic`). 같은 조각은 `admin/app-stats`, 같은 계산은 `AppStatsParts`.

## 방문자와 화면
- `AppVisitorInterceptor` → `DailyVisitors.visitApp` → `AppUseCounter`. 모아 쓰는 주기는 트래픽과 같습니다(`javaboard.app-traffic.*`).
- 방문자: 앱마다 하루 한 번(V167 `app_daily_traffic.visitor_count`). 세는 규칙은 하루 방문자와 같습니다(04-daily-visitors). 서버를 다시 켜거나 여러 대여도 한 번만 세려고 `app_visit_logs`에 날짜·앱·해시 키만 쓰고 이틀 지나면 지웁니다(회원 연결 없음).
- 본 화면: `app_daily_screens`(날짜, 앱, `AppScreen` 이름마다 횟수). 누가 보았는지는 남기지 않아 지우지 않습니다. `AppScreen.viewed`가 목록의 다음 쪽(`page=2`부터)과, 첫 화면이 별을 누른 게시판을 채우는 요청(`page` 없는 게시판 목록)은 뺍니다. 앱에서 목록을 부르는 방법을 바꾸면 여기도 봅니다.
- `AppScreen`의 이름(HOME 등)은 DB에 저장되므로 바꾸지 않습니다. 보이는 말(`label`)은 바꿔도 됩니다.
- 하루 평균은 기간 안에서 방문자가 처음 있던 날부터 나눕니다(기능이 생기기 전 날이 평균을 낮추지 않게).

## 트래픽

- 목적은 앱이 하루에 요청을 얼마나 하고 서버가 얼마나 보내는지, 안드로이드와 아이폰의 비율이 어떤지 보는 것입니다(사용자 요청 2026-12-27). V166 `app_daily_traffic`(날짜, `platform` = `android`·`ios`마다 한 줄), `service/analytics`.
- 세는 것: 앱이 모든 요청에 붙이는 `X-App-Platform`(`AppPlatform.HEADER`)이 있는 요청(API와 앱이 `getBytes`로 받는 우리 서버의 사진·파일). 막히거나 실패한 요청도 셉니다. 브라우저와 모르는 플랫폼은 세지 않습니다. 앱이 표시 없이 받는 것(닉네임 아이콘 `Image.network`)은 빠집니다.
- 용량은 Tomcat이 압축한 뒤 실제로 내보낸 본문 크기입니다(`config/AppTrafficLog`가 Tomcat의 접근 기록 자리(`AccessLog`)에서 읽음. 서블릿 필터는 압축 전 크기만 앎). 응답 머리글과 앱이 올린 것은 세지 않고, nginx가 다시 압축하면(INSTALL 8.4 brotli) 실제로 나간 것은 더 작습니다.
- `AppTrafficCounter`가 메모리에 모아 `javaboard.app-traffic.flush-interval`(60초)마다와 정상 종료 때 한 트랜잭션으로 더합니다(`PendingCounts`, `UpdateOrInsert.applyAll`, 실패하면 다음에 다시, 갑자기 멈추면 쓰기 전 수는 사라짐; 테스트는 `scheduled-flush`를 끄고 `flush()`). 요청마다 DB에 쓰지 않습니다. 날짜는 저장 시간대.
- 회원·IP·주소는 남기지 않고 한 해에 730줄이라, 지우지 않고 계속 둡니다(`daily_visit_stats`와 같음).
- 화면(`AppTrafficQueryService`): 기간(`?from=&to=`, 기본 최근 30일, 최대 366일, `DateRange`)의 요청 수·보낸 용량 합계와 비율, 날짜별 막대 두 개(`StackedChart`, 아래가 아이폰), 날짜별 표. 요청이 없는 날은 0.
