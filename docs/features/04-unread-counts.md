# 안 읽은 수 카운터 (Unread counts)

- V53 `users.unread_notifications`·`unread_messages`(INT, 기본 0)·`unread_synced_at`. 화면마다 COUNT 두 번 대신 회원 행의 두 숫자를 한 번 읽습니다(`service/member/unread/UnreadCounters.current`, 요청마다 한 번 — 두 Advice가 나눠 씀; 앱은 두 숫자를 한 번에 주는 `GET /api/v1/me/unread`, 하나씩 주는 `unread-count` 둘은 예전 앱을 위해 둠).
- 바꾸기: 같은 트랜잭션에서 회원 행 한 줄 UPDATE(`UnreadCounters.add`, 0 아래로 내려가지 않음). 알림: 만들 때 +1, 열기·종류별 읽음(쪽지를 열면 그 쪽지 알림)·모두 읽음·하나 삭제는 읽지 않았던 만큼 −, 전체 삭제는 0(`NotificationService`). 쪽지: 받는 사람마다 +1(나에게 쪽지 포함), 받은 사람이 처음 열 때 −1, 받은 쪽지함에서 안 읽은 것을 지우면 그만큼 −(`MessageService`, `MessageQueryService`).
- `User`의 세 칸은 `updatable = false`라 계정을 저장해도 옛 숫자를 덮어쓰지 않습니다. 바꾸는 것은 `UserRepository`의 직접 UPDATE뿐입니다.
- 다시 맞추기(`UnreadCounters.sync`, 자기 트랜잭션): 실제 개수는 각 모듈의 `UnreadSource` 구현(`MessageUnreadSource`, `NotificationUnreadSource`)이 셉니다. 로그인할 때(`MemberSignedInEvent`, 커밋 뒤) 마지막으로 맞춘 지 `member.unread_sync_hours`(기본 24, 1~720, `UnreadSettings`)가 지났으면, 알림함·쪽지함 목록을 열 때(웹·앱) 늘, `unread_synced_at`이 비었으면(V53 직후) 첫 화면에서 한 번. 오류나 동시 처리로 틀어진 숫자는 여기서 바로잡힙니다.
- 인덱스: `idx_notifications_unread (user_id, read_at)`(V18), `idx_messages_unread (receiver_id, receiver_deleted, read_at)`·`idx_notifications_created_at`(V53).
- 로그인 알림: 세션마다 한 번, 첫 전체 GET 화면(`/messages/**`·`/notifications` 제외)에 안 읽은 알림이 있고 회원이 LOGIN_ALERT 방법을 켜 두었으면(`NotificationChannelService`, 행 없음 = 켬) `loginAlert` 대화상자(`fragments/notification :: loginAlert`, 기본·좁은 레이아웃, `site-ui/common.js`). 회원이 끌 수 있는 것은 알려 주는 방법(로그인 알림, 앱 푸시)뿐입니다(`NotificationChannel`).
- 앱 푸시: 방법 `APP_PUSH`(V51, 기본 켬, 알림 설정 화면에도 보임)를 켠 회원의 앱 기기로 `AppPushService`가 보냅니다("회원 앱 API"). 브라우저 웹 푸시는 두지 않습니다(사용자 결정 2026-12-20).
- 완전 삭제된 회원의 알림은 지우고, 그 회원이 일으킨 알림은 "탈퇴한 회원"으로 남깁니다(`NotificationMemberCleaner`). 감사 없음.
- 구성: 알림(`domain/notification`, `repository/notification`, `dto/notification`, `service/notification`, `controller/notification`): 쪽지 모듈은 이벤트(`MessageSentEvent`, `MessageOpenedEvent`)만 발행하며 `NotificationEventListener`가 같은 트랜잭션에서 알림을 만들고, 게시판 이벤트(`CommentWrittenEvent`, `ArticleRepliedEvent`)는 게시판 모듈의 `PostNotifications`가 받아 `NotificationService`로 만듦(알림 모듈은 게시판을 모름).
  - 알림이 가리키는 글 제목은 그 모듈이 `NotificationPosts` 빈으로 알려 줌(게시판: `CommentNotificationPosts`, `ReplyNotificationPosts`; 종류마다 한 페이지 한 쿼리, `List<NotificationPosts>` 주입이라 새 종류는 빈만 더함).
  - 목록 `NotificationQueryService`, 변경 `NotificationService`, 알려 주는 방법 `NotificationChannelService`(새 방법은 `NotificationChannel` 상수 + 마이그레이션, 푸시 발송은 `NotificationCreatedEvent`를 받는 빈으로 추가), 화면 값 `NotificationAdvice`, 조각 `fragments/notification.html`
