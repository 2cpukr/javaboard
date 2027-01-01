# 빠른 첫 반응 (Prefetch, Warm-up, Start-up cache, Prepared beans)

글을 누르기 전, 서버를 켠 직후, 업데이트 직후에 기다리는 시간을 줄이는 네 가지와, 화면을 그릴 때마다 드는 시간을 줄이는 한 가지입니다.

## 글 미리 받기
- 사이트 설정 `site.prefetch_posts`(그룹 "화면 구성", 기본 켬, `controller/site/PrefetchRules`). 켜져 있으면 모든 사이트 화면(`@SitePage`)이 `Speculation-Rules` 헤더로 규칙 파일을 알리고(`PrefetchAdvice`), 브라우저가 글 링크(`/boards/<코드>/<번호>`)를 미리 받습니다. 크롬·엣지만 하고 다른 브라우저는 헤더를 무시합니다. 인라인 스크립트를 막는 CSP 때문에 규칙은 화면 안이 아니라 파일에 둡니다.
- 규칙 파일은 두 가지(누구나, 하루 캐시): PC `/prefetch-rules/pointer.json`은 링크에 마우스를 0.2초 올리면(`moderate`), 휴대폰 `/prefetch-rules/touch.json`은 링크를 누르는 순간(`conservative`). 휴대폰의 `moderate`는 화면에 보이는 글을 모두 받아 데이터를 쓰므로 나눴습니다. 글쓰기 링크는 빠지고, 다른 링크를 빼려면 `data-no-prefetch`를 붙입니다.
- 미리 받는 요청(`Sec-Purpose: prefetch`, `PrefetchRequest`)은 아무것도 바꾸지 않습니다.
  - 조회수를 세지 않습니다. 대신 화면의 `board.js`에 `data-seen` 주소가 붙고, 화면이 실제로 보이면 스크립트가 `POST /boards/{code}/{id}/seen`(204, `sendBeacon`, CSRF 토큰 없음)으로 알려 그때 평소 규칙(하루 한 번, 로봇·글쓴이 제외)대로 셉니다. 이 주소도 글을 볼 권한을 확인하고, 쓰기 스로틀링에는 세지 않습니다.
  - 글에서 본 알림을 읽음으로 바꾸는 것([알림](04-notifications.md))과 이 브라우저의 읽은 기록([읽은 글](05-recent-and-read-posts.md))도 화면이 실제로 보일 때입니다. 화면이 보일 때 실행할 것은 `window.javaboardWhenShown(함수)`(`site-ui/common.js`)에 넣습니다.
  - 읽을 때 포인트가 오가는 게시판은 미리 주지 않습니다(503, 본문 없음; 브라우저가 버리고 누를 때 다시 요청). 글을 열 때 무언가 바꾸는 모듈(`ArticleOpeningEvent`를 받아)은 `service/board/OpeningCharge` 빈으로 어느 게시판인지 알립니다(`PostReader.fetchableAhead`).
  - 볼 수 없는 글(403·404)도 503으로 답해, 링크에 마우스를 올린 것만으로 없는 주소 한도에 걸리지 않습니다. 누르면 이유를 보이는 화면이 나옵니다.
- 미리 받은 요청도 사이트 스로틀링(`web.rate_limits`)에는 셉니다.
- 효과(왕복 80ms를 흉내 낸 크롬, 글 15만 개): 누른 뒤 글이 보일 때까지 약 170ms에서 약 60ms로.

## 켜진 직후 예열
- `config/WarmUp`: 서버가 켜지면 뒤에서 스스로 첫 화면, 로그인, 첫 화면에 링크된 게시판 3개와 그 글을 6개씩 한 번 엽니다(약 3초, 그동안에도 방문자 요청은 받음). 화면을 처음 열 때 드는 준비를 방문자 대신 합니다.
- User-Agent `javaboard-warm-up-bot`은 로봇이라 방문자·조회수·배너에 세지 않습니다. User-Agent 통계에는 켤 때마다 20여 번 보입니다.
- 실패하면 로그 한 줄만 남기고 그만둡니다. 끄기: `javaboard.warm-up.enabled=false`. 포트를 정하지 않은 실행(테스트, `--create-admin`)에서는 하지 않습니다.
- 효과: 켠 직후 첫 화면 0.78초에서 0.07초로, 첫 목록 0.25초에서 0.05초로.

