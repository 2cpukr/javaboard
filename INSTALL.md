# javaboard 설치 매뉴얼

GitHub에서 소스를 받아 javaboard를 설치하고 운영하는 방법입니다.

> **기준 환경: Ubuntu 26.04 LTS.** 이 문서의 명령과 패키지 이름은 Ubuntu 26.04 LTS(Java 25는 `openjdk-25-jdk-headless`, PostgreSQL은 배포판 기본 18)를 기준으로 작성했습니다. 다른 Ubuntu 버전이나 Rocky·RHEL 같은 다른 배포판, Windows·macOS에서는 패키지 이름·버전·경로를 그 환경에 맞게 바꿔 쓰세요.

설치 방법이 바뀌면 이 문서도 함께 고칩니다. 바뀌는 예는 환경변수, 필요한 프로그램과 버전, DB 준비, 빌드·실행 방법, 업로드 폴더, 첫 관리자 만들기, 업데이트 절차 등입니다.

- 기능 안내는 [README.md](README.md)에 있습니다.
- 화면을 내 사이트에 맞게 고치는 방법은 [DEVELOPMENT.md](DEVELOPMENT.md)에 있습니다.
- 개발 작업 규칙은 [AGENTS.md](AGENTS.md)에 있습니다.

## 목차

1. [준비물](#1-준비물) (실행 계정 나누기, git 설치, Java 25 설치, Gradle, 나머지 프로그램)
2. [소스 받기](#2-소스-받기)
3. [데이터베이스 준비](#3-데이터베이스-준비) (psql 기록에 비밀번호 남기지 않기, PostgreSQL 권장 설정)
4. [환경 설정 (`.env`)](#4-환경-설정-env) (값 작성 규칙, 업로드 파일이 저장되는 곳)
5. [실행해 보기](#5-실행해-보기-개발확인용)
6. [첫 관리자 만들기](#6-첫-관리자-만들기)
7. [설치 후 첫 설정](#7-설치-후-첫-설정)
8. [운영 서버 배포](#8-운영-서버-배포) (systemd, HTTPS·HTTP/2, 장애·정비 화면, 방화벽, 로그, 백업·복원, 서버 여러 대)
9. [운영 전환(Live) 절차](#9-운영-전환live-절차) (보안 점검표)
10. [업데이트](#10-업데이트) (실패했을 때, 되돌리기)
11. [문제 해결](#11-문제-해결)
- [부록 A. 관리자 OTP](#부록-a-관리자-otp-2단계-로그인)
- [부록 B. 관리자 주소 숨기기와 허용 IP](#부록-b-관리자-주소-숨기기와-허용-ip)
- [부록 C. 두 글자 검색 (pg_bigm, 선택)](#부록-c-두-글자-검색-pg_bigm-선택)
- [부록 D. Cloudflare 뒤에서 방문자 IP 받기](#부록-d-cloudflare-뒤에서-방문자-ip-받기)
- [부록 E. SNS 로그인](#부록-e-sns-로그인-네이버카카오구글애플)
- [부록 F. 뜻이 가까운 글 찾기 (pgvector, 선택)](#부록-f-뜻이-가까운-글-찾기-pgvector-선택)

### 빠른 순서

- 개발·확인용 PC: 1 준비물(계정 → git → Java 25 → PostgreSQL 등) → 2 소스 → 3 DB → 4 `.env` → 5 `./gradlew bootRun` → 6 첫 관리자 → 7 첫 설정
- 운영 서버: 위 순서에 더해 8 배포(jar, systemd, HTTPS, 방화벽, 백업) → 9 운영 전환 → 이후 업데이트는 10
- 관리자 권한 없이 내 계정에서 켜 두기(호스팅, 내 PC): 3~4까지 준비한 뒤 소스 폴더에서 `./update-build.sh`, `./update-switch.sh`(8.0)

## 1. 준비물

| 항목 | 버전·내용 | 비고 |
|---|---|---|
| Java (JDK) | 25 | 빌드와 실행에 필요합니다. 설치는 1.3. 운영 서버에서 빌드하지 않으면 Java 25 실행 환경만 있어도 됩니다 |
| Gradle | 설치 안 함 | 저장소의 `./gradlew`가 맞는 버전을 받아 씁니다(1.4) |
| PostgreSQL | 13 이상 필수(Ubuntu 26.04 기본 18) | 데이터베이스 하나와 계정 하나가 필요합니다. 검색용 `pg_trgm` 확장(contrib, 보통 함께 설치됨)을 씁니다. 검색어에 3글자 이상인 낱말이 하나는 있어야 하고, 두 글자만으로도 찾아야 하면 `pg_bigm` 확장(선택, 부록 C) |
| git | 2.x | 소스 받기와 업데이트(`git pull`). 설치는 1.2 |
| 리버스 프록시 (nginx 등) | | 운영 서버만. HTTPS를 맡습니다 |
| Redis | | 선택. 서버 여러 대로 현재 접속자를 셀 때만 씁니다 |
| 시간 동기화(NTP) | | 운영 서버는 필수. 관리자 OTP 코드와 기록 시각이 서버 시계를 씁니다 |

- Node.js와 Tailwind CLI는 설치에 필요 없습니다. 빌드한 CSS와 편집기 스크립트가 저장소에 들어 있습니다. 화면 소스를 고치는 개발자만 필요합니다([DEVELOPMENT.md](DEVELOPMENT.md)).
- 서버 사양: 측정한 권장 사양은 아직 없습니다. 작은 사이트라면 2코어·메모리 4GB 정도에서 시작해 메모리 사용량(8.3 `-Xmx`)과 디스크(DB, 업로드 폴더, 백업)를 지켜보며 늘리세요.

### 1.1 실행 계정 나누기 (관리자와 javaboard)

설치와 운영은 두 계정으로 나눠서 합니다. 이 문서의 단계마다 어느 계정으로 실행하는지 적어 두었습니다.

| 표시 | 계정 | 하는 일 |
|---|---|---|
| **[관리자]** | `sudo`를 쓸 수 있는 서버 관리 계정(예: `svradmin`). root로 직접 로그인하지 않습니다 | 프로그램 설치(`apt`), DB·DB 계정 만들기(`sudo -u postgres psql`), pg_bigm 설치(선택), `/opt/javaboard` 준비, systemd·nginx·방화벽·백업 |
| **[javaboard]** | 앱 전용 일반 사용자 `javaboard`. `sudo` 권한이 없습니다(업데이트 때 쓰는 정해진 명령 몇 개만 허용, 10.1) | 소스 받기(`git clone`·`git pull`), 빌드(`./gradlew`), `.env`, 개발용 실행(`bootRun`), 운영 앱 실행(systemd가 이 계정으로 실행) |

[관리자] 앱 전용 사용자를 만듭니다. 비밀번호를 묻고, 나머지 질문은 Enter로 넘겨도 됩니다. `sudo` 그룹에는 넣지 않습니다.

```bash
sudo adduser javaboard
```

[관리자] → [javaboard]로 바꾸기(홈 폴더 `/home/javaboard`에서 시작합니다):

```bash
sudo -iu javaboard
```

[javaboard] → [관리자]로 돌아가기:

```bash
exit
```

- `javaboard` 계정에서 `sudo`가 들어간 명령을 실행하면 "sudoers 파일에 없습니다" 오류가 납니다. `exit`로 관리자 계정에 돌아가서 실행합니다.
- 관리자 계정에서 `sudo -u postgres ...`를 실행할 때 `could not change directory to ...` 경고가 나오면 무시해도 됩니다(postgres 계정이 지금 폴더를 못 읽는다는 뜻). `cd /tmp`를 한 뒤 실행하면 나오지 않습니다.
- 소스는 `/home/javaboard/javaboard`에 받습니다(2). 관리자 계정은 이 폴더의 파일을 `sudo`로만 읽을 수 있으므로, 관리자 명령에는 전체 경로를 씁니다.

### 1.2 git 설치

소스를 받고(2) 업데이트할 때(10) 씁니다.

> 실행 계정: **[관리자]**

```bash
sudo apt update
sudo apt install -y git
```

설치 확인:

```bash
git --version
```

### 1.3 Java 25 설치

javaboard는 Java 25로 빌드하고 실행합니다. PostgreSQL보다 먼저 설치합니다.

> 실행 계정: **[관리자]**

```bash
sudo apt install -y openjdk-25-jdk-headless
```

- 화면이 없는 서버는 `-headless`로 충분합니다. 데스크톱 PC는 `openjdk-25-jdk`도 됩니다.
- 배포판 패키지에 Java 25가 없으면 [Adoptium Temurin 25](https://adoptium.net/temurin/releases/?version=25)를 설치합니다.

설치 확인(`25`로 시작해야 합니다, 어느 계정이든):

```bash
java -version
```

[관리자] Java가 여러 개 있으면 25를 기본으로 고릅니다:

```bash
sudo update-alternatives --config java
```

[javaboard] `./gradlew`는 `JAVA_HOME`이 있으면 그 Java를 씁니다. 다른 버전을 가리키면 25로 바꿉니다(예: `export JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64`, `javaboard` 계정의 `~/.bashrc`에 넣어 둠).

### 1.4 Gradle

Gradle은 설치하지 않습니다(계정 작업 없음). 저장소의 `./gradlew`(Windows는 `gradlew.bat`)가 처음 실행할 때 맞는 버전의 Gradle을 받아 사용자 폴더(`~/.gradle`)에 둡니다. 그래서 첫 빌드에는 인터넷 연결(services.gradle.org, Maven 저장소)이 필요하고 몇 분 걸릴 수 있습니다. 이미 설치된 `gradle` 명령은 버전이 달라 쓰지 않습니다.

### 1.5 나머지 프로그램 설치

PostgreSQL(Ubuntu 26.04는 18):

> 실행 계정: **[관리자]**

```bash
sudo apt install -y postgresql
```

PostgreSQL 버전 확인(13 이상이면 됩니다):

```bash
psql --version
```

[관리자] 서버 시계 동기화 확인(`System clock synchronized: yes`가 아니면 `sudo timedatectl set-ntp true`):

```bash
timedatectl status
```

## 2. 소스 받기

> 실행 계정: **[javaboard]** — 관리자 계정이라면 먼저 `sudo -iu javaboard`로 바꿉니다. 홈 폴더(`/home/javaboard`)에 받습니다.

```bash
git clone https://github.com/2cpukr/javaboard.git
```

```bash
cd javaboard
```

## 3. 데이터베이스 준비

빈 데이터베이스와 계정만 만들면 됩니다. 테이블은 앱이 처음 기동할 때 Flyway 마이그레이션(`src/main/resources/db/migration`)으로 만듭니다.

> 실행 계정: **[관리자]** — `javaboard` 계정에서는 `sudo`를 쓸 수 없으므로 `exit`로 돌아와서 합니다.

psql을 **명령 기록을 남기지 않게** 엽니다. psql은 입력한 명령을 홈 폴더의 `.psql_history`에 저장하기 때문입니다.

```bash
cd /tmp
sudo -u postgres env PSQL_HISTORY=/dev/null psql
```

psql에서 계정과 데이터베이스를 만듭니다. **비밀번호는 SQL에 쓰지 않습니다.**

```sql
CREATE USER app_user;
CREATE DATABASE app_db OWNER app_user ENCODING 'UTF8' LC_COLLATE 'C.UTF-8' LC_CTYPE 'C.UTF-8' TEMPLATE template0;
```

비밀번호는 `\password`로 정합니다. 화면에 두 번 입력하며, psql이 암호화해서 보내므로 평문이 명령 기록·서버 로그 어디에도 남지 않습니다. 값은 4.1의 규칙(영문·숫자 위주)을 따르면 `.env`에 그대로 넣을 수 있습니다.

```sql
\password app_user
\q
```

- 이름은 바꿔도 됩니다. 아래 `.env`의 주소·계정과 맞추기만 하면 됩니다.
- 게시판 글과 로그 테이블은 PostgreSQL 파티션을 씁니다. 그래서 계정이 그 데이터베이스의 테이블을 만들 수 있어야 합니다(위처럼 OWNER면 됩니다).
- 검색 속도를 위해 마이그레이션(V35)이 `pg_trgm` 확장을 직접 만듭니다. 검색어에는 3글자 이상인 낱말이 하나는 있어야 합니다. 두 글자만으로도 찾아야 하면 `pg_bigm`을 설치합니다(선택, 부록 C). PostgreSQL 13 이상에서는 데이터베이스 소유자가 만들 수 있으므로 따로 할 일은 없습니다. 확장이 없다는 오류가 나면 contrib 패키지를 설치합니다(배포판에 따라 `postgresql-contrib`).
- `LC_CTYPE`은 UTF-8 로캘(`C.UTF-8`, `ko_KR.UTF-8` 등)이어야 합니다. `C`이면 한글 검색에 인덱스를 쓰지 못해 느려집니다(결과는 같음). `C.UTF-8`이 없는 시스템이면 `locale -a`로 보이는 UTF-8 로캘을 씁니다.

### 3.1 psql·셸 기록에 남은 비밀번호 지우기

`CREATE USER ... PASSWORD '...'`처럼 비밀번호를 SQL에 직접 썼거나, 명령줄에 비밀번호를 쓴 적이 있으면(`psql -c "...PASSWORD..."`, `PGPASSWORD=...`) 기록에 남아 있습니다. 설치가 끝나면 확인하고 지웁니다. 6절에서 넣은 관리자 비밀번호 해시도 psql 기록에 남으므로 같은 방법으로 지웁니다.

psql 기록은 psql을 실행한 계정의 홈 폴더에 있습니다. postgres 계정의 기록은 [관리자], `javaboard` 계정의 기록(6의 psql)은 [javaboard]로 확인합니다.

| psql을 연 방법 | 기록 파일 |
|---|---|
| `sudo -u postgres psql` | postgres 계정 홈의 `.psql_history`(Ubuntu는 보통 `/var/lib/postgresql/.psql_history`) |
| `psql -h 127.0.0.1 -U app_user app_db` 등 내 계정으로 | `~/.psql_history` |

postgres 계정의 기록 파일 위치 확인:

```bash
sudo -u postgres sh -c 'ls -l "$HOME/.psql_history"'
```

비밀번호·해시가 든 줄이 있는지 줄 번호만 봅니다(내용은 출력하지 않음).

```bash
sudo -u postgres sh -c 'grep -niE "password|\\\$2[aby]\\\$" "$HOME/.psql_history" | cut -d: -f1'
```

기록 파일을 통째로 지웁니다(psql 기록만 지워지고 DB에는 영향이 없습니다).

```bash
sudo -u postgres sh -c 'rm -f "$HOME/.psql_history"'
```

```bash
rm -f ~/.psql_history
```

셸 기록도 확인합니다. 비밀번호가 든 명령을 쳤다면 해당 줄을 지우거나 기록을 비웁니다.

```bash
grep -niE "password|PGPASSWORD" ~/.bash_history | cut -d: -f1
```

```bash
history -c && history -w
```

- **기록에 비밀번호가 남았던 적이 있으면 지우는 것만으로 끝내지 말고 비밀번호를 바꾸세요.** 그 사이 백업이나 복사본에 들어갔을 수 있습니다. psql에서 `\password app_user`로 바꾸고 `.env`의 `SPRING_DATASOURCE_PASSWORD`도 바꾼 뒤 재시작합니다.
- PostgreSQL 서버의 `log_statement`가 `all`이나 `ddl`이면 `CREATE USER ... PASSWORD` 문장이 서버 로그에도 남습니다. `\password`를 쓰면 이 문제가 없습니다.

### 3.2 PostgreSQL 설정 (권장)

> 실행 계정: **[관리자]**

PostgreSQL 기본 설정은 아주 작은 서버에 맞춰져 있어, 메모리가 있어도 거의 쓰지 않습니다. 아래 두 단계로 바꿉니다. 먼저 메모리와 상관없는 공통 설정을 넣고, 서버 메모리에 맞는 추천 설정 하나(4·8·16·32GB)를 넣은 뒤 재시작합니다. 추천값은 **앱(javaboard)과 PostgreSQL이 한 서버**에 있는 경우입니다.

1) 공통 설정(SSD 디스크 기준):

```bash
cd /tmp
sudo -u postgres psql <<'SQL'
-- SSD 디스크
ALTER SYSTEM SET random_page_cost = 1.1;
ALTER SYSTEM SET effective_io_concurrency = 200;
-- 쓰기(WAL): 체크포인트를 고르게
ALTER SYSTEM SET checkpoint_completion_target = 0.9;
-- 자동 정리(autovacuum): 조회수·댓글 수처럼 자주 고치는 표가 커지기 전에 자주 정리
ALTER SYSTEM SET autovacuum_vacuum_scale_factor = 0.05;    -- 기본 0.2(행의 20%가 바뀌어야 정리)
ALTER SYSTEM SET autovacuum_analyze_scale_factor = 0.02;   -- 기본 0.1, 통계를 자주 새로
ALTER SYSTEM SET autovacuum_vacuum_cost_limit = 1000;      -- 기본 200(-1), 한 번에 더 많이 정리
-- 느린 쿼리 기록: 1초 넘는 쿼리를 로그에
ALTER SYSTEM SET log_min_duration_statement = '1s';
SQL
```

2-A) 서버 메모리 **4GB** 추천(앱 `-Xmx1g`, DB 몫 약 2.5GB):

```bash
sudo -u postgres psql <<'SQL'
ALTER SYSTEM SET shared_buffers = '640MB';
ALTER SYSTEM SET effective_cache_size = '1800MB';
ALTER SYSTEM SET work_mem = '16MB';
ALTER SYSTEM SET maintenance_work_mem = '256MB';
ALTER SYSTEM SET max_wal_size = '2GB';
ALTER SYSTEM SET max_connections = 50;
SQL
sudo systemctl restart postgresql
```

2-B) 서버 메모리 **8GB** 추천(앱 `-Xmx2g`, 운영체제 여유 약 1GB, DB 몫 약 5GB):

```bash
sudo -u postgres psql <<'SQL'
ALTER SYSTEM SET shared_buffers = '1280MB';
ALTER SYSTEM SET effective_cache_size = '3500MB';
ALTER SYSTEM SET work_mem = '16MB';
ALTER SYSTEM SET maintenance_work_mem = '256MB';
ALTER SYSTEM SET max_wal_size = '2GB';
ALTER SYSTEM SET max_connections = 50;
SQL
sudo systemctl restart postgresql
```

2-C) 서버 메모리 **16GB** 추천(앱 `-Xmx4g`, 운영체제 여유 약 1GB, DB 몫 약 11GB):

```bash
sudo -u postgres psql <<'SQL'
ALTER SYSTEM SET shared_buffers = '3GB';            -- DB 몫의 약 25%. 바꾸면 재시작 필요
ALTER SYSTEM SET effective_cache_size = '8GB';      -- DB 몫의 약 75%(운영체제 캐시 포함, 계획 세울 때만 씀)
ALTER SYSTEM SET work_mem = '32MB';                 -- 정렬·해시 하나마다. 연결 수 × 몇 개만큼 쓸 수 있어 크게 잡지 않음
ALTER SYSTEM SET maintenance_work_mem = '512MB';    -- 색인 만들기, VACUUM
ALTER SYSTEM SET max_wal_size = '4GB';
ALTER SYSTEM SET max_connections = 50;              -- 앱 서버 수 × JAVABOARD_DB_POOL_SIZE(기본 10) + 관리·백업 여유. 바꾸면 재시작 필요
SQL
sudo systemctl restart postgresql
```

2-D) 서버 메모리 **32GB** 추천(앱 `-Xmx6g`, 운영체제 여유 약 2GB, DB 몫 약 24GB):

```bash
sudo -u postgres psql <<'SQL'
ALTER SYSTEM SET shared_buffers = '6GB';
ALTER SYSTEM SET effective_cache_size = '18GB';
ALTER SYSTEM SET work_mem = '32MB';
ALTER SYSTEM SET maintenance_work_mem = '1GB';
ALTER SYSTEM SET max_wal_size = '8GB';
ALTER SYSTEM SET max_connections = 100;             -- 앱 서버를 늘리거나 JAVABOARD_DB_POOL_SIZE를 키울 여유
SQL
sudo systemctl restart postgresql
```

| 서버 메모리 | 앱 `-Xms`·`-Xmx`(8.3) | `shared_buffers` | `effective_cache_size` | `work_mem` | `maintenance_work_mem` | `max_wal_size` | `max_connections` |
|---|---|---|---|---|---|---|---|
| 4GB | 1g | 640MB | 1800MB | 16MB | 256MB | 2GB | 50 |
| 8GB | 2g | 1280MB | 3500MB | 16MB | 256MB | 2GB | 50 |
| 16GB | 4g | 3GB | 8GB | 32MB | 512MB | 4GB | 50 |
| 32GB | 6g | 6GB | 18GB | 32MB | 1GB | 8GB | 100 |

- 앱의 메모리는 8.3 서비스 파일의 `-Xms`·`-Xmx`를 표의 값으로 바꿉니다(예: 16GB면 `-Xms4g -Xmx4g`).
- DB만 있는 서버(앱이 다른 서버)면 `shared_buffers`는 서버 메모리의 25%, `effective_cache_size`는 75%로 둡니다(16GB: 4GB·12GB, 32GB: 8GB·24GB).
- 표에 없는 메모리는 가까운 값의 비율로 맞춥니다. `work_mem`은 메모리를 늘려도 32MB 정도까지만 올립니다.
- 확인: `sudo -u postgres psql -c "SHOW shared_buffers;"`. 바꾼 값은 `postgresql.auto.conf`에 남고, 되돌리려면 `ALTER SYSTEM RESET <이름>;` 뒤 다시 읽거나 재시작합니다.
- HDD면 `random_page_cost`·`effective_io_concurrency`는 기본값(4, 1)으로 둡니다.
- 클라우드 DB(AWS RDS 등)는 `ALTER SYSTEM` 대신 파라미터 그룹에서 같은 이름으로 바꿉니다.
- 이 값은 출발점입니다. 실제 부하에서 [scripts/loadtest](scripts/loadtest/README.md)와 느린 쿼리 로그를 보며 고칩니다. 로그는 `journalctl -u postgresql` 또는 `/var/log/postgresql/`에 있습니다.

## 4. 환경 설정 (`.env`)

> 실행 계정: **[javaboard]** — 소스 폴더(`/home/javaboard/javaboard`)에서 합니다.

프로젝트 루트의 샘플 `.env.bak`을 `.env`로 복사합니다. `.env`는 git에 올라가지 않는 파일입니다. 권한은 좁혀 둡니다.

```bash
cp .env.bak .env
```

```bash
chmod 600 .env
```

내 사이트 저장소([DEVELOPMENT.md](DEVELOPMENT.md) "4")로 실행하면 `.env`는 **사이트 저장소 폴더**에 둡니다(`bootRun`은 실행한 폴더의 `.env`만 읽음). javaboard 폴더에서 만든 `.env`가 있으면 사이트 저장소 폴더로 옮기고(`mv ../javaboard/.env .env && chmod 600 .env`), javaboard 폴더의 `.env`는 남기지 않습니다(비밀번호 사본이 두 곳에 남지 않게). 사이트 저장소의 `.gitignore`에 `.env`가 있는지도 확인합니다.

샘플의 값은 모두 가짜입니다. DB 세 줄은 실제 값으로 바꾸고, 쓸 선택 항목은 줄 앞의 `#`를 지운 뒤 값을 넣습니다. 최소 내용:

```sh
SPRING_DATASOURCE_URL=jdbc:postgresql://127.0.0.1:5432/app_db
SPRING_DATASOURCE_USERNAME=app_user
SPRING_DATASOURCE_PASSWORD=여기에_DB_비밀번호
```

### 4.1 값 작성 규칙 (개발과 운영에서 같은 값이 되게)

같은 `.env`를 세 곳이 **서로 다른 규칙으로** 읽습니다.

- `./gradlew bootRun`: 줄을 `=` 앞뒤로 나눠 그대로 씁니다(따옴표·역슬래시도 값에 들어감).
- 운영의 systemd `EnvironmentFile`(8.3): 따옴표를 벗기고, 역슬래시를 이스케이프로 해석하고, 줄 끝 `\`는 다음 줄과 잇습니다.
- 셸에서 불러오기(`. ./.env`): 공백에서 끊고 `$`를 변수로 바꿉니다.

그래서 아래처럼 쓰면 세 곳 모두 같은 값이 됩니다.

- 한 줄에 `이름=값` 하나씩 씁니다. 주석은 줄 맨 앞의 `#`로만 씁니다.
- 따옴표와 `export`는 쓰지 않습니다.
- **비밀번호·키 값에는 영문·숫자와 `- _ . : / + = @`만 씁니다.** 역슬래시(`\`), 따옴표(`"` `'`), 백틱, 공백, `$`, `#`는 쓰지 않습니다.

| `.env`의 줄 | `bootRun` | systemd |
|---|---|---|
| `X=back\slash` | `back\slash` | `backslash` |
| `X="quoted"` | `"quoted"` | `quoted` |
| `X=abc+/=def==` | `abc+/=def==` | `abc+/=def==` (같음) |

값을 직접 정할 수 있으면 안전한 값으로 만듭니다(DB 비밀번호 등).

```bash
openssl rand -base64 32
```

기호가 걱정되면 영문·숫자만 나오는 `openssl rand -hex 32`를 씁니다.

받은 값에 특수문자가 있어 바꿀 수 없을 때:

- Gmail 앱 비밀번호는 보이는 공백을 빼고 붙여 씁니다.
- 그 밖의 값은 가능하면 그 서비스에서 비밀번호를 다시 만듭니다.
- 꼭 써야 하면 **운영 파일(`/opt/javaboard/.env`)에만** systemd 규칙으로 적습니다: 값 전체를 큰따옴표로 감싸고, 값 안의 `\`는 `\\`로, `"`는 `\"`로 씁니다. 이 운영 파일은 `bootRun`에 그대로 쓰지 않습니다(따옴표까지 값이 됨).

규칙에 맞지 않는 항목을 **이름만** 찾는 명령입니다(값은 출력하지 않음). `.env`를 만들거나 운영 서버로 옮긴 뒤 실행해 아무것도 나오지 않으면 됩니다.

```bash
grep -nE '^[A-Za-z_][A-Za-z0-9_]*=.*[\\"'"'"'`$ #]' .env | cut -d= -f1
```

### 4.2 선택 항목

| 환경변수 | 기본값 | 설명 |
|---|---|---|
| `SPRING_PROFILES_ACTIVE` | | 운영 서버는 `prod`. 세션 쿠키를 Secure로 두고, 프록시의 `X-Forwarded-*`를 믿습니다 |
| `SERVER_ADDRESS` | `prod`는 `127.0.0.1`, 아니면 모든 주소 | 앱이 접속을 받을 주소. `prod`는 같은 서버의 nginx만 접속합니다. nginx가 다른 컴퓨터에 있으면 `0.0.0.0`으로 두고 방화벽으로 그 컴퓨터만 허용합니다(8.4) |
| `JAVABOARD_PROXY_SECRET` | | nginx와 앱만 아는 값(32자 이상, `openssl rand -hex 32`). 넣으면 이 값을 함께 보낸 요청의 `X-Forwarded-*`(방문자 IP)만 믿습니다. 여러 사람이 계정을 쓰는 서버나 `SERVER_ADDRESS`를 연 서버는 꼭 넣습니다(8.4 "방문자 IP 속이기 막기") |
| `JAVABOARD_STORAGE_TIME_ZONE` | `Asia/Seoul` | DB에 저장하는 시각의 시간대입니다. 서버 시간대와 무관합니다. **데이터가 생긴 뒤에는 바꾸지 마세요**(기존 행 변환 필요) |
| `JAVABOARD_ATTACHMENT_UPLOAD_DIR` | `./data/attachments` | 첨부 파일·편집기 이미지 폴더 |
| `JAVABOARD_BANNER_UPLOAD_DIR` | `./data/banners` | 배너·팝업 이미지, 사이트 아이콘 폴더 |
| `JAVABOARD_FILE_CLEANUP_MAX_PERCENT` | `10` | 쓰는 곳이 없는 업로드 파일을 지우는 청소(첨부 일요일 04:50, 배너·팝업 이미지 매일 04:40)가 한 번에 지울 수 있는 비율(%). 넘으면(10개 이하는 제외) 지우지 않고 관리자에게 알립니다. 보통은 다른 DB나 옛 백업에 연결된 것이니 DB부터 확인하세요. `100`이면 제한 없음 |
| `JAVABOARD_LEVEL_ICON_DIR` | `./data/level-icons` | 회원 레벨 아이콘·닉네임 아이콘 폴더 |
| `JAVABOARD_MEMBER_LEDGER_FILE` | `./member-ledger.tsv` | 탈퇴·파기 기록 파일(회원 번호·종류·시각만, 30일). DB를 백업에서 되살리면 서버가 켜질 때 이 기록대로 다시 탈퇴·파기합니다. 백업·복원하는 폴더(`data`) **밖에** 둡니다(8.7) |
| `JAVABOARD_CUSTOM_DIR` | `./custom` | 내 사이트 화면 폴더. 같은 경로의 템플릿·`/site-ui` 파일이 기본 파일 대신 쓰입니다(관리자 화면 제외). 운영은 절대 경로 권장, 바꾼 뒤에는 재시작. [DEVELOPMENT.md](DEVELOPMENT.md) |
| `JAVABOARD_DB_POOL_SIZE` | `10` | 서버가 열어 두는 DB 연결 수. 5개에 하나(10이면 2개)는 이미 연결을 쓰는 요청이 하나 더 쓸 몫으로 남겨 두고, 나머지가 모두 쓰이면 다음 요청은 차례를 기다립니다(최대 5초 뒤 오류). 느린 쿼리나 잠금이 연결을 계속 잡지 못하게 쿼리 시간 제한과 잠금 대기 제한이 걸려 있습니다(관리자 사이트 설정 `db.statement_timeout_seconds` 30초, `db.lock_timeout_seconds` 10초). DB 서버 CPU가 남는데 요청이 대기하면 늘리고(코어 수 × 2~4 정도, 고르는 법과 메모리별 예는 [FAQ](FAQ.md#db-연결-수는-몇-개로-하고-어디서-바꾸나요)), 부하 테스트([scripts/loadtest](scripts/loadtest/README.md))로 확인합니다. 서버 여러 대면 대수 × 값이 PostgreSQL `max_connections`보다 작아야 합니다 |
| `JAVABOARD_SETTINGS_CACHE_TTL` | `60s` | 사이트 설정과 게시판 설정을 메모리에 두는 시간. 관리자 화면에서 바꾸면 그 서버에는 바로 반영되므로, 이 시간은 다른 서버에서 바꾼 것이나 DB에서 직접 고친 것이 늦게 보이는 한도입니다. 서버가 한 대면 `1d`처럼 길게 해도 됩니다 |
| `JAVABOARD_PRESENCE_STORE` | `db` | 현재 접속자 저장소: `db` 또는 `redis` |
| `SPRING_DATA_REDIS_HOST` / `_PORT` / `_PASSWORD` | `127.0.0.1` / `6379` / | `redis`일 때만 |
| `JAVABOARD_OAUTH_*` | | SNS 로그인 키. 넣은 SNS만 버튼이 나옵니다. `JAVABOARD_OAUTH_KAKAO_ADMIN_KEY`는 카카오의 연결 끊기 알림을 받고, 탈퇴한 회원의 카카오 연결을 끊을 때(부록 E) |
| `JAVABOARD_FCM_CREDENTIALS_FILE` | | 회원 앱 푸시 알림. Firebase 콘솔(프로젝트 설정 → 서비스 계정 → 새 비공개 키)에서 받은 JSON 키 파일의 경로. 비우면 푸시는 없고 알림은 앱 목록에만 쌓입니다. 경로가 틀리면 서버가 시작하지 않습니다. 키 파일은 `.p8`처럼 서버에만 두고 따로 백업합니다 |
| `JAVABOARD_GA_CLIENT_ID` | | 관리자 **구글 애널리틱스** 화면이 숫자를 읽으려고 구글 계정과 연결할 때 쓰는 클라이언트 ID. 비우면 그 화면에 연결 안내만 나옵니다. 서버가 `oauth2.googleapis.com`, `analyticsdata.googleapis.com`, `analyticsadmin.googleapis.com`(443)으로 나갈 수 있어야 합니다. [설정 방법](manual/stats.md#구글-애널리틱스) |
| `JAVABOARD_GA_CLIENT_SECRET` | | 위 클라이언트의 비밀값. DB에 둔 연결 정보도 이 값으로 암호화하므로, 바꾸면 그 화면에서 다시 연결합니다. |
| `JAVABOARD_RESEND_API_KEY`, `JAVABOARD_RESEND_WEBHOOK_SECRET` | | [Resend](https://resend.com)로 메일을 보낼 때의 API 키와, 되돌아온 메일을 받을 때의 웹훅 서명 키(`whsec_`로 시작). 만드는 법은 [4.4](#44-메일-서비스-resend-brevo) |
| `JAVABOARD_BREVO_SMTP_LOGIN`, `JAVABOARD_BREVO_SMTP_KEY`, `JAVABOARD_BREVO_WEBHOOK_TOKEN` | | [Brevo](https://www.brevo.com)로 메일을 보낼 때의 SMTP 로그인과 SMTP 키, 되돌아온 메일을 받을 때의 토큰. 만드는 법은 [4.4](#44-메일-서비스-resend-brevo) |
| `JAVABOARD_MAIL_PASSWORD` | | Resend·Brevo가 아닌 다른 메일 서버의 SMTP 비밀번호. **여기에만** 둡니다(관리자 화면에서 넣거나 보이지 않음). Gmail은 계정 비밀번호가 아니라 앱 비밀번호를 씁니다. 서버 주소·포트·아이디·연결 보안·보내는 주소·사이트 주소는 관리자 **메일 설정** 화면에서만 정합니다. 메일이 설정되기 전에는 아이디·비밀번호 찾기가 "준비 중"이고 가입 이메일 인증을 켤 수 없습니다(찾기 메일은 인증된 이메일로만 감). 사이트 주소는 메일 안의 링크, 앱 공유 주소, AI 연결(MCP) OAuth 주소에도 씁니다 |
| `JAVABOARD_EMAIL_DOMAIN_CHECK` | `true` | 가입하거나 이메일을 바꿀 때 `@` 뒤 도메인이 메일을 받는 곳인지 서버의 DNS로 확인합니다. DNS가 답하지 않으면 통과시킵니다. 서버의 DNS가 바깥 도메인을 모르는 폐쇄망이면 `false`로 끕니다(그대로 두면 가입이 막힘) |
| `JAVABOARD_TELEGRAM_BOT_TOKEN` | | 긴급 알림용 텔레그램 봇 토큰(BotFather에서 봇을 만들면 받음). **여기에만** 둡니다. 비우면 긴급 알림을 보내지 않습니다. 받는 사람과 알림 종류는 최고 관리자가 관리자 **긴급 알림** 화면에서 정합니다. 서버가 `api.telegram.org`(443)로 나갈 수 있어야 합니다 |
| `JAVABOARD_OPENAI_API_KEY`, `JAVABOARD_DEEPSEEK_API_KEY`, `JAVABOARD_CLAUDE_API_KEY` | | 링크 AI 요약, AI 광고 글 찾기, AI 답 보기에 쓰는 AI의 키. 쓸 것만 넣고 **여기에만** 둡니다. 관리자 "AI 링크 요약" 화면이나 게시판 설정의 "AI로 광고 글 찾기"를 켜야 쓰고, 어느 모델을 쓸지는 "AI 설정" 화면에서 고릅니다. 켜면 글에 올라온 링크가 가리키는 페이지의 글(AI 답 보기는 게시글, AI 광고 글 찾기는 게시글과 켜면 댓글과 사진도)이 그 AI로 갑니다 |
| `JAVABOARD_OPENAI_MODEL`, `JAVABOARD_OPENAI_URL`, `JAVABOARD_DEEPSEEK_MODEL`, `JAVABOARD_DEEPSEEK_URL`, `JAVABOARD_CLAUDE_MODEL`, `JAVABOARD_CLAUDE_URL` | `gpt-6-luna`, `deepseek-flash`, `claude-haiku-5-5`와 각 회사 주소 | 주소를 바꿀 때만 넣습니다. 모델은 관리자 "AI 설정" 화면에서 더하고 고르며, 여기의 모델은 그 화면에서 저장하기 전의 처음 목록에만 쓰입니다. OpenAI 주소에는 같은 방식(chat completions)을 받는 다른 AI도 됩니다 |
| `JAVABOARD_EMBEDDING_MODEL`, `JAVABOARD_EMBEDDING_URL`, `JAVABOARD_EMBEDDING_API_KEY`, `JAVABOARD_EMBEDDING_PRICE` | `text-embedding-3-small`, OpenAI 주소, (설명 참고), `0.02` | "AI 답 보기"가 글의 뜻을 숫자로 바꾸는 데 쓰는 모델(부록 F). 다른 것으로 바꿀 때만 넣습니다. 키를 넣지 않으면 이 주소와 `JAVABOARD_OPENAI_URL`이 같을 때만 `JAVABOARD_OPENAI_API_KEY`를 쓰고, 다르면 키 없이 보냅니다(OpenAI 주소인데 키가 없으면 벡터를 만들지 않음). OpenAI가 아니면 숫자 1,024개를 주는 모델이어야 하고, 모델을 바꾸면 켠 게시판의 글을 모두 다시 보냅니다. 값은 100만 토큰에 몇 달러인지(어림에만 씀) |
| `JAVABOARD_OTP_ENCRYPTION_KEY` | | 관리자 OTP 비밀값을 암호화하는 키. `openssl rand -base64 32`로 만든 값을 넣습니다. 없으면 OTP를 켤 수 없습니다. **DB와 따로 백업하세요**(키를 잃으면 등록된 OTP를 모두 다시 등록해야 합니다). 한 번 정한 뒤에는 바꾸지 않습니다 |
| `JAVABOARD_ADMIN_GITHUB_CLIENT_ID`, `JAVABOARD_ADMIN_GITHUB_CLIENT_SECRET` | | 관리자 2단계 인증을 OTP 앱 대신 GitHub 계정으로 하게 할 때 쓰는 GitHub OAuth 앱 값(부록 A "GitHub 계정으로 확인"). 없으면 GitHub 방법은 쓸 수 없고, 관리자 화면 위의 **GitHub**를 누르면 최고 관리자에게 설정 순서가 나옵니다 |
| `JAVABOARD_OTP_DISABLED` | `false` | `true`면 OTP 확인을 모두 건너뜁니다(GitHub 확인도). 관리자가 휴대폰을 잃었는데 초기화해 줄 다른 최고 관리자가 없을 때만 쓰고, 해결한 뒤 지우고 재시작합니다 |
| `JAVABOARD_ADMIN_PATH` | | 관리자 주소를 숨기는 비밀 경로(영문·숫자·`-`·`_` 8~64자). 넣으면 관리자 화면(과 화면이 쓰는 `/api/admin` 요청)이 `/<값>/` 아래에서만 열리고 원래 `/admin`은 404입니다. 관리자 주소는 `/<값>/admin`(로그인 전이면 `/<값>/admin/login`으로 감)입니다(부록 B) |
| `JAVABOARD_ADMIN_ALLOWED_IPS` | | 관리자 주소에 들어올 수 있는 IPv4 주소·대역, 쉼표로 구분(예: `203.0.113.7, 198.51.100.0/24`). 그 밖의 주소는 404. 비우면 모든 주소(부록 B) |
| `JAVABOARD_ADMIN_INFO_VIEWS_PER_HOUR`, `JAVABOARD_ADMIN_INFO_VIEWS_PER_DAY` | `30`, `240` | 관리자 한 명이 "정보 조회"로 볼 수 있는 회원 수(1시간, 하루, 탈퇴 회원과 로그 화면의 "개인정보 보기" 포함, 1 이상). 넘으면 정보 조회만 막히고 긴급 알림이 갑니다. 빼앗긴 관리자 계정이 늘릴 수 없게 여기서만 바꿉니다 |
| `JAVABOARD_TURNSTILE_DISABLED` | `false` | `true`면 Cloudflare Turnstile 확인을 서버에서 끕니다. 잘못된 키로 관리자도 들어가지 못할 때 비상용입니다 |

- 서비스 화면에 보이는 시간대는 설치 후 관리자 화면의 사이트 설정 `site.time_zone`(기본 `Asia/Seoul`)에서 정합니다.

### 4.3 업로드 파일이 저장되는 곳

올린 파일은 DB가 아니라 서버 디스크의 폴더에 저장됩니다. DB에는 원래 파일 이름, 크기, 어느 글의 파일인지 같은 정보만 남습니다. 폴더는 종류별로 세 개이고, 4.2의 환경변수로 바꿉니다.

| 저장되는 파일 | 기본 폴더(개발) | 운영 예(8.2) | 환경변수 | 누가 받을 수 있나 |
|---|---|---|---|---|
| 게시글 첨부 파일, 웹편집기 이미지 | `./data/attachments` | `/opt/javaboard/data/attachments` | `JAVABOARD_ATTACHMENT_UPLOAD_DIR` | 권한이 있는 사람만: 이미지는 그 글을 읽을 권한, 파일 받기는 읽기와 다운로드 권한(앱이 확인한 뒤 보냄) |
| 배너·팝업 이미지, 사이트 아이콘(파비콘) | `./data/banners` | `/opt/javaboard/data/banners` | `JAVABOARD_BANNER_UPLOAD_DIR` | 누구나(공개 이미지) |
| 회원 레벨 아이콘, 닉네임 아이콘 | `./data/level-icons` | `/opt/javaboard/data/level-icons` | `JAVABOARD_LEVEL_ICON_DIR` | 누구나(공개 이미지) |

- 파일은 올린 이름이 아니라 서버가 정한 무작위 이름으로 저장됩니다. 첨부 파일의 원래 이름은 받을 때의 파일 이름으로만 씁니다.
- 폴더는 웹 서버가 바로 내보내는 곳이 아닙니다. 모든 파일은 앱을 거쳐 나갑니다.
- 상대 경로(`./data/...`)는 앱을 실행한 폴더 기준입니다. 개발 PC에서는 프로젝트 폴더 아래 `data/`(git에 올라가지 않음)에 생깁니다. 운영에서는 절대 경로를 씁니다.
- 폴더는 실행 계정(`javaboard`)이 쓸 수 있어야 합니다(8.2의 `chown`).
- 업로드 폴더는 DB와 함께 백업합니다(8.7). DB만 복원하면 글은 있는데 파일이 없는 상태가 됩니다.
- 서버가 여러 대면 모든 서버가 같은 폴더를 봐야 하므로 공유 저장소를 씁니다(8.8).

### 4.4 메일 서비스 (Resend, Brevo)

직접 메일 서버를 돌리지 않고 메일을 보내는 방법입니다. 둘 다 무료로 시작할 수 있고(Resend 하루 100통, Brevo 하루 300통), 하나만 쓰거나 둘을 함께 쓸 수 있습니다. 함께 쓰면 하나가 안 되거나 하루 한도를 다 썼을 때 다른 하나가 대신 보냅니다.

1. 가입하고 내 도메인을 등록합니다. 서비스가 보여 주는 DNS 값(SPF·DKIM 등)을 도메인을 산 곳의 DNS 설정에 그대로 넣고 "확인됨"이 될 때까지 기다립니다. 둘을 함께 쓰면 두 서비스의 값을 모두 넣습니다.
2. 보내기 키를 만들어 `.env`에 넣습니다.
   - Resend: API Keys에서 만든 키를 `JAVABOARD_RESEND_API_KEY`에. 권한은 보내기만(Sending access)이면 됩니다.
   - Brevo: SMTP & API 화면의 로그인을 `JAVABOARD_BREVO_SMTP_LOGIN`에, 거기서 만든 **SMTP 키**(API 키가 아님)를 `JAVABOARD_BREVO_SMTP_KEY`에.
3. 되돌아온 메일(없는 주소, 꽉 찬 메일함)의 이유를 받으려면 웹훅을 만듭니다. 사이트가 인터넷에서 `https://`로 열려야 합니다. 적을 주소는 관리자 **메일 설정**의 "주소 복사"로 복사합니다.
   - Resend: Webhooks에서 주소를 넣고 `email.bounced`를 고릅니다. 만든 뒤 보이는 서명 키(Signing Secret)를 `JAVABOARD_RESEND_WEBHOOK_SECRET`에.
   - Brevo: 거래 메일(Transactional)의 웹훅에서 주소를 넣고 인증은 **Token**을 고릅니다. 토큰은 `openssl rand -hex 32`로 만들어 그 칸과 `JAVABOARD_BREVO_WEBHOOK_TOKEN`에 똑같이 넣습니다. 이벤트는 hard bounce, soft bounce, blocked, invalid email을 고릅니다.
4. 재시작한 뒤 관리자 **메일 설정**에서 쓸 서비스와 보내는 주소(등록한 도메인의 주소, 주소만 적으면 보낸 사람은 사이트 제목), 사이트 주소를 저장하고 **시험**으로 보내 봅니다.

- 서버가 `smtp.resend.com`, `smtp-relay.brevo.com`의 587 포트로 나갈 수 있어야 합니다.
- Brevo 시험이 로그인 실패(525)면 Brevo의 보안 설정에서 서버의 공인 IP를 허용하거나 IP 확인을 끕니다. 집 인터넷은 IP가 바뀔 수 있습니다.
- 한도는 요금제에 맞게 메일 설정에서 고칩니다. 세는 하루는 한국 시간 오전 9시에 바뀝니다.

## 5. 실행해 보기 (개발·확인용)

> 실행 계정: **[javaboard]**

```bash
./gradlew bootRun
```

- `bootRun`은 `.env`를 자동으로 읽습니다.
- 처음 기동할 때 마이그레이션을 모두 적용하고 기본 설정, 관리자 메뉴, 회원 레벨 1~10을 넣습니다.
- `Started JavaboardApplication`이 보이면 [http://localhost:8080](http://localhost:8080)에서 사이트가 열립니다.
- 다른 PC에서는 `http://<서버 IP>:8080`으로 엽니다. nginx와 SSL은 없어도 됩니다(`prod`가 아니면 HTTP로 로그인됨). 방화벽(`ufw`)을 켰다면 내부망에만 8080을 엽니다(8.4 "시험 서버" 가.).
- 서버는 IPv4로만 동작합니다(감사 로그의 IP를 IPv4로 남기기 위해).

`.env`를 읽어 들인 셸에서는 `./gradlew test`를 실행하지 마세요. 테스트가 실제 DB를 지울 수 있습니다. 테스트는 DB 없이 돌아갑니다.

## 6. 첫 관리자 만들기

기본 관리자 계정은 자동으로 만들지 않습니다(누구나 아는 기본 비밀번호가 생기지 않게). 설치한 뒤 명령 한 줄로 첫 최고 관리자를 만듭니다.

> 실행 계정: **[javaboard]** — 소스 폴더(`~/javaboard`, 내 사이트 저장소를 쓰면 그 폴더)에서, `.env`를 채운 뒤(4).

1. 명령을 실행합니다. 처음이면 테이블도 이때 만들어집니다. 사이트가 켜져 있어도 됩니다(이 명령은 포트를 열지 않음).

   ```bash
   ./create-admin.sh
   ```

   준비하는 동안(1분쯤, 처음이면 더) Gradle의 진행 줄이 보이다가 없어지고 `아이디:`를 묻습니다. 켜질 때의 로그는 나오지 않고 오류만 나옵니다.

   ```text
   == 준비합니다. 보통 1분 안에 끝나고, 처음이면 더 걸립니다. 끝나면 아이디부터 묻습니다.
   첫 최고 관리자를 만듭니다.
   아이디: myadmin
   닉네임(글과 댓글에 보이는 이름): 운영자
   비밀번호:
   비밀번호 확인:
   최고 관리자 'myadmin'을(를) 만들었습니다. /admin/login 에서 로그인하세요.
   ```

   jar로 운영 중이면(8) 서비스와 같은 환경변수로 `java -jar javaboard.jar --create-admin`을 실행해도 같습니다.

2. 묻는 대로 아이디, 닉네임, 비밀번호, 비밀번호 확인을 입력합니다. 닉네임은 글과 댓글에 보이는 이름이라 아이디와 달라야 합니다. 아이디·비밀번호 규칙은 회원과 같습니다(비밀번호 8자 이상, 영문·숫자·특수문자 포함). 틀리면 다시 묻고, 3번 틀리면 만들지 않고 끝납니다. 비밀번호는 입력해도 화면에 아무것도 보이지 않습니다. 그대로 입력하고 Enter를 누르세요. 값은 명령줄에 쓰지 않으므로 셸 기록에 남지 않습니다.

3. "최고 관리자 '아이디'을(를) 만들었습니다."가 나오면 [관리자 로그인 화면](http://localhost:8080/admin/login)에서 로그인합니다. `/admin`으로 열어도 로그인 전이면 로그인 화면, 로그인했으면 대시보드로 갑니다(`JAVABOARD_ADMIN_PATH`를 넣었다면 `/<값>/admin`).

4. 로그인되면 `create-admin.sh`를 지웁니다. 설치할 때 한 번만 쓰는 파일입니다.

   ```bash
   rm ~/javaboard/create-admin.sh
   ```

   내 사이트 저장소를 쓰면 그 폴더의 것도 지웁니다(예: `rm ~/2cpu-custom/create-admin.sh`). 지워도 `git pull`과 `update-build.sh`는 그대로 됩니다. 업데이트에서 이 파일이 바뀌면 `git pull`이 다시 만들 수 있는데, 그때 또 지우면 됩니다. DB를 비우고 처음부터 다시 설치하려면 그 폴더에서 `git checkout create-admin.sh`로 되살립니다.

이 명령은 **최고 관리자가 하나도 없을 때만** 만듭니다. 이미 있으면 "최고 관리자가 이미 있어 만들지 않았습니다."라고 알리고 오류 없이 끝나므로, 서버에 들어올 수 있는 다른 사람이 실행해도 기존 관리자를 바꾸거나 더하지 못합니다. 그 뒤의 관리자는 관리자 화면 "관리자 관리"에서 더합니다.

`./gradlew bootRun --args=--create-admin`으로도 만들 수 있지만(윈도우 등), 물음 아래에 Gradle의 진행 줄이 함께 보이고 입력한 비밀번호가 화면에 보입니다.

참고:

- 관리자는 `/admin/login`에서만 로그인합니다. 회원 로그인 화면(`/login`)은 관리자 계정을 받지 않습니다.
- 최고 관리자는 모든 메뉴를 쓸 수 있습니다. 다른 관리자는 관리자 화면 "관리자 관리"에서 추가하고 메뉴 권한을 줍니다.
- 비밀번호는 문서, 채팅, 커밋 어디에도 남기지 마세요.

## 7. 설치 후 첫 설정

관리자 화면에서 아래 순서로 설정하면 사이트를 쓸 수 있습니다.

1. **사이트 설정** (`/admin/settings`): 사이트 제목(`site.title`)·설명(`site.description`), 서비스 시간대(`site.time_zone`), 언어(`site.language`)
2. **약관·방침** (`/admin/policies`): 이용약관·개인정보처리방침·개인정보 수집·이용 동의 본문. 회원가입에 필요합니다. 처음 쓸 본문은 [docs/policies](docs/policies/README.md)의 견본을 붙여 넣고 `[대괄호]`를 사이트에 맞게 고칩니다(법률 자문이 아닌 견본)
3. **게시판 그룹 → 게시판 관리**: 게시판을 만들고 "권한"에서 목록·읽기·글쓰기 등을 정합니다. 공지는 게시판 행의 "공지"에서 정할 수 있습니다
4. **회원 레벨**: 레벨 이름·아이콘, 최고 레벨
5. 필요하면 SNS 로그인 키(`.env`), 배너, 금지어, 작성 제한, 포인트
6. 필요하면 **봇 차단** (`/admin/bot-block`)의 Cloudflare Turnstile: Cloudflare 대시보드(Turnstile)에서 사이트를 추가해 받은 사이트 키·비밀 키를 넣고, 확인할 곳(회원가입·로그인·아이디·비밀번호 찾기·관리자 로그인·쓰기·비회원 상담 문의·사이트 첫 방문(늘 또는 바쁠 때만))과 다시 확인할 시간을 고른 뒤 "사용"을 켭니다. 서버가 `https://challenges.cloudflare.com`으로 나가는 HTTPS 연결이 필요합니다(막혀 있으면 회원가입·관리자 로그인은 "잠시 후 다시 시도"로 막고, 나머지는 잠깐 통과시키며 보안 로그에 남깁니다. 곳은 봇 차단 화면의 "Cloudflare 장애 때 통과시킬 곳"에서 바꿉니다)
7. 메일(아이디·비밀번호 찾기, 가입 이메일 인증): Resend나 Brevo를 쓰면 [4.4](#44-메일-서비스-resend-brevo)대로, 다른 메일 서버를 쓰면 SMTP 비밀번호만 `.env`의 `JAVABOARD_MAIL_PASSWORD`에 넣고 재시작한 뒤, 최고 관리자가 **메일 설정** (`/admin/mail`)에서 쓸 서비스(다른 메일 서버면 그 주소·포트·아이디·연결 보안), 보내는 주소, 사이트 주소를 저장하고 "시험"으로 확인합니다(실패하면 무엇을 고치면 되는지와 메일 서버의 답이 보입니다). 서버가 메일 서버로 나가는 연결(587 또는 465 포트)이 필요합니다. 가입 이메일 인증을 켜면 새 회원은 레벨 1로 시작하고 메일의 링크로 인증하면 레벨 2가 됩니다. 인증 메일 제목·본문은 같은 화면에서 씁니다. 아이디·비밀번호 찾기는 인증한 이메일(SNS가 확인한 SNS 가입 이메일 포함)로만 보내므로, 가입 이메일 인증을 켜 두는 것을 권합니다
   - 메일이 스팸함으로 가지 않게 보내는 도메인에 SPF·DKIM·DMARC를 설정하고, 가능하면 개인 메일 계정 대신 거래 메일 서비스(Resend, Brevo 등)를 씁니다
   - 하루에 보낸 인증·찾기 메일이 500통(사이트 설정 `mail.daily_alert`)에 닿으면 관리자 알림이 옵니다. 메일은 계속 보내므로, 메일 서비스의 하루 한도가 있으면 그보다 낮게 정합니다
8. 필요하면 **관리자 OTP**(2단계 로그인, 설치 때는 꺼져 있음): [부록 A](#부록-a-관리자-otp-2단계-로그인)의 순서대로 켭니다. 운영 전환 때는 켜는 것을 권장합니다(9.2)

## 8. 운영 서버 배포

### 8.0 내 계정에서 켜고 업데이트하기 (sudo 없음)

호스팅이나 내 PC처럼 자기 계정만 쓰는 곳에서는 소스 폴더(내 사이트 저장소를 쓰면 그 폴더)에서 스크립트 두 개로 켜고 업데이트합니다. `sudo`, systemd, `/opt`는 쓰지 않습니다. DB(3)와 `.env`(4)는 먼저 준비합니다.

```bash
./update-build.sh
```

```bash
./update-switch.sh
```

- `update-build.sh`는 받은 코드를 GitHub와 견주어 본 뒤(10.1 "받은 코드 확인") 새 jar를 만들기만 합니다. 켜져 있는 사이트는 그대로입니다. 보통 1분 안에 끝나고, 처음이면 더 걸립니다(그동안 화면이 멈춘 듯해도 진행 중).
- `update-switch.sh`는 이 폴더의 `.env`와 새 jar로 사이트를 켭니다. 이미 켜져 있으면 멈추고, DB를 백업하고, 새 jar로 바꿔 켭니다. 창을 닫거나 로그아웃해도 계속 켜져 있습니다. 새로 빌드하지 않고 다시 실행하면 다시 켜기만 합니다(`.env`를 바꾼 뒤).
- 올린 파일(`data/`)은 bootRun 때와 같은 폴더를 씁니다. 나머지는 이 계정만 볼 수 있는 `run/` 폴더에 있고 git에 올라가지 않습니다: 쓰고 있는 `javaboard.jar`, 바로 전 `javaboard.jar.prev`, 로그 `logs/`(7일), 백업 `backup/`(DB 30일, 올린 파일 7일).
- 포트는 8080입니다. 다른 사람과 함께 쓰는 서버에서 겹치면 `.env`에 `SERVER_PORT=다른번호`를 넣습니다. bootRun으로 켜 둔 사이트가 있으면 먼저 끕니다.
- 메모리는 컴퓨터의 4분의 1까지 씁니다. 정하려면 `.env`에 `JDK_JAVA_OPTIONS=-Xmx2g`처럼 넣습니다.

| 명령 | 하는 일 |
|---|---|
| `./update-switch.sh --stop` | 끄기 |
| `./update-switch.sh --start` | 마지막에 쓰던 버전으로 다시 켜기(컴퓨터를 껐다 켠 뒤) |
| `./update-switch.sh --backup` | 지금 DB와 올린 파일을 백업하기(사이트는 켜 둔 채로, 매일 백업용) |
| `./update-switch.sh --no-backup` | DB를 백업하지 않고 바꾸기(호스팅 업체가 백업하거나 `pg_dump`가 없을 때) |

백업은 `.env`의 DB 계정으로 `pg_dump`를 실행해 만듭니다. `pg_dump`가 있고 버전이 DB 서버보다 낮지 않아야 합니다. 백업하지 못하면 바꾸지 않고 이전 버전을 다시 켭니다. DB에 접속할 수 없으면 켜져 있는 사이트를 멈추지 않고 끝냅니다. 처음 켤 때도 DB에 이미 내용이 있으면(bootRun으로 쓰던 DB 등) 먼저 백업합니다(`psql`로 확인). 올린 파일은 업데이트가 건드리지 않으므로 이 백업에 없습니다.

매일 백업(DB와 올린 파일)은 `crontab -e`에 한 줄 넣습니다(새벽 4시, 경로는 자기 폴더로). `run/backup/`에 DB는 30일, 올린 파일(`data/`와 `.env`에서 다른 곳으로 정한 업로드 폴더, 내 화면 폴더 `custom/`은 javaboard 폴더에서 바로 쓸 때만)은 자리를 많이 차지해 7일 둡니다. 올린 파일 크기의 8배쯤 빈 공간이 필요합니다.

```text
0 4 * * * /home/내계정/2cpu-custom/update-switch.sh --backup >> /home/내계정/2cpu-custom/run/logs/backup.log 2>&1
```

- 실패하면 `run/logs/backup.log`에 까닭이 남습니다. 가끔 `run/backup/`의 날짜를 확인하세요. 같은 컴퓨터가 고장 나면 함께 잃으니 다른 곳에도 복사해 둡니다.
- `.env`는 백업에 없습니다. 안전한 곳에 따로 둡니다(8.7).
- 올린 파일을 되살리려면 이 폴더에서 `tar -xzf run/backup/files-날짜.tar.gz data`(`custom`도 백업했으면 뒤에 붙임). `.env`에서 이 폴더 밖으로 정한 업로드 폴더는 묶음 안에 맨 앞 `/` 없이 들어 있으므로 따로 되살립니다. 예를 들어 `/srv/icons`면 `tar -C / -xzf run/backup/files-날짜.tar.gz srv/icons`. 묶음 전체를 `-C /`로 풀면 `data/`가 엉뚱한 곳(`/data`)으로 갑니다.
- 업로드 폴더를 사이트 폴더 밖에 두면 `.env`에 `/`로 시작하는 경로로 적습니다(`../`로 시작하면 묶음 안에서 `../`가 빠져 되살릴 자리를 알기 어려움).

#### 자동으로 받고 빌드하기

GitHub에 새 코드가 올라오면 서버가 스스로 받아서 새 jar까지 만들어 두게 할 수 있습니다. **켜져 있는 사이트는 바꾸지 않습니다.** 언제 바꿀지는 운영자가 정해 `./update-switch.sh`를 실행합니다. 서버가 GitHub에 물어보는 방식이라 밖에서 들어오는 문(웹훅)을 열지 않습니다.

먼저 소스 폴더(내 사이트 저장소를 쓰면 그 폴더)에서 한 번 손으로 실행해 봅니다. `git pull`(두 폴더 모두)과 `update-build.sh`를 차례로 합니다.

```bash
./auto-build.sh
```

잘 되면 사이트를 켜는 계정에서 `crontab -e`에 한 줄 넣습니다(`sudo` 없이, 10분마다, 경로는 자기 폴더로).

```text
*/10 * * * * /home/내계정/2cpu-custom/auto-build.sh >> /home/내계정/auto-build.log 2>&1
```

- 새 코드가 없으면 아무 일도 하지 않고 기록도 남기지 않습니다. 새로 만들었거나 멈췄을 때만 `auto-build.log`에 시각과 까닭을 남기고, 같은 까닭은 되풀이해 적지 않습니다.
- GitHub 테스트가 아직 돌고 있으면 끝난 뒤 다음번에 빌드합니다. 테스트가 실패했거나 "받은 코드 확인"(10.1)에 걸리면 빌드하지 않습니다. 그때는 `./update-build.sh`를 손으로 실행해 내용을 봅니다. 빌드 전에 멈춘 것이면 그 전에 만들어 둔 버전은 그대로 있어 `./update-switch.sh`로 바꿀 수 있습니다.
- 빌드하는 1~2분 동안 `./update-switch.sh`를 실행하면 바꾸지 않고 알려 줍니다. 끝난 뒤 다시 실행합니다.
- 빌드하는 동안 CPU와 메모리를 씁니다. 작은 서버면 `*/10 * * * *` 대신 사람이 적은 시간에 한 번(예: 새벽 3시 `0 3 * * *`)만 합니다.
- 소스 폴더를 옛 위치로 돌려 두면(10.3) 새 코드를 받지 못했다고 남기고 빌드하지 않습니다. `git checkout main`을 하면 다시 이어집니다.
- cron에서만 Java를 찾지 못하면(SDKMAN 등으로 설치) `crontab -e` 맨 위에 `JAVA_HOME=/자바/경로`를 한 줄 넣습니다.
- 멈추려면 `crontab -e`에서 그 줄을 지웁니다.

#### 컴퓨터를 켤 때 사이트도 켜기

컴퓨터가 켜질 때 저절로 켜지게 하려면 `crontab -e`에 한 줄 넣습니다(cron을 쓸 수 있는 곳, 경로는 자기 폴더로). DB가 먼저 켜지도록 1분 기다립니다.

```text
@reboot sleep 60 && /home/내계정/2cpu-custom/update-switch.sh --start
```

#### 이전 버전으로 되돌리기

새 버전이 켜지지 않으면 까닭을 보여 주고 끝납니다. DB가 이미 바뀌었을 수 있어 자동으로 되돌리지 않습니다. 되돌리려면 이전 jar로 바꾼 뒤 켜고, DB 마이그레이션이 적용됐으면 켜기 전에 `run/backup/`의 백업을 복원합니다(**지금 DB의 내용은 백업 때로 돌아갑니다**, `app_user`·`app_db`는 `.env`의 값으로). 백업은 가장 새것이 아니라 **화면에 나온 "이전 버전과 맞는 DB 백업"**을 씁니다. 업데이트가 두 번 이어서 실패했으면 가장 새 백업은 실패한 버전이 이미 바꾼 DB입니다. 그 이름은 `run/javaboard.jar.prev.backup`에도 적혀 있습니다.

```bash
./update-switch.sh --stop
```

```bash
psql -h 127.0.0.1 -U app_user -d app_db -c "DROP OWNED BY app_user" && pg_restore --no-owner -h 127.0.0.1 -U app_user -d app_db run/backup/app_db-날짜.dump
```

```bash
cp run/javaboard.jar.prev run/javaboard.jar && ./update-switch.sh --start
```

**서버 관리자(root)만 할 수 있는 일**은 이 방법에 들어 있지 않습니다. 필요하면 관리자에게 부탁합니다.

- Java 25, PostgreSQL, `curl` 설치와 DB·DB 계정 만들기(1, 3)
- 도메인과 HTTPS: nginx가 이 사이트의 포트로 넘기게 합니다(8.4). 그 뒤 `.env`에 `SPRING_PROFILES_ACTIVE=prod`를 넣습니다. 다른 사람도 계정을 쓰는 서버면 관리자에게 `JAVABOARD_PROXY_SECRET` 값도 nginx에 넣어 달라고 합니다(8.4 "방문자 IP 속이기 막기")
- 업데이트하는 동안의 화면: nginx의 장애 화면은 저절로 나옵니다. 점검 화면으로 바꾸려면 관리자가 `/var/www/javaboard-pages`를 이 계정이 쓸 수 있게 합니다(그러면 `update-switch.sh`가 켜고 끕니다)
- 앱이 갑자기 죽었을 때 다시 켜기, 방화벽, 서버 전체 백업(8.3, 8.5, 8.7)

아래 8.1~8.3은 서버 관리자가 `/opt/javaboard`에 systemd 서비스로 올리는 방법입니다. 그렇게 설치된 사이트는 같은 두 스크립트가 그쪽을 업데이트합니다(10.1).

### 8.1 jar 만들기

> 실행 계정: **[javaboard]** — 소스 폴더에서 합니다.

```bash
./gradlew bootJar
```

- 결과물은 `build/libs/javaboard.jar`입니다(버전은 `build.gradle`의 `version`, 파일 이름에는 넣지 않음).
- `-plain.jar`는 쓰지 않습니다.
- 내 사이트 저장소(화면·설정·확장, [DEVELOPMENT.md](DEVELOPMENT.md) "4")를 쓰면 javaboard 옆에 받아 두고 **사이트 저장소 폴더에서** `./gradlew bootJar`를 실행합니다. 두 저장소를 합친 jar가 그 폴더의 `build/libs/`에 생기고, 아래의 jar 대신 이것을 씁니다.
- jar로 실행할 때는 `.env`를 자동으로 읽지 않습니다. 환경변수는 아래 systemd 설정으로 넣습니다.
- DB 설정(`SPRING_DATASOURCE_URL`)이 없으면 빈 DB로 켜지 않고, 이유를 알려 주며 멈춥니다. 데이터는 그대로이니 설정을 넣고 다시 켜면 됩니다.

### 8.2 운영용 `.env`

예: 앱 폴더 `/opt/javaboard`, 실행 계정은 1.1에서 만든 `javaboard`.

> 실행 계정: **[관리자]** — 8.2부터 8.7까지 모두 관리자 계정으로 합니다(`javaboard` 계정이면 `exit`).

```bash
sudo mkdir -p /opt/javaboard/data
```

```bash
sudo cp /home/javaboard/javaboard/build/libs/javaboard.jar /opt/javaboard/javaboard.jar
```

jar를 켜는 스크립트도 옮깁니다(8.3).

```bash
sudo install -m 755 /home/javaboard/javaboard/deploy/javaboard-start.sh /opt/javaboard/javaboard-start.sh
```

```bash
sudo cp /home/javaboard/javaboard/.env /opt/javaboard/.env
```

`/opt/javaboard/.env`에 운영 값을 넣습니다(`sudo nano /opt/javaboard/.env`). 경로는 모두 절대 경로로 씁니다(값은 예시).

```sh
SPRING_PROFILES_ACTIVE=prod
SPRING_DATASOURCE_URL=jdbc:postgresql://127.0.0.1:5432/app_db
SPRING_DATASOURCE_USERNAME=app_user
SPRING_DATASOURCE_PASSWORD=여기에_DB_비밀번호
JAVABOARD_ATTACHMENT_UPLOAD_DIR=/opt/javaboard/data/attachments
JAVABOARD_BANNER_UPLOAD_DIR=/opt/javaboard/data/banners
JAVABOARD_LEVEL_ICON_DIR=/opt/javaboard/data/level-icons
JAVABOARD_MEMBER_LEDGER_FILE=/opt/javaboard/member-ledger.tsv
JAVABOARD_CUSTOM_DIR=/opt/javaboard/custom
JAVABOARD_OTP_ENCRYPTION_KEY=여기에_openssl_rand_base64_32_값
```

```bash
sudo chown -R javaboard:javaboard /opt/javaboard && sudo chmod 600 /opt/javaboard/.env
```

옮긴 뒤 4.1의 점검 명령으로 값 규칙을 확인합니다.

```bash
sudo grep -nE '^[A-Za-z_][A-Za-z0-9_]*=.*[\\"'"'"'`$ #]' /opt/javaboard/.env | cut -d= -f1
```

내 사이트 화면 폴더(`custom/`, [DEVELOPMENT.md](DEVELOPMENT.md))를 쓰면 `/opt/javaboard/custom`으로 옮기고 같은 소유자로 둡니다. 화면 폴더는 별도 git 저장소로 관리하면 서버에서 `git pull`로 받을 수 있습니다. 바꾼 뒤에는 재시작해야 반영됩니다.

### 8.3 systemd 서비스

서비스 파일은 [deploy/javaboard.service](deploy/javaboard.service)입니다. 옮긴 뒤 메모리(`-Xms`, `-Xmx`)를 서버에 맞게 고칩니다(`sudo nano /etc/systemd/system/javaboard.service`).

```bash
sudo install -m 644 /home/javaboard/javaboard/deploy/javaboard.service /etc/systemd/system/javaboard.service
```

- `-Xmx`는 앱이 쓸 최대 메모리입니다. PostgreSQL이 같은 서버에 있으면 3.2 표의 값(서버 4GB는 `1g`, 8GB는 `2g`, 16GB는 `4g`, 32GB는 `6g`)으로 두고 나머지는 DB에 남깁니다. 앱만 있는 서버면 서버 메모리의 절반 정도에서 시작합니다.
- `-Xms`를 `-Xmx`와 같게 두면 처음부터 그 메모리를 잡아 두어, 쓰는 중에 메모리를 늘리고 줄이는 일이 없습니다.
- `-XX:+UseCompactObjectHeaders`(Java 25)는 객체마다 붙는 머리 정보를 줄여 같은 일에 메모리를 덜 쓰고(보통 10~20%) 가비지 정리도 덜 합니다. 문제가 생기면 이 옵션만 빼면 됩니다.
- `-XX:+ExitOnOutOfMemoryError`는 메모리가 모자라면 앱을 바로 끝내, 반쯤 멈춘 채로 남지 않고 `Restart=on-failure`로 다시 켜지게 합니다.
- 가비지 정리 방식은 기본(G1)이 이 앱에 맞습니다. 다른 방식이나 스레드 수 옵션은 부하 테스트([scripts/loadtest/README.md](scripts/loadtest/README.md))로 차이를 잰 뒤에만 바꿉니다.
- `javaboard-start.sh`는 jar를 Java 25의 AOT 캐시와 함께 켜서, 재시작할 때 켜지는 시간을 40% 정도 줄입니다(시험한 2cpu jar: 약 14초 → 8초). 앱이 하는 일은 같고 java 옵션도 그대로 넘깁니다.
  - jar를 옆의 `/opt/javaboard/app/`에 풀어 두고, 새 jar(또는 Java·옵션이 바뀜) 뒤 첫 기동은 평소처럼 켜면서 쓰는 클래스를 기록합니다. 캐시는 앱을 **멈출 때** 만들어지므로(10~20초 더 걸림) `TimeoutStopSec=120`으로 기다리게 합니다. 그다음 기동부터 빨라집니다. 업데이트할 때는 멈추기 전에 캐시를 미리 만들어 첫 기동부터 빠르게 합니다(10.1의 `update-build.sh`).
  - 맞지 않는 캐시는 Java가 무시하고 그냥 켜므로 기동이 막히지 않습니다. 이상하면 `/opt/javaboard/app/`을 지우면 처음부터 다시 만듭니다. 캐시 없이 켜려면 `ExecStart`를 `/usr/bin/java ... -jar /opt/javaboard/javaboard.jar`로 바꿉니다.
- jar는 빌드할 때 미리 정해 둔 구성으로 켜져 기동이 더 빠릅니다(시험: 캐시와 함께 11초 → 8초). `.env`의 값은 그대로 켤 때 읽습니다. 이 문서에 없는 Spring Boot 설정(예: `SERVER_FORWARD_HEADERS_STRATEGY=framework`)이 듣지 않으면 java 옵션에 `-Dspring.aot.enabled=false`를 더해 예전 방식으로 켭니다.
- `EnvironmentFile`은 4.1의 systemd 규칙으로 읽습니다.
- 비밀값(DB 비밀번호, OTP 키, SNS·메일 비밀번호)은 `/opt/javaboard/.env`에만 둡니다. 다음 곳에는 넣지 않습니다.
  - 서비스 파일의 `Environment=`: 서비스 파일은 누구나 읽을 수 있고, `systemctl show`로 일반 계정도 값을 봅니다.
  - `/etc/environment`, `~/.bashrc`: 서버의 모든 프로그램과 셸에 퍼집니다.
  - 명령줄 `java -Dspring.datasource.password=…`: `ps`로 모든 계정이 보고 셸 기록에도 남습니다.
- root나 실행 계정을 빼앗기면 어떤 방식이든 값을 읽을 수 있습니다. 전용 계정, 방화벽(8.5), DB를 127.0.0.1에서만 받기, 관리자 OTP로 함께 막습니다.

```bash
sudo systemctl daemon-reload && sudo systemctl enable --now javaboard
```

### 8.4 HTTPS 리버스 프록시 (nginx 예)

`prod` 프로필은 HTTPS 뒤에서 동작한다고 가정합니다. SSL 없이 시험하려면 이 절 끝의 "시험 서버: SSL 없이 HTTP로 열기"를 봅니다.

- 세션 쿠키는 Secure이므로 HTTP로 열면 로그인이 유지되지 않습니다.
- 앱은 내부 주소(127.0.0.1, 10/8, 172.16/12, 192.168/16)에서 온 `X-Forwarded-*`만 믿습니다. 그래서 프록시는 같은 서버나 내부망에 둡니다.
- `prod`에서 앱은 `127.0.0.1`에서만 받습니다. nginx가 다른 컴퓨터(또는 다른 컨테이너)에 있으면 `.env`에 `SERVER_ADDRESS=0.0.0.0`을 넣고, 방화벽에서 그 컴퓨터만 앱 포트에 들어오게 합니다.

먼저 앱이 꺼졌을 때와 점검할 때 보일 화면을 nginx가 읽을 곳에 둡니다(**[관리자]** 계정. 화면 설명은 아래 "장애·정비 화면").

```bash
sudo install -d -m 755 /var/www/javaboard-pages
sudo install -m 644 /home/javaboard/javaboard/deploy/nginx/*.html /var/www/javaboard-pages/
```

```nginx
# 점검 중에도 사이트를 열어 볼 관리자 IP (여러 줄, 192.168.0.0/16 같은 범위도 됨)
geo $javaboard_admin_ip {
    default 0;
    203.0.113.10 1;
}

# 앱과 맺은 연결을 열어 두고 다시 씀(요청마다 새로 연결하지 않음)
upstream javaboard {
    server 127.0.0.1:8080;
    keepalive 32;                # 쉬는 연결을 32개까지 열어 둠
    keepalive_timeout 30s;       # 앱(60초)보다 먼저 닫아, 앱이 막 닫은 연결로 보내는 일이 없게
}

server {
    listen 443 ssl;
    http2 on;                    # HTTP/2 (nginx 1.25.1부터. 그 전 버전은 이 줄 대신 listen 443 ssl http2;)
    server_name example.com;
    # ssl_certificate / ssl_certificate_key 설정 (Let's Encrypt 등)

    client_max_body_size 100m;   # 관리자 사이트 설정 attachment.max_request_mb(기본 100MB) 이상

    # 장애·정비 화면: 앱이 응답하지 않으면(502·504) 장애 화면, 점검 중(503)이면 정비 화면
    root /var/www/javaboard-pages;
    error_page 502 504 /javaboard-error.html;
    error_page 503 /javaboard-maintenance.html;
    location = /javaboard-error.html { internal; add_header Cache-Control "no-store" always; }
    location = /javaboard-maintenance.html { internal; add_header Cache-Control "no-store" always; add_header Retry-After 600 always; }

    location / {
        # 점검 스위치: /var/www/javaboard-pages/maintenance.on 파일이 있으면 관리자 IP 말고는 정비 화면
        set $javaboard_maintenance "";
        if (-f /var/www/javaboard-pages/maintenance.on) { set $javaboard_maintenance 1; }
        if ($javaboard_admin_ip) { set $javaboard_maintenance ""; }
        if ($javaboard_maintenance) { return 503; }

        proxy_pass http://javaboard;
        proxy_http_version 1.1;          # 연결 재사용에 필요(nginx 1.29.7부터는 기본값이라 없어도 됨)
        proxy_set_header Connection "";
        proxy_set_header Host $host;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
    }
}
```

- **방문자 IP 속이기 막기**: 앱에 직접 접속할 수 있는 사람은 `X-Forwarded-For`를 꾸며 관리자 허용 IP와 IP별 로그인 차단을 피할 수 있습니다. 바깥에서는 접속할 수 없지만, 같은 서버에 다른 사람의 계정이 있거나(공용 서버, 호스팅) `SERVER_ADDRESS`를 열었다면 아래처럼 nginx와 앱만 아는 값을 넣습니다. 이 서버를 혼자 쓰면 넣지 않아도 됩니다.
  1. 값을 만듭니다.
     ```bash
     openssl rand -hex 32
     ```
  2. nginx에 넣습니다. nginx 설정 파일은 누구나 읽을 수 있으므로 값은 관리자만 읽는 파일에 따로 둡니다.
     ```bash
     sudo install -m 600 /dev/null /etc/nginx/javaboard-proxy-secret.inc && sudo nano /etc/nginx/javaboard-proxy-secret.inc
     ```
     ```nginx
     proxy_set_header X-Javaboard-Proxy 만든_값;
     ```
     앱으로 넘기는 `location`마다(위의 `location /`와, 쓰고 있으면 아래 `location /site-ui/`) 다른 `proxy_set_header` 옆에 `include /etc/nginx/javaboard-proxy-secret.inc;`를 더하고 적용합니다.
     ```bash
     sudo nginx -t && sudo systemctl reload nginx
     ```
  3. 앱의 `.env`에 `JAVABOARD_PROXY_SECRET=만든_값`을 넣고 앱을 다시 켭니다. nginx를 먼저 바꿔야 그 사이에도 로그인이 됩니다.
  - 확인: 관리자 화면의 보안 로그에 내 IP가 맞게 남는지 봅니다. `127.0.0.1`로 남으면 nginx가 값을 보내지 않거나 두 값이 다른 것입니다(이때는 로그인도 유지되지 않습니다).
- SNS 로그인을 쓰면 각 SNS 콘솔에 `https://<도메인>/login/oauth2/code/<SNS>` 콜백을 등록합니다.
- 접속 로그(권장, 개인정보): nginx는 기본으로 방문자 IP와 주소 전체를 `/var/log/nginx/access.log`에 남기고, Ubuntu 기본 설정으로 14일 보관합니다. 주소의 `?` 뒤에는 검색어와 메일 링크의 일회용 토큰(비밀번호 재설정·이메일 인증)이, 마케팅 수신거부 주소에는 회원마다 다른 토큰이 들어 있습니다. 이 로그는 앱의 로그 보관 설정(사이트 설정 "로그")과 상관없이 남으므로, `?` 뒤와 수신거부 토큰을 빼고 남기게 합니다:
  ```nginx
  # http { } 안 (예: /etc/nginx/conf.d/javaboard-log.conf)
  map $uri $javaboard_log_path {
      ~^/marketing/  /marketing/-;   # 수신거부 링크의 토큰
      default        $uri;           # $uri는 ? 뒤(검색어·토큰)가 없는 주소
  }
  log_format javaboard '$remote_addr - [$time_local] "$request_method $javaboard_log_path" '
                       '$status $body_bytes_sent "$http_user_agent"';
  ```
  그리고 위 `server { }` 안에 `access_log /var/log/nginx/access.log javaboard;`를 더합니다. 이전 사이트 주소(referer)도 남기지 않습니다. 보관 기간은 `/etc/logrotate.d/nginx`의 `rotate 14`(일)로 정하니 필요한 만큼만 둡니다(예: `rotate 7`). 앱이 따로 남기는 보안 로그(로그인·접근 실패)는 사이트 설정의 기간을 따릅니다.
- 요청 제한(선택): 앱에는 사이트 스로틀링이 있습니다(사이트 설정 "스로틀링" 그룹의 `web.rate_limits` 등, 회원은 계정마다·아니면 IP마다, 기본 1분 120번·1시간 3,000번, 없는 주소(404)를 1분에 20번 넘게 요청하면 5분 막음). 그와 별도로 한 IP가 몰아치는 요청을 앱에 닿기 전에 nginx에서 거절하려면 아래를 더합니다. nginx는 CSS·사진 같은 파일 요청도 함께 세므로 앱 한도보다 넉넉하게 둡니다(사진이 많은 화면 하나가 수십 번입니다).

  ```nginx
  # http { } 안 (예: /etc/nginx/conf.d/javaboard-limit.conf): IP마다 1초 20번
  limit_req_zone $binary_remote_addr zone=javaboard:10m rate=20r/s;
  limit_req_status 429;

  # 위 server의 location / 안: 잠깐 몰리는 100번까지는 바로 통과, 그 뒤는 429
  limit_req zone=javaboard burst=100 nodelay;
  ```

  한 IP가 연결을 많이 열어 두는 공격(느린 요청으로 연결을 붙잡기 등)도 막으려면 동시 연결 수를 함께 제한합니다. HTTP/2는 연결 하나로 여러 요청을 보내므로 보통 방문자는 연결 몇 개면 충분합니다. 회사·학교처럼 한 IP를 여럿이 쓰는 곳이 있으면 값을 넉넉하게 둡니다.

  ```nginx
  # http { } 안 (같은 파일): IP마다 동시 연결 수
  limit_conn_zone $binary_remote_addr zone=javaboard_conn:10m;
  limit_conn_status 429;

  # 위 server 안: 한 IP가 동시에 30개까지
  limit_conn javaboard_conn 30;
  ```

  Cloudflare처럼 nginx 앞에 다른 프록시가 있으면 `real_ip` 설정을 해야 방문자 IP마다 셉니다(부록 D). 큰 DDoS는 서버 앞단(Cloudflare 등)에서 막습니다.
- 앱과의 연결 재사용: nginx 1.29.7 전 버전은 따로 정하지 않으면 요청 하나마다 앱(8080)과 새로 연결하고 끊습니다. 화면 하나에 CSS·JS·사진까지 수십 번 요청이 오므로, 위 예처럼 `upstream`에 `keepalive`를 두고 `location`에 `proxy_http_version 1.1;`과 `proxy_set_header Connection "";`을 넣어 열어 둔 연결을 다시 씁니다. 앱의 포트를 바꿨으면 `upstream`의 `server` 줄을 맞춥니다. 버전은 `nginx -v`로 봅니다(1.29.7부터는 두 줄이 기본값이지만 그대로 둬도 됩니다).
- 방문자와의 연결 유지: `server`나 `http`의 `keepalive_timeout`은 정하지 않으면 75초이고 그대로 두면 됩니다. 줄인다면 60초 이상으로 둡니다. 회원 앱이 55초 동안 연결을 다시 쓰기 때문입니다(`upstream` 안의 `keepalive_timeout`은 앱과의 연결이라 상관없음).
- 정적 파일 보관(선택): 사이트의 CSS·JS·아이콘(`/site-ui/`)은 누구에게나 같고 파일 이름에 내용 해시가 들어 있어, nginx가 한 번 받아 두고 직접 보내게 할 수 있습니다. 처음 온 방문자의 파일 요청이 앱까지 가지 않습니다. 화면(HTML)과 글 사진은 사람마다 볼 수 있는 것이 달라 보관하지 않습니다.

  ```nginx
  # http { } 안 (예: /etc/nginx/conf.d/javaboard-cache.conf): 보관할 곳, 최대 200MB
  proxy_cache_path /var/cache/nginx/javaboard levels=1:2 keys_zone=javaboard_static:10m max_size=200m inactive=30d use_temp_path=off;

  # 위 server 안, location / 앞에
  location /site-ui/ {
      proxy_pass http://javaboard;
      proxy_http_version 1.1;
      proxy_set_header Connection "";
      proxy_set_header Host $host;
      proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
      proxy_set_header X-Forwarded-Proto $scheme;
      proxy_set_header Accept-Encoding "";   # 압축하지 않은 것을 받아 두고, 보낼 때 nginx가 압축
      proxy_cache javaboard_static;
      proxy_cache_key $uri;
      proxy_cache_valid 200 30d;
      gzip on;
      gzip_vary on;
      gzip_types text/css application/javascript text/javascript image/svg+xml;
  }
  ```
  앱을 업데이트하면 바뀐 파일은 이름(해시)이 달라져 새로 받으므로 보관한 것을 지울 필요가 없습니다. `custom/static/site-ui/`의 파일을 같은 이름으로 바꿨는데 예전 것이 보이면 `sudo rm -rf /var/cache/nginx/javaboard/*`로 비웁니다.
- 압축: 앱이 1KB가 넘는 화면·CSS·JS·JSON을 gzip으로 보내므로(nginx가 그대로 전달, 로그인하지 않은 방문자 화면 포함) 따로 할 일은 없습니다. 더 작게 보내려면 nginx의 brotli(gzip보다 보통 15~20% 작음)를 씁니다. `sudo apt install libnginx-mod-http-brotli-filter`로 설치하고, 위 `location /`에 아래를 더해 앱은 압축하지 않은 채 보내고 nginx가 브라우저에 맞춰 brotli나 gzip으로 압축하게 합니다:

  ```nginx
      proxy_set_header Accept-Encoding "";   # 앱은 압축하지 않고 보냄
      brotli on;
      brotli_comp_level 5;
      brotli_types text/css application/javascript text/javascript application/json application/problem+json text/plain image/svg+xml application/xml;
      gzip on;
      gzip_proxied any;
      gzip_types text/css application/javascript text/javascript application/json application/problem+json text/plain image/svg+xml application/xml;
  ```
  (`text/html`은 두 모듈 모두 늘 압축합니다.) 사진(JPEG·PNG·WebP)과 첨부 파일은 이미 압축된 형식이라 다시 압축하지 않습니다.
- 서버는 HTTP와 HTTPS 어느 쪽 요청이든 받습니다. 운영에서는 **HTTP 주소를 모두 HTTPS로 넘기는 것을 권장합니다**. 회원 앱 API(`/api/v1`)는 요청마다 로그인 토큰을 보내므로, HTTP로 열려 있으면 같은 망에서 토큰을 엿볼 수 있습니다. nginx 예:

```nginx
server {
    listen 80;
    server_name example.com;
    return 301 https://$host$request_uri;
}
```

- **대표 주소 하나로(검색엔진)**: 같은 사이트가 `www`가 붙은 주소와 안 붙은 주소, IP 주소로도 열리면 검색엔진이 같은 글을 두 번 색인할 수 있습니다. 대표 주소 하나를 정해 사이트 설정 "사이트 주소"(`mail.site_url`, 예: `https://www.example.com`)에 넣으면 글의 대표 주소(canonical)와 링크 미리보기 주소가 늘 그 주소가 됩니다. 그리고 nginx에서 다른 주소를 대표 주소로 301 넘기고, 모르는 이름(IP 주소 등)으로 온 요청은 받지 않습니다(`www`를 대표로 쓰는 예):

  ```nginx
  server {
      listen 443 ssl;
      server_name example.com;               # www 없는 주소 → www 주소
      # ssl_certificate ... (두 이름이 모두 든 인증서)
      return 301 https://www.example.com$request_uri;
  }
  server {
      listen 443 ssl default_server;         # 모르는 이름·IP 주소로 온 요청
      ssl_reject_handshake on;               # nginx 1.19.4부터
  }
  ```
  이때 위 443 서버의 `server_name`은 대표 주소(`www.example.com`)로 바꾸고, 80 서버는 `return 301 https://www.example.com$request_uri;`로 합니다.
- **네이버 서치어드바이저·구글 서치 콘솔 소유 확인**: 관리자 **사이트 설정**의 `seo.naver_verification`, `seo.google_verification`에 받은 HTML 태그를 붙여 넣습니다. HTML 파일로 확인하려면 네이버에서 받은 확인 파일(예: `naver0123abcd.html`)을 `/var/www/javaboard-pages/`에 복사하고, 위 443 서버 안에 `location = /naver0123abcd.html { }`를 더합니다(파일 이름은 받은 것으로). 어느 쪽이든 확인이 끝나도 지우지 않습니다. Google Search Console은 DNS 확인을 쓰면 파일이 필요 없습니다.

#### 장애·정비 화면

nginx가 직접 보내는 정적 HTML 두 개가 `deploy/nginx/`에 있습니다. 앱이 꺼져 있어도 보여야 하므로 CSS와 그림까지 한 파일에 들어 있고, 다른 파일을 부르지 않습니다.

| 파일 | 언제 보이나 |
|---|---|
| `javaboard-error.html` | 앱이 꺼졌거나 재시작 중이라 응답하지 않을 때(502), 너무 오래 걸릴 때(504). 30초마다 다시 엽니다 |
| `javaboard-maintenance.html` | 점검 스위치를 켰을 때(503). 1분마다 다시 열어, 점검이 끝나면 저절로 사이트로 돌아갑니다 |

- 점검 켜기·끄기(**[관리자]** 계정): `sudo touch /var/www/javaboard-pages/maintenance.on` / `sudo rm /var/www/javaboard-pages/maintenance.on`. nginx를 다시 읽힐 필요는 없습니다. 위 `geo`에 적은 관리자 IP는 점검 중에도 평소처럼 사이트를 씁니다(업데이트 뒤 확인용). Cloudflare처럼 nginx 앞에 다른 프록시가 있으면 `real_ip` 설정을 해야 IP가 맞습니다(부록 D).
- 앱이 직접 보내는 오류(회원 앱 API의 점검 503 등)는 그대로 전달되고, 이 화면으로 바뀌지 않습니다(nginx 기본값 `proxy_intercept_errors off`).
- 문구·모양 바꾸기: 두 파일을 고쳐 `/var/www/javaboard-pages/`에 다시 복사하면 됩니다. 사이트 저장소(예: 2cpu-custom)를 쓰면 javaboard의 파일은 그대로 두고, 사이트 저장소의 `deploy/nginx/`에 같은 이름의 파일을 두어 그것을 복사합니다(`DEVELOPMENT.md` "4"). 업데이트로 기본 파일이 바뀌어도 내 화면은 덮어쓰이지 않습니다. 정적 파일이라 앱의 화면 규칙(CSP)과는 상관없지만, 외부 글꼴·CDN을 부르면 장애 때 함께 안 뜰 수 있으니 한 파일로 둡니다.
- 사이트를 빠르게 하는 nginx 설정(HTTP/2, 압축 등)은 [FAQ](FAQ.md#사이트를-빠르게-하는-nginx-설정)에 모아 두었습니다.

#### 시험 서버: SSL 없이 HTTP로 열기

집이나 사무실 안에서 처음 설치해 시험할 때는 인증서 없이 HTTP로 열 수 있습니다. `prod`가 아니면 세션 쿠키가 Secure가 아니라서 HTTP로도 로그인이 유지됩니다. 먼저 `/opt/javaboard/.env`에서 `SPRING_PROFILES_ACTIVE=prod` 줄을 지우거나 `#`으로 막습니다.

```sh
# SPRING_PROFILES_ACTIVE=prod
```

그다음 둘 중 하나를 고릅니다.

**가. nginx 없이 `http://<서버 IP>:8080` (가장 간단)**

개발·시험만 할 때는 nginx가 없어도 됩니다. `prod`가 아니면 앱은 모든 주소의 8080번 포트에서 받으므로, 방화벽에서 내부망에만 8080을 열면 됩니다(`ufw`를 켜지 않았으면 이 명령은 건너뜀). `192.168.0.0/16`은 집·사무실 공유기 주소 범위의 예이니 내 망에 맞게 바꿉니다.

```bash
sudo ufw allow from 192.168.0.0/16 to any port 8080 proto tcp
```

```bash
sudo systemctl restart javaboard
```

브라우저에서 `http://<서버 IP>:8080`으로 엽니다. systemd 서비스로 돌리지 않고 소스 폴더에서 `./gradlew bootRun`(5절)으로 띄워도 같은 주소로 열립니다.

**나. nginx로 `http://<서버 IP>` (80번 포트)**

나중에 HTTPS로 바꿀 구성을 미리 맞춰 보려면 nginx가 80번 포트를 받아 앱에 넘기게 합니다. `.env`에 더할 것은 없습니다: 앱은 같은 컴퓨터의 nginx가 `X-Forwarded-For`로 보낸 실제 접속 IP를 읽습니다. 내부망의 다른 컴퓨터가 보낸 값은 믿지 않으므로, 8080이 열려 있어도 IP를 꾸밀 수 없습니다. 시험 서버의 nginx가 다른 컴퓨터나 컨테이너에 있을 때만 그 주소를 `.env`에 넣습니다(예: `SERVER_TOMCAT_REMOTEIP_INTERNALPROXIES=127.0.0.0/8, 192.168.0.10/32`).

```bash
sudo apt install -y nginx
```

`sudo nano /etc/nginx/sites-available/javaboard`에 넣습니다(위 443·80 예 대신).

```nginx
server {
    listen 80 default_server;
    server_name _;

    client_max_body_size 100m;   # 관리자 사이트 설정 attachment.max_request_mb(기본 100MB) 이상

    location / {
        proxy_pass http://127.0.0.1:8080;
        proxy_set_header Host $host;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
    }
}
```

```bash
sudo ln -sf /etc/nginx/sites-available/javaboard /etc/nginx/sites-enabled/javaboard && sudo rm -f /etc/nginx/sites-enabled/default && sudo nginx -t && sudo systemctl reload nginx
```

```bash
sudo systemctl restart javaboard
```

브라우저에서 `http://<서버 IP>`로 엽니다(방화벽은 8.5의 `'Nginx Full'`).

주의:

- 시험 서버는 **내부망에서만** 씁니다. 비밀번호와 로그인 토큰이 암호화되지 않은 채 오갑니다.
- 인터넷에 공개할 때는 `SPRING_PROFILES_ACTIVE=prod`를 다시 켜고, 위의 HTTPS 설정(443 + HTTP→HTTPS 넘기기)으로 바꾸고, 가.에서 연 8080은 닫습니다(8.5, 9. 운영 전환 점검표).
- `prod`를 켠 채 HTTP로 열면 로그인 화면에서 아이디·비밀번호를 넣어도 다시 로그인 화면으로 돌아옵니다(세션 쿠키가 Secure라 브라우저가 HTTP에서는 보내지 않음).

### 8.5 방화벽

밖에서는 SSH와 웹(80·443)만 열고, 앱 포트 8080과 PostgreSQL 5432는 열지 않습니다. Ubuntu `ufw` 예:

```bash
sudo ufw allow OpenSSH && sudo ufw allow 'Nginx Full'
```

```bash
sudo ufw enable && sudo ufw status
```

시험 서버(8.4 "시험 서버" 가.)에서 8080을 열었다면 운영 전에 닫습니다.

```bash
sudo ufw delete allow from 192.168.0.0/16 to any port 8080 proto tcp
```

#### SSH 지키기

> 실행 계정: **[관리자]**

비밀번호로 SSH에 들어올 수 있으면 봇이 하루 종일 비밀번호를 맞혀 봅니다. 키로만 들어오게 바꿉니다.

1. **내 PC에서** 키를 만들고 서버에 넣습니다(이미 키로 들어가고 있으면 건너뜀).

   ```bash
   ssh-keygen -t ed25519
   ssh-copy-id <관리자 계정>@<서버 IP>
   ```

2. 새 창에서 비밀번호를 묻지 않고 들어가지는지 확인합니다. **안 되면 3번을 하지 않습니다**(서버에 못 들어가게 됩니다).
3. 서버에서 비밀번호 로그인과 root 로그인을 끕니다. 같은 설정이 여러 파일에 있으면 먼저 읽은 값을 쓰므로 파일 이름을 `00-`으로 시작합니다(클라우드 서버의 `50-cloud-init.conf`보다 먼저 읽힘).

   ```bash
   printf 'PasswordAuthentication no\nPermitRootLogin no\n' | sudo tee /etc/ssh/sshd_config.d/00-keys-only.conf
   sudo sshd -t && sudo systemctl restart ssh.service
   sudo sshd -T | grep -E '^(passwordauthentication|permitrootlogin)'
   ```

   마지막 명령에 둘 다 `no`가 나와야 합니다. 지금 창은 열어 둔 채 새 창으로 한 번 더 들어가 봅니다.
4. 한 IP가 30초에 6번 넘게 SSH를 두드리면 잠시 막습니다.

   ```bash
   sudo ufw limit OpenSSH
   ```

   내 IP가 바뀌지 않는 곳이면 그 IP에만 열어도 됩니다. **허용을 먼저 넣고** 나머지를 지웁니다.

   ```bash
   sudo ufw allow proto tcp from <내 IP> to any port 22
   sudo ufw delete limit OpenSSH
   ```

#### 공격하는 IP 막기 (iptables)

> 실행 계정: **[관리자]**

javaboard는 공격을 **기록**하고, 서버에서 막는 것은 사람이 합니다. 먼저 관리자 화면에서 어느 IP가 무엇을 했는지 봅니다([매뉴얼 공격 시도](manual/blocks.md#공격-시도)). 몇 번 찔러 본 정도면 관리자 **IP 차단**으로 충분합니다. 서버에 들어올 필요가 없고, 마지막 날을 정할 수 있습니다. 요청이 아주 많아 앱이나 nginx까지 오지 않게 하고 싶을 때 서버에서 막습니다.

아래 명령은 웹(80·443)만 막습니다. SSH는 그대로라서 내 IP를 잘못 넣어도 서버에 들어와 풀 수 있습니다. `203.0.113.7`은 예시입니다.

| 하려는 것 | 명령 |
|---|---|
| 바로 막기(재시작하면 풀림) | `sudo iptables -I INPUT -p tcp -m multiport --dports 80,443 -s 203.0.113.7 -j DROP` |
| 막은 것과 막힌 횟수 보기 | `sudo iptables -nvL INPUT --line-numbers` |
| 풀기 | 막을 때 쓴 명령의 `-I`를 `-D`로 바꿔 실행 |
| 계속 막기(재시작해도 남음) | `sudo ufw insert 1 deny proto tcp from 203.0.113.7 to any port 80,443` |
| 계속 막은 것 보기 | `sudo ufw status numbered` |
| 계속 막은 것 풀기 | `sudo ufw delete deny proto tcp from 203.0.113.7 to any port 80,443` |

- `ufw`는 iptables 규칙을 대신 만들고 저장해 주는 도구입니다. 재시작 뒤에도 남기려면 `ufw`로 넣습니다. **`iptables-persistent`는 설치하지 않습니다.** Ubuntu 26.04에서는 `ufw`와 함께 쓸 수 없어 `ufw`가 지워질 수 있습니다.
- `insert 1`을 꼭 넣습니다. 규칙은 위에서부터 보므로, 그냥 `ufw deny`로 넣으면 앞에 있는 "80·443 열기"가 먼저 맞아 막히지 않습니다.
- `ufw`로 막아도 이미 맺은 연결은 끊길 때까지 이어집니다. 바로 끊으려면 `iptables` 명령도 함께 씁니다.
- **대역으로 막기**: IP 자리에 `203.0.113.0/24`를 넣으면 256개를 한꺼번에 막습니다. 휴대폰 통신사와 회사는 여러 사람이 IP를 함께 쓰므로 회원까지 막힐 수 있습니다. `whois 203.0.113.7`(`sudo apt install whois`)로 어디 것인지 먼저 보고, 해외 호스팅 업체처럼 회원이 들어올 일이 없는 대역만 막습니다.
- **Cloudflare 같은 프록시를 앞에 두면 이 방법을 쓰지 않습니다.** 서버에 들어오는 연결이 모두 Cloudflare의 IP라서 iptables에는 방문자 IP가 보이지 않습니다. 관리자 화면에 보이는 IP를 넣어도 막히지 않고, Cloudflare의 IP를 막으면 회원들이 못 들어옵니다. Cloudflare 화면이나 관리자 **IP 차단**에서 막습니다(부록 D).

방화벽 규칙을 크게 바꿀 때는 갇히지 않게, 10분 뒤 방화벽이 저절로 꺼지도록 걸어 두고 시작합니다.

```bash
sudo systemd-run --on-active=10m --unit=ufw-rescue /usr/sbin/ufw disable
```

새 창으로 SSH가 되는지 확인했으면 취소합니다.

```bash
sudo systemctl stop ufw-rescue.timer
```

그래도 갇혔으면 호스팅 업체의 웹 콘솔이나 서버에 붙인 모니터로 들어가 `sudo ufw disable`을 합니다.

### 8.6 로그

앱 로그는 파일이 아니라 표준 출력으로 나가고, systemd(journald)가 모읍니다.

```bash
journalctl -u javaboard -f
```

```bash
journalctl -u javaboard --since "1 hour ago" -p warning
```

- 보관 크기는 `/etc/systemd/journald.conf`의 `SystemMaxUse`(예: `1G`)로 정합니다.
- 로그인·관리자 작업 기록은 서버 로그가 아니라 관리자 화면의 감사 로그·보안 로그(DB)에 남습니다.
- 서버 오류(500)는 서버 로그에 `서버 오류 500: <메서드> <경로> user=… ip=…`와 스택 트레이스로 남고, 관리자 화면 "오류 기록"에도 남습니다(1분에 60건, 같은 오류는 10건까지). 없는 주소(404)를 찌른 IP는 "오류 기록"의 "없는 주소" 탭에서 횟수를 보고 차단합니다.
- 오류 기록과 AI 연결(MCP) 호출 통계는 PostgreSQL에서 월별 파티션이고, 보관 기간(사이트 설정 "로그 보관")이 지난 달은 매월 15일에 자동으로 지웁니다(앞으로 12달 파티션도 자동으로 만듦).

#### 장애 알림과 외부 감시

서버가 스스로 알리는 것(관리자 화면 머리글의 빨간 줄과 텔레그램 [긴급 알림](manual/admins.md#긴급-알림)): 정기 작업 실패, 서버 오류(500), 스로틀링 급증, 서버 시작, 운영 경고(메일·푸시를 5번 실패해 포기, 디스크 남은 공간 10% 아래 — 매일 새벽 5시 확인, DB가 30초 넘게 답하지 않거나 쓰기를 받지 않음, DB 연결을 1분 넘게 기다림), 보안 경고(10분 동안 로그인 실패 100번, 봇 확인 Turnstile 불가). 기준은 관리자 사이트 설정 "긴급 알림"의 `alert.disk_min_free_percent`(기본 10%), `alert.db_pool_wait_seconds`(기본 60초), `alert.sign_in_failures`(기본 100번)로 바꿉니다. DB가 멈춘 동안에도 텔레그램은 갑니다: 받는 사람을 메모리에 1분마다 읽어 두고, DB는 따로 도는 스레드가 20초마다 확인합니다. 다시 정상이 되면 한 번 더 알리고, 그동안 DB에 적지 못한 관리자 알림을 모아 보여 줍니다.

서버가 통째로 멈추면 스스로 알릴 수 없습니다. 바깥의 감시 서비스(예: UptimeRobot 무료, 5분 간격)에 `https://<사이트 주소>/healthz`를 등록해 응답이 없거나 200이 아니면 메일·텔레그램으로 받게 하세요. `/healthz`는 DB에 가장 작은 쿼리 하나만 보내고 `ok`를 답합니다(DB가 안 되면 5~10초 뒤 503이므로 감시 서비스의 응답 제한 시간은 10초보다 길게). 봇 차단에 걸리지 않고 방문 통계에도 세지 않습니다. 긴급 알림의 **서버 시작**을 받으면 직접 재시작하지 않았는데 서버가 다시 켜진 것(죽었다 살아남)도 알 수 있습니다.

### 8.7 백업과 복원

백업할 것:

- PostgreSQL 데이터베이스
- 업로드 폴더: 첨부·편집기 이미지, 배너·팝업 이미지, 레벨 아이콘
- 내 사이트 화면 폴더(`JAVABOARD_CUSTOM_DIR`): git에 올라가지 않으므로 따로 백업합니다(별도 저장소 권장)
- `.env`와 애플 `.p8` 키 파일, Firebase 서비스 계정 키 파일: 안전한 곳에 따로 보관합니다. 특히 `JAVABOARD_OTP_ENCRYPTION_KEY`는 DB 백업과 다른 곳에 둡니다(둘이 함께 유출되지 않게)

매일 백업은 소스 폴더에서 자기 계정으로 켠 사이트면 `./update-switch.sh --backup`을 씁니다(8.0). 서버 관리자가 `/opt/javaboard`에 올린 사이트면 [deploy/javaboard-backup.sh](deploy/javaboard-backup.sh)를 씁니다. root 소유로 옮깁니다. postgres 계정으로 백업하므로 비밀번호 파일이 필요 없습니다.

```bash
sudo install -m 700 /home/javaboard/javaboard/deploy/javaboard-backup.sh /usr/local/bin/javaboard-backup.sh
```

- 백업은 `/var/backups/javaboard`에 `<DB 이름>-날짜.dump`와 `files-날짜.tar.gz`로 생깁니다. DB 이름과 포트는 `/opt/javaboard/.env`의 DB 주소에서 읽습니다. DB가 다른 서버에 있으면 백업하지 않고 멈추므로 스크립트를 그 서버에 맞게 고칩니다.
- `pg_restore --list`는 백업 파일이 읽히는지 확인합니다(실패하면 스크립트가 멈춤). 어느 줄에서든 실패하면 텔레그램으로 알릴 수 있습니다: `/etc/javaboard-backup.conf`(root 소유, `chmod 600`)에 `TELEGRAM_BOT_TOKEN=`과 `TELEGRAM_CHAT_ID=` 두 줄을 넣습니다(없으면 알리지 않음). 봇은 서버 긴급 알림과 같은 봇을 써도 되고, chat id는 긴급 알림 받는 사람의 것과 같습니다. 백업이 아예 돌지 않는 것(cron 꺼짐)은 알 수 없으니, 가끔 백업 폴더의 날짜를 확인하세요.
- `data`와 `custom`, 그리고 `.env`에서 다른 곳으로 정한 업로드 폴더와 `JAVABOARD_CUSTOM_DIR`을 묶습니다. 정한 폴더가 없으면 백업은 하고 그 이름을 알려 줍니다. 묶는 동안 파일이 새로 올라오거나 지워져도 백업은 성공으로 끝납니다. 30일이 된 백업은 지웁니다(탈퇴·파기 기록보다 오래 남지 않게). 백업에는 탈퇴한 회원의 정보도 들어 있으므로 오래 두지 않습니다. 개인정보처리방침에 "백업은 30일 뒤 지워진다"고 적습니다([견본](docs/policies/privacy.md) 3항).
- 탈퇴·파기 기록 파일(`JAVABOARD_MEMBER_LEDGER_FILE`)은 백업에 넣지 않습니다. DB를 되살린 뒤 이 파일로 다시 탈퇴·파기하기 때문입니다(아래 "복원 순서").
- 백업을 다른 곳으로 보낸다면 암호화해 보냅니다. 예: [age](https://github.com/FiloSottile/age) 공개 키로 `age -r <공개 키> -o app_db-$DAY.dump.age app_db-$DAY.dump`(비밀 키는 서버에 두지 않음).
- root의 crontab(`sudo crontab -e`)에 매일 새벽 4시: `0 4 * * * /usr/local/bin/javaboard-backup.sh`
- 백업 폴더는 같은 서버만이 아니라 다른 곳(다른 서버, 외부 저장소)에도 복사해 둡니다.
- DB를 먼저 받고 파일을 나중에 묶으므로 둘 사이(보통 몇 분)에 지운 글의 첨부는 복원본에서 빠질 수 있습니다(글은 열리고 그 첨부만 받을 수 없음). 그래서 글이 적은 새벽에 돌립니다. 정확히 같은 시점이 필요하면 업데이트 전 백업처럼 앱을 잠시 멈추거나, 파일 시스템 스냅샷(LVM·ZFS 등)을 씁니다.

#### 파일이 많아지면: 바뀐 파일만 백업

위 예는 매일 업로드 폴더 전체를 `tar`로 묶습니다. 파일이 수만 개를 넘으면 오래 걸리고 백업 크기도 매일 전체만큼 늘어납니다. 올린 파일은 고쳐지지 않고 새로 생기거나 지워지기만 하므로, 바뀐 파일만 복사하는 방식이 잘 맞습니다.

`rsync --link-dest` 예: 날짜마다 폴더가 하나씩 생기고 각 폴더는 그날의 전체 모습입니다. 바뀌지 않은 파일은 전날 백업과 하드 링크로 공유해 디스크를 더 쓰지 않습니다. 위 스크립트의 `for folder in data custom`에서 `data`를 빼고 맨 아래 `find` 줄 위에 이 줄을 더합니다.

```sh
FILES=/var/backups/javaboard/files
mkdir -p "$FILES" && chmod 700 "$FILES"
LAST=$(ls -1d "$FILES"/20* 2>/dev/null | tail -n 1 || true)
rsync -a --delete ${LAST:+--link-dest="$LAST"} "$APP/data/" "$FILES/$DAY/" || [ $? -eq 24 ]
ls -1d "$FILES"/20* | head -n -30 | xargs -r rm -rf
```

- `24`는 복사하는 동안 사이트에서 지워진 파일이 있다는 뜻이라 실패로 보지 않습니다.
- 마지막 줄은 최근 30개만 남기고 지웁니다. 하드 링크라 다른 날 폴더의 파일은 남습니다.
- 다른 서버로 복사할 때도 `rsync -aH`(하드 링크 유지)를 쓰면 바뀐 파일만 갑니다. 암호화·중복 제거가 필요하면 `restic` 같은 백업 도구를 씁니다.
- 복원: `sudo rsync -a --delete /var/backups/javaboard/files/날짜/ /opt/javaboard/data/ && sudo chown -R javaboard:javaboard /opt/javaboard/data`

복원 순서(업데이트 되돌리기, 서버 장애 등). 앱을 멈춘 뒤 DB를 지우고 다시 만들어 넣습니다. **지금 DB의 내용은 모두 사라지므로** 복원 전 현재 상태도 한 번 더 백업해 둡니다. 복원하는 동안 회원이 들어오지 않게 nginx에서 정비 화면을 띄워 둡니다([8.4 "장애·정비 화면"](#장애정비-화면)).

```bash
sudo systemctl stop javaboard
```

```bash
sudo -u postgres psql -c "DROP DATABASE app_db;"
```

```bash
sudo -u postgres psql -c "CREATE DATABASE app_db OWNER app_user ENCODING 'UTF8' LC_COLLATE 'C.UTF-8' LC_CTYPE 'C.UTF-8' TEMPLATE template0;"
```

두 글자 검색(`pg_bigm`, 부록 C)을 쓰는 사이트면 넣기 전에 확장을 먼저 만듭니다. 빼먹으면 검색 색인이 빠진 채 복원됩니다. 먼저 만들어 두면 복원 때 `must be owner of extension pg_bigm` 오류 하나가 나오는데 무시해도 됩니다.

```bash
sudo -u postgres psql -d app_db -c "CREATE EXTENSION pg_bigm;"
```

뜻이 가까운 글 찾기(`pgvector`, 부록 F)를 쓰는 사이트도 똑같이 확장을 먼저 만듭니다. 빼먹으면 벡터 표가 빠진 채 복원됩니다. 그때는 부록 F의 3번을 실행하면 사이트가 벡터를 처음부터 다시 만듭니다(글은 잃지 않습니다). `must be owner of extension vector` 오류는 무시해도 됩니다.

```bash
sudo -u postgres psql -d app_db -c "CREATE EXTENSION vector;"
```

```bash
sudo cat /var/backups/javaboard/app_db-날짜.dump | sudo -u postgres pg_restore --no-owner --role=app_user -d app_db
```

업로드 폴더도 같은 시점으로 맞추려면(필요할 때만):

```bash
sudo tar -C /opt/javaboard -xzf /var/backups/javaboard/files-날짜.tar.gz data && sudo chown -R javaboard:javaboard /opt/javaboard/data
```

내 사이트 화면 폴더(`custom`)도 되살리려면 `data` 뒤에 `custom`을 붙입니다.

`/opt/javaboard` 밖에 둔 업로드 폴더는 묶음 안에 맨 앞 `/` 없이 들어 있습니다. 예를 들어 `/srv/uploads`면 `sudo tar -C / -xzf /var/backups/javaboard/files-날짜.tar.gz srv/uploads`로 되살립니다.

**업데이트를 되돌리는 중이면 여기서 켜지 않습니다.** 지금 켜면 새 버전이 되살린 DB를 다시 바꿉니다. 10.3의 3번으로 가서 이전 jar로 바꾼 뒤 켭니다.

```bash
sudo systemctl start javaboard
```

- `CREATE DATABASE`의 이름·로캘은 3절에서 만든 것과 같게 씁니다.
- `--role=app_user`로 복원한 테이블이 앱 계정 소유가 됩니다.
- **복원 뒤 서버가 켜질 때 자동으로 하는 일**: 탈퇴·파기 기록 파일(최근 30일)을 읽어, 백업 뒤에 탈퇴하거나 완전 삭제된 회원을 다시 탈퇴·완전 삭제합니다(관리자 감사 로그에 `system=true, restored=true`). 이어서 기다리는 날짜가 지난 탈퇴 회원을 완전 삭제합니다. 그래서 탈퇴한 회원이 복원으로 되살아나지 않습니다. 복원 뒤 새로 가입한 회원이 같은 번호를 받아도, 가입 전의 기록은 다른 사람 것으로 보고 건너뜁니다. 기록 파일을 지우거나 백업에서 덮어쓰면 이 일을 할 수 없습니다.
- **정비 화면을 내리기 전에** 서버 로그에서 `Member ledger:`로 시작하는 줄을 봅니다. `… members noted, … withdrawn or purged again, 0 failed, 0 unreadable lines`처럼 뒤의 두 수가 0이면 끝난 것입니다. `failed`가 있거나 `could not be read`가 나오면 관리자 알림도 생깁니다. 까닭을 고치고 서버를 다시 켜면 남은 회원만 다시 합니다.
- 복원한 DB의 메일 대기열에 남은 인증·비밀번호 재설정 메일은 링크가 만료됐으면 보내지 않고 버립니다.
- **복원 연습**: 백업이 실제로 복원되는지 가끔 다른 서버나 다른 DB 이름으로 복원해 앱을 붙여 봅니다. 이때 업로드 폴더(`data`)도 **복사본**을 쓰게 합니다. 운영 폴더를 그대로 가리키면 연습 DB에 없는 파일을 주인 없는 파일로 봅니다(너무 많으면 멈추고 알리지만, 몇 개뿐이면 지웁니다).

### 8.8 서버 여러 대

**서버 여러 대 운영은 아직 검증하지 않았습니다. 한 대로 운영하는 것을 권장합니다.** 여러 대가 필요하면 아래를 지키고 미리 시험하세요.

- 로그인 세션은 DB(`SPRING_SESSION`)에 있어 서버끼리 공유됩니다.
- 모든 서버에 같은 `.env` 값(특히 `JAVABOARD_OTP_ENCRYPTION_KEY`, `JAVABOARD_STORAGE_TIME_ZONE`)을 넣습니다.
- 업로드 폴더와 `custom/`은 모든 서버가 같은 내용을 봐야 합니다(공유 저장소).
- 현재 접속자는 `JAVABOARD_PRESENCE_STORE=redis`로 한곳에 모읍니다(대시보드의 현재 접속 회원 수도 함께).
- AI 연결(MCP)의 최근 접속 수와 호출 한도(앱 API 스로틀링도)는 서버마다 메모리로 셉니다. 여러 대면 대시보드 수는 그 서버의 수이고, 한도는 서버마다 따로 걸립니다. 호출 통계는 DB에 모이므로 합쳐서 보입니다.
- 다음 한도와 기록도 서버마다 메모리로 셉니다. 여러 대면 한도가 대수만큼 느슨해지고, 서버를 다시 켜면 처음부터 셉니다: 로그인 실패의 IP별 수(계정 잠금은 DB라 함께 셈), 가입 횟수 한도(`SignupLimit`), 웹 스로틀링과 404 차단(`web.*` 설정), 조회수 "사람마다 하루 한 번"(다른 서버로 가면 한 번 더 셀 수 있음).
- 정리·통계 쓰기 같은 예약 작업은 서버마다 따로 돕니다. 함께 돌아도 문제가 없는지는 검증하지 않았습니다.
- 권한 규칙은 서버마다 메모리에 60초까지 둡니다(`javaboard.acl.rules-cache-ttl`). 한 서버에서 권한을 바꾸면 다른 서버에는 최대 그 시간 뒤에 반영됩니다(게시판 목록 글 수, 홈 캐시도 서버마다 따로입니다). 게시판·그룹 목록(이름, 활성 여부, 그룹)도 서버마다 60초까지 두므로(`javaboard.board.settings-cache-ttl`), 게시판을 숨기거나 옮기면 다른 서버에는 최대 그 시간 뒤에 반영됩니다. 비로그인 사람의 글 목록·글 화면·댓글도 서버마다 5초까지 둡니다(`javaboard.board.visitor-cache`, `0s`면 끔).
- 업데이트 때는 한 대를 먼저 올려 마이그레이션을 마친 뒤 나머지를 올립니다.

## 9. 운영 전환(Live) 절차

개발·시험하던 사이트를 실제 서비스로 여는 날의 절차입니다. 한 번 순서대로 진행합니다.

### 9.1 전환 전 준비 (며칠 전)

- [ ] 도메인 DNS 연결, HTTPS 인증서 발급(8.4)
- [ ] 저장 시간대 `JAVABOARD_STORAGE_TIME_ZONE` 확정. **데이터가 생긴 뒤에는 바꿀 수 없습니다**
- [ ] SNS 로그인 **실제 키** 발급, 각 SNS 콘솔에 운영 도메인 콜백 등록(부록 E). 앱 검수나 비즈 앱 전환이 필요한 SNS는 미리 신청
- [ ] Turnstile을 쓰면 Cloudflare에 운영 도메인을 등록하고 키를 받음
- [ ] 메일: 보내는 도메인에 SPF·DKIM·DMARC, 메일 설정 화면의 사이트 주소를 운영 주소로
- [ ] 운영 DB를 새로 시작할지, 시험하던 DB를 그대로 쓸지 결정. 그대로 쓰면 시험 글·회원·관리자 계정·배너·팝업을 무엇을 지울지 목록을 만듦
- [ ] 백업 스크립트와 복원 순서 준비(8.7), 문제가 생겼을 때 되돌릴 기준 결정(예: 로그인이 10분 넘게 안 되면 되돌림)

### 9.2 전환 당일

- [ ] 운영 `.env` 최종 확인(8.2): `SPRING_PROFILES_ACTIVE=prod`, 실제 키, 절대 경로, 4.1 점검 명령에 아무것도 안 나옴
- [ ] 개발용 가짜 SNS(`./gradlew bootRunFakeSns`)는 운영에서 쓰지 않음(운영 프로필이면 기동을 거부합니다)
- [ ] 시작 로그에 오류·경고가 없는지(`journalctl -u javaboard`), `Custom screens` 줄이 의도한 화면 폴더인지
- [ ] 관리자: 본인 OTP 등록 후 `security.admin_otp_required` 켜기(부록 A), 쓰지 않는 관리자 계정 정리
- [ ] 약관·개인정보처리방침·수집 동의 본문이 실제 내용인지(`/admin/policies`, 견본을 썼다면 `[대괄호]`가 남지 않았는지)
- [ ] 시험용 게시판·글·배너·팝업·회원 정리(9.1 목록대로)
- [ ] 검색엔진 노출: 봇 차단 화면(`/admin/bot-block`)의 robots.txt 내용 확인, Google Search Console·네이버 서치어드바이저에 `https://내주소/sitemap.xml` 제출(저절로 만들어짐)
- [ ] 첫 백업을 받고 `pg_restore --list`로 확인
- [ ] 장애 알림(8.6 "장애 알림과 외부 감시"): 바깥 감시 서비스(예: UptimeRobot)에 `https://<사이트 주소>/healthz` 등록, 텔레그램 봇 토큰을 넣고 관리자 **긴급 알림** 화면에서 받는 사람마다 "서버 시작"·"운영 경고"(그리고 필요한 다른 종류)를 체크한 뒤 **시험 발송**, 백업 스크립트의 실패 알림 설정(8.7, `/etc/javaboard-backup.conf`)
- [ ] 아래 보안 점검표

### 9.3 보안 점검표

- [ ] HTTPS로만 접속되고, 8080·5432 포트가 밖에서 열리지 않음(8.5, 시험 때 연 8080도 닫음)
- [ ] SSH는 키로만 들어오고 비밀번호·root 로그인이 꺼짐(8.5)
- [ ] 여러 사람이 계정을 쓰는 서버면 `JAVABOARD_PROXY_SECRET`을 넣음(8.4)
- [ ] `prod` 프로필로 실행 중
- [ ] `/opt/javaboard/.env` 권한 600, 소유자 `javaboard`
- [ ] psql·셸 기록에 비밀번호·해시가 없음(3.1)
- [ ] `.env`·OTP 키·`.p8` 키가 DB 백업과 다른 곳에 보관됨
- [ ] 관리자 OTP 강제 켜짐
- [ ] 관리자 주소 숨김(`JAVABOARD_ADMIN_PATH`), 가능하면 허용 IP(`JAVABOARD_ADMIN_ALLOWED_IPS`); `https://<도메인>/admin/login`이 404(부록 B)
- [ ] 서버 시계 동기화 켜짐(1절)
- [ ] 백업이 매일 돌고 다른 곳에 복사됨

### 9.4 전환 뒤 확인 (실제 브라우저와 휴대폰으로)

- [ ] 회원가입 → (켰다면) 인증 메일 → 로그인, 아이디·비밀번호 찾기 메일
- [ ] 쓰는 SNS 로그인 모두
- [ ] 글쓰기·첨부·편집기 이미지·댓글, 게시판 권한(비회원으로도 확인)
- [ ] 관리자 로그인(OTP)
- [ ] 다음 날: 백업 파일이 생겼는지, 로그에 반복되는 오류가 없는지

### 9.5 문제가 생기면

- 정해 둔 되돌릴 기준에 닿으면 고치려고 오래 붙잡지 말고 되돌립니다(10.3).
- 로그인 자체가 막히면 비상 끄기를 씁니다: Turnstile은 `JAVABOARD_TURNSTILE_DISABLED=true`, 관리자 OTP는 `JAVABOARD_OTP_DISABLED=true`(재시작, 해결 뒤 지움).

## 10. 업데이트

### 10.1 업데이트하기

자기 계정의 폴더에서 켠 사이트(8.0)는 `git pull` 뒤 `./update-build.sh`, `./update-switch.sh`만 실행하면 됩니다. 이 절의 나머지는 서버 관리자가 `/opt/javaboard`에 올린 사이트 이야기입니다.

순서는 소스 받기(`git pull`), 새 버전 만들기(`./update-build.sh`, 사이트가 켜져 있는 동안), 운영 교체(`./update-switch.sh`)입니다.

업데이트 전 위치를 적어 둡니다(새 마이그레이션 확인, 내 화면 폴더 비교, 되돌리기에 씀). 새 버전이 켜지지 않아 고친 코드로 **다시 시도할 때는 새로 적지 않습니다**: 마지막으로 잘 돌던 버전의 위치가 남아 있어야 합니다.

> 실행 계정: **[javaboard]** — 소스 폴더(`/home/javaboard/javaboard`)에서 합니다.

```bash
git rev-parse HEAD > ../javaboard-before-update.txt
```

```bash
git pull
```

지난번에 되돌리면서 소스를 옛 위치로 돌렸으면(10.3) `You are not currently on a branch`가 나옵니다. `git checkout main`을 먼저 하고 다시 받습니다.

**자동으로 받고 빌드하기(8.0)를 쓰면** 받기와 빌드는 이미 되어 있으므로 `./update-switch.sh`만 실행하면 됩니다. 소스가 켜진 사이트보다 먼저 바뀌므로 위치는 `HEAD`가 아니라 만들어 둔 버전의 것을, 교체가 **잘 끝난 뒤에** javaboard 폴더에서 적어 둡니다. 다음 업데이트 때 아래의 비교와 되돌리기에 씁니다.

```bash
git rev-parse refs/javaboard/built > ../javaboard-before-update.txt
```

내 사이트 저장소를 쓰면 그 폴더에서도 `git pull`하고, 아래 스크립트(손으로 하면 빌드와 jar 복사)는 사이트 저장소 폴더에서 합니다.

이번에 새로 들어온 DB 마이그레이션을 확인합니다. 아무것도 나오지 않으면 DB는 바뀌지 않습니다.

```bash
git diff --name-only "$(cat ../javaboard-before-update.txt)" HEAD -- src/main/resources/db
```

- 이 문서의 변경 내역(`git log -p "$(cat ../javaboard-before-update.txt)"..HEAD -- INSTALL.md`)에서 새 환경변수나 설치 변경을 확인합니다.
- 새 마이그레이션이 있으면 사용자가 적은 시간에 점검 시간을 잡습니다.
  - 오래 걸리는 마이그레이션: V57(글마다 댓글 수를 한 번 세어 저장)은 글 30만 개·댓글 180만 개에서 약 1~1.5분 걸렸습니다(PostgreSQL 16). 그동안 기동이 멈춘 것처럼 보이니 로그를 보며 기다립니다. 마이그레이션에는 쿼리 시간 제한(사이트 설정 `db.statement_timeout_seconds`)이 걸리지 않습니다.
- 권장(리허설): 최근 백업을 다른 DB에 복원하고(8.7) 새 jar를 그 DB에 붙여 먼저 기동해 봅니다.

#### 새 버전 만들기 (사이트가 켜져 있는 동안)

> 실행 계정: **[javaboard]**

소스 폴더에서 실행합니다. 내 사이트 저장소를 쓰면 **사이트 저장소 폴더**의 같은 이름 스크립트를 실행합니다(예: 2cpu-custom, 옆의 javaboard를 씀).

```bash
./update-build.sh
```

- jar를 빌드하고, 새 jar의 기동 캐시를 `/opt/javaboard/app.next/`에 미리 만듭니다. 켜진 사이트와 운영 DB, `/opt/javaboard/.env`는 건드리지 않습니다. 업데이트 뒤 첫 기동이 절반 이하로 줄어, 멈춰 있는 시간이 짧아집니다(시험: 26초 → 8초).
- 그동안 메모리를 1GB쯤 더 씁니다(빌드는 따로 씀). 캐시를 못 만들어도 교체는 할 수 있고 첫 기동만 더 걸립니다.
- java 옵션은 지금 켜진 사이트의 것을 따릅니다. `ExecStart`의 옵션을 함께 바꾸면 그 첫 기동은 캐시 없이 켜집니다.

**받은 코드 확인.** `update-build.sh`는 빌드하기 전에 폴더마다(javaboard, 내 사이트 저장소) 코드를 GitHub와 견주고, 지난 빌드 뒤 들어온 PR의 제목을 보여 줍니다. 아래 경우에는 빌드하지 않고 멈춥니다.

| 멈추는 경우 | 할 일 |
|---|---|
| PR 없이 main에 들어온 코드가 있음 | 나온 주소에서 누가 무엇을 넣었는지 봅니다. 모르는 코드면 빌드하지 말고 GitHub 비밀번호와 토큰부터 바꿉니다 |
| 이 폴더에서만 바뀐 파일이나 커밋이 있음 | 내가 고친 것인지 봅니다 |
| 지난번에 빌드한 코드가 main에서 사라짐 | 누가 main의 기록을 바꿨는지 봅니다 |
| GitHub 테스트가 실패한 코드임 | 새 코드를 아직 받지 않은 폴더면 화면에 나온 `git pull`을 하고 다시 합니다. 최신 코드도 실패했으면 고쳐진 뒤 받습니다 |
| GitHub에서 답을 받지 못함 | 인터넷 연결을 봅니다. 로그인 없이 묻기 때문에 한 IP에서 한 시간에 60번까지만 되고, 넘으면 나중에 다시 합니다 |

- 테스트는 돌리지 않습니다. GitHub가 PR과 main에서 이미 돌렸고, 그 결과를 여기서 봅니다. 직접 돌리려면 `.env`를 불러오지 않은 셸에서 `./gradlew test`를 씁니다.
- 내용을 보고 그대로 빌드하려면 `./update-build.sh --anyway`. 한 번 그렇게 빌드한 main의 코드는 다음에 다시 묻지 않습니다.
- 멈추지 않는 경우: `git pull`을 하지 않은 폴더는 받지 않은 새 코드가 몇 개인지와 받는 명령을 알리고, 테스트가 실패한 코드가 아니면 그대로 빌드합니다. 테스트가 아직 돌고 있거나 기록이 없으면 그렇다고 알리고 빌드합니다. 처음 빌드할 때는 최근 20개만 봅니다. PR을 머지한 적이 없는 저장소는 들어온 코드의 제목만 보여 줍니다. 비공개 저장소는 git으로만 견주고, GitHub에서 받지 않은 폴더는 확인하지 않습니다.
- 막지 못하는 것: GitHub 계정을 빼앗은 사람이 PR을 만들어 머지한 코드, 이 확인 스크립트까지 고친 코드(스크립트도 `git pull`로 함께 바뀜), 받아 쓰는 라이브러리에 숨은 코드. 그래서 PR 제목이 아는 것인지 직접 보고, 계정은 [FAQ](FAQ.md#빌드하는-사이에-누가-코드를-숨겨-넣으면-알-수-있나요)대로 지킵니다.

#### 운영 교체

> 실행 계정: **[javaboard]** — `sudo`로 실행하지 않습니다.

```bash
./update-switch.sh
```

차례로 점검 화면 켜기, 사이트 멈추기, 백업(8.7), 이전 jar를 `javaboard.jar.prev`로 남기기, 새 jar와 `javaboard-start.sh`로 바꾸기, 켜기, `/healthz`가 답할 때까지 기다리기, 점검 화면 끄기를 합니다.

- 백업이 실패하면 바꾸지 않고 처음 상태로 돌려 둡니다: 켜져 있던 사이트는 이전 버전을 다시 켜고, 꺼져 있던 사이트와 이미 켜져 있던 점검 화면은 그대로 둡니다.
- `javaboard.jar.prev`에는 정상으로 켜진 적이 있는 버전만 남깁니다(켜진 것을 확인한 jar의 체크섬을 `javaboard.jar.ok`에 적어 둠). 켜지지 않은 버전을 다시 바꿔도 마지막으로 잘 돌던 jar가 남습니다.
- 새 버전이 10분 안에 켜지지 않으면 점검 화면을 켜 둔 채 알려 주고 끝납니다. DB 마이그레이션이 이미 적용됐을 수 있어 자동으로 되돌리지 않습니다. 10.2대로 고치거나 10.3대로 되돌립니다. DB 변경이 더 오래 걸리는 업데이트면 기다리는 시간을 초로 늘립니다(`JAVABOARD_START_WAIT=1800 ./update-switch.sh`).
- 점검 화면은 `/var/www/javaboard-pages` 폴더가 있을 때만 켜고 끕니다(8.4). 관리자 IP에서는 점검 중에도 사이트가 열립니다.
- 앱 폴더가 `/opt/javaboard`가 아니면 두 스크립트 모두 환경변수 `JAVABOARD_HOME`으로 알려 줍니다. 서비스 이름은 `javaboard`(8.3)여야 합니다.

**처음 한 번: 교체 권한.** `javaboard` 계정에는 `sudo` 권한이 없으므로, 교체에 필요한 명령 다섯 개만 허용합니다. **[관리자]** 계정에서 `sudo visudo -f /etc/sudoers.d/javaboard`로 열어 한 줄로 넣습니다. 백업 스크립트(8.7)도 먼저 만들어 둡니다.

```text
javaboard ALL=(root) NOPASSWD: /usr/bin/systemctl stop javaboard, /usr/bin/systemctl start javaboard, /usr/local/bin/javaboard-backup.sh "", /usr/bin/touch /var/www/javaboard-pages/maintenance.on, /usr/bin/rm -f /var/www/javaboard-pages/maintenance.on
```

- 적힌 그대로의 명령만 되고 다른 `sudo`는 여전히 안 됩니다. 백업 스크립트는 root 소유(`chmod 700`)여야 합니다. `javaboard` 계정이 고칠 수 있으면 root 권한을 넘겨주는 것과 같습니다.
- 소스 폴더의 스크립트를 관리자 계정이나 `sudo`로 실행하지 않는 것도 같은 까닭입니다. 그 파일은 `javaboard` 계정이 고칠 수 있습니다.

#### 손으로 교체하기

스크립트를 쓰지 않으면 같은 일을 명령으로 합니다. [javaboard] 소스 폴더에서 빌드하고 기동 캐시를 만듭니다(캐시는 선택).

```bash
./gradlew bootJar && JAVABOARD_APP_DIR=/opt/javaboard/app deploy/javaboard-start.sh --prepare build/libs/javaboard.jar
```

앱을 멈추고 **멈춘 상태에서** 백업합니다(백업 뒤에 쓰인 데이터가 없게). 점검 화면은 멈추기 전에 켜고(`sudo touch /var/www/javaboard-pages/maintenance.on`), 기동을 확인한 뒤 끕니다(`sudo rm /var/www/javaboard-pages/maintenance.on`).

> 실행 계정: **[관리자]** — `exit`로 관리자 계정에 돌아와서 합니다.

```bash
sudo systemctl stop javaboard && sudo /usr/local/bin/javaboard-backup.sh
```

```bash
sudo cp /opt/javaboard/javaboard.jar /opt/javaboard/javaboard.jar.prev
```

```bash
sudo cp /home/javaboard/javaboard/build/libs/javaboard.jar /opt/javaboard/javaboard.jar && sudo systemctl start javaboard
```

`deploy/javaboard-start.sh`가 바뀌었으면 켜기 전에 `/opt/javaboard/`에도 다시 복사합니다(8.2).

#### 교체한 뒤

- 정비 화면 파일이 바뀌었으면(`deploy/nginx/`) `/var/www/javaboard-pages/`에도 다시 복사합니다(8.4). `update-switch.sh`는 바뀐 파일이 있으면 복사할 명령을 알려 줍니다.
- 백업 스크립트가 바뀌었으면(`deploy/javaboard-backup.sh`) 다시 설치합니다(8.7의 `install` 명령).
- 기동할 때 새 마이그레이션이 자동으로 적용됩니다. `journalctl -u javaboard -f`로 `Started JavaboardApplication`까지 확인합니다.
- 이미 적용된 마이그레이션 파일은 고치지 않습니다. 고치면 기동이 실패합니다.
- [javaboard] 화면을 `custom/`에 복사해 고쳐 썼다면 `scripts/custom-changes.sh "$(cat ../javaboard-before-update.txt)"`로 원본이 바뀐 파일을 확인하고 옮깁니다([DEVELOPMENT.md](DEVELOPMENT.md) "6"). `src/main` 아래를 직접 고쳤다면 `git pull`이 충돌하므로 `custom/`으로 옮기세요.
- 새 관리자 메뉴가 생기면 최고 관리자는 바로 쓸 수 있습니다. 일반 관리자에게는 메뉴 권한을 따로 줍니다.
- 메일 서버·업로드 한도·운영 경고 기준은 `.env`가 아니라 관리자 화면에서 정합니다(메일 설정, 사이트 설정). 예전에 `.env`에 넣었던 `JAVABOARD_MAIL_HOST` 같은 줄은 더 읽지 않으니 화면에 옮겨 적고 지웁니다. `.env`에는 SMTP 비밀번호 `JAVABOARD_MAIL_PASSWORD`만 남깁니다.

### 10.2 기동이 실패했을 때

PostgreSQL에서는 마이그레이션이 버전마다 하나의 트랜잭션으로 실행됩니다. 한 버전이 실패하면 **그 버전은 통째로 취소**되고 앱은 기동하지 않습니다. 같은 업데이트에서 먼저 성공한 버전은 적용된 채로 남습니다(DB가 중간 버전까지 올라간 상태). 로그(`journalctl -u javaboard`)를 보고 경우에 맞게 처리합니다.

| 로그 내용 | 뜻과 조치 |
|---|---|
| `Migration V…__….sql failed` 와 SQL 오류 | 그 버전은 취소된 상태입니다. 원인(권한, `pg_trgm` 확장, 디스크 공간, 잠금 시간 초과 등)을 고치고 다시 기동하면 그 버전부터 이어서 적용됩니다 |
| `Validate failed` / `checksum mismatch` | 이미 적용된 마이그레이션 파일이 바뀌었습니다. 파일을 원래대로 되돌립니다(`git status`, `git diff`). 원인을 모르면 `flyway repair` 같은 기록 수정은 하지 않습니다 |
| `Schema-validation: missing column` 등 | jar와 DB의 버전이 맞지 않습니다. 빌드한 jar가 받은 소스와 같은지 확인합니다 |
| 기동이 멈춘 것처럼 보임 | 다른 서버나 프로세스가 같은 DB에 마이그레이션 중이거나 긴 잠금을 잡고 있는지 확인합니다. 서버 여러 대는 한 대씩 올립니다 |

원인을 점검 시간 안에 고칠 수 없으면 되돌립니다(10.3).

### 10.3 되돌리기

마이그레이션에는 되돌리는 기능이 없습니다. **업데이트 직전 백업으로 복원하는 것이 확실한 방법**입니다.

**순서가 중요합니다.** 되살린 DB는 이전 버전이 처음 열어야 합니다. 새 버전이 먼저 켜지면 DB를 다시 바꾸고, 이미 켜진 서비스는 jar를 바꾼 뒤 `start`를 해도 새 버전 그대로 돕니다.

1. [관리자] 점검 화면을 켜고(이미 켜져 있으면 그대로) 앱을 멈춥니다.

   ```bash
   sudo touch /var/www/javaboard-pages/maintenance.on
   ```

   ```bash
   sudo systemctl stop javaboard
   ```

2. [관리자] 8.7의 복원 순서로 이전 버전과 맞는 백업을 복원합니다(업로드 폴더는 필요할 때만). **8.7의 마지막 `systemctl start`는 하지 않습니다.**

   맞는 백업은 `javaboard.jar.prev`를 남긴 시각 전에 만든 것 중 가장 새것입니다. 업데이트가 두 번 이어서 실패했으면 그 뒤의 더 새 백업은 실패한 버전이 이미 바꾼 DB이니 쓰지 않습니다.

   ```bash
   ls -l --time-style=full-iso /opt/javaboard/javaboard.jar.prev && sudo ls -l /var/backups/javaboard
   ```

3. [관리자] 이전 jar로 바꾸고 켭니다.

   ```bash
   sudo cp /opt/javaboard/javaboard.jar.prev /opt/javaboard/javaboard.jar && sudo systemctl start javaboard
   ```

4. [관리자] `curl http://127.0.0.1:8080/healthz`가 `ok`를 답하고 서버 로그의 `Member ledger:` 줄(8.7)이 괜찮으면 점검 화면을 끕니다. 관리자 IP에서는 점검 중에도 사이트가 열리므로, 끄지 않은 것을 모르기 쉽습니다.

   ```bash
   sudo rm -f /var/www/javaboard-pages/maintenance.on
   ```

5. [javaboard] 소스도 이전 위치로 돌려 둡니다. 다음 업데이트 때는 `git pull` 전에 `git checkout main`을 먼저 합니다.

   ```bash
   git checkout "$(cat ../javaboard-before-update.txt)"
   ```

- 업데이트 뒤에 쓰인 글·가입 등은 복원하면 사라집니다. 그래서 업데이트는 점검 시간 안에서 하고, 되돌릴지도 그 안에서 정합니다.
- DB를 복원하지 않고 이전 jar만 올리는 것은 마이그레이션 내용에 따라 될 수도 있고 안 될 수도 있습니다(보장하지 않음).

## 11. 문제 해결

| 증상 | 확인할 것 |
|---|---|
| 기동 중 DB 연결 오류 | `.env`의 주소·계정·비밀번호, PostgreSQL 실행 여부, `pg_hba.conf` 접속 허용 |
| 개발(`bootRun`)에선 되는데 운영에서 DB·메일 비밀번호가 틀리다고 나옴 | 값에 역슬래시·따옴표·`$`·공백이 있는지(4.1 점검 명령). systemd는 이 문자를 다르게 읽습니다 |
| `Port 8080 was already in use` | 이미 실행 중인 앱이 있는지(`ss -ltnp 'sport = :8080'`), 개발 서버를 두 번 켜지 않았는지 |
| `Validate failed` / 마이그레이션 오류 | 10.2 |
| 두 글자로 검색하면 "3글자 이상인 낱말을 하나는 넣어 주세요" | 기본 동작입니다. 두 글자만으로도 찾아야 하면 `pg_bigm`을 설치하고 `search.bigram_enabled`를 켭니다(부록 C). 켰는데도 그러면 관리자 화면 시스템 상태의 "두 글자 검색" 줄을 봅니다. 색인이 없다고 나오면 부록 C 3의 색인 만들기를 실행합니다 |
| `extension "pg_trgm" is not available` | contrib 패키지 설치(`postgresql-contrib`), PostgreSQL 13 이상인지, 계정이 DB 소유자인지 |
| OTP 키 오류로 기동 실패 | `JAVABOARD_OTP_ENCRYPTION_KEY`가 `openssl rand -base64 32`로 만든 32바이트 Base64 값인지 |
| 관리자 로그인 화면이 404 | `JAVABOARD_ADMIN_PATH`를 넣었다면 `/<값>/admin`(또는 `/<값>/admin/login`)으로 엽니다. 값을 바꿨다면 앱을 다시 시작해야 반영됩니다. 허용 IP를 넣었다면 지금 내 IP가 목록에 있는지, 프록시 뒤라면 `prod` 프로필인지 확인합니다(부록 B) |
| 관리자가 OTP로 들어가지 못함 | 서버 시계가 맞는지(NTP), 다른 최고 관리자의 "2단계 인증 초기화", 최후에는 `JAVABOARD_OTP_DISABLED=true`로 재시작(부록 A) |
| 시간대 오류로 기동 실패 | `JAVABOARD_STORAGE_TIME_ZONE`이 올바른 ID(예: `Asia/Seoul`)인지 |
| 관리자 로그인이 안 됨 | `/admin/login`으로 들어갔는지, `users.status='ACTIVE'`, `admin_users.is_active=TRUE`, 해시를 그대로 넣었는지. 여러 번 틀리면 잠시 차단됩니다(기본 15분) |
| 운영에서 로그인이 바로 풀림 | HTTPS로 접속했는지, 프록시가 `X-Forwarded-Proto`를 보내는지, `JAVABOARD_PROXY_SECRET`을 넣었다면 nginx가 같은 값을 보내는지(8.4) |
| 업데이트한 뒤 nginx가 502(장애 화면)를 보이는데 앱은 켜져 있음 | nginx가 앱과 다른 컴퓨터에 있으면 `.env`에 `SERVER_ADDRESS=0.0.0.0`이 필요합니다(`prod`는 `127.0.0.1`에서만 받음, 8.4) |
| `http://` 주소에서 로그인해도 다시 로그인 화면이 나옴 | `prod` 프로필은 HTTPS 전용입니다. HTTPS로 열거나, 내부망 시험 서버면 `prod`를 끕니다(8.4 "시험 서버") |
| 큰 파일 업로드 실패 | nginx `client_max_body_size`, 관리자 사이트 설정 "첨부·이미지"의 `attachment.max_file_mb`·`attachment.max_request_mb`, 게시판의 첨부 크기, 웹편집기 사진은 관리자 웹편집기 메뉴의 "사진 한 장의 크기", Cloudflare를 거치면 그 요금제의 한도(무료는 한 번에 100MB) |
| 업로드·저장 때 권한 오류(`AccessDenied`, `Permission denied`) | 업로드 폴더가 실행 계정(`javaboard`) 소유인지, 경로가 절대 경로인지 |
| 화면이 예전 모양이거나 CSS가 깨짐 | `custom/` 파일을 바꾼 뒤 재시작했는지, 시작 로그의 `Custom screens` 줄, 브라우저 개발자 도구 콘솔의 CSP 오류([DEVELOPMENT.md](DEVELOPMENT.md) "3") |
| Turnstile 키를 잘못 넣어 로그인할 수 없음 | `.env`에 `JAVABOARD_TURNSTILE_DISABLED=true`를 넣고 재시작 → 관리자 로그인 → 봇 차단에서 키를 고치거나 "사용"을 끈 뒤 그 줄을 지우고 다시 재시작 |
| 아이디·비밀번호 찾기가 "준비 중" | 메일 설정 화면 위의 "발송 안 됨": 고른 서비스의 키(다른 메일 서버면 서버 주소)와 보내는 주소, 사이트 주소가 모두 있는지 |
| 찾기·인증 메일이 오지 않음 | 메일 설정의 "시험"(받을 주소에 보내기) 결과, 서버 로그의 "Sending a mail failed", SMTP 아이디·`JAVABOARD_MAIL_PASSWORD`(앱 비밀번호), 포트·연결 보안, 스팸함, 메일 서비스의 하루 한도. 같은 계정에는 종류별로 1분에 한 번, 하루 10통(가입 인증은 5통)까지만 보냅니다(사이트 설정 "메일·인증" 그룹에서 바꿈) |
| 접속이 많을 때 화면이 수십 초 걸리거나 로그에 `Connection is not available, request timed out` | DB 연결이 모두 쓰이는 중입니다. 느린 쿼리가 연결을 잡고 있는지(PostgreSQL `log_min_duration_statement`, `pg_stat_activity`) 먼저 보고, DB CPU가 남으면 `JAVABOARD_DB_POOL_SIZE`를 늘립니다(4.2). 부하 테스트로 확인하는 법은 [scripts/loadtest](scripts/loadtest/README.md) |
| 오류 기록이나 로그에 `canceling statement due to statement timeout` 또는 `due to lock timeout` | 쿼리 하나가 쿼리 시간 제한(사이트 설정 `db.statement_timeout_seconds`, 기본 30초)보다 오래 돌았거나 잠금을 잠금 대기 제한(`db.lock_timeout_seconds`, 기본 10초)보다 오래 기다려 DB가 취소했습니다. 어느 화면·작업의 어떤 쿼리였는지는 관리자 화면 "느린 쿼리 기록"에 있습니다. 같은 주소에서 되풀이되면 그 쿼리와 두 글자 검색 색인(부록 C)을 확인합니다. 한도를 늘리는 것은 마지막 방법입니다 |
| SNS 버튼이 안 보임 | `.env`에 그 SNS 키가 있는지, 재시작했는지, 사이트 설정 `social.<SNS>.enabled` |

## 부록 A. 관리자 OTP (2단계 로그인)

관리자가 로그인할 때 비밀번호 다음에 휴대폰 인증 앱의 6자리 코드(TOTP, 30초마다 바뀜)를 한 번 더 입력하게 합니다. 관리자마다 OTP 앱 대신 GitHub 계정으로 확인하게 할 수도 있습니다(아래 "GitHub 계정으로 확인"). 설치할 때는 꺼져 있고, 아래 순서대로 켭니다.

**어떻게 보관하나요**

- 관리자마다 다른 OTP 비밀값은 AES-256-GCM으로 **암호화해서 DB에만** 저장합니다(`users.totp_secret_enc`). 평문은 어디에도 남지 않습니다.
- 암호화 키는 **`.env`의 `JAVABOARD_OTP_ENCRYPTION_KEY`에만** 둡니다. DB나 관리자 화면에는 없습니다.
- 그래서 DB 백업만 새거나 `.env`만 새서는 OTP 코드를 만들 수 없습니다. **DB 백업과 `.env`는 서로 다른 곳에 보관하세요.**

### 1단계: 암호화 키 만들기

서버에서 32바이트 무작위 키를 만듭니다. 이 값은 비밀번호처럼 다루고 문서·채팅·커밋에 적지 않습니다.

```bash
openssl rand -base64 32
```

출력된 한 줄을 `.env`에 넣습니다(따옴표·`export` 없이).

```sh
JAVABOARD_OTP_ENCRYPTION_KEY=여기에_위에서_만든_값
```

- 운영 서버는 `/opt/javaboard/.env`(systemd `EnvironmentFile`)에 넣고 권한을 `chmod 600`으로 둡니다.
- 서버가 여러 대면 **모든 서버에 같은 키**를 넣습니다.
- 키 형식이 틀리면(32바이트 Base64가 아니면) 서버가 시작되지 않고 로그에 `JAVABOARD_OTP_ENCRYPTION_KEY must be 32 random bytes`가 남습니다.
- **한 번 정한 키는 바꾸지 않습니다.** 바꾸면 등록된 OTP가 모두 맞지 않게 됩니다(아래 "키를 잃었거나 바꿔야 할 때").
- 키는 `.env` 백업과 함께 안전한 곳에 따로 보관합니다. 키를 잃으면 모든 관리자가 OTP를 다시 등록해야 합니다.

### 2단계: 재시작하고 확인

```bash
sudo systemctl restart javaboard
```

(개발 서버는 `./gradlew bootRun`을 다시 실행합니다. `.env`는 기동할 때만 읽습니다.)

관리자로 로그인해 화면 위쪽(로그아웃 버튼 왼쪽)의 **OTP**를 엽니다. **1안 OTP 앱** 상자에 "아직 쓸 수 없습니다"가 보이지 않고 QR 코드가 나오면 준비된 것입니다.

### 3단계: 본인 OTP 등록

1. 휴대폰에 인증 앱을 준비합니다.
   - iPhone: 설치 없이 기본 **암호**(Passwords) 앱 또는 카메라로 QR을 찍으면 "인증 코드 설정"이 나옵니다
   - 안드로이드: Google Authenticator, Microsoft Authenticator 등
   - 그 밖에 1Password, Bitwarden 같은 비밀번호 관리자도 됩니다
2. 관리자 화면 **OTP**(`/admin/otp`)의 QR 코드를 앱으로 찍습니다. QR을 찍을 수 없으면 QR 아래의 문자열(4자씩 띄어 쓴 키)을 앱에 직접 입력합니다(종류: 시간 기반).
3. 앱에 나온 6자리 코드를 입력하고 **등록**을 누릅니다.
4. 이제 이 계정은 강제 설정과 관계없이 로그인할 때마다 OTP를 묻습니다.

복구 코드는 없습니다. 저장해 둔 코드가 새면 OTP를 건너뛸 수 있어서입니다. 휴대폰을 잃으면 아래처럼 OTP를 초기화합니다.

### 4단계: 모든 관리자에게 강제 (선택)

**사이트 설정**(`/admin/settings`)의 **로그인·계정 보안** 그룹에서 **2단계 인증 필수**(`security.admin_otp_required`)를 켜고 저장합니다.

- 서버에 키가 없으면 "서버에 OTP 암호화 키(JAVABOARD_OTP_ENCRYPTION_KEY)가 없습니다."로 거부됩니다.
- 저장하는 관리자 본인 2단계 인증(OTP나 GitHub)이 없으면 "먼저 본인 2단계 인증(OTP나 GitHub)을 등록하세요."로 거부됩니다(혼자 켜서 모두 잠기는 일을 막기 위함).
- 켜면 OTP가 없는 관리자는 다음 로그인 때 비밀번호 다음에 **OTP 등록 화면**으로 가서 등록을 마쳐야 들어갑니다(이미 로그인해 있던 세션은 그대로).
- 켜져 있는 동안은 누구도 자기 OTP를 해제할 수 없습니다.
- 끄면(`false`) 등록하지 않은 관리자는 다시 비밀번호만으로 들어오고, 등록한 관리자는 계속 OTP를 씁니다.
- 최고 관리자는 **관리자 관리**(`/admin/users`)에서 관리자마다 **OTP 없이 로그인**을 고를 수 있습니다(신고 처리처럼 맡긴 메뉴가 적은 관리자용). 최고 관리자 계정은 고를 수 없습니다.

### GitHub 계정으로 확인 (선택)

OTP 앱 대신 GitHub 계정으로 2단계를 할 수 있습니다. 관리자마다 OTP 앱과 GitHub 중 하나를 고르고, 필수 설정이 켜져 있으면 둘 중 하나가 있어야 합니다.

1. GitHub에서 **Settings → Developer settings → OAuth Apps → New OAuth App**([바로 가기](https://github.com/settings/applications/new))으로 앱을 만듭니다. 넣을 두 주소는 최고 관리자로 로그인해 화면 위의 **GitHub**를 누르면 내 사이트에 맞게 나옵니다.
   - Homepage URL: 사이트 주소(예: `https://example.com`)
   - Redirect URI(Authorization callback URL): `https://example.com/admin/login/github/callback`(관리자 비밀 경로를 쓰면 `https://example.com/<비밀 경로>/admin/login/github/callback`)
2. 만든 앱의 Client ID와 새로 만든 Client secret을 `.env`에 넣고 재시작합니다(값은 문서·채팅·커밋에 적지 않음).
   ```sh
   JAVABOARD_ADMIN_GITHUB_CLIENT_ID=여기에_Client_ID
   JAVABOARD_ADMIN_GITHUB_CLIENT_SECRET=여기에_Client_secret
   ```
3. 관리자마다 화면 위 **GitHub**(2단계 인증 화면)의 **2안 GitHub 계정**에서 **GitHub 계정 연결**을 누르고 GitHub에서 로그인합니다. OTP를 쓰던 관리자는 지금 OTP 코드를 넣어야 바꿀 수 있습니다.

- GitHub 계정에 **GitHub 자체의 2단계 인증**이 켜져 있어야 연결되고 로그인됩니다. 한 GitHub 계정은 관리자 한 명에게만 연결됩니다.
- 저장하는 것은 GitHub 계정 번호와 아이디뿐이고 토큰은 저장하지 않습니다.
- 로그인 때는 비밀번호 다음 **GitHub로 확인**을 눌러, 연결한 계정으로 GitHub에 로그인돼 있어야 끝납니다. 다른 계정은 틀린 OTP 코드처럼 셉니다.
- GitHub 계정을 잃으면 OTP와 같이 최고 관리자가 **2단계 인증 초기화**를 합니다.

### 로그인할 때

1. `/admin/login`에서 아이디·비밀번호
2. **OTP 확인** 화면에서 앱의 6자리 코드 입력(GitHub를 연결한 관리자는 **GitHub로 확인**)

- 비밀번호 다음 단계는 5분 안에 마쳐야 합니다. 그 사이에는 관리자 화면이 열리지 않습니다.
- 같은 코드는 한 번만 받습니다. 방금 쓴 코드가 거부되면 다음 코드(30초 뒤)를 넣으세요.
- 틀린 코드는 비밀번호 실패와 똑같이 셉니다. 사이트 설정 `login.*`의 한도를 넘으면 정해진 시간 동안 로그인이 차단되고, 한 번에 5번 틀리면 비밀번호부터 다시 합니다.
- 관리자는 로그인 화면으로만 들어옵니다. 요청마다 아이디·비밀번호를 보내는 방식(HTTP Basic)은 OTP 단계가 없어서 받지 않습니다.

### 휴대폰을 바꾸거나 잃었을 때

| 상황 | 방법 |
|---|---|
| 새 휴대폰으로 옮김(강제 설정 꺼짐) | **OTP** 화면에서 현재 코드로 **해제** → 다시 등록 |
| 새 휴대폰으로 옮김(강제 설정 켜짐) | 최고 관리자에게 초기화를 부탁 → 다음 로그인 때 새 휴대폰으로 등록 |
| 휴대폰이나 GitHub 계정을 잃음 | 최고 관리자가 **관리자 관리**(`/admin/users`)에서 그 관리자의 **2단계 인증 초기화** |

- 관리자 목록에서 OTP를 등록한 계정에는 **OTP**, GitHub를 연결한 계정에는 **GitHub** 표시가 있고, 최고 관리자에게만 **2단계 인증 초기화** 버튼이 보입니다. 초기화하면 OTP와 GitHub 연결이 지워집니다.
- 최고 관리자가 혼자이고 휴대폰을 잃었다면 아래 비상 끄기로 서버에서 잠시 OTP를 끄고 들어가, OTP를 다시 등록한 뒤 다시 켭니다.

### 비상: OTP 확인 끄기

모든 최고 관리자가 들어갈 수 없을 때만 씁니다.

1. 서버의 `.env`에 `JAVABOARD_OTP_DISABLED=true`를 넣고 재시작합니다(시작 로그에 경고가 남습니다).
2. 비밀번호만으로 로그인해 **관리자 관리**에서 필요한 계정의 OTP를 초기화합니다.
3. `.env`에서 `JAVABOARD_OTP_DISABLED` 줄을 지우고 다시 재시작합니다. 켜 둔 채로 두면 아무에게도 OTP를 묻지 않습니다.
4. 로그인해 OTP를 다시 등록합니다.

### 키를 잃었거나 바꿔야 할 때

키가 바뀌면 저장된 OTP 비밀값을 풀 수 없어 모든 OTP 코드가 "올바르지 않습니다"가 됩니다(서버 로그에 `does not decrypt` 경고). 키가 유출되었다고 의심될 때도 같은 순서로 바꿉니다.

1. 새 키를 만들어 `JAVABOARD_OTP_ENCRYPTION_KEY`를 바꾸고, 같은 `.env`에 `JAVABOARD_OTP_DISABLED=true`를 넣고 재시작합니다.
2. 최고 관리자로 로그인해 **관리자 관리**에서 OTP 표시가 있는 모든 계정을 **2단계 인증 초기화**합니다(본인 포함).
3. `JAVABOARD_OTP_DISABLED` 줄을 지우고 재시작합니다.
4. 각 관리자가 OTP를 새로 등록합니다(강제 설정이 켜져 있으면 로그인 때 자동으로 등록 화면).

### 서버 시계

TOTP는 서버와 휴대폰의 시각으로 코드를 만듭니다. 서버 시계가 30초 넘게 틀리면 맞는 코드도 거부됩니다. 운영 서버는 시간 동기화를 켜 둡니다.

```bash
timedatectl status
```

`System clock synchronized: yes`가 아니면 `sudo timedatectl set-ntp true`로 켭니다.

### 기록

- 등록·해제·초기화: **관리자 감사 로그**(`ADMIN_OTP_ENABLE`, `ADMIN_OTP_DISABLE`, `ADMIN_OTP_RESET`)
- OTP로 마친 로그인: **보안 로그**의 `ADMIN_LOGIN_SUCCESS`(세부 `otp=code`, 로그인 중 등록이면 `otp=setup`)
- 틀린 코드: **보안 로그**의 `LOGIN_FAILURE`(사유 `OTP_INVALID`)

## 부록 B. 관리자 주소 숨기기와 허용 IP

관리자 화면(`/admin`)은 누구나 짐작할 수 있는 주소라 비밀번호 대입 시도를 받기 쉽습니다. 서버 환경변수 두 개로 문을 좁힙니다. 관리자 화면이 아니라 서버 설정이므로, 화면에서 잘못 눌러 관리자가 갇히는 일은 없습니다. 바꾼 뒤에는 재시작해야 적용됩니다. 값이 틀리면(경로 형식, IP 형식) 서버가 시작하지 않고 로그에 이유가 남습니다.

### 비밀 경로 (`JAVABOARD_ADMIN_PATH`)

1. 짐작하기 어려운 값을 만듭니다(영문·숫자·`-`·`_` 8~64자, `admin`·`api`는 안 됨). 예: `openssl rand -hex 12`.
2. 서버 `.env`에 `JAVABOARD_ADMIN_PATH=<값>`을 넣고 재시작합니다.
3. 이제 관리자 주소는 `https://<도메인>/<값>/admin`입니다. 로그인 전이면 로그인 화면(`/<값>/admin/login`), 로그인했으면 대시보드(`/<값>/admin/dashboard`)로 갑니다. 관리자 화면이 안에서 쓰는 요청도 `/<값>/api/admin/...`로 바뀝니다. 원래 `/admin`, `/api/admin` 주소는 없는 주소처럼 404를 돌려줍니다.

- 관리자 화면의 링크·이동, 사이트 위쪽의 "관리자 포털" 링크는 자동으로 새 주소를 씁니다.
- 새 주소는 관리자끼리만 알리고, 브라우저 즐겨찾기를 바꿉니다. 값이 새어 나갔다면 바꾸고 재시작하면 됩니다.
- 비밀 경로는 숨기는 것일 뿐 잠금이 아닙니다. OTP 강제(부록 A)와 허용 IP를 함께 쓰세요.

### 허용 IP (`JAVABOARD_ADMIN_ALLOWED_IPS`)

- 관리자가 접속하는 IPv4 주소나 대역을 쉼표로 적습니다. 예: `JAVABOARD_ADMIN_ALLOWED_IPS=203.0.113.7, 198.51.100.0/24`(대역은 `/8`~`/32`).
- 목록에 없는 주소는 관리자 주소에서 404를 받습니다. 사이트와 회원 앱은 그대로 쓸 수 있습니다.
- 앱은 nginx가 `X-Forwarded-For`로 보낸 방문자의 IP를 봅니다(8.4의 nginx 설정에 들어 있음, 운영은 `prod` 프로필로 실행). Cloudflare처럼 프록시 앞에 또 다른 프록시가 있으면 nginx의 `real_ip` 설정으로 실제 방문자 IP를 넘겨야 합니다(부록 D).
- 집이나 사무실 IP가 바뀌면 들어가지 못합니다. 그럴 때는 서버에서 값을 고치고 재시작합니다.

### 관리자 API는 공개하지 않음

관리자 화면이 안에서 쓰는 요청(`/api/admin`)은 로그인 화면(+OTP)으로 들어온 세션과 CSRF 토큰으로만 받습니다. 요청마다 아이디·비밀번호를 보내는 방식(HTTP Basic)이나 API 문서(Swagger)는 없어서, 스크립트로 비밀번호를 보내 관리자 기능을 부를 수 없습니다.

## 부록 C. 두 글자 검색 (pg_bigm, 선택)

> 실행 계정: **[관리자]**

기본 설치에서는 검색어에 **3글자 이상인 낱말이 하나는** 있어야 합니다("자바"처럼 두 글자뿐이면 "3글자 이상인 낱말을 하나는 넣어 주세요."). 기본 검색 색인(`pg_trgm`)은 세 글자 이상인 낱말에만 쓰입니다. 더 짧은 낱말은 긴 낱말로 찾은 글 가운데서만 보고, 짧은 낱말만 있으면 모든 글과 댓글을 읽어야 해서 글이 수십만 개면 한 번에 1~3초가 걸리고 검색이 몰리면 다른 화면까지 느려지기 때문입니다. 두 글자만으로도 찾아야 하면 PostgreSQL에 `pg_bigm` 확장을 설치하고 관리자 설정을 켭니다. 설치가 번거로우므로 필요한 사이트만 하면 됩니다. 부하 테스트에서는 글 30만 개 기준으로 두 글자 검색이 1.3초에서 0.02초가 됐습니다([scripts/loadtest](scripts/loadtest/README.md)).

1. DB 서버에 pg_bigm을 설치합니다. Ubuntu 26.04 기본 저장소에는 pg_bigm 패키지가 없으므로 [소스](https://github.com/pgbigm/pg_bigm)로 빌드합니다(숫자 18은 PostgreSQL 버전):
   ```bash
   sudo apt install -y build-essential postgresql-server-dev-18
   git clone https://github.com/pgbigm/pg_bigm.git
   cd pg_bigm
   make USE_PGXS=1
   sudo make USE_PGXS=1 install
   ```
   클라우드 DB는 지원하는지 확인합니다(예: AWS RDS는 지원).
2. 슈퍼유저로 javaboard가 쓰는 데이터베이스(3장에서 만든 `app_db`)에 확장을 만듭니다(pg_bigm은 DB 소유자가 만들 수 없는 확장입니다):
   ```bash
   sudo -u postgres psql -d app_db -c "CREATE EXTENSION pg_bigm;"
   ```
3. 처음 설치라면 이제 javaboard를 실행하면 됩니다. 마이그레이션(V56)이 확장을 보고 두 글자 색인을 만들고, 기존 `pg_trgm` 색인은 지웁니다(pg_bigm 색인이 모든 길이를 맡고 크기도 절반 이하).
   이미 운영 중인 사이트라면 V56은 지나갔으므로 한 번 실행합니다(소스 폴더의 SQL 파일을 `sudo`로 읽어 넘김):
   ```bash
   sudo cat /home/javaboard/javaboard/scripts/search-bigram-indexes.sql | sudo -u postgres psql -d app_db
   ```
   글이 많으면 몇 분 걸리고(글 30만·댓글 180만에 약 1분 반) 그동안 글쓰기가 기다리므로 접속이 적을 때 합니다. 다시 실행해도 됩니다.

4. 관리자 화면 **사이트 설정**의 "게시판·검색" 그룹에서 `search.bigram_enabled`(두 글자 검색 사용, 기본 꺼짐)를 켜고 저장합니다.
5. 관리자 화면 **시스템 상태**의 "두 글자 검색 (pg_bigm)" 줄이 "설치됨(확장과 색인 있음), 두 글자 검색 사용 중"이면 됩니다. 서버가 DB에 확장과 색인 세 개가 있는지 10분마다(설정을 저장하면 바로) 확인하고, 없으면 설정을 켜 두어도 검색어에 3글자 이상인 낱말이 하나는 있어야 합니다.

pg_bigm이 없으면 V56은 아무것도 바꾸지 않고, 검색은 지금처럼(`pg_trgm`, 3글자 이상인 낱말 하나는 필요) 동작합니다.

## 부록 D. Cloudflare 뒤에서 방문자 IP 받기

> 실행 계정: **[관리자]**

Cloudflare 프록시(주황 구름)를 켜면 nginx에 들어오는 연결은 모두 Cloudflare의 IP에서 옵니다. 그대로 두면 앱은 모든 방문자를 Cloudflare IP 몇 개로 보아 IP 차단, 로그인 차단, 스로틀링, 감사 로그, 현재 접속자 수가 맞지 않습니다(한 사람 때문에 모두가 막힐 수도 있습니다). Cloudflare는 실제 방문자 IP를 `CF-Connecting-IP` 헤더에 넣어 보내므로, nginx가 Cloudflare에서 온 연결일 때만 이 헤더를 믿게 합니다.

1. Cloudflare IP 목록(https://www.cloudflare.com/ips-v4/)을 받아 nginx 설정으로 만듭니다. 서버는 IPv4만 씁니다.

   ```bash
   curl -fsS https://www.cloudflare.com/ips-v4/ | sed 's/.*/set_real_ip_from &;/' | sudo tee /etc/nginx/conf.d/cloudflare-ips.inc
   ```

2. `http { }` 안(예: `/etc/nginx/conf.d/cloudflare-real-ip.conf`)에 아래를 둡니다. 이제 nginx의 `$remote_addr`가 방문자 IP가 되어 `limit_req`·`limit_conn`도 방문자마다 셉니다.

   ```nginx
   include /etc/nginx/conf.d/cloudflare-ips.inc;
   real_ip_header CF-Connecting-IP;
   ```

   (`conf.d/*.conf`만 자동으로 읽으므로 목록 파일은 `.inc`로 두고 이 파일에서 읽습니다.)
3. 8.4의 `location /`에서 앱에 넘기는 IP를 nginx가 확인한 값 하나로 바꿉니다. 방문자가 보낸 `X-Forwarded-For`를 그대로 붙여 넘기지 않게 합니다.

   ```nginx
   proxy_set_header X-Forwarded-For $remote_addr;
   ```

4. `sudo nginx -t && sudo systemctl reload nginx`로 적용하고, 다른 회선(휴대폰 데이터 등)으로 로그인한 뒤 관리자 화면 **보안 로그**나 **회원 감사 로그**에 그 회선의 IP가 찍히는지 봅니다.
5. Cloudflare를 거치지 않고 서버 IP로 바로 들어오는 요청은 `CF-Connecting-IP`를 믿지 않으므로 IP는 맞게 남지만, 공격을 Cloudflare가 막아 주지 못합니다. 방화벽(8.5)에서 80·443 포트를 Cloudflare IP 목록에만 열면 서버 IP가 알려져도 바로 들어올 수 없습니다.

- Cloudflare IP 목록은 가끔 바뀝니다. 몇 달에 한 번 1번을 다시 하거나, 위 명령을 `cron`에 넣고 끝에 `&& sudo systemctl reload nginx`를 붙입니다.
- 앱 쪽은 할 일이 없습니다. `prod` 프로필이면 앱이 nginx가 넘긴 `X-Forwarded-For`를 방문자 IP로 씁니다(8.4).

## 부록 E. SNS 로그인 (네이버·카카오·구글·애플)

- 네이버·카카오·구글·애플 로그인은 **키를 넣고 관리자가 사용으로 둔 SNS만** 켜집니다.
  로그인·회원가입 화면에 그 SNS 버튼만 나옵니다(사이드바 로그인 카드에는 없음).
- 키는 관리자 화면이나 DB가 아니라 **`.env`에만** 넣습니다.
  DB 백업이나 관리자 계정이 유출돼도 키가 새지 않게 하기 위해서입니다.
- 키 값은 README, 문서, 코드, 커밋, 채팅 어디에도 적지 마세요.
  `.env`는 git 추적에서 제외되어 있습니다.

### 1단계: `.env`에 키 넣기

프로젝트 루트의 `.env`에 쓰는 SNS의 줄만 추가합니다.

```sh
# 네이버
JAVABOARD_OAUTH_NAVER_CLIENT_ID=네이버_Client_ID
JAVABOARD_OAUTH_NAVER_CLIENT_SECRET=네이버_Client_Secret

# 카카오 (Client ID 자리에 "REST API 키")
JAVABOARD_OAUTH_KAKAO_CLIENT_ID=카카오_REST_API_키
JAVABOARD_OAUTH_KAKAO_CLIENT_SECRET=카카오_Client_Secret
# 카카오 로그인을 쓰면 넣는 것을 권장: 연결 끊기 알림과 탈퇴한 회원의 연결 끊기 (아래 "연결 끊기 알림")
JAVABOARD_OAUTH_KAKAO_ADMIN_KEY=카카오_어드민_키

# 구글
JAVABOARD_OAUTH_GOOGLE_CLIENT_ID=구글_Client_ID
JAVABOARD_OAUTH_GOOGLE_CLIENT_SECRET=구글_Client_Secret

# 애플 (Secret 대신 키 파일 경로)
JAVABOARD_OAUTH_APPLE_CLIENT_ID=애플_Services_ID
JAVABOARD_OAUTH_APPLE_TEAM_ID=애플_Team_ID
JAVABOARD_OAUTH_APPLE_KEY_ID=애플_Key_ID
JAVABOARD_OAUTH_APPLE_PRIVATE_KEY_PATH=/home/<사용자>/secrets/AuthKey_XXXXXXXXXX.p8
```

- 작성 규칙(따옴표·`export` 없이, 특수문자 주의)은 "4.1 값 작성 규칙"을 따릅니다.
- 애플 `.p8` 파일은 저장소 밖에 두고 권한을 좁힙니다(`chmod 600 <파일>`). 운영 서버는 실행 계정(`javaboard`)이 읽을 수 있어야 합니다.

### 2단계: 각 SNS 개발자 콘솔에 콜백 주소 등록

콜백 주소 형식은 `<사이트 주소>/login/oauth2/code/<SNS>`입니다.

| SNS | 콜백 주소 (개발 서버 기준) | 참고 |
|---|---|---|
| 네이버 | `http://localhost:8080/login/oauth2/code/naver` | 이메일·별명 제공 항목 선택 |
| 카카오 | `http://localhost:8080/login/oauth2/code/kakao` | 이메일을 받으려면 비즈 앱의 `account_email` 동의 항목이 필요. 없으면 가입할 때 회원이 직접 입력 |
| 구글 | `http://localhost:8080/login/oauth2/code/google` | OAuth 동의 화면에 email·profile 범위 |
| 애플 | `https://<도메인>/login/oauth2/code/apple` | https만 허용해 localhost로는 확인 불가. 실제 도메인이나 https 터널 필요 |

운영 서버에서는 `<사이트 주소>`를 실제 도메인(https)으로 등록합니다(예: `https://example.com/login/oauth2/code/naver`). 개발용과 운영용 주소를 둘 다 등록해 두어도 됩니다. 실제 키 발급과 콘솔 검수는 운영 전환 전에 미리 합니다("9. 운영 전환(Live) 절차").

#### 연결 끊기 알림 (네이버·카카오·애플)

회원이 네이버, 카카오, 애플에서 이 사이트와의 연결을 끊거나 그 SNS를 탈퇴하면 알림을 받아 사이트의 연동도 정리합니다. 등록하지 않아도 로그인은 되지만, 애플은 한국 개발자에게 알림 주소를 꼭 등록하게 합니다(2026-01-01부터). 사이트가 인터넷에서 열려 있어야 합니다.

| SNS | 적는 곳 | 적을 주소 | 진짜 알림인지 확인하는 법 |
|---|---|---|---|
| 네이버 | 개발자센터 → 애플리케이션 → API 설정 → **연결끊기 Callback URL** | `https://<도메인>/webhooks/social/naver` | 네이버의 서명(Client Secret으로 확인, 더 넣을 키 없음). 서버 시계가 5분 넘게 틀리면 거절 |
| 카카오 | 카카오디벨로퍼스 → 앱 → 웹훅 → **연결 해제 웹훅**, 메서드는 **POST** | `https://<도메인>/webhooks/social/kakao` | `.env`의 `JAVABOARD_OAUTH_KAKAO_ADMIN_KEY`(앱의 대표 어드민 키). 없으면 알림을 받지 않음(404) |
| 애플 | Apple Developer → Certificates, Identifiers & Profiles → Identifiers → 기본 App ID → Sign in with Apple의 **Server-to-Server Notification Endpoint** | `https://<도메인>/webhooks/social/apple` | 애플의 서명(더 넣을 키 없음) |

- 비밀번호나 다른 SNS로 로그인할 수 있는 회원은 그 SNS 연동만 지웁니다.
- 그 SNS로만 로그인하는 회원은 연동과 계정을 그대로 두고, 관리자 **회원 관리**의 정보 수정 창에 끊은 날을 보입니다. 같은 SNS로 다시 로그인하면 이어서 씁니다.
- 반대로 회원이 이 사이트를 탈퇴하면 카카오와 애플의 연결도 끊습니다. 두 회사가 탈퇴 기능에 요구하는 것입니다. 카카오는 어드민 키가 있어야 하고, 애플은 더 할 일이 없습니다. 보내지 못하면 몇 번 다시 보냅니다.
- 2018년 9월 19일 전에 만든 카카오 앱은 카카오디벨로퍼스에서 **사용자 아이디 고정**을 켜세요. 켜지 않으면 연결을 끊은 회원이 다시 올 때 카카오가 다른 회원 번호를 줘서 예전 계정을 알아보지 못합니다.
- 카카오 어드민 키는 카카오 앱 전체를 다룰 수 있는 키입니다. 다른 비밀값처럼 `.env`에만 둡니다.
- 확인되지 않은 알림은 거절하고 보안 로그에 남깁니다(`SOCIAL_DISCONNECT_UNPROVEN`). 네이버는 실패한 알림을 다시 보내지 않습니다.

### 3단계: 재시작해 적용

1. `.env`는 기동할 때만 읽으므로, 저장한 뒤 서버를 재시작합니다(개발 `./gradlew bootRun`, 운영 `sudo systemctl restart javaboard`).
2. [로그인 화면](http://localhost:8080/login)에 키를 넣은 SNS 버튼이 나오면 적용된 것입니다.

### 4단계: 관리자 화면에서 사용할 SNS 선택

[사이트 설정 관리](http://localhost:8080/admin/settings)에서 SNS별 설정을 `true`(사용) / `false`(사용 안 함)로 바꿉니다.

| 설정 키 | 기본값 |
|---|---|
| `social.naver.enabled` | `true` |
| `social.kakao.enabled` | `true` |
| `social.google.enabled` | `true` |
| `social.apple.enabled` | `true` |

- 키가 있어도 `false`면 버튼이 사라지고, 그 SNS로는 로그인·가입·연동을 시작할 수 없습니다.
- 서버 재시작 없이 저장 즉시 적용됩니다(다른 서버 인스턴스는 최대 1분 뒤).
- 그 SNS로만 가입해 비밀번호가 없는 회원은 끄는 동안 로그인할 수 없으니 주의하세요. 끌 때 설정 화면이 그런 회원 수를 경고합니다(저장은 막지 않음).
- 키가 없는 SNS는 `true`여도 나오지 않습니다.

### 키 없이 개발 서버에서 확인하기

실제 키가 없을 때는 가짜 SNS로 개발 서버를 띄웁니다.

```sh
./gradlew bootRunFakeSns
```

- `bootRun`과 같은 DB와 `.env`를 쓰고, 네이버·카카오·구글·애플 버튼이 모두 나옵니다.
- 버튼을 누르면 가짜 SNS 화면(`http://127.0.0.1:8089`)에서 SNS 사용자 ID·이메일·닉네임을 입력해 가입·로그인·연동을 해 볼 수 있습니다.
- 가짜로 가입한 회원도 개발 DB에 실제로 저장됩니다.
- 포트는 `JAVABOARD_FAKE_SNS_PORT`(기본 8089)로 바꿀 수 있습니다.
- 개발 전용입니다. 누구든 입력한 사람으로 로그인되므로 운영(`prod` 프로필)에서는 시작을 거부하고, 운영용 jar에는 들어가지 않습니다.

## 부록 F. 뜻이 가까운 글 찾기 (pgvector, 선택)

> 실행 계정: **[관리자]**

관리자 **AI 답 보기**를 켠 게시판에서, 낱말이 달라도 뜻이 가까운 글("8TB 하드"와 "8테라 HDD")을 함께 찾게 합니다. PostgreSQL 확장 `pgvector`(0.7 이상)가 필요합니다. 없어도 사이트와 AI 답 보기는 그대로 돌고, 낱말로만 찾습니다.

1. DB 서버에 pgvector를 설치합니다(숫자는 PostgreSQL 버전).
   ```bash
   sudo apt install -y postgresql-18-pgvector
   ```
   PostgreSQL 공식 저장소(PGDG)의 19를 쓰면 `postgresql-19-pgvector`입니다. 클라우드 DB는 지원하는지 확인합니다.
2. 슈퍼유저로 javaboard가 쓰는 데이터베이스(3장에서 만든 `app_db`)에 확장을 만듭니다:
   ```bash
   sudo -u postgres psql -d app_db -c "CREATE EXTENSION IF NOT EXISTS vector;"
   ```
3. 이제 javaboard를 처음 켜거나 이 기능이 든 버전으로 처음 올리면 마이그레이션(V198)이 표를 만듭니다. **그 뒤에 설치했다면** V198은 이미 지나갔으므로 한 번 실행합니다(소스 폴더의 SQL 파일을 `sudo`로 읽어 넘김). 다시 실행해도 됩니다:
   ```bash
   sudo cat /home/javaboard/javaboard/src/main/resources/db/vendor/postgresql/V198__Post_vectors.sql | sudo -u postgres psql -d app_db
   ```
4. `.env`에 `JAVABOARD_OPENAI_API_KEY`를 넣고 사이트를 다시 켭니다. 서버가 `api.openai.com`(443)으로 나갈 수 있어야 합니다. `JAVABOARD_OPENAI_URL`이나 `JAVABOARD_EMBEDDING_URL` 하나만 다른 곳으로 바꿨다면 벡터를 만드는 쪽의 키는 `JAVABOARD_EMBEDDING_API_KEY`에 따로 넣습니다. 키가 필요 없는 자기 서버라면 넣지 않습니다.
5. 관리자 **AI > AI 답 보기**의 "준비 상태"에 pgvector가 "설치됨"으로 나오면 쓸 게시판을 고릅니다. 글은 뒤에서 새 글부터 저절로 채워지고(걸리는 시간은 글의 길이와 AI의 속도에 따라 다름), 키를 나중에 넣거나 옛 글을 나중에 옮겨 와도 그때부터 채워집니다. 비용은 작은 모델로 글 10만 개에 약 1달러입니다(2026-12 값, 글 하나 500토큰 어림).

켠 게시판의 글은 OpenAI로 갑니다. 비밀글은 보내지 않습니다. 보이는 글이 "본인 글만"인 게시판의 글은 보내지 않습니다. 전화번호·이메일·주민등록번호·카드·계좌번호·자세한 주소는 지우고 보내지만 글에 적힌 이름은 남을 수 있으므로, 켜기 전에 [개인정보처리방침](docs/policies/privacy.md)에 적습니다.
