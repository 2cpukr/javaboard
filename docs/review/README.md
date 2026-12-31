# 설계 검토

리뷰 PR에서 의견을 교환하고 메인테이너가 정한 방향과 근거를 해당 문서에 남깁니다. 구현이 끝나면 개발 PR, [작업 기록](../prompts/README.md), 검증 결과를 연결합니다. 결정이 나면 그 문서와 이 표의 상태를 반드시 고칩니다(처리 순서는 [DOCS_GUIDE](../DOCS_GUIDE.md) "설계 검토").

| 날짜 | 검토 주제 | 상태 |
|---|---|---|
| 2026-12-31 | [AI 기능의 비용·개인정보·운영 안정성](2026-12-31-ai-operations.md) | 구현 완료([#942](https://github.com/2cpukr/javaboard/pull/942), A01·A02·A03·A05와 새로 찾은 N01·N02). A04·A06은 현행 유지, 리뷰 PR [#938](https://github.com/2cpukr/javaboard/pull/938) |
| 2026-12-31 | [외부 서비스 장애와 의존성 격리](2026-12-31-external-service-failures.md) | 구현 완료([#936](https://github.com/2cpukr/javaboard/pull/936), E02·E01·E05와 새로 찾은 N1). E03·E04는 현행 유지, E06은 보류, 리뷰 PR [#928](https://github.com/2cpukr/javaboard/pull/928)은 닫음 |
| 2026-12-30 | [업데이트 실패와 백업 복구](2026-12-30-update-recovery.md) | 구현 완료([#902](https://github.com/2cpukr/javaboard/pull/902). U05는 현행 유지, 리뷰 PR [#897](https://github.com/2cpukr/javaboard/pull/897)은 닫음) |
| 2026-12-29 | [불필요한 기능과 과도한 설계](2026-12-29-feature-simplification.md) | 구현 완료([#864](https://github.com/2cpukr/javaboard/pull/864)). R04는 보류, R03·R06은 현행 유지, 리뷰 PR [#856](https://github.com/2cpukr/javaboard/pull/856)은 닫음 |
| 2026-12-29 | [D05·D06·D07·D08·D10 포인트와 A vs B 재검토](2026-12-29-points-and-vote-followup.md) | 구현 완료([#841](https://github.com/2cpukr/javaboard/pull/841), D08만. D05·D06은 보류, D07·D09·D10은 문제없음, 리뷰 PR #838) |
| 2026-12-29 | [D02·D03 회원 파기 후 복원과 재이관 검토](2026-12-29-member-recovery-reimport.md) | 구현 완료([2cpu-custom #114](https://github.com/2cpukr/2cpu-custom/pull/114) 안내만 보완. D02는 현행 유지, D03은 보류, 리뷰 PR [#835](https://github.com/2cpukr/javaboard/pull/835)는 닫음) |
| 2026-12-29 | [기능 간 상호작용과 정책 충돌 검토](2026-12-29-feature-interactions.md) | 결정 완료(R01~R07 모두 보류, 구현 없음. 리뷰 PR [#833](https://github.com/2cpukr/javaboard/pull/833)은 닫음) |
| 2026-12-28 | [데이터 정합성·수집·보관·파기 검토](2026-12-28-data-integrity-lifecycle.md) | 구현 완료([#816](https://github.com/2cpukr/javaboard/pull/816). D03·D04·D05·D06·D09는 보류 또는 안 함) |
| 2026-12-28 | [코드 구조와 중복 재검토](2026-12-28-structure-duplication.md) | 구현 완료([#809](https://github.com/2cpukr/javaboard/pull/809). R05·R07·R09는 안 함, 리뷰 PR #804는 닫음) |
| 2026-12-28 | [보안과 개인정보 보호 재검토](2026-12-28-security-privacy-followup.md) | 구현 완료([#799](https://github.com/2cpukr/javaboard/pull/799). S02·S07은 안 함, 리뷰 PR #793은 닫음) |
| 2026-12-28 | [게시판·통합검색 성능 재검토](2026-12-28-board-search-performance.md) | 구현 완료(#792, #797, #798. R07은 안 함, 리뷰 PR #788은 닫음) |
| 2026-12-27 | [기능과 테스트의 모듈 경계 재검토](2026-12-27-module-boundaries-tests.md) | 구현 완료([#761](https://github.com/2cpukr/javaboard/pull/761), [#763](https://github.com/2cpukr/javaboard/pull/763), [#766](https://github.com/2cpukr/javaboard/pull/766), [#767](https://github.com/2cpukr/javaboard/pull/767), [#769](https://github.com/2cpukr/javaboard/pull/769), 리뷰 PR #759는 닫음) |
| 2026-12-22 | [운영 모니터링과 장애 진단](2026-12-22-monitoring.md) | 구현 완료([#445](https://github.com/2cpukr/javaboard/pull/445), [#448](https://github.com/2cpukr/javaboard/pull/448)) |
| 2026-12-21 | [코드 구조·중복·유지보수성 재검토](2026-12-21-code-structure-maintainability.md) | 구현 완료([#362](https://github.com/2cpukr/javaboard/pull/362)) |
| 2026-12-21 | [검색 노출과 외부 링크 공유](2026-12-21-search-and-link-sharing.md) | 구현 완료([#361](https://github.com/2cpukr/javaboard/pull/361), 2cpu-custom [#51](https://github.com/2cpukr/2cpu-custom/pull/51)) |
| 2026-12-20 | [라이선스와 외부 배포 준비](2026-12-20-license-distribution.md) | 구현 완료(2cpu-custom #48, jar 라이선스 문서는 javaboard 개선 PR, 체험판과 GitHub 릴리스는 2026-12-22 없앰) |
| 2026-12-21 | [테스트 시나리오와 리뷰 순서](2026-12-21-test-scenarios.md) | 결정 완료, [시나리오 문서](../TEST_SCENARIOS.md)에 반영(리뷰 PR #326은 닫음) |
| 2026-12-20 | [테스트 영역별 실행과 공통화](2026-12-20-test-groups.md) | 구현 완료(개선 PR, 리뷰 PR #302는 닫음) |
| 2026-12-20 | [의존성 개선 후 호환성 재검토](2026-12-20-dependency-followup.md) | 구현 완료(개선 PR, 리뷰 PR #229는 닫음) |
| 2026-12-20 | [오래된 의존성과 대체 후보](2026-12-20-dependency-modernization.md) | 구현 완료([#231](https://github.com/2cpukr/javaboard/pull/231), 2cpu-custom #38) |
| 2026-12-20 | [홈페이지와 게시판 성능](2026-12-20-home-board-performance.md) | 구현 완료([#209](https://github.com/2cpukr/javaboard/pull/209), R03 동시 요청 묶기·R05 본문 읽기는 [#213](https://github.com/2cpukr/javaboard/pull/213)) |
| 2026-12-20 | [보안과 개인정보 보호, 침해 사고 피해 최소화](2026-12-20-privacy-data-minimization.md) | 구현 완료([#209](https://github.com/2cpukr/javaboard/pull/209), 회원 전용 글 제목 빼기는 후속 PR) |
| 2026-12-19 | [데이터 보호와 배포 안정성](2026-12-19-deployment-test-safety.md) | 구현 완료(javaboard·2cpu-custom 개선 PR, 리뷰 PR #139는 닫음) |
| 2026-12-18 | [javaboard와 2cpu-custom의 책임 분리](2026-12-18-core-site-separation.md) | 구현 완료(#138, 2cpu-custom #10, R03 출석 카드 분리 추가, R06 테스트 기반 공용화 2026-12-20) |