## 화면 속 식 기억하기
- `config/PageExpressionCache`: 템플릿의 `${...}`·`~{...}` 식을 해석한 것을 5,000개까지 기억합니다. Thymeleaf의 처음 값 500개는 화면 몇 개만 열어도 넘쳐, 같은 식을 요청마다 다시 해석했습니다. 메모리가 모자라면 스스로 비웁니다(soft reference).
- 효과: 화면마다 1~2ms(게시판 40개, 글 14만 개, 여러 화면을 섞어 연 중앙값: 비회원 8.5ms에서 7.4ms로, 회원 13.5ms에서 11.8ms로).

## 기동 캐시 미리 만들기
- `deploy/javaboard-start.sh --prepare <새 jar>`: 사이트가 켜져 있는 동안 새 jar의 Java AOT 캐시를 `app.next/`에 만들고, 새 jar의 첫 기동이 그것을 씁니다(INSTALL 10.1). 빈 메모리 DB로 포트를 열기 직전까지만 켜 보므로 운영 DB·파일은 건드리지 않습니다.
- 효과: 업데이트 뒤 첫 기동 26초에서 11초로, 아래 "빌드할 때 빈 정해 두기"까지 하면 8초로(만드는 데 약 40초). 실패하면 `app.next/`를 남기지 않고, 업데이트는 예전처럼 됩니다.

- 운영 업데이트 스크립트(소스 폴더, 2cpu-custom은 짧은 같은 이름 스크립트가 `JAVABOARD_SITE_DIR`로 부름): `update-build.sh`는 빌드와 `--prepare`까지 하고 통과한 jar를 `build/update-ready`(cksum)에 적으며, `update-switch.sh`는 그 jar만 받아 점검 화면·멈춤·백업·교체·기동 확인(`/healthz`)을 합니다. 앱 계정으로만 돌고(root 거부) root가 필요한 명령은 `/etc/sudoers.d/javaboard`에 적힌 것만 씁니다. 백업이 실패하면 바꾸지 않고 처음 상태로 돌려 둡니다(실행 중이던 서비스는 응답하지 않았더라도 다시 켜고, 이미 켜져 있던 점검 화면은 끄지 않음). 새 버전이 안 켜지면 되돌리지 않고 이전 jar와 그 jar에 맞는 백업의 시각을 알립니다(INSTALL 10.1, 10.3).
- `javaboard.jar.prev`에는 정상으로 켜진 적이 있는 버전만 남깁니다. 켜진 것을 확인한 jar의 체크섬을 `javaboard.jar.ok`에 적고(`note_run`), 지금 응답하거나 그 표시와 같은 jar만 남길 버전으로 봅니다(`has_run`, 두 방식이 함께 씀). 프로세스가 살아 있는지로는 정하지 않습니다(켜지다 멈춘 버전도 살아 있음). 결정 근거는 [설계 검토](../review/2026-12-30-update-recovery.md).
- 빌드 전 코드 확인 `deploy/check-source.sh`(Gradle보다 먼저, 코어와 사이트 폴더마다): origin의 기본 브랜치에 있는 커밋인지, 폴더에서만 바뀐 파일이 없는지, main의 첫 부모 커밋이 모두 머지된 PR의 `merge_commit_sha`인지(리베이스 머지는 커밋마다 물음), `tests.yml` push 실행의 결과를 봅니다. 로그인 없이 GitHub API를 한 폴더에 두세 번 부르고 git·curl만 씁니다. 문제가 있거나 답을 못 받으면 멈추고 `--anyway`로 넘어갑니다. 테스트가 실패한 옛 코드이고 main에 실패하지 않은 새 코드가 있으면 `git pull`만 하면 되므로 종료 코드 2로 구분해 그 안내만 보여 줍니다. 빌드한 커밋은 그 폴더의 git ref `refs/javaboard/built`에 두어 다음 확인이 거기서 시작합니다(답을 못 받은 채 빌드하면 옮기지 않음).
- 자동 받기·빌드 `auto-build.sh`(cron용, 교체는 하지 않음, INSTALL 8.0): 두 폴더를 `git pull --ff-only`하고, 두 `HEAD`가 `build/auto-build.done`과 다르거나 `build/update-ready`가 없으면 `update-build.sh --auto`를 부릅니다. `--auto`는 GitHub 테스트가 아직 돌면 미루고(`check-source.sh --tested`, 종료 코드 3), 빌드 전에 멈추면 전에 만든 `update-ready`를 지우지 않습니다. 터미널이 아니면 지난번(`build/auto-build.said`)과 다른 내용만 출력합니다. 빌드·받기·교체는 `deploy/build-lock.sh`의 잠금(`build/update.lock`, `flock`)으로 한 번에 하나만 하고, 오래 도는 프로세스는 잠금을 물려받지 않게 `9>&-`로 켭니다.
- 이 계정이 쓸 수 있는 설치된 사이트(`JAVABOARD_HOME/javaboard.jar`)가 없으면 `update-switch.sh`가 `deploy/run-here.sh`를 읽어 소스 폴더에서 이 계정으로 켭니다(INSTALL 8.0, sudo·systemd 없음). 작업 폴더와 `.env`는 bootRun과 같고, 쓰는 jar·이전 jar·로그·DB 백업·프로세스 번호는 `run/`(권한 700, 스스로 git 제외)에 둡니다. 바꿀 때 멈춤, `pg_dump`, jar 교체, 켜기 순서이고 백업이 실패하면 이전 버전을 다시 켭니다. DB에 접속하지 못하면 멈추기 전에 끝냅니다(이전 버전도 DB 없이는 다시 켜지지 않고, 나중에 켜 줄 systemd가 없음). 이전 jar에 맞는 백업의 이름은 `run/javaboard.jar.prev.backup`에 적습니다. 처음 켤 때는 `psql`로 DB에 표가 있는지 보고 있으면 똑같이 백업합니다(확인하지 못하면 켜지 않음). `--backup`은 켜 둔 채 DB(30일)와 올린 파일 폴더(7일)를 `run/backup/`에 둡니다(cron용). 사이트 저장소는 jar 안의 화면을 쓰게 `JAVABOARD_CUSTOM_DIR`를 없는 폴더로 둡니다(`git pull`만으로 켜진 사이트의 화면이 바뀌지 않게).

