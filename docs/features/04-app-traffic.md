# 앱 트래픽 (App traffic)

- 목적은 앱이 하루에 요청을 얼마나 하고 서버가 얼마나 보내는지, 안드로이드와 아이폰의 비율이 어떤지 보는 것입니다(사용자 요청 2026-12-27). V166 `app_daily_traffic`(날짜, `platform` = `android`·`ios`마다 한 줄), `service/analytics`, 관리자 `/admin/app-traffic`(메뉴 `app-traffic`).
- 세는 것: 앱이 모든 요청에 붙이는 `X-App-Platform`(`AppPlatform.HEADER`)이 있는 요청(API와 앱이 `getBytes`로 받는 우리 서버의 사진·파일). 막히거나 실패한 요청도 셉니다. 브라우저와 모르는 플랫폼은 세지 않습니다. 앱이 표시 없이 받는 것(닉네임 아이콘 `Image.network`)은 빠집니다.
- 용량은 Tomcat이 압축한 뒤 실제로 내보낸 본문 크기입니다(`config/AppTrafficLog`가 Tomcat의 접근 기록 자리(`AccessLog`)에서 읽음. 서블릿 필터는 압축 전 크기만 앎). 응답 머리글과 앱이 올린 것은 세지 않고, nginx가 다시 압축하면(INSTALL 8.4 brotli) 실제로 나간 것은 더 작습니다.
- `AppTrafficCounter`가 메모리에 모아 `javaboard.app-traffic.flush-interval`(60초)마다와 정상 종료 때 한 트랜잭션으로 더합니다(`PendingCounts`, `UpdateOrInsert.applyAll`, 실패하면 다음에 다시, 갑자기 멈추면 쓰기 전 수는 사라짐; 테스트는 `scheduled-flush`를 끄고 `flush()`). 요청마다 DB에 쓰지 않습니다. 날짜는 저장 시간대.
- 회원·IP·주소는 남기지 않고 한 해에 730줄이라, 지우지 않고 계속 둡니다(`daily_visit_stats`와 같음).
- 화면(`AppTrafficQueryService`): 기간(`?from=&to=`, 기본 최근 30일, 최대 366일, `DateRange`)의 요청 수·보낸 용량 합계와 비율, 날짜별 막대 두 개(`StackedChart`, 아래가 아이폰), 날짜별 표. 요청이 없는 날은 0.
