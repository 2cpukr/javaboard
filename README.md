# javaboard

Java 25와 Spring Boot 4로 만든 **커뮤니티 게시판 사이트**입니다. 회원이 쓰는 사이트 화면과 운영자가 쓰는 관리자 화면이 함께 들어 있어, 받아서 설치하면 바로 게시판 사이트를 열 수 있습니다.

- 게시판 스킨 8종(기본, 갤러리, Q&A, 1:1 문의, 상담 문의, 중고장터, 구인, 한줄), 웹편집기, 첨부 파일, 댓글·투표·나눔 신청·사다리 타기·신고·스크랩
- 회원가입·SNS 로그인(네이버·카카오·구글·애플), 회원 레벨·포인트·출석·미니 게임, 쪽지·알림
- 관리자 메뉴 권한, 감사 로그, 관리자 OTP, 로그인 차단·IP·봇 차단·Cloudflare Turnstile
- 화면은 서버에서 그리고(Thymeleaf), 엄격한 Content-Security-Policy를 지킵니다. 내 사이트 화면은 배포 파일을 고치지 않고 `custom/` 폴더로 바꿉니다

현재 상태: 베타(`0.4.26-beta`, `build.gradle`의 `version`)입니다. 정식 릴리스 전이므로 업데이트 때 [INSTALL.md](INSTALL.md) "10. 업데이트"의 백업·되돌리기 절차를 지켜 주세요.

## 목차