## 빌드할 때 빈 정해 두기 (Spring AOT)
- `./gradlew bootJar`의 `processAot`(플러그인 `org.springframework.boot.aot`)가 어떤 빈을 어떻게 만들지 미리 정해 코드로 jar에 넣고, 켤 때는 찾지 않고 바로 만듭니다. DB는 필요 없습니다. jar에 그 코드가 있으면 `config/PreparedStart`가 `main`에서 켜고(`spring.aot.enabled`), 없으면(`bootRun`, 테스트, 플러그인을 넣지 않은 사이트 저장소) 예전처럼 켭니다. 끄기: java 옵션 `-Dspring.aot.enabled=false`. 빌드 중의 이 준비는 DB 없이 하므로 시작 안내(배너, Hibernate의 "Database info … undefined/unknown")를 찍지 않고 경고와 오류만 보입니다(`PreparedStart.buildSettings`, 사이트 저장소 빌드도 같음).
- **빈을 고르는 조건은 빌드할 때 정해집니다**(`@ConditionalOn...`, `@Profile`). 값(`@Value`, 설정 속성, `.env`, `prod` 프로필의 `application-prod.yml`)은 예전처럼 켤 때 읽습니다. 그래서 서버 설정에 따라 고르는 것은 `@Bean` 메서드나 코드에서 합니다(예: `service/presence/PresenceStoreConfig`). `@Lazy` 생성자 인자 대신 `ObjectProvider`를 씁니다. `PreparedStartTest`가 코드에서 막습니다.
- Spring Boot 자체의 조건 가운데 기본값이 아닌 것을 서버에서 켜려면(예: `SERVER_FORWARD_HEADERS_STRATEGY=framework`; `native`는 상관없음) `-Dspring.aot.enabled=false`로 켭니다.
- 테스트는 이 코드를 거치지 않으므로, CI는 만든 jar를 그대로 켜 봅니다(`scripts/check-jar.sh <jar>`: 기본 설정, 그리고 `prod`+Redis 설정으로 켜서 주요 화면을 엶).
- 효과: 기동 캐시와 함께 11초에서 8초로.
- Spring Data는 이 준비에서 리포지토리마다 엔티티를 찾으려고 앱의 모든 클래스를 다시 읽습니다. `config/SharedEntityScan`이 첫 리포지토리가 찾은 것을 나눠 쓰게 해 빌드를 줄입니다(합친 2cpu jar를 고친 뒤 다시 빌드할 때 약 60초에서 37초로). 빌드할 때만 쓰고 켜진 사이트에서는 쓰지 않습니다. Spring Boot를 올릴 때 Spring Data의 그 클래스가 바뀌면 컴파일이나 `SharedEntityScanTest`가 실패합니다.

- 테스트: `StartScriptTest`, `UpdateScriptsTest`, `CheckSourceTest`, `PostPrefetchTest`, `PostPrefetchBrowserTest`, `WarmUpTest`, `PreparedStartTest`, `scripts/check-jar.sh`.
