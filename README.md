# javaboard

Java 25와 Spring Boot 4로 만든 **커뮤니티 게시판 사이트**입니다. 회원이 쓰는 사이트 화면과 운영자가 쓰는 관리자 화면이 함께 들어 있어, 받아서 설치하면 바로 게시판 사이트를 열 수 있습니다.

- 게시판 스킨 8종(기본, 갤러리, Q&A, 1:1 문의, 상담 문의, 중고장터, 구인, 한줄), 웹편집기, 첨부 파일, 댓글·투표·추첨·신고·스크랩
- 회원가입·SNS 로그인(네이버·카카오·구글·애플), 회원 레벨·포인트·출석·미니 게임, 쪽지·알림
- 관리자 메뉴 권한, 감사 로그, 관리자 OTP, 로그인 차단·IP·봇 차단·Cloudflare Turnstile
- 화면은 서버에서 그리고(Thymeleaf), 엄격한 Content-Security-Policy를 지킵니다. 내 사이트 화면은 배포 파일을 고치지 않고 `custom/` 폴더로 바꿉니다

현재 상태: 베타(`0.9.32-beta`, `build.gradle`의 `version`)입니다. 정식 릴리스 전이므로 업데이트 때 [INSTALL.md](INSTALL.md) "10. 업데이트"의 백업·되돌리기 절차를 지켜 주세요.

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

- Java 25, Spring Boot 4.2.1, Spring Security 7, Spring Data JPA (Hibernate 7.4)
- Thymeleaf 3.1 (서버 렌더링 화면), Tailwind CSS 3.4 (빌드한 CSS를 저장소에 포함), 웹편집기 Tiptap 3 (빌드한 스크립트를 저장소에 포함)
- PostgreSQL 13 이상(개발 환경은 19.0, Ubuntu 26.04 기본은 18), Flyway 12 마이그레이션, Spring Session JDBC (세션은 DB `SPRING_SESSION` 테이블)
- Gradle (저장소의 `gradlew`), 테스트는 H2 메모리 DB·Playwright(브라우저 테스트, 선택)
- 선택: Redis(현재 접속자, 서버 여러 대), Cloudflare Turnstile, 메일(Resend, Brevo, 다른 SMTP 서버)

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

