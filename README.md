# javaboard

Java 25와 Spring Boot 4로 만든 **커뮤니티 게시판 사이트**입니다. 회원이 쓰는 사이트 화면과 운영자가 쓰는 관리자 화면이 함께 들어 있어, 받아서 설치하면 바로 게시판 사이트를 열 수 있습니다.

- 게시판 스킨 8종(기본, 갤러리, Q&A, 1:1 문의, 상담 문의, 중고장터, 구인, 한줄), 웹편집기, 첨부 파일, 댓글·투표·나눔 신청·사다리 타기·신고·스크랩
- 회원가입·SNS 로그인(네이버·카카오·구글·애플), 회원 레벨·포인트·출석·미니 게임, 쪽지·알림
- 관리자 메뉴 권한, 감사 로그, 관리자 OTP, 로그인 차단·IP·봇 차단·Cloudflare Turnstile
- 화면은 서버에서 그리고(Thymeleaf), 엄격한 Content-Security-Policy를 지킵니다. 내 사이트 화면은 배포 파일을 고치지 않고 `custom/` 폴더로 바꿉니다

현재 상태: 베타(`0.1.68-beta`, `build.gradle`의 `version`)입니다. 정식 릴리스 전이므로 업데이트 때 [INSTALL.md](INSTALL.md) "10. 업데이트"의 백업·되돌리기 절차를 지켜 주세요.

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
- PostgreSQL 13 이상(Ubuntu 26.04 기본 18), Flyway 11 마이그레이션, Spring Session JDBC (세션은 DB `SPRING_SESSION` 테이블)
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

