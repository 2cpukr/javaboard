# DB 테이블 (Database tables)

- 관리자 "DB 테이블"(`/admin/db-tables?q=&sort=&dir=`, `/admin/db-tables/{이름}`, 메뉴 `db-tables`, 최고 관리자만, 그룹 관리자, DB 파티션 아래): 테이블마다 설명·파티션 수·행 수(DB 추정 `reltuples`, 아직 세지 않았으면 "-")·데이터·인덱스·전체 크기를 처음에는 전체가 큰 순서로, 제목 칸을 누르면 그 칸으로(`DbTableSort`, 다시 누르면 거꾸로, 아직 세지 않은 행 수는 늘 끝), 이름이나 설명으로 찾기. 위에 DB 전체 용량·테이블 수·인덱스 용량. 이름을 누르면 필드와 인덱스.
- **보기만 하고 테이블의 행은 읽지 않습니다**(사용자 결정 2026-12-25). 카탈로그(`pg_class` 등)만 읽고, 주소의 이름은 카탈로그의 목록과 비교만 하며 없으면 404(파티션 이름도 404). 부분 인덱스의 조건은 보이지 않습니다.
- 파티션은 부모 테이블 한 줄에 더합니다. 다른 스키마의 테이블은 보이지 않습니다. PostgreSQL이 아니면 안내 한 줄만 보입니다.
- 설명은 `TableDescriptions` 빈에서 옵니다. 코어의 테이블은 `CoreTableDescriptions`이고, **마이그레이션으로 테이블을 더하면 여기에 한 줄을 더합니다**(`DbTableAdminTest`가 빠진 것을 찾음). 모듈·사이트 저장소는 자기 빈을 더하고, 없으면 설명 칸이 빕니다.
- 구성: `service/dbtable`(`TableCatalog` 카탈로그 조회, `DbTableService` 화면 값), `controller/admin/dbtable`, `dto/dbtable`, 화면 `admin/db-tables.html`·`admin/db-table.html`. 진짜 카탈로그는 `PostgresFeaturesTest`가 확인합니다.
