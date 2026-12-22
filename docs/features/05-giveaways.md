# 나눔 신청 (Giveaways)

- 사용자 결정(2026-12-19): 나눔을 댓글 대신 글 안의 신청으로. 게시판 설정 `use_giveaway`(V77, 기본 끔, 관리자 게시판 화면 "나눔 신청 사용"). 끄면 새 나눔만 막고 이미 만든 나눔은 그대로 보이고 신청·추첨도 됩니다(사용자 결정 2026-12-19). 글 화면은 나눔을 켰거나 나눔이 있는 게시판의 글에서만 나눔을 읽습니다(`GiveawayBoards`: 나눔이 있는 게시판 번호를 메모리에 `javaboard.board.settings-cache-ttl` 동안 두고 나눔이 저장·삭제되면 잊음), 그래서 다른 글은 쿼리가 없습니다.
- 글쓴이가 자기 글에 하나(`/boards/{code}/{id}/giveaway/new`, `board/giveaway.html`): 방법(선착순 FIRST_COME — 인원이 차면 그 신청이 바로 추첨; 추첨 RANDOM — 끝나는 일시에 `SecureRandom`으로), 인원 1~100, 기간(시작 비우면 지금, 최대 1년), 차감 포인트(당첨자, 포인트 꺼진 사이트는 0만), 신청 조건 하나 이상(가입 n일·포인트 n점·글 n개·댓글 n개 이상, `GiveawayEligibility`). 만든 뒤 바꿀 수 없음.
- 포인트(사용자 결정): 당첨자는 차감 포인트를 냄(사라짐, `GIVEAWAY_WIN`). 떨어진 신청자는 만들 때 정해진 수수료(차감 포인트 × 사이트 설정 `giveaway.loser_fee_percent`, "포인트" 그룹, 기본 20%, 내림, 가진 만큼만)를 내고(`GIVEAWAY_FEE`), 그 합이 글쓴이에게(`GIVEAWAY_INCOME`). 신청자가 한 명이면 글쓴이가 받는 것이 없어 판매가 되지 않음. 포인트는 추첨 때만 움직임. 차감 포인트 상한은 사이트 설정 `giveaway.max_cost_points`(기본 10,000, 0~1,000,000, 리뷰 2026-12-19: 큰 차감 포인트로 가짜 나눔에서 수수료를 모으지 못하게, 상한은 관리자가 정함 — 사용자). 추첨은 신청자가 많아도 가볍게: 잔액은 천 명씩 한 쿼리(`PointQueryService.balances`), 포인트는 `PointLedger.applyAll`로 회원 잠금과 사용할 포인트를 묶어 읽고 회원마다 기록 한 줄만 씀(회원마다 잠금·flush·조회 없음). 드물게 추첨 사이 포인트가 줄어 당첨자 잔액이 음수가 될 수 있음(사용자: 그대로 둠).
- 신청(`/giveaway/apply`, 로그인·읽기 권한·회원 등급): 한 사람 한 번(유일 제약), 글쓴이 본인·글쓴이가 차단한 회원(`MessageBlockService.hasBlocked`) 안 됨, 조건 미달·차감 포인트보다 적게 가지면 안 됨(이유를 그대로 보여 줌). 신청 중에는 취소(`/withdraw`). 나눔 행을 잠그고(`lockByArticleId`) 처리해 선착순이 넘치지 않음.
- 추첨(`GiveawayDraw`): 선착순은 인원이 찬 신청에서, 아니면 끝난 뒤 매분(`javaboard.giveaway.draw-cron`, 기본 매분 30초, 테스트는 `-`; `@JobLabel` "나눔 추첨") 끝난 OPEN 나눔을 50개씩 각자 트랜잭션에서. 당첨 순서의 회원이 차감 포인트를 못 내면 다음 사람. 신청한 뒤 탈퇴·이용정지된 회원은 뽑지 않고 포인트도 받지 않으며, 선착순·사다리의 찬 자리와 추첨 전 신청 수에서도 뺌(`GiveawayEntryRepository.findActive`). 다시 뽑기 없음. 끝났을 때 글쓴이가 탈퇴·차단됐거나 글이 비밀글이면(`GiveawayRepository.isOffered`) 추첨하지 않고 취소(CANCELED)하며 포인트는 움직이지 않음; 사다리도 같음. 그런 나눔에는 새로 신청할 수도 없음(선착순이 마지막 신청으로 추첨되지 않게). 당첨자에게 알림 `GIVEAWAY`(V77 제약, 글쓴이 이름으로, 글 `#giveaway`).
- 누가 보나(사용자 결정): 신청한 사람 수는 모두, 누가 신청했는지는 글쓴이도 못 봄. 추첨 뒤 당첨자 닉네임만 글에. 주소 같은 정보는 사이트가 받지 않고 쪽지로. 당첨자가 연락이 없어도 다음 순번으로 넘기지 않음.
- 취소: 글쓴이가 추첨 전에만(`/giveaway/cancel`). 신청자가 없으면 나눔을 지움(다시 만들 수 있음), 있으면 CANCELED로 두고 신청을 지움. 추첨 뒤 취소 없음. 글을 지우면 나눔과 신청도 지우고 돌려주지 않음. 글을 옮기면 나눔과 신청·당첨이 따라감(`GiveawayMover`), 복사에는 안 따라감(두 번 추첨 방지).
- 앱 `/api/v1/boards/{code}/articles/{id}/giveaway`(GET 보기, POST 만들기 JSON, `/apply`, `/withdraw`, `/cancel` → `{message, state}`), 글 보기 JSON의 `giveaway`(`GiveawayView`, 게시판이 안 쓰면 null).
- 회원 완전 삭제: 그 회원의 신청을 지움(`GiveawayMemberCleaner`), 그 회원의 나눔은 글과 함께 남음.
- 사다리 타기(사용자 결정 2026-12-19, "글쓴이가 조건을 만드는 사다리, 나눔처럼"): 나눔의 세 번째 방법 `LADDER`(같은 게시판 설정·만들기 화면·신청 조건·기간·신청/취소·옮기기·삭제·앱 API).
  - 글쓴이가 결과를 한 줄에 하나씩 2~10개(한 줄 20자, 금지어 검사; `ladderResults`, V79 `giveaways.ladder_results`) 쓰면 결과 수가 인원(`winners`)이고 포인트는 쓰지 않음(차감 포인트를 넣으면 거부).
  - 자리가 다 찬 참가에서 바로, 아니면 끝난 뒤 추첨 작업이 사다리를 한 번 그림(`domain/giveaway/Ladder`: 10줄, 이웃 사이마다 반반으로 가로대, 붙은 가로대 없음 → 칸마다 다른 결과; `SecureRandom`).
  - 참가자는 무작위 칸을 받고(`giveaway_entries.ladder_lane`·`ladder_result`), 가로대는 `ladder_rungs`("줄:칸;…").
  - 참가자 모두에게 알림 `LADDER`(V79 제약).
  - 추첨 뒤에는 참가자 닉네임과 결과가 글에 보임(나눔과 달리, 사다리라서).
  - 글 화면은 `GiveawayView.ladder`(`LadderPanel`: 결과, 줄 수, 가로대, 칸별 이름·결과)로 그리고 `site-ui/ladder.js`가 SVG로 사다리를 그려 참가자마다 내려가는 길을 차례로 보여 줌(이름을 누르면 다시, 움직임 줄이기면 바로).
  - 결과는 서버가 정한 목록이 기준.
- 구성: `domain/giveaway`, `repository/giveaway`, `service/giveaway`(`GiveawayService` 만들기·취소, `GiveawayEntryService` 신청, `GiveawayDraw`, `GiveawayQueryService` 화면, `GiveawaySettings`), `controller/board/GiveawayController`, `controller/app/AppGiveawayController`, `fragments/giveaway.html`.
