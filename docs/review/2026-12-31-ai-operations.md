# AI 기능의 비용·개인정보·운영 안정성 검토

**결정 완료, A01·A02·A03·A05·N01·N02를 고침** · 2026-12-31 · 리뷰 PR [#938](https://github.com/2cpukr/javaboard/pull/938) · [검토 기준 0.7.80-beta · 34bb421d0](https://github.com/2cpukr/javaboard/commit/34bb421d0cc497ace96fb15b585288233f9db482)

게시판의 **AI 답 보기**는 질문을 받을 때 답변을 만들고, 백그라운드에서 글의 의미를 숫자로 바꾸는 작업(임베딩)을 수행한다. 두 경로가 공유하는 설정과 각 경로에서 별도로 적용하는 제한을 검토했다. 아래 권고는 메인테이너 결정 전의 의견이다.

| 항목 | 확인한 동작 | 영향 | 권고 |
|---|---|---|---|
| [A01](#a01) | 본인 글만 보도록 바꾼 게시판의 새 문의가 임베딩 대상에 남음 | 높음 | 수정 |
| [A02](#a02) | AI 숨김을 켠 작성자가 직접 질문하면 자기 글이 답변 요청에 포함됨 | 중간 | 본인 예외 정책 확인 후 조정 |
| [A03](#a03) | 별도 임베딩 서버에도 기본 OpenAI 키가 쓰일 수 있음 | 높음 | 수정 |
| [A04](#a04) | 답변 한도 소진 뒤에도 새 검색어의 임베딩 호출 발생 | 낮음 | 비용 관찰 후 판단 |
| [A05](#a05) | 한 묶음이 반복해서 거부되면 뒤 게시판의 벡터 생성도 지연 | 중간 | 수정 |
| [A06](#a06) | 잘못된 응답의 중복 집계와 짧은 요청의 예상 비용 절삭 | 낮음 | 보류 |

[12월 30일 결정](../prompts/2026-12-30-ai-answers.txt)에 따라 AI를 켠 일반 게시판의 비밀글도 벡터를 만들고 검색 결과에서 제외한다. 이 정책은 유지한다. [#928](https://github.com/2cpukr/javaboard/pull/928)에서 정한 광고 검사·응답 시간·푸시 처리 사항은 [#936](https://github.com/2cpukr/javaboard/pull/936)에서 별도로 다룬다.

## A01

### 게시판을 1:1 문의용으로 바꿔도 새 문의를 계속 처리한다

AI를 켠 일반 게시판을 관리자 API로 '본인 글만'(OWN), '항상 비밀글'(ALWAYS)로 바꿨다. 변경은 성공했다(HTTP 200). 관리자 AI 목록에서는 사라지고 이 상태에서 AI 설정을 OFF로 저장하면 400을 받았다. AI 게시판 설정 캐시를 비운 뒤에도 대상 ID가 남았다. 전환 후 작성한 새 문의를 대기 쿼리가 골랐고, 모의 임베딩 서비스가 받은 본문에서 이 문의의 표식을 확인했다.

[관리자 목록·저장](https://github.com/2cpukr/javaboard/blob/34bb421d0cc497ace96fb15b585288233f9db482/src/main/java/com/javaboard/service/answer/AnswerAdminService.java#L64-L93)과 [답변 제공 조건](https://github.com/2cpukr/javaboard/blob/34bb421d0cc497ace96fb15b585288233f9db482/src/main/java/com/javaboard/service/answer/BoardAnswers.java#L85-L90)은 공개 범위를 검사한다. [대상 ID 조회](https://github.com/2cpukr/javaboard/blob/34bb421d0cc497ace96fb15b585288233f9db482/src/main/java/com/javaboard/service/answer/AnswerBoards.java#L39-L46)는 선택 기록만 읽고 [생성 작업](https://github.com/2cpukr/javaboard/blob/34bb421d0cc497ace96fb15b585288233f9db482/src/main/java/com/javaboard/service/answer/PostVectorMaker.java#L51-L91)과 [대기 쿼리](https://github.com/2cpukr/javaboard/blob/34bb421d0cc497ace96fb15b585288233f9db482/src/main/java/com/javaboard/service/answer/PostVectors.java#L76-L82)는 바뀐 공개 범위를 다시 확인하지 않는다. 벡터 기능과 외부 임베딩이 켜져 있으면 이후의 문의까지 외부 처리 대상이 된다.

**권고** — 현재 게시판 상태와 공개 범위를 배치 대상 선정에도 적용하고, 대상에서 빠지면 기존 벡터를 정리한다. 관리자가 기존 선택을 해제할 수 있어야 한다. 일반 게시판으로 되돌릴 때 자동으로 재개할지, 다시 켜야 할지는 별도로 결정한다.

**확인 기준** — 전환 후 새 문의가 다음 배치의 입력에서 빠지고 기존 벡터가 정리되어야 한다. 계속 AI를 켠 일반 게시판에서는 기존 비밀글 정책이 유지되어야 한다.

## A02

### AI 숨김을 선택한 작성자에게만 예외가 적용된다

[마이페이지 안내](https://github.com/2cpukr/javaboard/blob/34bb421d0cc497ace96fb15b585288233f9db482/src/main/resources/templates/my/info.html#L269-L274)와 [AI 답 보기 설명](../features/05-ai-answers.md)은 숨김을 선택한 회원의 글을 제외한다고 안내한다. [답변 근거 선정](https://github.com/2cpukr/javaboard/blob/34bb421d0cc497ace96fb15b585288233f9db482/src/main/java/com/javaboard/service/answer/FoundPosts.java#L96-L102)은 본인 글이면 숨김 확인을 건너뛴다. [벡터 생성 조건](https://github.com/2cpukr/javaboard/blob/34bb421d0cc497ace96fb15b585288233f9db482/src/main/java/com/javaboard/service/answer/PostVectors.java#L32-L33)에는 이 예외가 없다.

같은 검색어로 다른 회원이 요청했을 때는 숨긴 글의 표식이 답변 입력에 없었다. 작성자가 직접 요청했을 때만 포함됐다. 다른 회원에게 숨긴 글이 노출되는 현상은 관찰하지 않았다.

**결정할 점** — 본인이 답변을 요청한 경우에도 숨김을 우선하는 방안을 권한다. 본인 요청을 명시적 허용으로 본다면 예외가 적용되는 범위를 화면과 문서에 밝힌다. 두 사용자와 벡터 생성을 각각 검증한다.

## A03

### 임베딩 서버를 바꿔도 기존 키가 기본값으로 남는다

[설정](https://github.com/2cpukr/javaboard/blob/34bb421d0cc497ace96fb15b585288233f9db482/src/main/resources/application.yml#L189-L195)은 임베딩 전용 키가 정의되지 않으면 OpenAI 키를 기본값으로 사용한다. [요청 생성](https://github.com/2cpukr/javaboard/blob/34bb421d0cc497ace96fb15b585288233f9db482/src/main/java/com/javaboard/service/ai/AiEmbedding.java#L82-L92)은 설정된 키가 있으면 인증 헤더에 넣는다. 기존 OpenAI 키가 있는 운영자가 주소만 자체 서버나 별도 업체로 바꾸면 그 서버에 기존 키가 전달될 수 있다. 설정과 코드를 정적으로 확인했으며 실제 전송 사실은 확인하지 않았다.

**권고** — 기본 OpenAI 목적지에서만 기존 키를 자동으로 사용한다. 다른 목적지에는 전용 키가 지정된 경우에만 인증 정보를 보낸다. [설치 안내](https://github.com/2cpukr/javaboard/blob/34bb421d0cc497ace96fb15b585288233f9db482/INSTALL.md#L430)와 기존 호환 프록시 사용자에게 미칠 영향도 검토한다.

**확인 기준** — 기본 서버, 전용 키가 있는 별도 서버, 키가 필요 없는 별도 서버를 구분한다. 검증에는 실제 자격 증명이나 외부 연결이 필요 없다.

## A04

### 답변 횟수 한도와 검색어 임베딩 호출 범위가 다르다

[답변 처리](https://github.com/2cpukr/javaboard/blob/34bb421d0cc497ace96fb15b585288233f9db482/src/main/java/com/javaboard/service/answer/BoardAnswers.java#L93-L125)는 근거 글을 찾고 기존 답변을 재사용할 수 있는지 확인한 뒤 새 답변의 한도를 검사한다. [근거 글 조회](https://github.com/2cpukr/javaboard/blob/34bb421d0cc497ace96fb15b585288233f9db482/src/main/java/com/javaboard/service/answer/FoundPosts.java#L80-L85)에서 [검색어 임베딩](https://github.com/2cpukr/javaboard/blob/34bb421d0cc497ace96fb15b585288233f9db482/src/main/java/com/javaboard/service/answer/NearPosts.java#L65-L78)이 먼저 실행될 수 있다.

회원 한도를 하루 1회로 두고 서로 다른 검색어로 두 번 요청했다. 두 번째는 한도 안내를 받았다. 모의 서비스에서 검색어 임베딩은 총 2회, 답변 생성은 1회였다. 답변 횟수 제한은 지켜졌다.

**보류 권고** — 기존 답변을 한도 소진 후에도 재사용하는 장점이 있다. 실제 검색어 임베딩 비용을 확인한 뒤 별도 제한이 필요한지 판단한다. 한도를 먼저 검사해 재사용까지 차단하는 변경은 피한다.

## A05

### 한 묶음이 계속 거부되면 뒤 게시판도 처리되지 않는다

[벡터 생성 작업](https://github.com/2cpukr/javaboard/blob/34bb421d0cc497ace96fb15b585288233f9db482/src/main/java/com/javaboard/service/answer/PostVectorMaker.java#L51-L91)은 전체 게시판 반복문 밖에서 실패를 처리한다. 게시판 두 개를 고정 순서로 두고 첫 묶음이 계속 거부되는 상황을 모의했다. 작업을 세 번 실행했을 때 첫 묶음을 세 번 호출했고 두 번째 게시판의 대기 글 조회는 한 번도 실행되지 않았다.

**권고** — 특정 입력의 문제라면 해당 묶음의 반복 처리를 제한하고 다음 게시판으로 진행한다. 인증 실패·서비스 중단처럼 모든 게시판에 영향을 주는 오류는 전체 호출을 멈추고 재시도 간격을 늘린다. 둘을 구분할 근거가 있는지 [HTTP 오류 분류](https://github.com/2cpukr/javaboard/blob/34bb421d0cc497ace96fb15b585288233f9db482/src/main/java/com/javaboard/service/ai/AiHttp.java#L38-L51)부터 확인한다.

**확인 기준** — 특정 입력만 거부될 때 다른 게시판은 진척이 있어야 한다. 서비스 전체가 거부할 때는 게시판 수만큼 실패 요청이 늘지 않아야 한다.

## A06

### 요청 횟수는 많게, 예상 비용은 적게 집계될 수 있다

[임베딩 처리](https://github.com/2cpukr/javaboard/blob/34bb421d0cc497ace96fb15b585288233f9db482/src/main/java/com/javaboard/service/ai/AiEmbedding.java#L70-L79)는 사용량을 먼저 기록하고 응답의 벡터 길이를 검사한다. 규격이 다르면 실패도 기록한다. [사용량 기록](https://github.com/2cpukr/javaboard/blob/34bb421d0cc497ace96fb15b585288233f9db482/src/main/java/com/javaboard/service/ai/AiUsage.java#L47-L74)과 [일별 합산](https://github.com/2cpukr/javaboard/blob/34bb421d0cc497ace96fb15b585288233f9db482/src/main/java/com/javaboard/repository/ai/AiUsageDayRepository.java#L11-L16)은 두 경로에서 각각 호출 수를 1씩 늘린다. 로컬 모의 서버가 잘못된 길이의 벡터를 한 번 반환했을 때 두 기록 경로가 모두 호출됐다.

또한 기본 단가인 100만 토큰당 0.02달러에서 10토큰은 0.2마이크로달러다. 호출마다 정수로 바꾸면 0이 되어 작은 금액이 누적되지 않는다. 이는 관리자 화면의 예상 비용에 관한 문제다.

**보류 권고** — 통계 개선 때 하나의 응답은 한 번만 세면서 실패 여부와 공급자가 보고한 토큰 수를 함께 보존한다. 비용은 같은 단가의 토큰을 합한 뒤 반올림하는 방안을 검토한다.

## 검증 범위

- 기준 커밋의 AI 답변·임베딩·광고 검사·링크 요약 관련 기존 테스트 16개 클래스 156건 통과.
- 별도 복사본에서 임시 테스트 3건으로 A01·A02·A04의 설정과 요청, A05의 반복 거부, A06의 집계 경로를 확인했다. A03은 정적 검토다. 임시 테스트는 이 문서 PR에 포함하지 않았다.
- H2에서 대기 글 조회를 실행했고 벡터 저장·최근접 검색과 AI 응답은 모의 처리했다. 운영 사이트, 실제 외부 AI, 실제 과금, PostgreSQL의 pgvector 연산은 검증하지 않았다.

## 교차 검토 (Claude)

[PR 댓글](https://github.com/2cpukr/javaboard/pull/938#issuecomment-8244025392)에 항목마다 재현 결과, 가능성, 고치는 방법과 부작용을 적었다. 2cpu-custom에는 AI·임베딩 코드가 없어 모두 코어의 문제다. 새로 확인한 것만 옮긴다.

- **A01**: 게시판을 "사용 안 함"으로 바꿔도 관리자 목록에서 사라지고 끌 수 없었다.
- **A03**: 가짜 키와 모의 서버로 재현했다. 임베딩 주소만 바꾸면 그 서버가 OpenAI 키를 받았다.
- **N01**(새로 찾음): 반대 방향이다. `JAVABOARD_OPENAI_URL`만 다른 서버로 바꾸면 임베딩은 OpenAI 주소에 그대로 남고 새 서버의 키를 이어받는다. 모두 옮겼다고 여기는 동안 글과 검색어, 다른 서버의 키가 OpenAI로 간다.
- **A05**: 특정 글만 거부될 가능성은 낮다(글마다 2,000자까지, 제목은 늘 있음). 실제로 막히는 것은 시간 초과다. 그래픽카드 없는 컴퓨터의 KURE-v1로 긴 글 50개에 약 3분이 걸려 40초 안에 하나도 만들지 못했다.
- **N02**(새로 찾음): 검색어 임베딩도 40초까지 기다린다. 뒤에서 벡터를 만드는 동안 검색어 하나에 35초 넘게 걸렸다.
- **A04·A06**: 사실은 맞지만 금액이 100만 번에 1달러 미만이다.

## 최종 결정

2026-12-31 메인테이너 결정: **A01, A02, A03, A05, N01, N02를 고치고 A04, A06은 그대로 둔다.** 켠 일반 게시판의 비밀글을 벡터로 만들고 찾을 때만 빼는 결정은 유지한다.

(2027-01-01에 바뀜: 비밀글은 보내지 않고, 만들어 둔 벡터도 지운다. [기능 문서](../features/05-ai-answers.md))

- **A01**: 보이는 글이 "모든 글"인 게시판만 보낸다. "본인 글만"으로 바꾸면 있던 벡터를 1분 안에 지우고, 되돌리면 저절로 다시 만든다(따로 기억할 상태를 두지 않음). "사용 안 함" 게시판은 잠깐 닫았다 열 때마다 모두 다시 만들지 않도록 벡터를 둔다. 이미 켠 게시판은 조건이 바뀌어도 관리자 목록에 남겨 끌 수 있게 한다. 관리자의 시험도 "본인 글만" 게시판에서는 거부한다.
- **A02**: 본인 예외를 없앤다. 회원이 스스로 연결한 AI 앱(MCP)에서 자기 글을 여는 것과, 숨김과 관계없이 하는 광고 검사는 그대로다.
- **A03·N01**: 임베딩 키를 따로 넣지 않았으면 두 주소가 같을 때만 OpenAI 키를 이어 쓴다. 같은 프록시를 쓰는 사이트는 그대로 돈다.
- **A05**: 개수가 아니라 글자 수로 나눠 보내고(한 번에 4,500자, 제목까지 넣은 가장 긴 글 두 개), 1분에 40번 대신 1분이라는 시간으로 끊는다. 게시판별 격리와 오류 분류는 넣지 않는다.
- **N02**: 검색어는 5초만 기다리고 낱말로 찾은 글로 답한다.
- **A04**: 현행 유지. 한도를 먼저 검사하면 같은 답을 다시 보여 주지 못한다.
- **A06**: 현행 유지. 비용은 추정이고 오차가 작다.

## 구현·검증 결과

- 개선 PR: [#942](https://github.com/2cpukr/javaboard/pull/942). 작업 기록: [2026-12-31-ai-operations.txt](../prompts/2026-12-31-ai-operations.txt). 스키마와 화면 모양은 바뀌지 않았다.
- 설정: `JAVABOARD_EMBEDDING_API_KEY`의 기본값이 없어졌다. 두 주소 가운데 하나만 바꾼 사이트는 전용 키를 넣어야 한다(키가 필요 없는 서버는 제외).
- 새 테스트: `AnswerBoardsTest`, `NearPostsTest`, `ListAnswerWebTest`(본인의 숨김 글, 조건이 바뀐 게시판 끄기, 문의 게시판 시험 거부), `AiEmbeddingTest`(주소와 키의 조합, 설정 파일, 5초 제한), `PostVectorMakerTest`(나눠 보내기, 시간으로 끊기, 실패해도 앞의 것은 남음).
- `PostgresPostVectorsTest`를 pgvector가 있는 PostgreSQL 18에서 돌려, "본인 글만"으로 바꾸면 벡터가 지워지고 새 문의가 가지 않으며 되돌리면 다시 만들어지는 것을 확인했다. 실제 OpenAI, 실제 과금, 집 서버의 AI 속도, 운영 서버에서는 확인하지 않았다.