9. **[javaboard]** 첫 관리자: 기본 관리자 계정은 자동으로 만들지 않습니다. `.env`가 있는 폴더(내 사이트 저장소를 쓰면 그 폴더)에서 `./create-admin.sh`를 실행해 묻는 대로 아이디·닉네임·비밀번호를 넣으면 최고 관리자가 생깁니다(최고 관리자가 없을 때만). 만든 뒤에는 `create-admin.sh`를 지웁니다. 그다음 [관리자 로그인](http://localhost:8080/admin/login)으로 들어갑니다(`/admin`으로 열어도 로그인 화면으로 감, 비밀 경로 `JAVABOARD_ADMIN_PATH`를 넣었다면 `/<값>/admin`). ([INSTALL 6](INSTALL.md#6-첫-관리자-만들기))

선택: 검색어에는 기본으로 3글자 이상인 낱말이 하나는 있어야 합니다("R720 팬 소음"은 되고 "팬 소음"은 안 됨). "자바"처럼 두 글자만으로 찾아야 하면 **[관리자]** 계정으로 PostgreSQL에 `pg_bigm` 확장을 소스로 설치하고, 관리자 사이트 설정 `search.bigram_enabled`를 켭니다. 서버가 설치를 확인해야 쓰이고, 결과는 관리자 화면 **시스템 상태**에 보입니다. ([INSTALL 부록 C](INSTALL.md#부록-c-두-글자-검색-pg_bigm-선택))

권장: PostgreSQL 기본 설정은 메모리를 거의 쓰지 않습니다. **[관리자]** 계정으로 서버 메모리 4·8·16·32GB용 추천 설정(앱과 DB가 한 서버일 때, 앱 `-Xmx`와 함께)을 넣습니다. ([INSTALL 3.2](INSTALL.md#32-postgresql-설정-권장))

시험 서버: `prod` 프로필을 켜지 않으면 nginx도 SSL도 없이 `http://<서버 IP>:8080`으로 열고 로그인됩니다. 내부망에서만 쓰고, 공개할 때는 `prod`와 HTTPS로 바꾸고 8080은 닫습니다. ([INSTALL 8.4 "시험 서버"](INSTALL.md#시험-서버-ssl-없이-http로-열기))

운영 서버: nginx가 HTTPS를 맡고 앱은 `127.0.0.1`에서만 받습니다. ([INSTALL 8.4](INSTALL.md#84-https-리버스-프록시-nginx-예))

- 장애 화면과 점검 화면(`deploy/nginx/`의 HTML)도 nginx가 보냅니다. 속도 설정은 [FAQ](FAQ.md#사이트를-빠르게-하는-nginx-설정)에 모았습니다.
- 여러 사람이 계정을 쓰는 서버면 방문자 IP를 속이지 못하게 nginx와 앱만 아는 값 `JAVABOARD_PROXY_SECRET`을 넣습니다.
- Cloudflare 뒤에서는 nginx가 방문자 IP를 따로 받게 합니다([INSTALL 부록 D](INSTALL.md#부록-d-cloudflare-뒤에서-방문자-ip-받기)).
- 검색엔진에 대표 주소 하나만 보이게 사이트 설정 "사이트 주소"를 넣고 nginx에서 다른 주소를 그리로 넘깁니다.

서버 지키기: 방화벽은 SSH와 웹(80·443)만 열고, SSH는 키로만 들어오게 합니다. 공격 시도는 관리자 화면에 저절로 기록되고, 심한 IP는 관리자 **IP 차단**이나 서버의 iptables로 막습니다([INSTALL 8.5](INSTALL.md#85-방화벽), [FAQ](FAQ.md#비싼-보안-장비utm-없이-서버를-지킬-수-있나요)).

장애 알림: 운영을 시작하면 바깥 감시 서비스(예: UptimeRobot)에 `https://<사이트 주소>/healthz`를 등록하고(서버가 멈추면 스스로 알릴 수 없음), 관리자 **긴급 알림** 화면에서 받는 사람마다 "서버 시작"·"운영 경고"를 체크하고, 백업 스크립트의 실패 알림을 설정합니다([INSTALL 8.6·8.7·9.2](INSTALL.md#86-로그), [FAQ](FAQ.md#서버가-멈추거나-문제가-생기면-어떻게-알-수-있나요)).

내 계정에서 켜 두기: 호스팅이나 내 PC(WSL)에서는 소스 폴더(내 사이트 저장소를 쓰면 그 폴더)에서 `./update-build.sh`, `./update-switch.sh`를 차례로 실행합니다. `sudo` 없이 켜지고 창을 닫아도 계속 켜져 있습니다. 업데이트도 `git pull` 뒤 같은 두 명령이고, 바꾸기 전에 DB를 백업합니다. cron으로 매일 백업하고 새 코드를 미리 빌드해 두는 법도 있습니다. ([INSTALL 8.0](INSTALL.md#80-내-계정에서-켜고-업데이트하기-sudo-없음))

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

무엇이 되는지만 적습니다. 정확한 규칙(테이블·주소·클래스)은 항목 이름에 걸린 기능 문서와 [docs/FEATURES.md](docs/FEATURES.md) 목차에, 관리자 화면 쓰는 법은 [관리자 매뉴얼](https://2cpukr.github.io/javaboard/)에 있습니다. "기본 끔"은 관리자가 켜야 나오는 기능입니다.

### 회원

- [가입](docs/features/02-sign-up.md): 약관 동의, 이메일 인증(선택), 없는 이메일 도메인 거부, [아이디·비밀번호 찾기](docs/features/02-account-recovery.md), [SNS 로그인](docs/features/02-sns-sign-in.md)(네이버·카카오·구글·애플)
- [마이페이지](docs/features/02-my-account.md): 내 글·댓글·스크랩, 내 정보 고치기, 로그인한 기기와 로그인 방법, 다른 기기 로그아웃, 내 신고·차단, 회원 탈퇴
- [내 게시판](docs/features/02-site-pages.md): 자주 가는 게시판을 별로 모아 메뉴 위에 둠(웹과 앱이 같은 목록)
- [자기소개·서명](docs/features/02-member-bio.md), [닉네임 아이콘](docs/features/02-member-icon.md), [회원 레벨](docs/features/02-member-levels.md)
- [내 글 모음](docs/features/02-post-collection.md)(기본 끔): 회원이 고른 자기 글을 밖에 보여 주는 화면. [모음](docs/features/02-site-collection.md)(기본 끔): 모음 관리자들이 회원들의 글을 골라 `/moum/`에서 보여 주는 화면
- [포인트](docs/features/07-points.md): 활동마다 적립과 차감, 소멸, 회원끼리 선물하기(기본 끔)
- [출석체크](docs/features/07-attendance.md), [회원순위](docs/features/07-member-rankings.md), [미니 게임](docs/features/07-mini-games.md)(기본 끔: 달팽이 경주, 섯다, [A vs B](docs/features/07-daily-vote.md) 투표, 댓글 봇)
- [쪽지](docs/features/04-messages.md)(사진 첨부, 보관함, 하루 한도), [회원 차단](docs/features/04-member-blocks.md)(쪽지를 막고 그 회원의 글·댓글을 가림), [알림](docs/features/04-notifications.md)

### 게시판

- [게시판과 그룹](docs/features/05-boards.md): 게시판마다 [권한](docs/features/05-board-permissions.md)(레벨·그룹 기준), [공지](docs/features/05-notices.md)(게시판·그룹·전체, 기간 예약), [카테고리](docs/features/05-categories.md), [비밀글](docs/features/05-secret-posts.md), [작성 제한](docs/features/06-writing-limits.md)
- [스킨](docs/features/05-skins.md) 8종: 기본, 갤러리, [Q&A](docs/features/05-qna-boards.md)(포인트 걸고 채택), [1:1 문의](docs/features/05-inquiry-boards.md), [상담 문의](docs/features/05-consultation-boards.md)(비회원도), [중고장터](docs/features/05-market-boards.md), [구인](docs/features/05-job-boards.md), [한줄](docs/features/05-oneline-boards.md)
- [글쓰기](docs/features/05-post-writing.md): 텍스트 또는 [웹편집기](docs/features/05-web-editor.md)(표, 체크 목록, 유튜브·틱톡, [사진](docs/features/05-editor-pictures.md) 여러 장), [첨부 파일](docs/features/05-attachments.md), 글쓰기 양식과 안내문, [등록하지 못한 글 되살리기](docs/features/05-unsent-posts.md)
- [댓글](docs/features/05-comments.md): 대댓글, [사진·동영상](docs/features/05-comment-media.md)(게시판마다), 쓰던 댓글 지키기
- 읽기: [읽은 글과 새 댓글 표시](docs/features/05-recent-and-read-posts.md), 최근 게시글 이어 보기, [휴대폰 화면](docs/features/02-phone-pages.md), [글 공유](docs/features/05-post-sharing.md)
- [추천·비추천](docs/features/05-votes.md), [스크랩](docs/features/02-scraps.md), [인기글](docs/features/05-popular-posts.md), [투표](docs/features/05-polls.md), [추첨](docs/features/05-giveaways.md)(선착순·무작위·사다리), [글 이동·복사](docs/features/05-copy-and-move.md)
- [검색](docs/features/05-list-searches.md): 게시판 안과 사이트 전체. 3글자부터, `pg_bigm`을 설치하면 2글자부터
- [신고](docs/features/05-reports.md): 관리자와 게시판 관리자가 처리 상태를 기록, 허위신고 제한. [금지어](docs/features/04-banned-words.md)
- AI(모두 기본 끔): [링크 요약](docs/features/05-link-summaries.md), [오늘의 링크](docs/features/05-today-links.md), [광고 글 찾기](docs/features/05-ad-check.md), [AI 답 보기](docs/features/05-ai-answers.md)

### 사이트 운영

- [사이트 설정](docs/features/10-site-settings-screen.md)(찾기, 파일로 내보내고 다른 서버에 올리기), [약관·방침](docs/features/02-sign-up-consent.md)(시행일 예약, 지난 판 보관), 첫 화면 배치, 메뉴바와 바닥글
- 사이트 테마: 기본, daisyUI, Flowbite, TailAdmin, HyperUI, Meraki UI 모양([DEVELOPMENT.md](DEVELOPMENT.md) "3"). [기간마다 바뀌는 로고](docs/features/04-site-logos.md), [명절 장식](docs/features/04-site-decorations.md)
- [배너](docs/features/04-banners.md)(위치마다, 이미지 또는 [애드센스](docs/features/04-banner-adsense.md), 노출·클릭 통계), [팝업](docs/features/04-popup-notices.md), [마케팅·공지 발송](docs/features/04-marketing-mailings.md)(알림·쪽지)
- 통계: [현재 접속자](docs/features/04-current-visitors.md), [방문자](docs/features/04-daily-visitors.md), [앱](docs/features/04-app-traffic.md), [검색어](docs/features/04-search-statistics.md), [User-Agent](docs/features/04-user-agent-statistics.md), [구글 애널리틱스](docs/features/04-google-analytics.md)
- [메일 설정](docs/features/02-mail-settings.md)과 [메일 요청 기록](docs/features/01-mail-request-records.md), [오래 안 온 회원 정리](docs/features/02-idle-members.md), [이용 제한](docs/features/01-site-restrictions.md)(가입 중단, 읽기 전용)
- 서버 살피기: [시스템 상태](docs/features/08-system-status.md)와 정기 작업 결과, 메일 긴급 알림, [오류](docs/features/01-error-records.md)·[느린 쿼리](docs/features/01-slow-query-records.md) 기록, [DB 파티션](docs/features/08-database-partitions.md)·[DB 테이블](docs/features/08-database-tables.md)
- 트래픽이 몰리면 비회원에게 조금 전 화면을 보이고 검색을 줄여 글 읽기와 쓰기를 살립니다([몰릴 때](docs/features/01-busy-times.md), [FAQ](FAQ.md#접속이-갑자기-몰리면대용량-트래픽-어떻게-되나요)). 부하 테스트는 [scripts/loadtest](scripts/loadtest/README.md)
- [AI 연결(MCP)](docs/features/12-mcp-connector.md)(기본 끔): Claude·ChatGPT 같은 AI 앱이 글을 읽고, 따로 켜면 회원을 대신해 글과 댓글을 씁니다(아래 "API")
- 내 사이트 화면: `custom/` 폴더나 내 사이트 저장소에 같은 경로로 넣은 파일이 기본 화면 대신 쓰입니다([DEVELOPMENT.md](DEVELOPMENT.md))

### 보안

- 회원과 관리자는 [로그인 화면](docs/features/01-sign-in-pages.md)이 따로이고, 관리자는 2단계 인증을 씁니다(아래 "관리자 OTP 설정")
- [로그인 실패 차단](docs/features/02-sign-in-attempt-limits.md), [스로틀링](docs/features/01-web-request-limits.md)과 [그 기록](docs/features/01-rate-limit-logs.md), [공격 시도 기록](docs/features/04-attack-logs.md)
- [IP 차단](docs/features/04-ip-blocks.md), [이메일 도메인 차단](docs/features/04-email-domain-blocks.md), [봇 차단](docs/features/04-bot-block.md)(`robots.txt`, `llms.txt`), [Cloudflare Turnstile](docs/features/04-turnstile.md), 외부 사이트의 이미지 가져다 쓰기 차단
- [감사 로그](docs/features/01-audit-logging.md) 4종(관리자, 회원, 게시판, 보안)과 [보관 기간](docs/features/01-log-retention.md). 비밀번호·토큰·요청 본문·설정 값은 남기지 않습니다
- 모든 화면에 엄격한 [Content-Security-Policy](docs/features/01-static-files-csp.md). 사진의 [위치 정보](docs/features/05-photo-metadata.md)는 지우고 저장합니다
- SNS 키·SMTP 비밀번호·OTP 암호화 키는 DB가 아니라 환경변수에만 둡니다
- 서버는 IPv4로만 동작합니다(감사 로그의 IP를 IPv4로 남기기 위해)

## SNS 로그인 설정

네이버·카카오·구글·애플 로그인은 **키를 `.env`에 넣고**(DB·관리자 화면에는 두지 않음) 관리자가 사이트 설정 `social.<SNS>.enabled`로 켠 SNS만 로그인·회원가입 화면에 버튼이 나옵니다. 키 넣기, 각 SNS 콘솔의 콜백 주소(`<사이트 주소>/login/oauth2/code/<SNS>`), 키 없이 가짜 SNS로 시험하기(`./gradlew bootRunFakeSns`), 회원이 네이버·카카오·애플에서 연결을 끊은 것을 알림으로 받기, 탈퇴한 회원의 카카오·애플 연결 끊기는 [INSTALL 부록 E](INSTALL.md#부록-e-sns-로그인-네이버카카오구글애플)에 있습니다.

## 관리자 OTP 설정

관리자 로그인에 2단계 인증(휴대폰 인증 앱의 6자리 코드, 또는 관리자마다 GitHub 계정)을 더합니다. **설치할 때는 꺼져 있고**, `.env`에 `JAVABOARD_OTP_ENCRYPTION_KEY`를 넣고 재시작한 뒤 관리자 화면 위쪽 **OTP**에서 등록합니다. OTP 비밀값은 암호화해서 DB에, 키는 `.env`에만 둡니다(복구 코드는 없고, 잃으면 최고 관리자가 초기화). 켜기·강제·휴대폰 분실·키 교체·비상 끄기는 [INSTALL 부록 A](INSTALL.md#부록-a-관리자-otp-2단계-로그인)에 있습니다.

## 관리자 화면

[관리자 로그인](http://localhost:8080/admin/login) 뒤 대시보드에서 할 일(미처리 신고, 답변 대기 문의), 사이트 요약, 최근 14일 방문자 그래프, 지금 접속, 최근 관리자 작업·로그인 결과를 봅니다. 메뉴별 사용법과 화면 사진은 [관리자 매뉴얼](https://2cpukr.github.io/javaboard/)에 있습니다.

- 관리자 종류: 최고 관리자(관리자 전용), 관리자 관리에서 등록한 관리자, 회원 중에서 지정한 관리자. 최고 관리자 말고는 회원이기도 해서 사이트와 관리자 화면에 따로 로그인합니다
- 메뉴 권한: 일반 관리자는 최고 관리자가 **메뉴 관리**에서 메뉴마다 준 권한(없음·보기·관리)만 씁니다. 사이트의 게시판에서는 자기 회원 계정의 권한만 가집니다(비밀글·1:1 문의는 관리를 맡은 게시판만). 메뉴의 그룹과 순서, 숨길 메뉴는 **메뉴 관리**에서 배치 잠금을 풀고 끌어서 정합니다
- 감사 로그: 관리자·회원·게시판 감사 로그와 보안 로그 네 화면. 관리자 감사 로그를 뺀 세 화면과 다른 기록 화면(포인트, 다운로드, 메일 요청, 스로틀링, 오류, AI 연결)은 닉네임·아이디·IP를 가리고, "개인정보 보기"를 누르면 관리자 감사 로그에 남기고 보여 줍니다(한 번 연 회원과 IP는 그 관리자에게 1시간 동안 모든 줄에서 그대로). IP를 누르면 그 IP가 모든 기록에 남긴 것을 한 화면에 모아 봅니다. 보관 기간은 사이트 설정 "보관 기간"이고 매월 15일에 기간이 지난 월 파티션을 지웁니다
- 관리자 화면은 로그인 세션과 CSRF 토큰을 쓰고, 외부에 공개하는 관리자 API는 없습니다(아래 "API")

## API

관리자용 API는 따로 공개하지 않습니다. 관리자 화면이 안에서 쓰는 요청(`/api/admin/**`)은 관리자 로그인 화면(+OTP)으로 들어온 세션과 CSRF 토큰으로만 받고, 요청마다 아이디·비밀번호를 보내는 방식(HTTP Basic)이나 API 문서(Swagger)는 없습니다. 관리자 메뉴 권한도 화면과 똑같이 확인합니다.

- 성공한 관리자 변경은 같은 트랜잭션에서 관리자 감사 로그에 남습니다(설정 값 자체는 남기지 않음). 인증·인가 실패(로그인 실패, 권한 부족, CSRF 거부)는 별도 트랜잭션으로 보안 로그에 남고, 계정명·자격 증명·요청 본문·쿼리 문자열은 남기지 않습니다

### 회원 앱 API (`/api/v1`)

회원용 모바일 앱([javaboard-flutter](https://github.com/2cpukr/javaboard-flutter))이 쓰는 API입니다. 웹과 같은 권한·비밀글·금지어·작성 제한 규칙을 씁니다. 주소는 [docs/API.md](docs/API.md), 동작은 `docs/FEATURES.md` "11. 회원 앱 API"에 있습니다.

- 로그인은 `POST /api/v1/auth/login`의 접근 토큰(`Authorization: Bearer`)과 로그인 유지 토큰(`/api/v1/auth/refresh`, 이미 쓴 토큰이 다시 오면 그 로그인을 끊음)으로 하고, 쿠키·세션·CSRF·HTTP Basic은 쓰지 않습니다. 관리자 계정은 앱으로 로그인할 수 없습니다
- 가입·SNS(PKCE)·찾기·탈퇴, 게시판·글·댓글·첨부, 추천·스크랩·투표·추첨, 쪽지·알림·푸시(Firebase), 내 정보·포인트·프로필을 제공합니다. 다른 회원은 공개 ID로만 가리킵니다
- 로그인 유지 기간, 최소·최신 앱 버전, 점검 안내는 사이트 설정 "앱" 그룹, 스로틀링은 "스로틀링" 그룹에서 정합니다

### AI 연결 (MCP, `/mcp/guest`·`/mcp/member`)

AI 앱(Claude, ChatGPT 등)이 MCP(Model Context Protocol, 규격 2026-07-28과 2025-11-25)로 글을 읽고, 관리자가 쓰기를 켜면 회원을 대신해 새 글과 댓글을 쓰는 주소입니다. 관리자 "AI 연결 (MCP)" 화면에서 켜야 열립니다(기본 꺼짐). 자세한 동작은 `docs/FEATURES.md` "AI 연결 (MCP connector)", 연결 방법은 [FAQ](FAQ.md#ai-앱claude-chatgpt에서-사이트-글을-읽게-할-수-있나요).

- 도구: 게시판 목록, 글 목록, 검색, 글 읽기(긴 본문은 나눠서, 댓글은 쪽으로), 회원은 내 알림·내 글, 쓰기를 켜고 회원이 허락하면 새 글·댓글 쓰기(올릴 때마다 회원에게 알림). 웹과 같은 권한으로(목록 권한만 있으면 제목과 글쓴이만, 읽기 권한이 있으면 본문까지), 관리자가 AI 허용한 게시판만 나오고 사진·파일은 주지 않습니다. 읽을 때 포인트가 빠지는 글은 읽지 않고 필요한 포인트와 주소만 알려 줍니다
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
- **PR마다 전체 테스트**(`.github/workflows/tests.yml`): 모든 PR과 main에서 모든 테스트를 다섯 검사(**기능·성능·화면·보안·데이터**)로 나눠 돌립니다. 데이터는 실제 PostgreSQL(19와 18)도 씁니다. 같은 PR에서 사이트 저장소(2cpu-custom, javaboard-custom)를 이 변경과 합쳐 빌드하고 그 테스트도 돌려(`site` 작업), 코어 변경이 사이트를 깨는지 머지 전에 봅니다. 화면·스크립트를 바꾼 PR과 매일 한 번은 화면 검사가 브라우저 테스트도 돌립니다. 분류의 뜻과 분류마다 살필 것은 [테스트 시나리오](docs/TEST_SCENARIOS.md#다섯-분류)에 있습니다. 실행 요약(느린 테스트, Spring 기동 수)은 Actions 실행 화면의 Summary에 나옵니다.
- **검사를 통과해야 머지**: Settings → Rules → Rulesets에서 `main` 규칙을 만들고 "Require status checks to pass"에 검사 이름(기능, 성능, 화면, 보안, 데이터)을 더하면, 테스트가 실패한 PR은 머지 버튼이 막힙니다. 다만 문서만 바꾼 PR(`docs/`, `manual/`, `src/` 밖의 `*.md`, `build.gradle`의 `version` 줄)은 테스트를 건너뛰어 이 이름의 검사가 생기지 않으므로, 필수로 두면 그런 PR은 관리자가 직접 머지해야 합니다.

## 문서 안내

| 문서 | 누구를 위한 것 | 내용 |
|---|---|---|
| README.md (이 문서) | 처음 보는 사람 | 소개, 기술 스택, 빠른 설치, 주요 기능, 다른 문서로 가는 길 |
| [INSTALL.md](INSTALL.md) | 설치·운영하는 사람 | 설치, 환경변수 전체, 운영 배포, 운영 전환(Live), 백업·복원, 업데이트와 되돌리기, 문제 해결, 관리자 OTP·SNS 로그인 설정 |
| [FAQ.md](FAQ.md) | 설치·운영하는 사람 | 자주 묻는 질문: 업데이트와 백업, 서버 지켜보기, 회원과 로그인, 메일, 게시판, AI 기능, 개인정보, 업로드, 보안, 성능, 라이선스 |
| [DEVELOPMENT.md](DEVELOPMENT.md) | 받아서 내 사이트로 고치는 사람 | `custom/` 화면 폴더, 내 사이트 저장소와 합친 빌드, 화면 규칙(CSP), 업데이트 때 바뀐 원본 확인, Java 확장(새 화면, 관리자 메뉴와 설정, 확장 자리 목록), AI 코딩 도구로 고칠 때 주의할 점 |
| [docs/policies](docs/policies/README.md) | 사이트를 운영하는 관리자 | 커뮤니티 사이트용 이용약관·개인정보처리방침·개인정보 수집·이용 동의 등 견본(게시글 AI 활용 조항 포함, 관리자 화면 "약관·방침"에 붙여 넣고 고쳐 씀, 법률 자문 아님) |
| [관리자 매뉴얼](https://2cpukr.github.io/javaboard/) (`manual/`) | 사이트를 운영하는 관리자 | 관리자 화면 메뉴별 사용법과 화면 사진 (GitHub Pages) |
| [docs/FEATURES.md](docs/FEATURES.md) | 기능을 고치는 개발자 | 기능별 정책과 구현(테이블·주소·클래스), 목차와 기능마다 파일 하나 |
| [docs/API.md](docs/API.md) | 개발자 | API 주소마다 하는 일, 쓰는 곳, 필요한 권한 |
| [docs/COMMON_CODE.md](docs/COMMON_CODE.md) | 개발자 | 새 코드를 쓰기 전에 먼저 찾아볼 공통 코드 |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | 개발자 | 패키지 구조와 모듈 연결 |
| [docs/DB_DESIGN.md](docs/DB_DESIGN.md), [docs/DB_MIGRATIONS.md](docs/DB_MIGRATIONS.md) | 개발자 | 테이블과 파티션 규칙, DB 이관 기준 / 마이그레이션마다 바뀐 것 |
| [AGENTS.md](AGENTS.md), [CLAUDE.md](CLAUDE.md) | 개발자·AI 코딩 도구 | 늘 지킬 작업 규칙(코어와 사이트 저장소의 구분 포함, 원본은 AGENTS.md, CLAUDE.md는 그것을 불러오고 Claude Code 전용 몇 줄만) |
| [CONTRIBUTING.md](CONTRIBUTING.md) | PR을 보내는 사람 | 어느 저장소(javaboard / 사이트 저장소)로 보낼지, PR 규칙, 설명에 적을 것(PR 템플릿 `.github/pull_request_template.md`) |
| [docs/DOCS_GUIDE.md](docs/DOCS_GUIDE.md) | 개발자·AI 코딩 도구 | 어떤 변경에 어떤 문서를 고치는지, 작업 기록 쓰는 법, 설계 검토(리뷰 PR) 처리 순서 |
| [테스트 시나리오](docs/TEST_SCENARIOS.md) | 개발자·검토자 | 영역별 실행 명령, 수동 확인 절차, 주제별 리뷰 요청과 결과 양식 |
| [docs/review](docs/review/README.md) | 설계를 검토하는 사람 | 검토 의견과 메인테이너 결정, 구현·검증 결과(목록은 그 폴더의 README) |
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
- 함께 들어 있는 웹편집기 번들(`src/main/resources/static/site-ui/editor.js`)은 Tiptap·ProseMirror(MIT 라이선스)를, 글 속 코드의 색(`code-view.js`)은 highlight.js(BSD-3-Clause)를, 템플릿의 아이콘은 Heroicons(MIT)를, 사진 저장의 네이티브 라이브러리는 libwebp(BSD-3-Clause)를 포함합니다.
- 사이트 테마(`site.css`, `themes.css`)는 [daisyUI](https://github.com/saadeghi/daisyui)(MIT, Copyright (c) 2020 Pouya Saadeghi)의 테마를 포함하고, [Flowbite](https://github.com/themesberg/flowbite)(MIT, Copyright (c) 2023 Bergside Inc.), [TailAdmin Free](https://github.com/TailAdmin/tailadmin-free-tailwind-dashboard-template)(MIT, Copyright (c) 2023 TailAdmin), [HyperUI](https://github.com/markmead/hyperui)(MIT, Copyright (c) Mark Mead), [Meraki UI](https://github.com/merakiuilabs/merakiui)(MIT, Copyright (c) 2021 Khatab Wedaa)의 색과 모양을 본뜬 예제 테마가 있습니다(`src/main/tailwind/daisyui-themes.css`·`themes.css`). 그 밖의 라이브러리는 각자의 라이선스를 따릅니다. 배포 jar의 `META-INF`에 javaboard의 `LICENSE`·`NOTICE`와 제3자 라이선스 문서(`THIRD-PARTY-NOTICES.txt`는 빌드 때 자동, `BUNDLED-NOTICES.txt`는 손으로)가 들어 있어 jar 하나로 재배포할 수 있습니다. 자세한 것은 [docs/LICENSES.md](docs/LICENSES.md)에 있습니다.