- [기술 스택](#기술-스택)
- [설치](#설치)
- [환경변수](#환경변수)
- [주요 기능](#주요-기능)
- [SNS 로그인 설정](#sns-로그인-설정)
- [관리자 OTP 설정](#관리자-otp-설정)
- [관리자 화면](#관리자-화면)
- [API](#api)
- [테스트](#테스트)
- [문서 안내](#문서-안내)
- [기여](#기여)
- [보안 문제 신고](#보안-문제-신고)
- [라이선스](#라이선스)

## 기술 스택

- Java 25, Spring Boot 4.2.0, Spring Security 7, Spring Data JPA (Hibernate 7.4)
- Thymeleaf 3.1 (서버 렌더링 화면), Tailwind CSS 3.4 (빌드한 CSS를 저장소에 포함), 웹편집기 Tiptap 3 (빌드한 스크립트를 저장소에 포함)
- PostgreSQL 13 이상(개발 환경은 19.0, Ubuntu 26.04 기본은 18), Flyway 12 마이그레이션, Spring Session JDBC (세션은 DB `SPRING_SESSION` 테이블)
- Gradle (저장소의 `gradlew`), 테스트는 H2 메모리 DB·Playwright(브라우저 테스트, 선택)
- 선택: Redis(현재 접속자, 서버 여러 대), Cloudflare Turnstile, SMTP 메일

DB 이관: 엔티티는 표준 JPA 매핑(`IDENTITY` 키)을 지켜 MariaDB/MySQL 이관을 고려합니다. 다만 PostgreSQL 전용 기능이 있어 이관할 때는 대체가 필요합니다: 게시글·로그 테이블 파티션(V26, V30, AI 연결 호출 통계 V64)과 검색용 `pg_trgm` 인덱스(V35)는 `db/vendor/postgresql`에만 있습니다.

## 설치

빠른 설치(개발·확인용 PC). 명령마다 자세한 설명과 주의할 점은 [INSTALL.md](INSTALL.md)의 같은 절에 있습니다.

> **기준 환경: Ubuntu 26.04 LTS.** 이 문서의 명령과 패키지 이름은 Ubuntu 26.04 LTS(Java 25는 `openjdk-25-jdk-headless`, PostgreSQL은 배포판 기본 18)를 기준으로 작성했습니다. 다른 Ubuntu 버전이나 Rocky·RHEL 같은 다른 배포판, Windows·macOS에서는 패키지 이름·버전·경로를 그 환경에 맞게 바꿔 쓰세요.

1. **[관리자]** 앱 전용 일반 사용자 만들기: 단계마다 **[관리자]**(`sudo`를 쓸 수 있는 서버 관리 계정)와 **[javaboard]**(앱 전용 일반 사용자, `sudo` 없음) 중 어느 계정으로 실행하는지 적어 두었습니다. 프로그램 설치·DB·서비스 등록은 관리자, 소스·빌드·`.env`·실행은 javaboard입니다. 관리자에서 javaboard로는 `sudo -iu javaboard`, 돌아올 때는 `exit`. ([INSTALL 1.1](INSTALL.md#11-실행-계정-나누기-관리자와-javaboard))

   ```bash
   sudo adduser javaboard
   ```

2. **[관리자]** git 설치: 소스를 받고 업데이트할 때 씁니다. ([INSTALL 1.2](INSTALL.md#12-git-설치))

   ```bash
   sudo apt update && sudo apt install -y git
   ```

3. **[관리자]** Java 25 설치(PostgreSQL보다 먼저): `java -version`이 `25`로 시작하는지 확인하고, Java가 여러 개면 javaboard 계정의 `JAVA_HOME`을 25로 맞춥니다. ([INSTALL 1.3](INSTALL.md#13-java-25-설치))

   ```bash
   sudo apt install -y openjdk-25-jdk-headless
   ```

   ```bash
   java -version
   ```

   Gradle은 설치하지 않습니다. 저장소의 `./gradlew`(Windows는 `gradlew.bat`)가 처음 실행할 때 맞는 버전을 받아 오므로 첫 빌드에는 인터넷이 필요합니다. Node.js도 필요 없습니다(빌드한 CSS·편집기 스크립트가 저장소에 들어 있음). ([INSTALL 1.4](INSTALL.md#14-gradle))

4. **[관리자]** 나머지 프로그램 설치: PostgreSQL(13 이상, Ubuntu 26.04는 18). ([INSTALL 1.5](INSTALL.md#15-나머지-프로그램-설치))

   ```bash
   sudo apt install -y postgresql apache2-utils
   ```

5. **[javaboard]** 소스 받기: `sudo -iu javaboard`로 바꾼 뒤 홈 폴더(`/home/javaboard`)에 받습니다. ([INSTALL 2](INSTALL.md#2-소스-받기))

   ```bash
   git clone https://github.com/2cpukr/javaboard.git && cd javaboard
   ```

6. **[관리자]** 데이터베이스 준비(javaboard 계정이면 `exit`로 돌아와서): PostgreSQL에 이 프로그램이 쓸 계정과 빈 데이터베이스를 만듭니다. 테이블은 처음 실행할 때 만들어지므로 만들지 않습니다. 비밀번호는 SQL에 쓰지 말고 `\password`로 정합니다. ([INSTALL 3](INSTALL.md#3-데이터베이스-준비))

   ```bash
   cd /tmp && sudo -u postgres env PSQL_HISTORY=/dev/null psql
   ```

   ```sql
   CREATE USER app_user;
   CREATE DATABASE app_db OWNER app_user ENCODING 'UTF8' LC_COLLATE 'C.UTF-8' LC_CTYPE 'C.UTF-8' TEMPLATE template0;
   \password app_user
   ```

7. **[javaboard]** 환경 설정(`sudo -iu javaboard`, 소스 폴더에서): 샘플 `.env.bak`(가짜 값)을 `.env`로 복사하고, DB 세 줄(`SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`)을 6에서 만든 값으로 바꿉니다. `.env`는 git에 올라가지 않습니다. ([INSTALL 4](INSTALL.md#4-환경-설정-env))

   ```bash
   cp .env.bak .env && chmod 600 .env
   ```

8. **[javaboard]** 실행: 처음 기동할 때 마이그레이션이 테이블과 기본 설정을 만듭니다. [http://localhost:8080](http://localhost:8080)에서 사이트가 열립니다. ([INSTALL 5](INSTALL.md#5-실행해-보기-개발확인용))

   ```bash
   ./gradlew bootRun
   ```

9. **[javaboard]** 첫 관리자: 기본 관리자 계정은 자동으로 만들지 않습니다. `./gradlew bootRun --args=--create-admin`을 실행해 묻는 대로 아이디·닉네임·비밀번호를 넣으면 최고 관리자가 생깁니다(최고 관리자가 없을 때만). 그다음 [관리자 로그인](http://localhost:8080/admin/login)으로 들어갑니다(`/admin`으로 열어도 로그인 화면으로 감, 비밀 경로 `JAVABOARD_ADMIN_PATH`를 넣었다면 `/<값>/admin`). ([INSTALL 6](INSTALL.md#6-첫-관리자-만들기))

선택: 검색어는 기본으로 낱말마다 3글자 이상입니다. "자바" 같은 두 글자 검색이 필요하면 **[관리자]** 계정으로 PostgreSQL에 `pg_bigm` 확장을 소스로 설치하고, 관리자 사이트 설정 `search.bigram_enabled`를 켭니다. 서버가 설치를 확인해야 쓰이고, 결과는 관리자 화면 **시스템 상태**에 보입니다. ([INSTALL 부록 C](INSTALL.md#부록-c-두-글자-검색-pg_bigm-선택))

권장: PostgreSQL 기본 설정은 메모리를 거의 쓰지 않습니다. **[관리자]** 계정으로 서버 메모리 16GB·32GB용 추천 설정(앱과 DB가 한 서버일 때, 앱 `-Xmx`와 함께)을 넣습니다. ([INSTALL 3.2](INSTALL.md#32-postgresql-설정-권장))

시험 서버: 개발·시험만 할 때는 nginx도 SSL도 없어도 됩니다. `prod` 프로필을 켜지 않으면 HTTP로도 로그인되므로, 다른 PC에서 `http://<서버 IP>:8080`으로 바로 엽니다(방화벽을 켰다면 **[관리자]** 계정으로 내부망에만 8080 허용). nginx로 `http://<서버 IP>`(80번)로 여는 예도 있습니다. 내부망에서만 쓰고, 공개할 때는 `prod`와 HTTPS로 바꾸고 8080은 닫습니다. ([INSTALL 8.4 "시험 서버"](INSTALL.md#시험-서버-ssl-없이-http로-열기))

운영 서버: nginx가 HTTPS와 HTTP/2를 맡고 앱과 맺은 연결을 다시 쓰며(`upstream` `keepalive`), 앱이 응답하지 않을 때(502·504)의 장애 화면과 점검 스위치(`maintenance.on` 파일, 관리자 IP는 통과)로 켜는 정비 화면을 직접 보냅니다. 한 IP가 몰아치는 요청은 앱의 사이트 스로틀링(사이트 설정 "스로틀링")이 막고, nginx `limit_req`·`limit_conn`을 앞에 더할 수 있습니다(선택). `prod`에서 앱은 `127.0.0.1`에서만 받습니다(nginx가 다른 컴퓨터면 `SERVER_ADDRESS`). 여러 사람이 계정을 쓰는 서버면 방문자 IP를 속이지 못하게 nginx와 앱만 아는 값 `JAVABOARD_PROXY_SECRET`을 넣습니다. Cloudflare 뒤에서는 nginx가 `CF-Connecting-IP`로 방문자 IP를 받게 합니다([INSTALL 부록 D](INSTALL.md#부록-d-cloudflare-뒤에서-방문자-ip-받기)). **[관리자]** 계정으로 `deploy/nginx/`의 두 HTML을 `/var/www/javaboard-pages/`에 복사하고 INSTALL의 nginx 예를 씁니다. 사이트 저장소는 같은 이름의 파일로 바꿔 씁니다. 검색엔진에는 대표 주소 하나만 보이게, 사이트 설정 "사이트 주소"에 대표 주소(예: `www`가 붙은 주소)를 넣고 nginx에서 다른 주소를 그리로 넘깁니다. 네이버 서치어드바이저 소유 확인 파일도 nginx로 둡니다. ([INSTALL 8.4](INSTALL.md#84-https-리버스-프록시-nginx-예), 속도 설정 모음은 [FAQ](FAQ.md#사이트를-빠르게-하는-nginx-설정))

장애 알림: 운영을 시작하면 바깥 감시 서비스(예: UptimeRobot)에 `https://<사이트 주소>/healthz`를 등록하고(서버가 멈추면 스스로 알릴 수 없음), 관리자 **긴급 알림** 화면에서 받는 사람마다 "서버 시작"·"운영 경고"를 체크하고, 백업 스크립트의 실패 알림을 설정합니다([INSTALL 8.6·8.7·9.2](INSTALL.md#86-로그), [FAQ](FAQ.md#서버가-멈추거나-문제가-생기면-어떻게-알-수-있나요)).

내 계정에서 켜 두기: 호스팅이나 내 PC(WSL)에서는 DB와 `.env`를 준비한 뒤 소스 폴더(내 사이트 저장소를 쓰면 그 폴더)에서 `./update-build.sh`, `./update-switch.sh`를 차례로 실행합니다. `sudo` 없이 그 폴더에서 켜지고 창을 닫아도 계속 켜져 있습니다. 업데이트도 `git pull` 뒤 같은 두 명령이고, 빌드 전에 받은 코드를 GitHub와 견주어 PR 없이 들어온 코드가 있으면 멈추고, 바꾸기 전에 DB를 백업합니다. 매일 백업은 cron에 `./update-switch.sh --backup`을 넣습니다. ([INSTALL 8.0](INSTALL.md#80-내-계정에서-켜고-업데이트하기-sudo-없음))

서버 관리자가 `/opt/javaboard`에 올린 사이트의 업데이트: `git pull` 뒤 소스 폴더(내 사이트 저장소를 쓰면 그 폴더)에서 `./update-build.sh`(받은 코드 확인, 사이트가 켜져 있는 동안 빌드), `./update-switch.sh`(점검 화면, 백업, 교체, 켜기)를 차례로 실행합니다. 처음 한 번 권한 설정이 필요합니다([INSTALL 10.1](INSTALL.md#101-업데이트하기)).

더 볼 문서: 운영 서버 배포·백업·업데이트는 [INSTALL.md](INSTALL.md), 화면을 내 사이트에 맞게 바꾸기와 내 사이트 저장소(예: [2cpu-custom](https://github.com/2cpukr/2cpu-custom))는 [DEVELOPMENT.md](DEVELOPMENT.md) "2"·"4", 관리자 화면 사용법은 [관리자 매뉴얼](https://2cpukr.github.io/javaboard/)(관리자 화면 왼쪽 메뉴 맨 아래 "도움말"), 그 밖에는 아래 [문서 안내](#문서-안내)를 보세요.

## 환경변수

값은 `.env` 파일에 넣습니다. 꼭 필요한 것은 DB 세 개입니다.

- 개발: 프로젝트 루트의 `.env`를 `bootRun`이 자동으로 읽습니다. 내 사이트 저장소로 실행하면 `.env`를 사이트 저장소 폴더로 옮기고 javaboard 폴더의 `.env`는 지웁니다(사이트 저장소 `.gitignore`에 `.env` 확인, [INSTALL 4](INSTALL.md#4-환경-설정-env)).
- 운영: 실행 계정만 읽을 수 있는 `.env`(`chmod 600`)를 systemd `EnvironmentFile`로 읽어 앱에만 넘깁니다([INSTALL 8.2](INSTALL.md#82-운영용-env)).
- 비밀값은 서비스 파일의 `Environment=`, `/etc/environment`·`~/.bashrc`, 명령줄 `java -D…`, git에 올리는 파일에 넣지 않습니다. 다른 계정이나 기록에서 보입니다.

| 환경변수 | 기본값 | 설명 |
|---|---|---|
| `SPRING_DATASOURCE_URL` | (필수, 예: `jdbc:postgresql://127.0.0.1:5432/app_db`) | DB 주소. 없으면 켜지 않고 이유를 알려 줌 |
| `SPRING_DATASOURCE_USERNAME` | `app_user` | DB 계정 |
| `SPRING_DATASOURCE_PASSWORD` | (필수) | DB 비밀번호 |

- 나머지 선택 항목(운영 프로필, 저장 시간대, 업로드 폴더, 화면 폴더, Redis, 메일, SNS 키, OTP 키, 비상 끄기)의 전체 표는 [INSTALL.md](INSTALL.md) "4.2 선택 항목" 한 곳에 있습니다.
- 올린 파일은 DB가 아니라 서버 폴더에 저장됩니다(기본은 실행 폴더 아래 `data/`). 첨부 파일·편집기 이미지는 `data/attachments`, 배너·팝업 이미지와 사이트 아이콘은 `data/banners`, 회원 레벨 아이콘·닉네임 아이콘은 `data/level-icons`입니다. 운영 경로, 백업, 권한은 [INSTALL 4.3](INSTALL.md#43-업로드-파일이-저장되는-곳)에 있습니다.
- 값 작성 규칙(따옴표·역슬래시를 쓰지 않는 이유, 개발과 운영에서 같은 값이 되게)은 INSTALL.md "4.1"에 있습니다.
- `JAVABOARD_STORAGE_TIME_ZONE`(기본 `Asia/Seoul`)은 DB에 저장하는 시각의 시간대이며 서버 시간대와 무관합니다. **데이터가 생긴 뒤에는 바꾸지 마세요.** 화면에 보이는 시간대는 관리자 사이트 설정 `site.time_zone`으로 따로 정합니다.
- 스키마의 유일한 기준은 Flyway 마이그레이션(`src/main/resources/db/migration`)이고, 기동할 때 Hibernate가 스키마를 검증합니다(`ddl-auto=validate`). 스키마 변경은 새 버전의 마이그레이션으로만 합니다.

## 주요 기능

각 기능의 자세한 규칙(테이블·주소·클래스)은 [docs/FEATURES.md](docs/FEATURES.md) 목차의 기능별 파일에 있습니다. 아래 주소의 `localhost:8080`은 개발 서버 기준입니다.

### 회원

- 회원가입(약관·개인정보 수집 동의 필수, 선택 동의), 없는 이메일 도메인 거부, 가입 이메일 인증(선택), 아이디·비밀번호 찾기(메일)
- SNS 로그인·가입·연결: 네이버·카카오·구글·애플(아래 "SNS 로그인 설정")
- 마이페이지: 첫 화면에 최근 내 글·내 댓글·스크랩과 내 정보를 상자 넷으로 모으고, 모든 화면의 같은 자리에 메뉴 한 줄(마이페이지·내 글·내 댓글·스크랩·내 정보). 스크랩은 제목으로 찾습니다
  - **내 정보**: 닉네임·이메일·비밀번호·아이콘·자기소개·서명·선택 동의(마케팅 동의 때 받을 방법 이메일·SMS·알림·쪽지)·SNS 연동·AI 앱을 한 줄에 하나씩, 누른 자리에서 바로 고칩니다. 본인 확인은 첫 변경 때 한 번만 합니다(비밀번호, 비밀번호 없는 SNS 계정은 SNS 다시 로그인 또는 인증 메일 코드, 10분 유지)
  - 여기서 포인트 내역, 로그인 기록(성공과 내 아이디로 틀린 시도, 시각·IP·브라우저, 90일, 앱도 같음)과 다른 기기 모두 로그아웃(지금 브라우저만 남김), 내가 한 신고, 차단, 글 모음, **회원 탈퇴**(비밀번호를 다시 물음)로 갑니다
- 자기소개·서명(관리자가 각각 켜면): 자기소개는 공개하면 닉네임 메뉴 "프로필 보기" 창에서만, 서명은 그 회원의 글 아래에 보입니다(글자만, 주소는 링크, 글자 수 관리자 설정). 관리자는 회원 정보 수정 창에서 부적절한 부분만 고치거나 닉네임 아이콘을 지울 수 있습니다
- 내 글 모음(기본 끔, 관리자가 사이트 설정과 게시판마다 켬): 회원이 자기 글을 골라 밖에 보여 주는 화면(`/collections/<주소>`, 주소는 회원이 정함). 사진 타일·잡지형·목록형, 로고·배너, 사이트 테마 색 또는 가져온 색, 모음에서 연 글 아래 꼬리말(웹편집기). 누가 보는지는 게시판 권한을 따르고, 모음에 든 글의 댓글은 회원만 봅니다. 모음 주인은 방문 수와 다녀간 검색봇을 봅니다(누가 봤는지는 남기지 않음, 숫자만 1년)
- 사이트 모음(기본 끔): 담당자가 회원들의 글을 골라 보여 주는 화면(`/site-collections`), 여러 개를 두고 하나를 첫 화면으로 고를 수 있음(비회원만 또는 모두). 최고 관리자가 회원을 담당자로 정하면 그 회원은 마이페이지에서 자기 모음만 고칩니다(관리자 권한 없음). 글쓴이는 실린 글을 승인 없이 바로 내릴 수 있고, 실린 글의 댓글은 회원만 봅니다
- 닉네임 아이콘(관리자가 켜면): 회원이 PNG·GIF·WebP 그림을 올리면 글·댓글·목록에서 닉네임 대신 보입니다(기본 높이 20px·최대 너비 80px·50KB, 관리자 설정)
- 회원 레벨(1~최고 레벨, 아이콘), 포인트(로그인·글·댓글 적립과 차감, 소멸, 오래된 글(기본 90일) 댓글은 적립 없음, 회원끼리 포인트 선물하기(기본 끔, 수수료·범위·기간별 횟수는 관리자 설정, 메시지는 쪽지로, 앱 API도)), 출석체크(`/attendance`, 출석 게임(덕담·가위바위보, 사이트 저장소가 게임 추가 가능) 중 관리자가 선택, 주간 명예의 전당, 날짜별 출석 목록), 회원 순위(`/rankings`, 회원만, 지난주·지난달의 얻은 포인트·글·댓글 순위, 표시 인원은 관리자 설정 기본 30명, 앱 API도), 미니 게임(`/games`, 기본 꺼짐; 달팽이 경주: 달팽이 하나에 포인트를 걸면 서버가 순위를 정함, 하루 판 수 제한; 댓글 봇: 새 글에 관리자가 정한 확률로 축하 댓글과 포인트; 달팽이 경주는 앱 API도)
- 쪽지(닉네임으로 보내기, 최근 주고받은 회원에서 고르기, 답장에 이전 내용 가져오기, 글쓴이 이름 메뉴에서 보내기, 관리자 계정도 사용(최고 관리자 빼고), 받은 쪽지·보낸 쪽지·보관함, 닉네임으로 찾기, 보관 기간(기본 2년, 보관한 쪽지는 남김), 하루 한도(관리자 계정은 없음), 레벨 1 회원은 쪽지를 쓰지 못함), 회원 차단(이름 메뉴 "차단하기": 서로 쪽지 금지, 차단한 회원의 글·댓글 내용과 이름을 가림, 앱도 같음), 알림(쪽지, 내 글의 댓글·답글, Q&A 답변 채택, 투표 마감(글쓴이), 게시판 관리자에게 새 문의·새 신고(한 사람이 처리하면 모두 읽음), "전체 / 안 읽음" 탭, 글에서 본 댓글의 알림은 저절로 읽음), 마케팅·공지 발송(관리자가 편집기로 써서 알림·쪽지로 예약 발송, 공지는 모든 회원에게·유효기간 지나면 지움, 대상 전체·레벨·그룹, 수신 동의한 방법으로만, 큐에서 보냄, 성공·실패 통계와 실패 모아 보기, 로그인 없이 누르는 수신거부; 이메일·SMS는 메뉴만)
- 아이디·비밀번호 찾기 메일은 인증한 이메일로만 보냅니다(SNS가 확인한 이메일로 SNS 가입하면 처음부터 인증됨, SNS를 탈퇴해도 되찾을 수 있음)

### 게시판

- 게시판 그룹·게시판, 게시판마다 권한(목록·읽기·쓰기·댓글·다운로드 등, 레벨·그룹 기준), 공지(목록 첫 쪽 맨 위), 그룹·전체 공지(그룹 관리자는 그룹, 관리자는 관리하는 게시판, 최고 관리자는 모든 게시판 맨 위, 시작·끝 일시 예약, 게시판마다 허용 선택), 카테고리(게시판마다 안 씀·선택·필수, 목록 위 단추로 좁힘), 사진 글만 보기(게시판마다 켬, 본문·첨부에 사진이 있는 글만 목록에), 댓글 정렬(사이트 설정), 비밀글
- 게시판 스킨 8종: 기본, 갤러리, Q&A(포인트 걸고 답변 채택, 정한 기간 댓글이 없는 질문은 포인트 돌려줌), 1:1 문의(본인 글만, 게시판 관리자에게 답변 대기 목록), 상담 문의(비회원 문의 폼, 연락처·비밀번호로 보낸 문의 수정·삭제, 이름·연락처는 가려 두고 게시판 관리자가 "개인정보 보기"를 누르면 기록을 남기고 보여 줌), 중고장터(판매중·보류·완료), 구인(마감일), 한줄. 첫 화면 최신글 위젯 스킨(기본·갤러리)은 따로 고릅니다. 관리자가 메뉴바(게시판·이름+링크 항목, 그룹, 순서, 숨길 게시판; 휴대폰은 머리글의 메뉴 버튼으로 열고, 로그인·프로필과 약관 같은 사이트 정보도 그 안에 있음)와 첫 화면 두 칸 배치(최근 글·인기글·게시판마다 글 수, 배너 자리), 바닥글 항목(링크·글자 줄)을 정할 수 있음
- 글쓰기: 텍스트 또는 웹편집기(Tiptap, 표·형광펜·체크 목록·접기, 유튜브·틱톡 동영상 포함, 허용 기능은 관리자가 정함; 사진은 여러 장을 한 번에 넣고 큰 것은 줄여 올리며 다 올라가면 등록됨, 엑셀 칸은 표로), 첨부 파일(게시판별 개수·크기·확장자, 이미지 작은 사본), 글쓰기 서식·안내문, 쓰는 동안 로그인 유지, 등록하지 못한 글 되살리기
- 읽기: 첫 화면 "최근 게시글"의 더보기로 모든 게시판의 새 글을 한 목록에서 이어 봄, 글자 글과 댓글의 주소는 새 탭에서 열리는 링크, 글의 "목록"은 보던 쪽·카테고리·검색으로 돌아감(다른 글로 가거나 댓글을 써도), 연 글은 제목이 흐리고 그 뒤에 달린 댓글 수("+3")가 보이며 다시 열면 새 댓글에만 "N"과 바로 가는 "새 댓글 3"(브라우저만 알고 사이트는 기록하지 않음), 휴대폰과 세운 태블릿은 긴 제목을 다음 줄까지 보임, 글과 댓글은 낱말째 줄을 바꾸고 PC에서 세로 사진은 창 높이까지만
- 답글(답변 글)을 쓸 때 버튼으로 원글 내용을 내 글 아래에 가져오기
- 댓글·대댓글(답글에 답하면 "@닉네임" 자동 입력, 글쓴이가 쓴 댓글은 이름 뒤에 점, 게시판마다 켜면 댓글에 사진 1장(큰 사진은 줄여서 올림, 캡처 붙여넣기)이나 동영상 링크 1개 — 유튜브·쇼츠·틱톡·릴스, 댓글 안에서 재생, 알림을 누르면 원래 댓글과 답글이 함께 보임, 쓰던 댓글은 묻지 않고 지우지 않음, 최상위 댓글 기준 페이지 나눔, 쪽당 수는 관리자 설정, 댓글 하나의 답글 수 제한 기본 30), 추천·비추천, 투표, 나눔 신청(선착순·추첨, 신청 조건, 당첨자만 공개, 게시판마다 켬)·사다리 타기(글쓴이가 결과 칸을 정하고 서버가 사다리를 그림, 포인트 없음), 신고, 스크랩, 인기글(추천·조회 기준), 글 아래 목록(게시판마다 켬), 다른 게시판으로 글 이동·복사(이동한 글의 스크랩은 따라가고 옛 주소는 새 글로 연결), 새 글 "N" 표시, "수정됨" 표시(고친 뒤 기간은 관리자 설정, 기본 3일), 글 주소 복사(공유 미리보기 Open Graph)
- 글자 수 한도: 본문(기본 20,000자)·댓글(2,000자)·쪽지(1,000자), 입력창 아래에 남은 글자 표시
- 첨부 칸 미리보기(사진·이름·크기, 파일 추가), 사진은 WebP 작은 사본을 만들어 목록·본문에 씀(글을 먼저 저장하고 이어서 여러 장을 함께, 몰리면 줄을 세움), 사진의 위치 정보(GPS)는 지우고 저장
- 신고 처리: 신고된 글·댓글마다 한 줄로 모아(신고한 사람과 사유 함께) 관리자·게시판 관리자가 미처리·처리 완료·조치 불필요·보류로 기록, 게시판 관리자는 신고 목록에서 바로 삭제(신고도 처리 완료), 관리자는 허위신고 표시(신고자 경고), 신고 담당 관리자는 신고된 글을 비밀글로 바꾸는 것까지(지우기는 최고 관리자·게시판 관리자)
- 게시판을 맡은 사람에게는 메뉴의 게시판 이름 옆에 남은 신고와 답변 대기 문의 수가 보임
- 신고 규칙(관리자 설정): 허위신고 횟수 제한, 가입 일수·포인트, 하루 횟수, 같은 회원 기간, 신고받은 회원 기간, 받은 쪽지 신고, 신고 정책 페이지
- 검색: 게시판 목록 검색(제목·내용·댓글·글쓴이), 사이트 전체 검색(`/search`, 정확도순·최신순, PostgreSQL `pg_trgm` 인덱스). 검색어는 낱말마다 3글자 이상, `pg_bigm`을 설치하고 관리자가 켜면 2글자부터(선택). 검색 화면·앱 API에 인기 검색어(관리자가 켜면, 최근 7일, 3명 이상 찾은 검색어), 관리자 금지어 화면에서 검색 금지어·검색 결과 숨김어(그 단어가 든 글을 결과에서 감춤)·인기 검색어 숨김어
- 작성 제한(기간별 글·댓글·쪽지 수, 새 회원·비회원 별도), 금지어(글·댓글·쪽지·닉네임, 저장된 글·댓글·닉네임에서 금지어 찾기)

### 사이트 운영

- 사이트 테마: 기본, daisyUI 테마 7가지(어두운·부드러운 어두운·차분한 파랑·북유럽·겨울 파랑·초록·파스텔), Flowbite·TailAdmin·HyperUI·Meraki UI 모양 중에서 고름(배치는 그대로, 색·모서리·부품 모양만; 사이트 저장소는 자기 테마를 목록에 더함, [DEVELOPMENT.md](DEVELOPMENT.md) "4") 관리자 화면도 고른 테마의 색·모서리를 따릅니다.
- 사이트 설정(제목, 언어, 화면 시간대 등, 그룹으로 정리, 낱말로 찾기, 로그인 제한·로그 보관 같은 설정은 최고 관리자에게만 보임), 약관·개인정보처리방침·이메일무단수집거부(초안 저장과 게시, 시행일 예약, 게시 버전·오타 수정; 커뮤니티용 견본: [docs/policies](docs/policies/README.md))
- 배너(관리자 "배너 위치" 화면에서 자리마다 놓인 배너 확인과 마우스를 올렸을 때의 효과 고르기, 홈 상단·첫 화면 칸·사이드바·게시판 상단·글 보기 댓글 아래·머리글 작은·큰 배너(머리글 배너는 사이트 머리글이 자리를 둘 때만), 이미지 또는 애드센스, 통계; 이미지 배너는 광고 차단기 필터 목록에 걸리지 않는 주소·이름), 팝업(새 창·레이어·사이트 맨 위 띠, 통계)
- 현재 접속자(관리자 대시보드에 회원·비회원·봇·MCP 수와 목록, 휴대폰 앱 포함, 사이트 요약), 방문자 통계(일별·월별 방문자와 최대 동시접속), 검색어 통계, User-Agent 통계, 첨부 다운로드 기록, 오류 기록, 느린 쿼리 기록(DB가 취소한 쿼리와 오래 걸린 쿼리, 어느 화면·작업에서 나왔는지), 메일 요청 기록(인증·본인 확인·찾기 메일의 요청과 결과·실패 이유, IP·아이디·이메일별 횟수와 일별 통계, 이메일은 해시로만)
- 회원별 하루 업로드 한도(기본 100개·200MB)와 하루 다운로드 한도(기본 없음), 관리자 업로드 사용량 화면
- 포인트 정책 페이지(`/legal/points`, 포인트 설정에서 자동으로 만듦)
- 시스템 상태 화면: 관리자 알림(예약 작업 실패·정한 날 안 돎·스로틀링 조건을 넘은 IP, 모든 관리자 화면 위 빨간 줄, 확인 처리), 메모리 대기열, 예약 작업, DB 연결·썸네일 작업의 바쁜 정도(서버마다). 달력 예약 작업은 성공·실패를 실행 기록 표에 남김(관리자 "정기 작업 결과" 화면: 전체·실패·안 돈 작업)
- 긴급 알림(최고 관리자): 텔레그램 받는 사람마다 받을 알림을 골라 바로 알림. 종류는 서버 시작, 정기 작업 실패, 서버 오류(500, 같은 오류는 10분에 한 번, 머리글 빨간 줄에도 표시), 운영 경고(메일·푸시 포기, 디스크 10% 아래, DB 응답 없음·쓰기 불가·연결 대기), 보안 경고(로그인 실패 급증, 봇 확인 불가, 관리자의 회원 정보 조회 한도 넘음, 최고 관리자 전용 설정 바뀜), 스로틀링 급증(예: 1분 5회·10분 20회 넘음, 같은 조건은 30분에 한 번). 봇 토큰은 `.env`의 `JAVABOARD_TELEGRAM_BOT_TOKEN`
- 스로틀링 기록(보안 로그와 따로, 위쪽에 지금 적용 중인 조건과 기능별 제한 표): 웹·앱·MCP 스로틀링, 없는 주소(404) 스로틀링, 보안 실패 기록 한도를 넘은 IP를 넘을 때마다 한 줄(관리자 "스로틀링", 월 파티션·보관 기간 설정), 넘으면 바로 관리자 알림(같은 IP는 10분 동안 횟수만 모음, 설정). 보안 실패가 IP마다 1분 30건을 넘으면 그 IP는 쿨링 타임(기본 10분, 관리자 설정) 동안 관리자 화면 밖 전체 429
- 부하를 줄이는 설정: 첫 화면 최신글 캐시(기본 10분), 비로그인 목록·글 화면 캐시(기본 5초), 게시판 글 수 다시 세는 간격(기본 60분), 검색 건수 상한(기본 500, "500+")과 동시 검색 수(기본 5), 썸네일 동시 작업 수. 많이 도는 쿼리는 보여 주는 칸만 읽고, 깊은 쪽 목록은 인덱스만 읽어 글 번호를 먼저 찾고, 요청당 쿼리 수를 줄였습니다. 부하 테스트 스크립트는 [scripts/loadtest](scripts/loadtest/README.md)
- 메일 설정 화면(SMTP, 테스트 메일, 인증 메일 문구, 본인 확인·아이디 찾기·비밀번호 재설정 메일 제목·본문, 메일마다 미리보기와 테스트로 받아 보기). 회원마다 하루 한도·유효 시간·하루 알림 기준은 사이트 설정
- DB 파티션 화면(PostgreSQL: 게시판별·월별 파티션 확인, 보관 기간이 지난 달만 삭제)
- AI 연결(MCP, 읽기만): Claude·ChatGPT 같은 AI 앱이 글을 읽음. 비회원 주소 `/mcp/guest`, 회원 주소 `/mcp/member`(OAuth 허용), 관리자가 켜고(기본 꺼짐) 게시판별 허용·호출 한도·월별 통계(회원·IP·게시판)·연결 끊기, 회원은 연결 관리와 "내 글 AI 제외"
- 내 사이트 화면: `custom/` 폴더(또는 내 사이트 저장소로 합쳐 빌드한 jar 안의 `custom/`)에 같은 경로로 넣은 템플릿·`/site-ui` 파일이 기본 파일 대신 쓰임, 사이트 설정 값은 `custom/application.yml`([DEVELOPMENT.md](DEVELOPMENT.md))

### 보안

- 회원과 관리자는 로그인 화면이 따로입니다(`/login`, `/admin/login`). 각 화면은 다른 쪽 계정을 비밀번호가 틀린 것과 똑같이 거부합니다. 회원은 로그인하면 보던 화면으로 돌아가고, 로그아웃하면 첫 화면으로 갑니다(누구나 보는 게시판 글과 목록에서는 그대로 있음)
- 관리자 2단계 인증(OTP 앱 또는 GitHub 계정, 모든 관리자에게 강제 가능, 아래 "관리자 OTP 설정")
- 로그인 유지: 회원 로그인 화면에서 "로그인 유지"를 선택하면 그 브라우저에서 30일 동안 로그인이 유지됨(SNS 로그인도 같음, [사이트 설정](http://localhost:8080/admin/settings) `login.keep_enabled`로 끌 수 있음, 기간 `login.keep_days`, 관리자 로그인에는 없음)
- 비밀번호 보기: 비밀번호 칸의 눈 아이콘으로 입력한 비밀번호를 확인(웹·앱, [사이트 설정](http://localhost:8080/admin/settings) `login.password_reveal`로 끌 수 있음, 기본 켬)
- 글 미리 받기: 글 링크에 마우스를 올리면 브라우저가 글을 미리 받아 바로 열림(크롬·엣지, 조회수는 실제로 본 글만, `site.prefetch_posts`로 끌 수 있음, 기본 켬)
- 로그인 실패 차단: [사이트 설정](http://localhost:8080/admin/settings)의 `login.*`로 "실패를 세는 시간"(기본 15분) 안에 한 IP·한 아이디 5회, 한 IP·여러 아이디 20회, 여러 IP·한 아이디 30회 실패하면 "차단 시간"(기본 15분) 동안 막습니다. 24시간 안에 다시 차단되면 차단 시간이 두 배씩 늘고(최대 24시간), 차단 중에는 맞는 비밀번호도 거부합니다. 회원에게는 두 번 남았을 때부터 미리 알리고, 메일로 새 비밀번호를 정하면 바로 풀립니다
- 회원 차단(이유와 기간을 꼭 정함, 기간이 끝나면 저절로 풀림), [IP 차단](http://localhost:8080/admin/ip-blocks)(IPv4 주소·대역, 종료일), 이메일 도메인 차단(가입), [봇 차단](http://localhost:8080/admin/bot-block)(User-Agent 규칙, "추천 목록 넣기" 버튼, `/robots.txt` 편집), Cloudflare Turnstile(첫 방문·가입·로그인·찾기·관리자 로그인·쓰기 중 선택), 외부 사이트 이미지 차단(핫링크, 사이트 설정 `image.hotlink_block` 기본 켬)
- 감사 로그 4종(관리자 작업, 회원 자기 작업, 게시판 글·댓글, 보안 이벤트). 사이트 저장소도 자기 작업 종류를 더해 같은 감사 로그에 남깁니다(DEVELOPMENT.md). 비밀번호·토큰·요청 본문·설정 값 같은 민감 정보는 남기지 않습니다
- 모든 화면에 엄격한 Content-Security-Policy(인라인 스크립트·스타일·외부 CDN 금지), 정적 파일은 내용 해시 주소
- SNS 키·SMTP 비밀번호·OTP 암호화 키는 DB가 아니라 환경변수에만 둡니다
- 서버는 IPv4로만 동작합니다(감사 로그의 IP를 IPv4로 남기기 위해)

## SNS 로그인 설정

네이버·카카오·구글·애플 로그인은 **키를 `.env`에 넣고**(DB·관리자 화면에는 두지 않음) 관리자가 사이트 설정 `social.<SNS>.enabled`로 켠 SNS만 로그인·회원가입 화면에 버튼이 나옵니다. 키 넣기, 각 SNS 콘솔의 콜백 주소(`<사이트 주소>/login/oauth2/code/<SNS>`), 키 없이 가짜 SNS로 시험하기(`./gradlew bootRunFakeSns`)는 [INSTALL 부록 E](INSTALL.md#부록-e-sns-로그인-네이버카카오구글애플)에 있습니다.

## 관리자 OTP 설정

관리자 로그인에 2단계 인증(휴대폰 인증 앱의 6자리 코드, 또는 관리자마다 GitHub 계정)을 더합니다. **설치할 때는 꺼져 있고**, `.env`에 `JAVABOARD_OTP_ENCRYPTION_KEY`를 넣고 재시작한 뒤 관리자 화면 위쪽 **OTP**에서 등록합니다. OTP 비밀값은 암호화해서 DB에, 키는 `.env`에만 둡니다(복구 코드는 없고, 잃으면 슈퍼 관리자가 초기화). 켜기·강제·휴대폰 분실·키 교체·비상 끄기는 [INSTALL 부록 A](INSTALL.md#부록-a-관리자-otp-2단계-로그인)에 있습니다.

## 관리자 화면

[관리자 로그인](http://localhost:8080/admin/login) 뒤 대시보드에서 할 일(미처리 신고, 답변 대기 문의), 사이트 요약, 최근 14일 방문자 그래프, 지금 접속, 최근 관리자 작업·로그인 결과를 봅니다. 메뉴별 사용법과 화면 사진은 [관리자 매뉴얼](https://2cpukr.github.io/javaboard/)에 있습니다.

- 관리자 종류: 최고 관리자(관리자 전용), 관리자 관리에서 등록한 관리자, 회원 중에서 지정한 관리자. 최고 관리자 말고는 회원이기도 해서 사이트와 관리자 화면에 따로 로그인합니다
- 메뉴 권한: 일반 관리자는 슈퍼 관리자가 메뉴마다 준 권한(없음·보기·관리)만 씁니다. 사이트의 게시판에서는 자기 회원 계정의 권한만 가집니다(비밀글·1:1 문의는 관리를 맡은 게시판만). 메뉴의 그룹과 순서는 **메뉴 관리**에서 정합니다
- 감사 로그: 관리자·회원·게시판 감사 로그와 보안 로그 네 화면. 관리자 감사 로그를 뺀 세 화면과 다른 기록 화면(포인트, 출석, 다운로드, 메일 요청, 스로틀링, 오류, AI 연결)은 닉네임·아이디·IP를 가리고, "개인정보 보기"를 누르면 관리자 감사 로그에 남기고 보여 줍니다. 보관 기간은 사이트 설정 "로그 보관"이고 매월 15일에 기간이 지난 월 파티션을 지웁니다
- 관리자 화면은 로그인 세션과 CSRF 토큰을 쓰고, 외부에 공개하는 관리자 API는 없습니다(아래 "API")

## API

관리자용 API는 따로 공개하지 않습니다. 관리자 화면이 안에서 쓰는 요청(`/api/admin/**`)은 관리자 로그인 화면(+OTP)으로 들어온 세션과 CSRF 토큰으로만 받고, 요청마다 아이디·비밀번호를 보내는 방식(HTTP Basic)이나 API 문서(Swagger)는 없습니다. 관리자 메뉴 권한도 화면과 똑같이 확인합니다.

- 성공한 관리자 변경은 같은 트랜잭션에서 관리자 감사 로그에 남습니다(설정 값 자체는 남기지 않음). 인증·인가 실패(로그인 실패, 권한 부족, CSRF 거부)는 별도 트랜잭션으로 보안 로그에 남고, 계정명·자격 증명·요청 본문·쿼리 문자열은 남기지 않습니다

### 회원 앱 API (`/api/v1`)

회원용 모바일 앱([javaboard-flutter](https://github.com/2cpukr/javaboard-flutter))이 쓰는 API입니다. 웹과 같은 권한·비밀글·금지어·작성 제한 규칙을 씁니다. 주소와 동작은 `docs/FEATURES.md` "11. 회원 앱 API"에 있습니다.

- 로그인은 `POST /api/v1/auth/login`의 접근 토큰(`Authorization: Bearer`)과 로그인 유지 토큰(`/api/v1/auth/refresh`, 이미 쓴 토큰이 다시 오면 그 로그인을 끊음)으로 하고, 쿠키·세션·CSRF·HTTP Basic은 쓰지 않습니다. 관리자 계정은 앱으로 로그인할 수 없습니다
- 가입·SNS(PKCE)·찾기·탈퇴, 게시판·글·댓글·첨부, 추천·스크랩·투표·나눔, 쪽지·알림·푸시(Firebase), 내 정보·포인트·프로필을 제공합니다. 다른 회원은 공개 ID로만 가리킵니다
- 로그인 유지 기간, 최소·최신 앱 버전, 점검 안내는 사이트 설정 "앱" 그룹, 스로틀링은 "스로틀링" 그룹에서 정합니다

### AI 연결 (MCP, `/mcp/guest`·`/mcp/member`)

AI 앱(Claude, ChatGPT 등)이 MCP(Model Context Protocol, 규격 2026-07-28과 2025-11-25)로 글을 **읽기만** 하는 주소입니다. 관리자 사이트 설정 "MCP" 그룹에서 켜야 열립니다(기본 꺼짐). 자세한 동작은 `docs/FEATURES.md` "AI 연결 (MCP connector)", 연결 방법은 [FAQ](FAQ.md#ai-앱claude-chatgpt에서-사이트-글을-읽게-할-수-있나요).

- 도구: 게시판 목록, 글 목록, 검색, 글 읽기(긴 본문은 나눠서, 댓글은 쪽으로), 회원은 내 알림·내 글. 웹에서 그 사람이 읽을 수 있는 글만, 관리자가 AI 허용한 게시판만 나오고 사진·파일은 주지 않습니다. 읽을 때 포인트가 빠지는 글은 읽지 않고 필요한 포인트와 주소만 알려 줍니다
- 회원 주소는 OAuth 2.1(PKCE): 앱 등록은 CIMD(앱 문서 주소)나 동적 등록, 회원이 사이트 화면에서 로그인하고 허용, 토큰은 앱 API와 따로(서로 못 씀). 관리자는 연결할 수 있는 AI 앱을 주소로 제한할 수 있습니다
- 호출 한도는 웹·앱과 따로(비회원 IP마다, 회원 계정마다), 넘으면 `429`. 호출 통계는 월별(PostgreSQL 월별 파티션)

## 테스트

[테스트 시나리오와 리뷰 순서](docs/TEST_SCENARIOS.md)에서 변경 영역별 명령, 회원·게시판 등 기본 시나리오의 통과 기준과 출시 전 검토 항목을 확인하세요.

테스트는 메모리 H2 DB에서 돌아 PostgreSQL과 `.env`가 필요 없습니다. **`.env`를 불러온 셸에서는 테스트를 돌리지 마세요**(`TestDatabaseGuard`가 막지만 실제 DB가 지워질 수 있음).

```sh
python3 scripts/test-changed.py           # 바뀐 파일로 고른 테스트만 한 번에(작업 중 기본)
./gradlew test -Pgroups=board,quick       # 그룹을 직접 골라서(패키지 이름, gradle/test-groups.properties)
./gradlew test -Pgroups=security          # 다섯 분류 중 하나(feature, performance, screen, security, data)
./gradlew test                            # 전체(약 3~4분, PR마다 CI도 돌림)
python3 scripts/test-report.py            # 방금 돌린 테스트의 실패 이유·느린 순서·Spring 기동 수
```

머지 전 판정은 PR마다 도는 전체 테스트 CI입니다. 어떤 테스트를 고를지, 브라우저 테스트(`JAVABOARD_BROWSER_TESTS=true`)와 실제 PostgreSQL 마이그레이션 테스트(`JAVABOARD_PG_TEST_*`)는 [AGENTS.md](AGENTS.md) "5. 명령과 테스트"에 있습니다.

### Pull Request 보안 검사

- **Dependabot**(`.github/dependabot.yml`): 매주 월요일 Gradle 라이브러리, npm 패키지(웹편집기 `src/main/editor`, 테마 빌드 `scripts/site-themes`), GitHub Actions의 새 버전을 확인해, 있으면 PR을 엽니다(작은 업데이트는 종류마다 한 PR로 묶음). npm은 작은 버전(minor·patch)과 보안 패치만 받고 큰 버전(major)은 받지 않습니다. npm PR은 `scripts/build-editor.sh`·`scripts/build-site-themes.sh`로 만든 파일을 다시 만들어 함께 커밋한 뒤 머지합니다. 다른 PR처럼 테스트를 확인하고 머지합니다.
- **저장소 설정 체크리스트**(새 저장소를 만들 때마다 손으로 한 번, javaboard와 사이트 저장소 모두. 사이트 저장소는 라이브러리 버전을 javaboard에서 받으므로 Dependabot 파일은 없습니다). Settings → Advanced Security에서 공개 저장소는 모두 무료입니다.
  - [ ] Private vulnerability reporting: 취약점을 공개 이슈 대신 비공개로 알릴 수 있게
  - [ ] Dependency graph
  - [ ] Automatic dependency submission
  - [ ] Dependabot alerts, Malware alerts
  - [ ] Dependabot security updates, Grouped security updates(보안 업데이트 PR을 하나로 묶음)
  - [ ] Secret Protection, Push protection(토큰·키가 섞인 push를 막음)
  - 켜지 않음: CodeQL(쓰지 않기로 함), AI Scan(AI 크레딧을 씀), 아래 필수 검사 규칙
- **PR마다 전체 테스트**(`.github/workflows/tests.yml`): 모든 PR과 main에서 모든 테스트를 다섯 검사(**기능·성능·화면·보안·데이터**)로 나눠 돌립니다. 데이터는 실제 PostgreSQL(19와 18)도 씁니다. 같은 PR에서 사이트 저장소(2cpu-custom)를 이 변경과 합쳐 빌드하고 그 테스트도 돌려(`site` 작업), 코어 변경이 사이트를 깨는지 머지 전에 봅니다. 화면·스크립트를 바꾼 PR과 매일 한 번은 화면 검사가 브라우저 테스트도 돌립니다. 분류의 뜻과 분류마다 살필 것은 [테스트 시나리오](docs/TEST_SCENARIOS.md#다섯-분류)에 있습니다. 실행 요약(느린 테스트, Spring 기동 수)은 Actions 실행 화면의 Summary에 나옵니다.
- **검사를 통과해야 머지**: Settings → Rules → Rulesets에서 `main` 규칙을 만들고 "Require status checks to pass"에 검사 이름(기능, 성능, 화면, 보안, 데이터)을 더하면, 테스트가 실패한 PR은 머지 버튼이 막힙니다. 다만 문서만 바꾼 PR(`docs/`, `manual/`, `src/` 밖의 `*.md`, `build.gradle`의 `version` 줄)은 테스트를 건너뛰어 이 이름의 검사가 생기지 않으므로, 필수로 두면 그런 PR은 관리자가 직접 머지해야 합니다.

## 문서 안내

| 문서 | 누구를 위한 것 | 내용 |
|---|---|---|
| README.md (이 문서) | 처음 보는 사람 | 소개, 기술 스택, 빠른 설치, 주요 기능, 다른 문서로 가는 길 |
| [INSTALL.md](INSTALL.md) | 설치·운영하는 사람 | 설치, 환경변수 전체, 운영 배포, 운영 전환(Live), 백업·복원, 업데이트와 되돌리기, 문제 해결, 관리자 OTP·SNS 로그인 설정 |
| [FAQ.md](FAQ.md) | 설치·운영하는 사람 | 자주 묻는 질문: 설치, 개인정보(보관 기간·사진 정보·쪽지·애널리틱스), 비밀값, 업로드 파일, 보안, 성능(nginx 속도 설정 포함), 문서 대신 AI에게 묻기, AI 도구로 고치기, 백업 |
| [DEVELOPMENT.md](DEVELOPMENT.md) | 받아서 내 사이트로 고치는 사람 | `custom/` 화면 폴더, 내 사이트 저장소와 합친 빌드, 화면 규칙(CSP), 업데이트 때 바뀐 원본 확인, Java 확장, AI 코딩 도구로 고칠 때 주의할 점 |
| [docs/policies](docs/policies/README.md) | 사이트를 운영하는 관리자 | 커뮤니티 사이트용 이용약관·개인정보처리방침·개인정보 수집·이용 동의 등 견본(게시글 AI 활용 조항 포함, 관리자 화면 "약관·방침"에 붙여 넣고 고쳐 씀, 법률 자문 아님) |
| [관리자 매뉴얼](https://2cpukr.github.io/javaboard/) (`manual/`) | 사이트를 운영하는 관리자 | 관리자 화면 메뉴별 사용법과 화면 사진 (GitHub Pages) |
| [docs/FEATURES.md](docs/FEATURES.md) | 기능을 고치는 개발자 | 기능별 정책과 구현(테이블·주소·클래스), 목차와 기능마다 파일 하나 |
| [docs/COMMON_CODE.md](docs/COMMON_CODE.md) | 개발자 | 새 코드를 쓰기 전에 먼저 찾아볼 공통 코드 |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md), [docs/DB_DESIGN.md](docs/DB_DESIGN.md) | 개발자 | 패키지 구조와 모듈 연결, 테이블·마이그레이션 이력과 DB 이관 기준 |
| [AGENTS.md](AGENTS.md), [CLAUDE.md](CLAUDE.md) | 개발자·AI 코딩 도구 | 늘 지킬 작업 규칙(코어와 사이트 저장소의 구분 포함, 원본은 AGENTS.md, CLAUDE.md는 그것을 불러오고 Claude Code 전용 몇 줄만) |
| [CONTRIBUTING.md](CONTRIBUTING.md) | PR을 보내는 사람 | 어느 저장소(javaboard / 사이트 저장소)로 보낼지, PR 규칙, 설명에 적을 것(PR 템플릿 `.github/pull_request_template.md`) |
| [docs/DOCS_GUIDE.md](docs/DOCS_GUIDE.md) | 개발자·AI 코딩 도구 | 어떤 변경에 어떤 문서를 고치는지, 작업 기록 쓰는 법, 설계 검토(리뷰 PR) 처리 순서 |
| [테스트 시나리오](docs/TEST_SCENARIOS.md) | 개발자·검토자 | 영역별 실행 명령, 수동 확인 절차, 주제별 리뷰 요청과 결과 양식 |
| [docs/review](docs/review/README.md) | 설계를 검토하는 사람 | 검토 의견과 메인테이너 결정, 구현·검증 결과. [테스트 영역별 실행과 공통화](docs/review/2026-12-20-test-groups.md), [의존성 검토](docs/review/2026-12-20-dependency-modernization.md), [의존성 개선 후 호환성 검토](docs/review/2026-12-20-dependency-followup.md), [개인정보 보호 검토](docs/review/2026-12-20-privacy-data-minimization.md), [홈페이지와 게시판 성능 검토](docs/review/2026-12-20-home-board-performance.md), [데이터 보호와 배포 안정성 검토](docs/review/2026-12-19-deployment-test-safety.md) |
| [docs/prompts/README.md](docs/prompts/README.md) | 개발 이력을 보는 사람 | 지금 상태와 다음 할 일, 작업별 기록 `YYYY-MM-DD-<작업>.txt`, 끝난 작업 목록 `HISTORY.md` |

문서를 읽는 대신 AI에게 물어보려면 저장소를 받아 그 폴더에서 AI 코딩 도구(Claude Code, Codex 등)를 켜고 물어보면 됩니다([FAQ](FAQ.md#문서를-읽는-대신-ai에게-물어볼-수-있나요)).

문서 고치는 규칙: 바뀐 것에 맞는 문서를 같은 작업에서 고칩니다(어느 문서인지는 [docs/DOCS_GUIDE.md](docs/DOCS_GUIDE.md)의 표).

## 기여

버그 신고와 개선 제안은 GitHub 이슈로, 코드는 Pull Request로 보내 주세요. 모든 사이트에 쓸모 있는 수정·기능·확장 지점은 javaboard로, 한 사이트만의 화면·설정·기능은 그 사이트 저장소(예: [2cpu-custom](https://github.com/2cpukr/2cpu-custom))로 보냅니다. 지킬 규칙과 PR 설명에 적을 것은 [CONTRIBUTING.md](CONTRIBUTING.md)에 있고, 기여는 이 프로젝트와 같은 Apache License 2.0으로 배포됩니다.

## 보안 문제 신고

보안 취약점은 **공개 이슈에 올리지 마세요.** 저장소 관리자에게 비공개로 알려 주세요(GitHub 저장소의 Security 탭에서 비공개 신고를 쓸 수 있으면 그것으로). 재현 방법과 영향 범위를 적어 주시면 확인 후 수정하고 알려 드립니다.

## 라이선스

javaboard는 [Apache License 2.0](LICENSE)으로 배포됩니다. javaboard가 쓰는 Spring Framework·Spring Boot와 같은 라이선스입니다.

- 상업적 사용, 수정, 재배포가 자유롭습니다. 재배포할 때는 라이선스 사본을 함께 두고, 고친 파일에는 고쳤다는 표시를 남깁니다.
- 기여자의 특허 사용 허락이 포함되어 있습니다. 상표(javaboard 이름) 사용 허락은 포함되지 않습니다.
- 소프트웨어는 "있는 그대로" 제공되며 보증하지 않습니다.
- 함께 들어 있는 웹편집기 번들(`src/main/resources/static/site-ui/editor.js`)은 Tiptap·ProseMirror(MIT 라이선스)를, 템플릿의 아이콘은 Heroicons(MIT)를, 사진 저장의 네이티브 라이브러리는 libwebp(BSD-3-Clause)를 포함합니다.
- 사이트 테마(`site.css`)는 [daisyUI](https://github.com/saadeghi/daisyui)(MIT, Copyright (c) 2020 Pouya Saadeghi)의 테마를 포함하고, [Flowbite](https://github.com/themesberg/flowbite)(MIT, Copyright (c) 2023 Bergside Inc.), [TailAdmin Free](https://github.com/TailAdmin/tailadmin-free-tailwind-dashboard-template)(MIT, Copyright (c) 2023 TailAdmin), [HyperUI](https://github.com/markmead/hyperui)(MIT, Copyright (c) Mark Mead), [Meraki UI](https://github.com/merakiuilabs/merakiui)(MIT, Copyright (c) 2021 Khatab Wedaa)의 색과 모양을 본뜬 예제 테마가 있습니다(`src/main/tailwind/daisyui-themes.css`·`themes.css`). 그 밖의 라이브러리는 각자의 라이선스를 따릅니다. 배포 jar의 `META-INF`에 javaboard의 `LICENSE`·`NOTICE`와 제3자 라이선스 문서(`THIRD-PARTY-NOTICES.txt`는 빌드 때 자동, `BUNDLED-NOTICES.txt`는 손으로)가 들어 있어 jar 하나로 재배포할 수 있습니다. 자세한 것은 [docs/LICENSES.md](docs/LICENSES.md)에 있습니다.
