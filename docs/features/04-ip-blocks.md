# IP 차단 (IP blocks)

- V1 `access_blocks`(`block_type` `IP`, 마지막 날 `expires_at`), `service/block`, 관리자 `/admin/ip-blocks`(메뉴 `ip-blocks`, `POST/PUT/DELETE /api/admin/ip-blocks[/{id}]`).
- IPv4 주소·대역(`IpRange`: `a.b.c.d` 또는 `/n`, n은 8~32; `/24`는 앞 세 자리가 같은 256개). 대역의 첫 주소로 저장하고(`192.168.1.1/24` → `192.168.1.0/24`) 같은 대역은 한 번(409). 사유(관리용 메모, 막힌 사람에게는 안 보임)와 마지막 날(서비스 시간대, 그날 끝까지, 없으면 계속; 지나면 "만료"로 남고 막지 않음)은 선택.
- `security/IpBlockFilter`(Spring Security 앞)가 막힌 `getRemoteAddr()`에 403과 짧은 `no-store` 화면 "접속이 차단되었습니다"(`RefusalPage`)를 줍니다. 관리자 영역(`/admin/**`, `/api/admin/**`)은 막지 않아 잘못 등록해도 관리자가 풀 수 있고, 목록은 지금 관리자 IP가 포함된 항목에 "내 IP 포함"을 표시합니다.
- `BlockedAddresses`가 규칙을 캐시하고(`javaboard.ip-block.cache-ttl` 30초, 저장한 서버는 `AccessBlocksChangedEvent`로 바로), 읽지 못하면 아무도 막지 않습니다. IPv6 클라이언트는 막지 않습니다(서버가 IPv4 전용).
- 가린 IP의 "차단"(오류 기록 404·403, MCP 호출 통계): `POST /api/admin/ip-blocks/recorded {menu, id}`(그 화면의 READ와 IP 차단의 MANAGE). 화면마다 `RecordedAddress` 빈(`NotFoundAddress`, `McpCallerAddress`)이 기록 번호로 주소와 사유를 주고 `RecordedAddressBlocks`가 등록합니다. 응답은 204, 이미 차단했으면 409이고 주소는 어느 쪽에도 싣지 않습니다.
- 감사 `IP_BLOCK_CREATE`/`UPDATE`/`DELETE`(대상 id), 막힌 요청 하나하나는 기록하지 않습니다.
- 구성: IP 차단(`domain/security/AccessBlock`, `repository/security/AccessBlockRepository`, `service/block`, 관리자 `controller/admin/block`, 필터 `security/IpBlockFilter`): 주소·대역 `IpRange`, 차단 판단·캐시 `BlockedAddresses`, 관리자 등록·수정·삭제 `IpBlockAdminService`. 이메일 도메인 차단도 같은 테이블·패키지: 도메인 `EmailDomain`, 판단·캐시 `BlockedEmailDomains`(회원 입력은 `MemberAccountRules.createOwn`·`changeOwn`·`requireOwnEmail`로 검사), 관리자 `EmailDomainBlockAdminService`. 두 차단의 저장·감사·캐시 갱신은 `AccessBlockStore`, 규칙 캐시는 `CachedBlocks`. 필터는 Spring Security보다 먼저 돌고 관리자 영역(`/admin/**`, `/api/admin/**`, `security/AdminArea`)은 건너뜀
