# 회원 순위 (Member rankings)

- 사용자 결정(2026-12-19): 지난주(월~일)와 지난달만, 이번 주·이번 달은 보이지 않음(경쟁 부추기지 않게). 기간은 서비스 시간대(`ServiceTimeZone`, 관리자가 정한 `site.time_zone`). 세 순위: 기간에 얻은 포인트(관리자 지급·조정·취소 포함, `point_histories`의 EARN·ADJUST·CANCEL 합이 0보다 큰 회원; 쓴 포인트가 되돌아온 것은 얻은 것이 아니라서 0보다 큰 CANCEL(Q&A에 걸었다 돌려받음, 돈 내고 쓴 글을 지움)과 중고장터 마감 환급 `MARKET_REFUND`는 빼고, 다른 회원에게 선물받은 포인트 `GIFT_RECEIVE`와 미니 게임에서 받은 포인트 `MINIGAME`도 뺌 — `RankingScores.NOT_EARNED`), 게시글 수(비밀글 제외, 회원 전용 게시판 포함), 댓글 수(지운 댓글·비밀 댓글·비밀글의 댓글 제외, 짧은 댓글도 셈). 관리자 계정과 탈퇴 회원은 빠지고, 차단된 회원은 그대로. 동점은 같은 등수(1, 2, 2, 4). 로그인한 회원만 봄.
- 실시간 집계 없음: `RankingBuilder`가 매시 10분(`javaboard.ranking.cron`, 기본 `0 10 * * * *`; 테스트는 `-`로 끔)에 끝난 기간이 아직 안 세어졌으면 한 번 세어 V76 `member_ranking_periods`(기간 종류 WEEK·MONTH, 시작일, 유일)와 `member_rankings`(기간·종류·등수·회원·점수)에 저장하고, 같은 종류의 더 오래된 기간은 지웁니다(가장 최근 하나만). 세어 둔 뒤 글을 지워도 순위는 그대로(사용자 결정). 서버 여러 대가 동시에 세면 유일 제약으로 한 번만 남음.
- 쿼리: 종류마다 집계 한 번(`RankingScores`, JPQL, 최대 300행) → `RankingBuilder.places`가 등수를 매겨 표시 인원 최대(100)까지 저장. 화면은 기간 하나·저장된 행만 읽고 이름은 `MemberDisplayNames.authors`로.
- 설정 `ranking.size`(사이트 설정 "회원" 그룹, `RankingSettings`, 빈 `rankingSettings`): 보여 줄 등수, 기본 30, 0~100, 0이면 순위 끔(화면·API 404, 아이콘 숨김). 보여 줄 때 이 등수까지(동점이면 넘는 사람도 같은 등수로).
- 화면 `/rankings`(`?period=week|month`, 기본 지난주; `controller/ranking/RankingController`, `templates/rankings.html`): 기간 탭, 기간 날짜(또는 "아직 집계 전"), 세 칸. 사이드바 바로가기 아이콘 줄(`fragments/quick-icons`, `#ranking-link`, 트로피)에 로그인한 회원에게만. 비회원은 로그인 화면으로(`SecurityConfig`).
- 앱 API `GET /api/v1/rankings?period=week|month`(`AppRankingController`, 토큰 필요): `{period, label, from, to, boards:[{category, label, unit, places:[{rank, name, key, icon, score}]}]}`, 아직 없으면 `from`·`to` null과 빈 places, 꺼지면 404.
- 회원 완전 삭제 시 그 회원의 순위 행도 지움(`RankingMemberCleaner`, FK도 CASCADE).