9. **[javaboard]** 첫 관리자: 기본 관리자 계정은 자동으로 만들지 않습니다. `./gradlew bootRun --args=--create-admin`을 실행해 묻는 대로 아이디·비밀번호를 넣으면 최고 관리자가 생깁니다(최고 관리자가 없을 때만). 그다음 [관리자 로그인](http://localhost:8080/admin/login)으로 들어갑니다(`/admin`으로 열어도 로그인 화면으로 감, 비밀 경로 `JAVABOARD_ADMIN_PATH`를 넣었다면 `/<값>/admin`). ([INSTALL 6](INSTALL.md#6-첫-관리자-만들기))

선택: 검색어는 기본으로 낱말마다 3글자 이상입니다. "자바" 같은 두 글자 검색이 필요하면 **[관리자]** 계정으로 PostgreSQL에 `pg_bigm` 확장을 소스로 설치하고, 관리자 사이트 설정 `search.bigram_enabled`를 켭니다. 서버가 설치를 확인해야 쓰이고, 결과는 관리자 화면 **시스템 상태**에 보입니다. ([INSTALL 부록 C](INSTALL.md#부록-c-두-글자-검색-pg_bigm-선택))

권장: PostgreSQL 기본 설정은 메모리를 거의 쓰지 않습니다. **[관리자]** 계정으로 서버 메모리 16GB·32GB용 추천 설정(앱과 DB가 한 서버일 때, 앱 `-Xmx`와 함께)을 넣습니다. ([INSTALL 3.2](INSTALL.md#32-postgresql-설정-권장))

시험 서버: 개발·시험만 할 때는 nginx도 SSL도 없어도 됩니다. `prod` 프로필을 켜지 않으면 HTTP로도 로그인되므로, 다른 PC에서 `http://<서버 IP>:8080`으로 바로 엽니다(방화벽을 켰다면 **[관리자]** 계정으로 내부망에만 8080 허용). nginx로 `http://<서버 IP>`(80번)로 여는 예도 있습니다. 내부망에서만 쓰고, 공개할 때는 `prod`와 HTTPS로 바꾸고 8080은 닫습니다. ([INSTALL 8.4 "시험 서버"](INSTALL.md#시험-서버-ssl-없이-http로-열기))

운영 서버: nginx가 HTTPS와 HTTP/2를 맡고, 앱이 응답하지 않을 때(502·504)의 장애 화면과 점검 스위치(`maintenance.on` 파일, 관리자 IP는 통과)로 켜는 정비 화면을 직접 보냅니다. 한 IP가 몰아치는 요청은 앱의 사이트 요청 한도(사이트 설정 "요청 한도")가 막고, nginx `limit_req`·`limit_conn`을 앞에 더할 수 있습니다(선택). Cloudflare 뒤에서는 nginx가 `CF-Connecting-IP`로 방문자 IP를 받게 합니다([INSTALL 부록 D](INSTALL.md#부록-d-cloudflare-뒤에서-방문자-ip-받기)). **[관리자]** 계정으로 `deploy/nginx/`의 두 HTML을 `/var/www/javaboard-pages/`에 복사하고 INSTALL의 nginx 예를 씁니다. 사이트 저장소는 같은 이름의 파일로 바꿔 씁니다. ([INSTALL 8.4](INSTALL.md#84-https-리버스-프록시-nginx-예), 속도 설정 모음은 [FAQ](FAQ.md#사이트를-빠르게-하는-nginx-설정))

더 볼 문서:

- 자세한 설치와 운영 서버(배포: jar, systemd(AOT 캐시로 빠른 재시작), HTTPS·HTTP/2 프록시, 장애·정비 화면, SSL 없는 내부망 시험 서버, 방화벽, 백업(30일 보관)·복원(복원 뒤 탈퇴·파기 다시 적용), 운영 전환 절차, 업데이트와 실패 때 되돌리기): [INSTALL.md](INSTALL.md)
- 화면을 내 사이트에 맞게 바꾸기(기본 파일은 고치지 않고 `custom/` 폴더에 복사해 고침): [DEVELOPMENT.md](DEVELOPMENT.md)
- 내 사이트 저장소: javaboard(코어)는 원본 그대로 두고(보안 패치를 그대로 받음) 내 사이트의 화면·설정·새 기능(쇼핑몰 등)·관리자 메뉴와 그 화면, 관리자 화면 로고를 별도 저장소에 두어 둘을 합쳐 빌드(예: [2cpu-custom](https://github.com/2cpukr/2cpu-custom)). 사이트가 기대도 되는 조각·id·화면 값(사이드바 부품 `sidebar-parts`, 이름 줄 `profile-name`, 바닥글 링크 `footer-links`, 레이아웃 `#site-columns` 등)과 사이트 저장소의 합친 화면 테스트도 같은 곳에. 코어를 고치는 것은 javaboard와 결별(fork)하는 것: [DEVELOPMENT.md](DEVELOPMENT.md) "4"·"7"
- 설치한 뒤 관리자 화면 사용법: [관리자 매뉴얼](https://2cpukr.github.io/javaboard/) (관리자 화면 왼쪽 메뉴 맨 아래 "도움말"에서도 열림)
- 자주 묻는 질문(설치 준비물, 윈도우 WSL에서 띄우기·포트 바꾸기, 개인정보(탈퇴 회원·로그·쪽지 보관 기간, 사진 정보, 구글 애널리틱스 범위), 비밀값, 업로드 파일, 보안, 성능(bootRun 빨리 켜기, 동시 접속·부하 테스트, JVM, 사이트를 빠르게 하는 nginx 설정, 알림 수 세기, 두 글자 검색), AI 도구로 고치기, 백업): [FAQ.md](FAQ.md)

## 환경변수

값은 `.env` 파일에 넣습니다. 꼭 필요한 것은 DB 세 개입니다.

- 개발: 프로젝트 루트의 `.env`를 `bootRun`이 자동으로 읽습니다. 내 사이트 저장소로 실행하면 `.env`를 사이트 저장소 폴더로 옮기고 javaboard 폴더의 `.env`는 지웁니다(사이트 저장소 `.gitignore`에 `.env` 확인, [INSTALL 4](INSTALL.md#4-환경-설정-env)).
- 운영: 실행 계정만 읽을 수 있는 `.env`(`chmod 600`)를 systemd `EnvironmentFile`로 읽어 앱에만 넘깁니다([INSTALL 8.2](INSTALL.md#82-운영용-env)).
- 비밀값은 서비스 파일의 `Environment=`, `/etc/environment`·`~/.bashrc`, 명령줄 `java -D…`, git에 올리는 파일에 넣지 않습니다. 다른 계정이나 기록에서 보입니다.

| 환경변수 | 기본값 | 설명 |
|---|---|---|
| `SPRING_DATASOURCE_URL` | `jdbc:postgresql://127.0.0.1:5432/app_db` | DB 주소 |
| `SPRING_DATASOURCE_USERNAME` | `app_user` | DB 계정 |
| `SPRING_DATASOURCE_PASSWORD` | (필수) | DB 비밀번호 |

- 나머지 선택 항목(운영 프로필, 저장 시간대, 업로드 폴더, 화면 폴더, Redis, 메일, SNS 키, OTP 키, 비상 끄기)의 전체 표는 [INSTALL.md](INSTALL.md) "4.2 선택 항목" 한 곳에 있습니다.
- 올린 파일은 DB가 아니라 서버 폴더에 저장됩니다(기본은 실행 폴더 아래 `data/`). 첨부 파일·편집기 이미지는 `data/attachments`, 배너·팝업 이미지와 사이트 아이콘은 `data/banners`, 회원 레벨 아이콘·닉네임 아이콘은 `data/level-icons`입니다. 운영 경로, 백업, 권한은 [INSTALL 4.3](INSTALL.md#43-업로드-파일이-저장되는-곳)에 있습니다.
- 값 작성 규칙(따옴표·역슬래시를 쓰지 않는 이유, 개발과 운영에서 같은 값이 되게)은 INSTALL.md "4.1"에 있습니다.
- `JAVABOARD_STORAGE_TIME_ZONE`(기본 `Asia/Seoul`)은 DB에 저장하는 시각의 시간대이며 서버 시간대와 무관합니다. **데이터가 생긴 뒤에는 바꾸지 마세요.** 화면에 보이는 시간대는 관리자 사이트 설정 `site.time_zone`으로 따로 정합니다.
- 스키마의 유일한 기준은 Flyway 마이그레이션(`src/main/resources/db/migration`)이고, 기동할 때 Hibernate가 스키마를 검증합니다(`ddl-auto=validate`). 스키마 변경은 새 버전의 마이그레이션으로만 합니다.

## 주요 기능

각 기능의 자세한 규칙(테이블·주소·클래스)은 [docs/FEATURES.md](docs/FEATURES.md)에 있습니다. 아래 주소의 `localhost:8080`은 개발 서버 기준입니다.

### 회원

- 회원가입(약관·개인정보 수집 동의 필수, 선택 동의), 가입 이메일 인증(선택), 아이디·비밀번호 찾기(메일)
- SNS 로그인·가입·연결: 네이버·카카오·구글·애플(아래 "SNS 로그인 설정")
- 마이페이지: 내 글 화면과 같은 틀(사이드바, 마이페이지·내 글·내 댓글·스크랩 탭, 넓은 화면은 2단), 계정 요약, 최근 로그인 기록(성공과 내 아이디로 틀린 시도, 시각·IP·브라우저; 10개와 "전체 보기"로 90일 전체, 앱도 같음), 내 글·내 댓글·스크랩(제목 검색), 포인트 내역. **회원 정보 수정**(정보·선택 동의 변경, 마케팅 동의 때 받을 방법 이메일·SMS·알림·쪽지 고르기)과 **회원 탈퇴**는 버튼으로 들어가며, 들어가기 전에 본인 확인을 한 번 더 합니다(비밀번호, 비밀번호 없는 SNS 계정은 SNS 다시 로그인 또는 인증 메일 코드, 10분 유지)
- 자기소개·서명(관리자가 각각 켜면): 자기소개는 공개하면 닉네임 메뉴 "프로필 보기" 창에서만, 서명은 그 회원의 글 아래에 보입니다(글자만, 주소는 링크, 글자 수 관리자 설정). 관리자는 회원 정보 수정 창에서 부적절한 부분만 고치거나 닉네임 아이콘을 지울 수 있습니다
- 닉네임 아이콘(관리자가 켜면): 회원이 PNG·GIF·WebP 그림을 올리면 글·댓글·목록에서 닉네임 대신 보입니다(기본 높이 20px·최대 너비 80px·50KB, 관리자 설정)
- 회원 레벨(1~최고 레벨, 아이콘), 포인트(로그인·글·댓글 적립과 차감, 소멸, 오래된 글(기본 90일) 댓글은 적립 없음), 출석체크(`/attendance`, 출석 게임(덕담·가위바위보, 사이트 저장소가 게임 추가 가능) 중 관리자가 선택, 주간 명예의 전당, 날짜별 출석 목록), 회원 순위(`/rankings`, 회원만, 지난주·지난달의 얻은 포인트·글·댓글 순위, 표시 인원은 관리자 설정 기본 30명, 앱 API도), 미니 게임(`/games`, 기본 꺼짐; 달팽이 경주: 달팽이 하나에 포인트를 걸면 서버가 순위를 정함, 하루 판 수 제한; 댓글 봇: 새 글에 관리자가 정한 확률로 축하 댓글과 포인트; 달팽이 경주는 앱 API도)
- 쪽지(닉네임으로 보내기, 글쓴이 이름 메뉴에서 보내기, 관리자 계정도 사용(최고 관리자 빼고), 받은 쪽지·보낸 쪽지·보관함, 닉네임으로 찾기, 보관 기간(기본 2년, 보관한 쪽지는 남김), 하루 한도(관리자 계정은 없음), 레벨 1 회원은 쪽지를 쓰지 못함), 회원 차단(이름 메뉴 "차단하기": 서로 쪽지 금지, 차단한 회원의 글·댓글 내용과 이름을 가림, 앱도 같음), 알림(쪽지, 내 글의 댓글·답글, Q&A 답변 채택, 투표 마감(글쓴이), 게시판 관리자에게 새 상담 문의·새 신고, "전체 / 안 읽음" 탭), 마케팅·공지 발송(관리자가 편집기로 써서 알림·쪽지로 예약 발송, 공지는 모든 회원에게·유효기간 지나면 지움, 대상 전체·레벨·그룹, 수신 동의한 방법으로만, 큐에서 보냄, 성공·실패 통계와 실패 모아 보기, 로그인 없이 누르는 수신거부; 이메일·SMS는 메뉴만)
- 아이디·비밀번호 찾기 메일은 인증한 이메일로만 보냅니다

### 게시판

- 게시판 그룹·게시판, 게시판마다 권한(목록·읽기·쓰기·댓글·다운로드 등, 레벨·그룹 기준), 공지, 그룹·전체 공지(그룹 관리자는 그룹, 관리자는 관리하는 게시판, 최고 관리자는 모든 게시판 맨 위, 시작·끝 일시 예약, 게시판마다 허용 선택), 댓글 정렬(사이트 설정), 비밀글
- 게시판 스킨 8종: 기본, 갤러리, Q&A(포인트 걸고 답변 채택, 정한 기간 댓글이 없는 질문은 포인트 돌려줌), 1:1 문의(본인 글만, 게시판 관리자에게 답변 대기 목록), 상담 문의(비회원 문의 폼, 연락처·비밀번호로 보낸 문의 수정·삭제), 중고장터(판매중·보류·완료), 구인(마감일), 한줄. 첫 화면 최신글 위젯 스킨(기본·갤러리)은 따로 고릅니다. 관리자가 메뉴바(게시판·이름+링크 항목, 그룹, 순서, 숨길 게시판; 휴대폰은 머리글의 메뉴 버튼으로 열고, 로그인·프로필과 약관 같은 사이트 정보도 그 안에 있음)와 첫 화면 두 칸 배치, 바닥글 항목(링크·글자 줄)을 정할 수 있음
- 글쓰기: 텍스트 또는 웹편집기(Tiptap, 표·형광펜·체크 목록·접기 포함, 허용 기능은 관리자가 정함), 첨부 파일(게시판별 개수·크기·확장자, 이미지 작은 사본), 글쓰기 서식·안내문, 등록하지 못한 글 되살리기
- 댓글·대댓글(답글에 답하면 "@닉네임" 자동 입력, 최상위 댓글 기준 페이지 나눔, 쪽당 수는 관리자 설정, 댓글 하나의 답글 수 제한 기본 30), 추천·비추천, 투표, 나눔 신청(선착순·추첨, 신청 조건, 당첨자만 공개, 게시판마다 켬)·사다리 타기(글쓴이가 결과 칸을 정하고 서버가 사다리를 그림, 포인트 없음), 신고, 스크랩, 인기글(추천·조회 기준), 글 아래 목록(게시판마다 켬), 글 복사·이동(이동한 글의 스크랩은 따라가고 옛 주소는 새 글로 연결), 새 글 "N" 표시, "수정됨" 표시(고친 뒤 기간은 관리자 설정, 기본 3일), 글 주소 복사(공유 미리보기 Open Graph)
- 글자 수 한도: 본문(기본 20,000자)·댓글(2,000자)·쪽지(5,000자), 입력창 아래에 남은 글자 표시
- 첨부 칸 미리보기(사진·이름·크기, 파일 추가), 사진은 WebP 작은 사본을 만들어 목록·본문에 씀(업로드가 몰리면 줄을 세워 나중에), 사진의 위치 정보(GPS)는 지우고 저장
- 신고 처리: 관리자·게시판 관리자가 신고마다 미처리·처리 완료·조치 불필요·보류로 기록, 관리자는 허위신고 표시(신고자 경고)
- 신고 규칙(관리자 설정): 허위신고 횟수 제한, 가입 일수·포인트, 하루 횟수, 같은 회원 기간, 신고받은 회원 기간, 받은 쪽지 신고, 신고 정책 페이지
- 검색: 게시판 목록 검색(제목·내용·댓글·글쓴이), 사이트 전체 검색(`/search`, 정확도순·최신순, PostgreSQL `pg_trgm` 인덱스). 검색어는 낱말마다 3글자 이상, `pg_bigm`을 설치하고 관리자가 켜면 2글자부터(선택). 검색 화면·앱 API에 인기 검색어(관리자가 켜면, 최근 7일, 3명 이상 찾은 검색어), 관리자 금지어 화면에서 검색 금지어·검색 결과 숨김어(그 단어가 든 글을 결과에서 감춤)·인기 검색어 숨김어
- 작성 제한(기간별 글·댓글·쪽지 수, 새 회원·비회원 별도), 금지어(글·댓글·쪽지·닉네임, 이미 저장된 글·댓글·닉네임에서 찾기)

### 사이트 운영

- 사이트 테마: 기본, daisyUI 테마 7가지(어두운·부드러운 어두운·차분한 파랑·북유럽·겨울 파랑·초록·파스텔), Flowbite·TailAdmin·HyperUI·Meraki UI 모양 중에서 고름(배치는 그대로, 색·모서리·부품 모양만; 사이트 저장소는 자기 테마를 목록에 더함, [DEVELOPMENT.md](DEVELOPMENT.md) "4") 관리자 화면도 고른 테마의 색·모서리를 따릅니다.
- 사이트 설정(제목, 언어, 화면 시간대 등, 그룹으로 정리), 약관·개인정보처리방침·이메일무단수집거부(커뮤니티용 견본: [docs/policies](docs/policies/README.md))
- 배너(관리자 "배너 위치" 화면에서 자리마다 놓인 배너 확인, 홈 상단·사이드바·게시판 상단·글 보기 댓글 아래·머리글 작은·큰 배너(머리글 배너는 사이트 머리글이 자리를 둘 때만), 이미지 또는 애드센스, 통계; 이미지 배너는 광고 차단기 필터 목록에 걸리지 않는 주소·이름), 팝업 공지(새 창·레이어·사이트 맨 위 띠, 통계)
- 현재 접속자(관리자 대시보드에 회원 수·MCP 사용 중 수, 사이트 요약), 방문자 통계(일별·월별 방문자와 최대 동시접속), 검색어 통계, User-Agent 통계, 첨부 다운로드 기록, 오류 기록
- 회원별 하루 업로드 한도(기본 100개·200MB)와 하루 다운로드 한도(기본 없음), 관리자 업로드 사용량 화면
- 포인트 정책 페이지(`/policies/points`, 포인트 설정에서 자동으로 만듦)
- 시스템 상태 화면: 관리자 알림(예약 작업 실패·정한 날 안 돎·요청 한도를 넘은 IP, 모든 관리자 화면 위 빨간 줄, 확인 처리), 메모리 대기열, 예약 작업, DB 연결·썸네일 작업의 바쁜 정도(서버마다). 달력 예약 작업은 성공·실패를 실행 기록 표에 남김(관리자 "정기 작업 결과" 화면: 전체·실패·안 돈 작업)
- 긴급 알림(최고 관리자): 텔레그램 받는 사람마다 받을 알림을 골라 바로 알림. 종류는 정기 작업 실패, 서버 오류(500, 같은 오류는 10분에 한 번, 머리글 빨간 줄에도 표시), 스로틀링 급증(예: 1분 5회·10분 20회 넘음, 같은 조건은 30분에 한 번). 봇 토큰은 `.env`의 `JAVABOARD_TELEGRAM_BOT_TOKEN`
- 스로틀링 기록(보안 로그와 따로): 웹·앱·MCP 요청 한도, 없는 주소(404) 요청 한도, 보안 실패 기록 한도를 넘은 IP를 넘을 때마다 한 줄(관리자 "스로틀링 기록", 월 파티션·보관 기간 설정), 넘으면 바로 관리자 알림(같은 IP는 10분 동안 횟수만 모음, 설정). 보안 실패가 IP마다 1분 30건을 넘으면 그 IP는 쿨링 타임(기본 10분, 관리자 설정) 동안 관리자 화면 밖 전체 429
- 부하를 줄이는 설정: 첫 화면 최신글 캐시(기본 10분), 비로그인 목록·글 화면 캐시(기본 5초), 게시판 글 수 다시 세는 간격(기본 60분), 사이트 검색 건수 상한("1000+"), 썸네일 동시 작업 수. 많이 도는 쿼리는 보여 주는 칸만 읽고, 깊은 쪽 목록은 인덱스만 읽어 글 번호를 먼저 찾고, 요청당 쿼리 수를 줄였습니다. 부하 테스트 스크립트는 [scripts/loadtest](scripts/loadtest/README.md)
- 메일 설정 화면(SMTP, 테스트 메일, 인증 메일 문구, 본인 확인·아이디 찾기·비밀번호 재설정 메일 제목·본문, 하루 발송 한도)
- DB 파티션 화면(PostgreSQL: 게시판별·월별 파티션 확인, 지난 달 로그·AI 연결 호출 통계 삭제)
- AI 연결(MCP, 읽기만): Claude·ChatGPT 같은 AI 앱이 글을 읽음. 비회원 주소 `/mcp/guest`, 회원 주소 `/mcp/member`(OAuth 허용), 관리자가 켜고(기본 꺼짐) 게시판별 허용·호출 한도·월별 통계(회원·IP·게시판)·연결 끊기, 회원은 연결 관리와 "내 글 AI 제외"
- 내 사이트 화면: `custom/` 폴더(또는 내 사이트 저장소로 합쳐 빌드한 jar 안의 `custom/`)에 같은 경로로 넣은 템플릿·`/site-ui` 파일이 기본 파일 대신 쓰임, 사이트 설정 값은 `custom/application.yml`([DEVELOPMENT.md](DEVELOPMENT.md))

### 보안

- 회원과 관리자는 로그인 화면이 따로입니다(`/login`, `/admin/login`). 각 화면은 다른 쪽 계정을 비밀번호가 틀린 것과 똑같이 거부합니다
- 관리자 2단계 인증(OTP 앱 또는 GitHub 계정, 모든 관리자에게 강제 가능, 아래 "관리자 OTP 설정")
- 비밀번호 보기: 비밀번호 칸의 눈 아이콘으로 입력한 비밀번호를 확인(웹·앱, [사이트 설정](http://localhost:8080/admin/settings) `login.password_reveal`로 끌 수 있음, 기본 켬)
- 로그인 실패 차단: [사이트 설정](http://localhost:8080/admin/settings)의 `login.*`로 "실패를 세는 시간"(기본 15분) 안에 한 IP·한 아이디 5회, 한 IP·여러 아이디 20회, 여러 IP·한 아이디 30회 실패하면 "차단 시간"(기본 15분) 동안 막습니다. 24시간 안에 다시 차단되면 차단 시간이 두 배씩 늘고(최대 24시간), 차단 중에는 맞는 비밀번호도 거부합니다
- [IP 차단](http://localhost:8080/admin/ip-blocks)(IPv4 주소·대역, 종료일), 이메일 도메인 차단(가입), [봇 차단](http://localhost:8080/admin/bot-block)(User-Agent 규칙, "추천 목록 넣기" 버튼, `/robots.txt` 편집), Cloudflare Turnstile(첫 방문·가입·로그인·찾기·관리자 로그인·쓰기 중 선택), 외부 사이트 이미지 차단(핫링크, 사이트 설정 `image.hotlink_block` 기본 켬)
- 감사 로그 4종(관리자 작업, 회원 자기 작업, 게시판 글·댓글, 보안 이벤트). 사이트 저장소도 자기 작업 종류를 더해 같은 감사 로그에 남깁니다(DEVELOPMENT.md). 비밀번호·토큰·요청 본문·설정 값 같은 민감 정보는 남기지 않습니다
- 모든 화면에 엄격한 Content-Security-Policy(인라인 스크립트·스타일·외부 CDN 금지), 정적 파일은 내용 해시 주소
- SNS 키·SMTP 비밀번호·OTP 암호화 키는 DB가 아니라 환경변수에만 둡니다
- 서버는 IPv4로만 동작합니다(감사 로그의 IP를 IPv4로 남기기 위해)

## SNS 로그인 설정

- 네이버·카카오·구글·애플 로그인은 **키를 넣고 관리자가 사용으로 둔 SNS만** 켜집니다.
  로그인·회원가입 화면에 그 SNS 버튼만 나옵니다(사이드바 로그인 카드에는 없음).
- 키는 관리자 화면이나 DB가 아니라 **`.env`에만** 넣습니다.
  DB 백업이나 관리자 계정이 유출돼도 키가 새지 않게 하기 위해서입니다.
- 키 값은 README, 문서, 코드, 커밋, 채팅 어디에도 적지 마세요.
  `.env`는 git 추적에서 제외되어 있습니다.

### 1. `.env`에 추가

프로젝트 루트의 `.env`에 쓰는 SNS의 줄만 추가합니다.

```sh
# 네이버
JAVABOARD_OAUTH_NAVER_CLIENT_ID=네이버_Client_ID
JAVABOARD_OAUTH_NAVER_CLIENT_SECRET=네이버_Client_Secret

# 카카오 (Client ID 자리에 "REST API 키")
JAVABOARD_OAUTH_KAKAO_CLIENT_ID=카카오_REST_API_키
JAVABOARD_OAUTH_KAKAO_CLIENT_SECRET=카카오_Client_Secret

# 구글
JAVABOARD_OAUTH_GOOGLE_CLIENT_ID=구글_Client_ID
JAVABOARD_OAUTH_GOOGLE_CLIENT_SECRET=구글_Client_Secret

# 애플 (Secret 대신 키 파일 경로)
JAVABOARD_OAUTH_APPLE_CLIENT_ID=애플_Services_ID
JAVABOARD_OAUTH_APPLE_TEAM_ID=애플_Team_ID
JAVABOARD_OAUTH_APPLE_KEY_ID=애플_Key_ID
JAVABOARD_OAUTH_APPLE_PRIVATE_KEY_PATH=/home/<사용자>/secrets/AuthKey_XXXXXXXXXX.p8
```

- 작성 규칙(따옴표·`export` 없이, 특수문자 주의)은 [INSTALL.md](INSTALL.md) "4.1 값 작성 규칙"을 따릅니다.
- 애플 `.p8` 파일은 저장소 밖에 두고 권한을 좁힙니다(`chmod 600 <파일>`). 운영 서버는 실행 계정(`javaboard`)이 읽을 수 있어야 합니다.

### 2. 각 SNS 개발자 콘솔에 콜백 주소 등록

콜백 주소 형식은 `<사이트 주소>/login/oauth2/code/<SNS>`입니다.

| SNS | 콜백 주소 (개발 서버 기준) | 참고 |
|---|---|---|
| 네이버 | `http://localhost:8080/login/oauth2/code/naver` | 이메일·별명 제공 항목 선택 |
| 카카오 | `http://localhost:8080/login/oauth2/code/kakao` | 이메일을 받으려면 비즈 앱의 `account_email` 동의 항목이 필요. 없으면 가입할 때 회원이 직접 입력 |
| 구글 | `http://localhost:8080/login/oauth2/code/google` | OAuth 동의 화면에 email·profile 범위 |
| 애플 | `https://<도메인>/login/oauth2/code/apple` | https만 허용해 localhost로는 확인 불가. 실제 도메인이나 https 터널 필요 |

운영 서버에서는 `<사이트 주소>`를 실제 도메인(https)으로 등록합니다(예: `https://example.com/login/oauth2/code/naver`). 개발용과 운영용 주소를 둘 다 등록해 두어도 됩니다. 실제 키 발급과 콘솔 검수는 운영 전환 전에 미리 합니다([INSTALL.md](INSTALL.md) "9. 운영 전환(Live) 절차").

### 3. 적용

1. `.env`는 기동할 때만 읽으므로, 저장한 뒤 서버를 재시작합니다(개발 `./gradlew bootRun`, 운영 `sudo systemctl restart javaboard`).
2. [로그인 화면](http://localhost:8080/login)에 키를 넣은 SNS 버튼이 나오면 적용된 것입니다.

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

### 4. 관리자 화면에서 사용할 SNS 선택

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

## 관리자 OTP 설정

관리자 로그인에 2단계 인증(TOTP, 휴대폰 인증 앱의 30초마다 바뀌는 6자리 코드)을 더합니다. **설치할 때는 꺼져 있습니다.** 키 만들기부터 휴대폰 분실, 키 교체, 비상 끄기까지 전체 절차는 [INSTALL.md](INSTALL.md) "부록 A. 관리자 OTP"에 있고, 여기에는 순서만 적습니다.

1. `openssl rand -base64 32`로 만든 값을 `.env`의 `JAVABOARD_OTP_ENCRYPTION_KEY`에 넣고 재시작합니다(키 값은 문서·커밋·채팅에 적지 않음).
2. 관리자 화면 위쪽 **OTP**(`/admin/otp`)에서 QR을 인증 앱으로 찍어 등록합니다.
3. 필요하면 [사이트 설정](http://localhost:8080/admin/settings)의 `security.admin_otp_required`를 `true`로 해 모든 관리자에게 강제합니다. 슈퍼 관리자는 [관리자 관리](http://localhost:8080/admin/users)에서 관리자마다 **OTP 없이 로그인**을 고를 수 있습니다(맡긴 메뉴가 적은 관리자용, 슈퍼 관리자는 안 됨).

- OTP 비밀값은 **암호화해서 DB에**, 암호화 키는 **`.env`에만** 둡니다. DB 백업만, 또는 `.env`만 새서는 코드를 만들 수 없습니다.
- OTP 앱 대신 **GitHub 계정**으로 확인할 수도 있습니다(관리자마다 둘 중 하나). `.env`에 GitHub OAuth 앱의 `JAVABOARD_ADMIN_GITHUB_CLIENT_ID`·`JAVABOARD_ADMIN_GITHUB_CLIENT_SECRET`을 넣으면 2단계 인증 화면에 보이고, GitHub 계정 자체의 2단계 인증이 켜져 있어야 연결됩니다(INSTALL.md 부록 A "GitHub 계정으로 확인").
- 휴대폰이나 GitHub 계정을 잃으면 슈퍼 관리자가 **2단계 인증 초기화**합니다(복구 코드는 없음). 비상시 `.env`에 `JAVABOARD_OTP_DISABLED=true`를 넣고 재시작하면 OTP 확인을 건너뜁니다.

## 관리자 화면

[관리자 로그인](http://localhost:8080/admin/login) 뒤 [대시보드](http://localhost:8080/admin/dashboard)에서 맨 위에 사이트 요약(회원 수·24시간 새 회원, 24시간 글·댓글 수, 7일 활동 회원; 5분마다 셈), 현재 접속 회원 수(전체 접속자 함께)와 지금 MCP 사용 중인 회원·비회원 IP 수, 그 아래 설정 수, 최근 관리자 작업, 최근 24시간 로그인 성공·실패 건수를 봅니다(카드를 누르면 보안 로그가 그 결과로 걸러져 열림).

- 메뉴 권한: 슈퍼 관리자는 항상 모든 메뉴를 씁니다. 일반 관리자는 슈퍼 관리자가 [관리자 관리](http://localhost:8080/admin/users)의 **메뉴 권한**에서 준 메뉴만 사이드바에 보이며, 메뉴마다 없음·보기(조회만)·관리(변경까지)입니다. 새 관리자는 권한 없이 시작하고, 대시보드는 모두에게 열립니다
- 관리자 종류: 최고 관리자(관리자 전용), 관리자 관리에서 **등록**한 관리자, 회원 중에서 **지정**한 관리자(**회원을 관리자로 지정**, 해제하면 다시 회원). 최고 관리자 말고는 회원이기도 해서 사이트는 회원 로그인, 관리자 화면은 관리자 로그인으로 따로 들어옵니다. 최고 관리자는 관리자 관리에서 다른 관리자의 역할(관리자↔최고 관리자)과 활성·비활성을 바꿉니다(바뀌면 그 관리자의 로그인이 끊김)
- 관리자 메뉴의 그룹과 순서는 슈퍼 관리자가 **메뉴 관리**에서 정합니다
- 투표 모아 보기: 글에 붙은 투표와 항목별 결과(최고 관리자는 모든 게시판, 다른 관리자는 관리하는 게시판만)
- 회원 대상 권한(게시판 그룹·게시판)은 각 화면의 **권한** 대화상자에서, 전체는 **권한 관리**(조회)에서 봅니다
- 감사 로그는 목적별로 네 화면(각각 메뉴 권한 따로)에서 최신순으로 봅니다: [관리자 감사 로그](http://localhost:8080/admin/audit-logs)(관리자 작업), [회원 감사 로그](http://localhost:8080/admin/member-audit-logs)(가입·정보 수정·탈퇴·SNS 연결), [게시판 감사 로그](http://localhost:8080/admin/board-audit-logs)(글·댓글 작성·수정·삭제), [보안 로그](http://localhost:8080/admin/security-logs)(로그인 성공, 인증·인가 실패). 작업 구분 선택이나 작업 배지 클릭으로 한 작업만 거르고, 줄마다 **더보기**를 누르면 User-Agent와 상세(실패 사유 등)를 봅니다. 보관 기간은 사이트 설정 "로그 보관"(기본 관리자 감사 로그 3년, 보안 로그 1년, 회원·게시판 감사 로그·검색 기록·다운로드 기록·MCP 호출 통계·오류 기록·출석 기록 1년, 포인트 내역 2년(남은 포인트는 그때 소멸), 날짜별 검색어 집계 2년)이고, 매월 15일에 기간이 지난 월 파티션을 통째로 지웁니다(검색어 집계는 매일 지난 날을 지움)
- 회원 메뉴: 회원 관리(닉네임·아이디·이메일 검색, 상태·레벨 거르기, 회원마다 사이트 전체 글·댓글 모아 보기(신고 관리의 글쓴이 이름에서도)와 포인트 내역 바로 가기, 정보 수정 창에서 이메일 인증 상태 바꾸기·연동 SNS 보기와 해제·로그인 기록(보안 로그) 바로 가기), 회원 그룹(순서 바꾸기), 회원 레벨, 탈퇴 회원(완전 삭제, 탈퇴 30일 뒤 자동; 글·댓글의 닉네임은 남고 감사 로그는 가명으로; 가입 이메일 인증을 30일 안에 안 한 가입은 자동 취소), 포인트, 출석체크, 마케팅·공지 발송(알림·쪽지 예약 발송, 공지 유효기간, 보내는 중 중지, 보낸 알림·쪽지 회수, 통계, 실패 모아 보기), 차단 내역(많이 차단당한 회원과 사유)
- 사이트 아이콘(파비콘): **사이트 설정** "사이트 기본"의 `site.icon` 줄 "수정"에서 그림을 올리면 192×192 PNG로 바뀌어 모든 화면 탭·홈 화면 아이콘과 링크 미리보기에 쓰입니다
- 관리자 화면은 로그인 세션을 쓰고, 저장 요청에 CSRF 토큰을 자동으로 붙입니다

## API

관리자용 API는 따로 공개하지 않습니다. 관리자 화면이 안에서 쓰는 요청(`/api/admin/**`)은 관리자 로그인 화면(+OTP)으로 들어온 세션과 CSRF 토큰으로만 받고, 요청마다 아이디·비밀번호를 보내는 방식(HTTP Basic)이나 API 문서(Swagger)는 없습니다. 관리자 메뉴 권한도 화면과 똑같이 확인합니다.

- 성공한 관리자 변경은 같은 트랜잭션에서 관리자 감사 로그에 남습니다(설정 값 자체는 남기지 않음). 인증·인가 실패(로그인 실패, 권한 부족, CSRF 거부)는 별도 트랜잭션으로 보안 로그에 남고, 계정명·자격 증명·요청 본문·쿼리 문자열은 남기지 않습니다

### 회원 앱 API (`/api/v1`)

회원용 모바일 앱(javaboard-flutter)이 쓰는 API입니다. 웹과 같은 권한·비밀글·금지어·작성 제한 규칙을 씁니다. 자세한 동작은 `docs/FEATURES.md` "회원 앱 API"에 있습니다.

- 로그인: `POST /api/v1/auth/login`(아이디·비밀번호) → 접근 토큰과 로그인 유지 토큰. 요청마다 `Authorization: Bearer <접근 토큰>`을 보내고, 접근 토큰이 끝나면 `POST /api/v1/auth/refresh`로 두 토큰을 새로 받습니다. 쿠키·세션·CSRF 토큰을 쓰지 않고, HTTP Basic도 받지 않습니다
- 로그인 유지 기간과 접근 토큰 시간, 최소·최신 앱 버전, 점검 안내는 관리자 사이트 설정의 "앱" 그룹(`app.*`)에서 정합니다
- 앱 시작 정보: `GET /api/v1/app`(점검 중에도 응답). 앱은 `X-App-Version` 헤더로 버전을 보내고, 최소 버전보다 낮으면 다른 요청은 `426`, 점검 중이면 `503`입니다
- 게시판: `GET /api/v1/boards`, `GET /api/v1/boards/{code}/articles`, `GET·POST·PUT·DELETE /api/v1/boards/{code}/articles[/{id}]`, 댓글 `/api/v1/boards/{code}/articles/{id}/comments[/{commentId}]`
- 회원가입: `POST /api/v1/auth/register`(웹 가입과 같은 칸·약관 동의 + 만 14세 이상 확인, 가입하면 바로 로그인). 아이디·비밀번호 찾기 `POST /api/v1/auth/find-username`·`find-password`(메일 설정 시, 웹과 같은 메일), 탈퇴 `DELETE /api/v1/me`
- SNS 로그인·가입: 앱이 브라우저로 `/app/social/{sns}?challenge=...`를 열면 웹과 같은 단계(약관 동의·이메일 입력, 같은 이메일 계정 연동)를 거친 뒤 브라우저가 앱 주소(`app.sign_in_callback`, 기본 `javaboard://auth`)로 1회용 코드를 넘기고, 앱은 `POST /api/v1/auth/social/exchange`로 코드를 토큰으로 바꿉니다(PKCE)
- 첨부: 글쓰기·답글·수정을 multipart(`article` JSON + `files`)로 보내면 웹과 같은 첨부 규칙으로 저장합니다. 사진의 위치 정보(GPS)는 웹·앱 모두 지우고 저장합니다
- 신고 `/api/v1/boards/{code}/articles/{id}/report`(댓글은 `.../comments/{commentId}/report`), 알림 `/api/v1/notifications`(열면 앱 화면으로 갈 곳을 줌)
- 추천 `POST .../articles/{id}/vote`, 스크랩 `PUT·DELETE .../articles/{id}/scrap`, 투표 `.../articles/{id}/poll`(보기·만들기·고치기·마감·삭제·투표하기), 나눔 신청·사다리 타기 `.../articles/{id}/giveaway`(보기·만들기·신청·신청 취소·나눔 취소, 사다리는 `method` LADDER와 `ladderResults`), 편집기 이미지 `POST /api/v1/boards/{code}/images`와 글의 `contentDoc`
- 내 정보 `/api/v1/me/profile`(별명·이메일·비밀번호, 비밀번호를 바꾸면 이 기기만 새 토큰), 아이디 바꾸기·선택 동의·인증 메일, SNS 연동·해제(`/api/v1/me/social`), 포인트·내 글·내 댓글·스크랩(`/api/v1/me/points` 등)
- 회원 프로필: 내 프로필 글 `GET·PUT /api/v1/me/bio`, 다른 회원 프로필 `GET /api/v1/members/{공개 ID}/profile`(비공개면 빈 목록). 관리자가 프로필을 켜야 쓸 수 있고, 꺼져 있으면 404. 서명 `GET·PUT /api/v1/me/signature`, 글 보기의 `authorSignature`
- 닉네임 아이콘: `GET·POST(multipart file)·DELETE /api/v1/me/icon`(웹과 같은 규칙, 관리자가 켜야 쓸 수 있고 꺼져 있으면 404). 글·댓글의 `authorIcon`은 높이 2배 PNG
- 포인트 정책 `GET /api/v1/points/policy`(웹 포인트 정책 페이지와 같은 내용, 포인트를 쓰지 않으면 404)
- 다른 회원은 공개 ID(글·댓글의 `authorKey`)로만 가리킵니다: 작성글 보기 `GET /api/v1/boards/{code}/articles?author=<공개 ID>`, 쪽지 쓰기 `GET /api/v1/messages/compose?toKey=<공개 ID>`. 아이디·회원 번호는 응답에 나오지 않습니다
- 쪽지 `/api/v1/messages`(받은·보낸 쪽지함·보관함, 읽기, 보내기, 지우기, 보관·보관 해제, 안 읽은 수), 쪽지 차단 `/api/v1/messages/blocks`. 하루 한도·작성 제한·금지어·차단은 웹과 같습니다
- 푸시 알림: 앱이 기기 토큰을 `PUT /api/v1/me/push/token`으로 등록하면 새 알림을 Firebase Cloud Messaging으로 보냅니다(`JAVABOARD_FCM_CREDENTIALS_FILE`, INSTALL 4.2). 회원은 `PUT /api/v1/me/push`나 웹 알림 설정에서 끌 수 있습니다
- 요청 한도(쓰로틀링): 관리자 사이트 설정 "요청 한도" 그룹에서 모든 요청·쓰기 요청의 "기간 개수" 한도와 넘었을 때 막는 시간을 정합니다. 로그인한 회원은 계정마다, 아니면 IP마다 세고, 넘으면 `429`와 `Retry-After`(초)를 줍니다
- 관리자 계정은 앱 API로 로그인할 수 없습니다(비밀번호가 틀린 것과 같은 답)

### AI 연결 (MCP, `/mcp/guest`·`/mcp/member`)

AI 앱(Claude, ChatGPT 등)이 MCP(Model Context Protocol, 규격 2026-07-28과 2025-11-25)로 글을 **읽기만** 하는 주소입니다. 관리자 사이트 설정 "MCP" 그룹에서 켜야 열립니다(기본 꺼짐). 자세한 동작은 `docs/FEATURES.md` "AI 연결 (MCP connector)", 연결 방법은 [FAQ](FAQ.md#ai-앱claude-chatgpt에서-사이트-글을-읽게-할-수-있나요).

- 도구: 게시판 목록, 글 목록, 검색, 글 읽기(긴 본문은 나눠서, 댓글은 쪽으로), 회원은 내 알림·내 글. 웹에서 그 사람이 읽을 수 있는 글만, 관리자가 AI 허용한 게시판만 나오고 사진·파일은 주지 않습니다
- 회원 주소는 OAuth 2.1(PKCE): 앱 등록은 CIMD(앱 문서 주소)나 동적 등록, 회원이 사이트 화면에서 로그인하고 허용, 토큰은 앱 API와 따로(서로 못 씀). 관리자는 연결할 수 있는 AI 앱을 주소로 제한할 수 있습니다
- 호출 한도는 웹·앱과 따로(비회원 IP마다, 회원 계정마다), 넘으면 `429`. 호출 통계는 월별(PostgreSQL 월별 파티션)

## 테스트

테스트는 메모리 H2 DB에서 실행되어 PostgreSQL과 `.env`가 필요 없습니다. `.env`를 읽어 들인 셸에서는 테스트를 실행하지 마세요(`TestDatabaseGuard`가 H2가 아닌 DB를 막지만, 실제 DB가 지워질 수 있습니다).

변경한 부분에 관련된 테스트만 실행하는 것이 기본입니다.

- 바뀐 클래스의 테스트
- 바뀐 화면(템플릿)을 그리는 웹 테스트
- 변경에 걸리는 규칙 검사 테스트(예: CSP 검사 `TemplateContentSecurityPolicyTest`, 새 설정이면 `SiteSettingAdminControllerTest`, 새 감사 작업이면 `V11SplitAuditLogsTest`)

```sh
./gradlew test --tests '*PolicyConsentWebTest' --tests '*MemberSelfServiceWebTest'
```

전체 테스트는 보안 설정·마이그레이션·공통 기반 코드처럼 영향이 넓은 변경에만 실행합니다.

```sh
./gradlew test
```

브라우저 테스트(바뀐 화면만, 처음 한 번 `./gradlew playwrightInstall`)와 실제 PostgreSQL 마이그레이션 테스트(마이그레이션을 바꿨을 때)는 따로 켜야 실행됩니다.

```sh
JAVABOARD_BROWSER_TESTS=true ./gradlew test --tests '*MemberScreensBrowserTest'
```

```sh
JAVABOARD_PG_TEST_URL=... JAVABOARD_PG_TEST_USERNAME=... JAVABOARD_PG_TEST_PASSWORD=... ./gradlew test --tests com.javaboard.db.PostgresFlywayMigrationTest
```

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
- **검사를 통과해야 머지**: Settings → Rules → Rulesets에서 `main` 규칙을 만들고 "Require status checks to pass"에 검사를 더하면, 그 검사가 실패한 PR은 머지 버튼이 막힙니다. 다만 지금 있는 검사(PostgreSQL 마이그레이션 `migrations`)는 스키마를 바꾼 PR에서만 돌아서, 필수로 두면 돌지 않은 다른 PR이 "기다리는 중"으로 머지되지 않습니다. 모든 PR에서 도는 검사가 생기기 전까지는 필수로 두지 않습니다.

## 문서 안내

| 문서 | 누구를 위한 것 | 내용 |
|---|---|---|
| README.md (이 문서) | 처음 보는 사람 | 소개, 기술 스택, 주요 기능, SNS·OTP 설정, 관리자 화면, API |
| [INSTALL.md](INSTALL.md) | 설치·운영하는 사람 | 설치, 환경변수 전체, 운영 배포, 운영 전환(Live), 백업(30일)·복원(탈퇴·파기 기록 재반영), 업데이트와 되돌리기, 문제 해결 |
| [FAQ.md](FAQ.md) | 설치·운영하는 사람 | 자주 묻는 질문: 설치 준비물, WSL에서 개발용 실행·8080 포트 충돌, 개인정보 묶음(약관·방침 견본과 게시글 AI 활용, 탈퇴 회원 정보·로그·쪽지 보관 기간, 사진 위치·카메라 정보, 쪽지 암호화, 구글 애널리틱스가 들어가는 화면), 쪽지 창의 주소 줄, 이미지 핫링크 차단, 광고 차단기와 배너, 비밀값 두는 곳, 업로드 파일 위치와 파일이 많을 때, 보안(로그인 공격·XSS·웹편집기·SQL 인젝션·악성 파일·스팸), 성능(bootRun 빨리 켜기: WSL 폴더·Gradle 설정·실서버 AOT 캐시, 동시 접속·부하 테스트, JVM 설정, 사이트를 빠르게 하는 nginx 설정(HTTP/2·압축·캐시), 안 읽은 알림 수, 두 글자 검색(pg_bigm)), 쓰지 않는 의존성 점검, AI 도구로 고치기(클라우드 작업을 내 PC로 받기, 클라우드·PC 차이와 토큰), 백업 |
| [DEVELOPMENT.md](DEVELOPMENT.md) | 받아서 내 사이트로 고치는 사람 | `custom/` 화면 폴더, 내 사이트 저장소와 합친 빌드, 화면 규칙(CSP), 업데이트 때 바뀐 원본 확인, Java 확장, AI 코딩 도구로 고칠 때 주의할 점 |
| [docs/policies](docs/policies/README.md) | 사이트를 운영하는 관리자 | 커뮤니티 사이트용 이용약관·개인정보처리방침·개인정보 수집·이용 동의 등 견본(게시글 AI 활용 조항 포함, 관리자 화면 "약관·방침"에 붙여 넣고 고쳐 씀, 법률 자문 아님) |
| [관리자 매뉴얼](https://2cpukr.github.io/javaboard/) (`manual/`) | 사이트를 운영하는 관리자 | 관리자 화면 메뉴별 사용법과 화면 사진 (GitHub Pages) |
| [docs/FEATURES.md](docs/FEATURES.md) | 기능을 고치는 개발자 | 기능별 정책과 구현(테이블·주소·클래스) |
| [docs/COMMON_CODE.md](docs/COMMON_CODE.md) | 개발자 | 새 코드를 쓰기 전에 먼저 찾아볼 공통 코드 |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md), [docs/DB_DESIGN.md](docs/DB_DESIGN.md) | 개발자 | 패키지 구조와 모듈 연결, 테이블·마이그레이션 이력과 DB 이관 기준 |
| [AGENTS.md](AGENTS.md), [CLAUDE.md](CLAUDE.md) | 개발자·AI 코딩 도구 | 늘 지킬 작업 규칙(코어와 사이트 저장소의 구분 포함, 원본은 AGENTS.md, CLAUDE.md는 그것을 불러오고 Claude Code 전용 몇 줄만) |
| [CONTRIBUTING.md](CONTRIBUTING.md) | PR을 보내는 사람 | 어느 저장소(javaboard / 사이트 저장소)로 보낼지, PR 규칙, 설명에 적을 것(PR 템플릿 `.github/pull_request_template.md`) |
| [docs/DOCS_GUIDE.md](docs/DOCS_GUIDE.md) | 개발자·AI 코딩 도구 | 어떤 변경에 어떤 문서를 고치는지, 작업 기록 쓰는 법, 설계 검토(리뷰 PR) 처리 순서 |
| [docs/review](docs/review/README.md) | 설계를 검토하는 사람 | 검토 의견과 메인테이너 결정, 구현·검증 결과. [의존성 검토](docs/review/2026-12-20-dependency-modernization.md), [의존성 개선 후 호환성 검토](docs/review/2026-12-20-dependency-followup.md), [개인정보 보호 검토](docs/review/2026-12-20-privacy-data-minimization.md), [홈페이지와 게시판 성능 검토](docs/review/2026-12-20-home-board-performance.md), [데이터 보호와 배포 안정성 검토](docs/review/2026-12-19-deployment-test-safety.md) |
| [docs/prompts/README.md](docs/prompts/README.md) | 개발 이력을 보는 사람 | 지금 상태와 다음 할 일, 작업별 기록 `YYYY-MM-DD-<작업>.txt`, 끝난 작업 목록 `HISTORY.md` |

문서 고치는 규칙: 바뀐 것에 맞는 문서를 같은 작업에서 고칩니다(어느 문서인지는 [docs/DOCS_GUIDE.md](docs/DOCS_GUIDE.md)의 표).

## 기여

버그 신고와 개선 제안은 GitHub 이슈로, 코드는 Pull Request로 보내 주세요. PR 규칙(javaboard와 사이트 저장소 중 어디로 보내는지, 확인할 것, 설명에 적을 것)은 [CONTRIBUTING.md](CONTRIBUTING.md)에 있습니다. 요약:

- 모든 사이트에 쓸모 있는 수정·기능·확장 지점은 javaboard로, 한 사이트만의 화면·설정·기능은 그 사이트 저장소(예: [2cpu-custom](https://github.com/2cpukr/2cpu-custom))로 보냅니다. 코어를 내 사이트에 맞게 고친 것은 보내지 않습니다.

- 작업 규칙은 [AGENTS.md](AGENTS.md)(규칙 원본, 사람과 AI 도구 공통)를 따릅니다(운영에 필요한 최소한의 정보만 수집하고 개인정보·사생활을 존중, 복사·붙여넣기 대신 공통 코드, 스키마는 새 마이그레이션으로만, 서버 시간대 사용 금지 등).
- 바꾼 부분의 테스트를 함께 넣고, 관련 테스트가 통과하는지 확인합니다(위 "테스트").
- 기본 템플릿을 바꾸면 `custom/`에 복사해 쓰는 사람에게 영향이 있으므로 PR 설명에 바뀐 템플릿과 이유를 적습니다([DEVELOPMENT.md](DEVELOPMENT.md) "5").
- 내 사이트 전용 화면(`custom/`), `.env`, 비밀번호·키·토큰은 PR에 넣지 않습니다.
- 보내 주신 기여는 이 프로젝트와 같은 Apache License 2.0으로 배포됩니다(라이선스 5조).

## 보안 문제 신고

보안 취약점은 **공개 이슈에 올리지 마세요.** 저장소 관리자에게 비공개로 알려 주세요(GitHub 저장소의 Security 탭에서 비공개 신고를 쓸 수 있으면 그것으로). 재현 방법과 영향 범위를 적어 주시면 확인 후 수정하고 알려 드립니다.

## 라이선스

javaboard는 [Apache License 2.0](LICENSE)으로 배포됩니다. javaboard가 쓰는 Spring Framework·Spring Boot와 같은 라이선스입니다.

- 상업적 사용, 수정, 재배포가 자유롭습니다. 재배포할 때는 라이선스 사본을 함께 두고, 고친 파일에는 고쳤다는 표시를 남깁니다.
- 기여자의 특허 사용 허락이 포함되어 있습니다. 상표(javaboard 이름) 사용 허락은 포함되지 않습니다.
- 소프트웨어는 "있는 그대로" 제공되며 보증하지 않습니다.
- 함께 들어 있는 웹편집기 번들(`src/main/resources/static/site-ui/editor.js`)은 Tiptap·ProseMirror(MIT 라이선스)를 포함합니다.
- 사이트 테마(`site.css`)는 [daisyUI](https://github.com/saadeghi/daisyui)(MIT, Copyright (c) 2020 Pouya Saadeghi)의 테마를 포함하고, [Flowbite](https://github.com/themesberg/flowbite)(MIT, Copyright (c) 2023 Bergside Inc.), [TailAdmin Free](https://github.com/TailAdmin/tailadmin-free-tailwind-dashboard-template)(MIT, Copyright (c) 2023 TailAdmin), [HyperUI](https://github.com/markmead/hyperui)(MIT, Copyright (c) Mark Mead), [Meraki UI](https://github.com/merakiuilabs/merakiui)(MIT, Copyright (c) 2021 Khatab Wedaa)의 색과 모양을 본뜬 예제 테마가 있습니다(`src/main/tailwind/daisyui-themes.css`·`themes.css`). 그 밖의 라이브러리는 각자의 라이선스를 따릅니다. 배포 jar에 들어가는 라이브러리와 라이선스 목록은 [docs/LICENSES.md](docs/LICENSES.md)에 있습니다(의존성을 바꾸면 `scripts/list-licenses.sh`로 다시 만듦).
