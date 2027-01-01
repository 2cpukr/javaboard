# 구글 애널리틱스 화면 (Google Analytics)

관리자 `/admin/google-analytics`(메뉴 `google-analytics`, 통계 그룹의 방문자 통계 다음, 사용자 결정 2026-12-31 A안 "통계에 따로 한 화면"). 사이트에 측정 코드를 넣는 쪽은 `analytics.script`(FAQ "구글 애널리틱스는 어느 화면에 들어가나요?")이고, 여기는 쌓인 숫자를 읽어 오는 쪽입니다.

- 코드는 `service/analytics/google`: `GoogleAnalyticsApi`(Data API v1beta `batchRunReports` 호출과 거절을 쉬운 말로), `GoogleAnalyticsReader`(보고서 → 화면 값), `GoogleAnalyticsNames`(기기·지역·들어온 곳의 한국어 이름), `GoogleAnalyticsScreen`(기간, 기억, 속성 고르기), `GoogleAnalyticsAccount`(연결한 구글 계정과 토큰), `GoogleOAuthApp`(구글 OAuth 주소 셋: 동의, 토큰, 거두기), `GoogleAnalyticsConnections`(저장).
- 연결은 키 파일이 아니라 구글 로그인입니다(사용자 결정 2027-01-01 "키는 너무 위험하다고"). 순서 넷: 측정 ID(`analytics.script`), 클라이언트(`JAVABOARD_GA_CLIENT_ID`·`JAVABOARD_GA_CLIENT_SECRET`), 구글 계정 연결, 속성 고르기(`analytics.property_id`). 하나라도 없으면 연결 안내(`admin/google-analytics-setup`)가 나옵니다.
- 왕복(`controller/admin/analytics/GoogleAnalyticsTrip`): `POST /api/admin/google-analytics/connection`이 세션에 state를 두고(10분, 한 번만) 구글 주소를 답하면 스크립트가 그리로 갑니다(CSP form-action 때문). 돌아오는 주소는 `/admin/google-analytics/callback`이고 결과는 `?outcome=`의 이름으로만 전합니다. 범위는 `openid email analytics.readonly`, 체크를 빼고 허용하면 연결하지 않습니다.
- 갱신 토큰만 `google_analytics_connections`에 클라이언트 비밀값에서 만든 키로 암호화해(`security/SecretBox`) 둡니다. DB만 새어 나가면 쓸 수 없고, 비밀값을 바꾸면 다시 연결합니다. 접근 토큰은 메모리에만 둡니다.
- 끊으면 구글에도 권한을 거두라고 알리고(못 알리면 화면이 말함) 고른 속성도 비웁니다. 구글 쪽에서 끊긴 때는 속성을 남겨 다시 연결하면 바로 보입니다.
- 속성은 Admin API(`accountSummaries`)의 목록에서 고릅니다. `PUT /api/admin/google-analytics/property`는 구글에 먼저 물어보고 답이 올 때만 저장합니다.
- 숫자는 DB에 두지 않고 기간(7·28·90일, 기본 28)마다 메모리에 한 시간(`javaboard.analytics.google.keep`) 둡니다. 구글이 답하지 않으면 전의 숫자와 까닭을 함께 보입니다. 속성 ID를 바꾸면 버립니다.
- 어제까지의 하루 전체만 셉니다(앞 기간과 비교가 맞게). 날짜는 구글 속성의 시간대입니다.
- 많이 본 글은 `/boards/<코드>/<번호>` 주소만 셉니다. 제목은 구글에 보낸 것을 그대로 쓰고, 보내지 않은 제목은 "글 번호"로 보입니다(DB의 제목을 찾아 붙이지 않음). 구글에서 온 글자는 글자로만 보입니다.
- 누가 보았는지는 구글이 주지 않고 묻지도 않습니다(모두 합계). 비밀값과 토큰은 화면·로그에 나오지 않고, 연결한 구글 계정의 이메일은 이 화면에만 보입니다(감사 로그에는 남기지 않음).
