# 이메일 도메인 차단 (Email domain blocks)

- V1 `access_blocks`(종류 `EMAIL_DOMAIN`), `service/block`, 관리자 `/admin/email-domain-blocks`(메뉴 `email-domain-blocks`, `POST/PUT/DELETE /api/admin/email-domain-blocks[/{id}]`).
- 도메인(`EmailDomain`): 소문자 ASCII, 한글 도메인은 퓨니코드로 저장하고 화면은 한글, 앞의 `@`·`*.`·`.`은 뺌, 점이 없으면 최상위 도메인 전체(`xyz`). 그 도메인과 하위 도메인을 막습니다(`test.com`은 `mail.test.com`도, `mytest.com`은 아님).
- 등록은 한 번에 여러 개(줄·공백·쉼표, 최대 500개; 이미 있는 것은 건너뛰고 알림, 도메인이 아닌 값이 하나라도 있으면 전체 거부), 수정은 하나씩. 사유·마지막 날·캐시(`javaboard.email-domain-block.cache-ttl` 30초)·읽지 못하면 막지 않음은 IP 차단과 같습니다. 공유 코드: `AccessBlockStore`(저장·감사·갱신, `Kind`별), `CachedBlocks`.
- 회원이 직접 넣는 이메일만 막습니다(`BlockedEmailDomains`, 400 `email` 칸 "이 이메일 도메인은 사용할 수 없습니다."): 가입(`MemberAccountRules.createOwn`), SNS 가입(`requireOwnEmail`, 막힌 SNS 이메일은 미리 채우지 않음), 내 정보의 새 이메일(`changeOwn`, 그대로 둔 이메일은 허용). 이미 가입한 회원과 관리자의 회원 관리는 막지 않습니다.
- 일회용 메일 도메인 목록은 내장하지 않고 관리자가 등록합니다(협의).
- 감사 `EMAIL_DOMAIN_BLOCK_CREATE`(도메인마다)/`UPDATE`/`DELETE`, 거부된 입력은 기록하지 않습니다.
- `GET /api/admin/email-domain-blocks/members?domain=`: 그 도메인(하위 포함)을 쓰는 회원 수(탈퇴 빼고). [메일 요청 기록](01-mail-request-records.md)의 "도메인 차단"이 차단하기 전에 보여 줍니다.
