# javaboard 개발 매뉴얼 (내 사이트로 고쳐 쓰기)

git으로 javaboard를 받아 **내 사이트에 맞게 화면을 바꾸거나 기능을 더하는 사람**을 위한 문서입니다.
설치·배포는 [INSTALL.md](INSTALL.md)를 먼저 보세요.

핵심은 하나입니다. **javaboard가 배포하는 파일은 고치지 말고, 바꾸고 싶은 화면만 `custom/` 폴더에 복사해서 고칩니다.**
이렇게 하면 `git pull`로 업데이트해도 내 화면이 덮어써지지 않고, 복사하지 않은 화면은 계속 새 버전의 개선을 받습니다.
보안 패치 같은 코어 업데이트를 쉽게 받으려면 javaboard(코어)는 원본 그대로 두고, 내 사이트의 화면·설정·Java 확장은 **내 사이트 저장소**에 모아 두 저장소를 합쳐 빌드하는 방법(4절)을 권장합니다.

## 1. 무엇을 어디서 고치나

| 하고 싶은 것 | 방법 | 업데이트(`git pull`) 때 |
|---|---|---|
| 색·글꼴·여백 등 디자인 조정 | `custom/static/site-ui/custom.css` | 충돌 없음 |
| 사이트 화면 동작 추가(작은 스크립트) | `custom/static/site-ui/custom.js` | 충돌 없음 |
| 사이트 화면(HTML) 모양 바꾸기 | 기본 템플릿을 `custom/templates/`에 같은 경로로 복사해서 고침 | 충돌 없음, 기본 화면이 바뀌었는지는 직접 비교(6절) |
| 로고·이미지·사이트 스크립트 바꾸기·추가 | `custom/static/site-ui/`에 같은 이름으로 넣음 | 충돌 없음 |
| 브라우저 탭 아이콘(파비콘, 쪽지 창 머리에도 보임) 바꾸기 | 관리자 > 사이트 설정 맨 위 "사이트 아이콘"에서 올리기(가장 쉬움). 파일로 바꾸려면 `custom/static/site-ui/icons/`에 `favicon.ico`·`favicon-32.png`·`favicon-192.png`·`apple-touch-icon.png`를 같은 이름으로(관리자가 올린 아이콘이 있으면 그것이 먼저) | 충돌 없음 |
| 사이트 이름·테마·메뉴·첫 화면 배치·바닥글·로고·배너·팝업·약관·게시판 | 관리자 화면(코드 수정 아님). 첫 화면에 놓을 게시판·최근 글·인기글·배너는 사이트 설정의 "첫 화면 배치" | 영향 없음 |
| 내 사이트 설정 값(`application.yml`의 값) | 사이트 저장소의 `custom/application.yml`(4절, 비밀값 제외) | 충돌 없음 |
| 새 게시판 스킨, 새 기능(쇼핑몰 등 내 사이트만의 기능) | 사이트 저장소의 Java 코드(4절·7절) — javaboard는 고치지 않음 | 충돌 없음, 확장 지점이 바뀌면 맞춰 고침 |
| 내 사이트만의 새 화면(주소) | 사이트 저장소의 `@SitePage` 컨트롤러와 `custom/templates/<사이트>/`(7.1) | 충돌 없음 |
| 내 기능의 설정 값을 관리자가 바꾸게 하기 | 사이트 저장소의 `SiteSettingDefinitions` 빈(7.3) | 충돌 없음 |
| 내 사이트만의 관리자 메뉴와 그 화면 추가 | 사이트 저장소의 `@AdminMenu` 컨트롤러와 `custom/templates/admin/<사이트>/`(7절) | 충돌 없음 |
| 관리자 화면 왼쪽 위 로고 | 사이트 저장소 jar의 `custom/templates/admin/site-brand.html`(7절) | 충돌 없음 |
| javaboard 자체(코어)의 동작이나 기본 관리자 화면 바꾸기 | javaboard를 fork해서 고침 — javaboard와 **결별**하는 것(7절) | 충돌할 수 있음 |

고치지 않는 것:

- `src/main/**` (Java, 기본 템플릿, 기본 정적 파일, 마이그레이션) — 배포 원본입니다. 고치면 업데이트 때마다 충돌합니다.
- 관리자 화면(`templates/admin/**`, `static/admin/**`) — `custom/`에 넣어도 **쓰이지 않습니다**(보안 화면이 섞이지 않게). 단, 사이트 저장소의 jar 안에서는 javaboard에 **없는 새 이름**의 관리자 화면(내 관리자 메뉴의 화면)을 더할 수 있습니다(7절).
- 관리자 화면과 함께 쓰는 조각 `fragments/form`, `fragments/editor`, `fragments/policy`와 관리자 화면이 읽는 `/site-ui/editor.js`, `/site-ui/rich.css` — 같은 이유로 `custom/`의 것은 쓰이지 않습니다. 모양은 `custom.css`로 바꾸세요.

## 2. custom 폴더

`custom/`은 두 곳에서 읽습니다. 서버의 폴더(환경변수 `JAVABOARD_CUSTOM_DIR`)와, 사이트 저장소로 합쳐 빌드한 jar 안의 `custom/`(4절)입니다. 둘 다 있으면 같은 파일은 **폴더 → jar → 기본 파일** 순서로 먼저 있는 것을 씁니다(급히 화면 하나만 서버에서 바꿀 때 폴더를 쓰면 됨).

폴더 위치는 환경변수 `JAVABOARD_CUSTOM_DIR`(기본 `./custom`, 실행한 폴더 기준)입니다. 운영 서버에서는 절대 경로를 권장합니다(예: `/opt/javaboard/custom`). 폴더가 없으면 기본 화면만 씁니다.

```text
custom/
├── templates/                ← src/main/resources/templates 와 같은 구조
│   ├── index.html            ← 첫 화면을 내 것으로
│   ├── fragments/header.html ← 머리글(로고·검색)
│   └── fragments/footer.html ← 바닥글
└── static/
    └── site-ui/              ← src/main/resources/static/site-ui 와 같은 구조, 주소는 /site-ui/...
        ├── custom.css        ← 있으면 모든 사이트 화면에 자동으로 붙음(기본 CSS 다음)
        ├── custom.js         ← 있으면 모든 사이트 화면에 자동으로 붙음(defer)
        └── logo.png          ← 새 파일은 /site-ui/logo.png 로 씀
```

- 같은 경로의 파일이 있으면 그것을 쓰고, 없으면 기본 파일을 씁니다(파일 단위). 고칠 파일만 복사하세요.
- `custom/`은 javaboard 저장소의 `.gitignore`에 들어 있어 실수로 javaboard 쪽에 올라가지 않습니다. 내 화면은 **따로 보관**하세요(별도 git 저장소 권장, 4절).
- **파일을 바꾸면 서버를 재시작**해야 반영됩니다. 정적 파일 주소에 내용 해시가 붙고(`custom-<해시>.css`) 브라우저가 1년간 캐시하기 때문입니다. 재시작하면 새 해시 주소가 나가므로 방문자 캐시 문제는 없습니다.
- 시작할 때 로그에 덮어쓴 파일과 무시한 파일이 나옵니다.

```text
Custom screens from the jar (custom/): 3 template(s), 2 site file(s)
  ...
Custom screens from /opt/javaboard/custom: 2 template(s), 1 site file(s)
  template index.html (overrides the shipped file)
  /site-ui/custom.css (added)
Custom template admin/login.html is ignored: admin screens and the fragments they share (...) always use the shipped files
```

### 처음 시작하기

```bash
mkdir -p custom/templates/fragments custom/static/site-ui
```

```bash
cp src/main/resources/templates/fragments/footer.html custom/templates/fragments/
```

`custom/templates/fragments/footer.html`을 고치고 서버를 재시작합니다.

글쓰기 화면의 첨부 파일 칸(`fragments/attachment.html`의 `form`)은 `site-ui/attachments.js`가 파일 단추(`.attachment-add`)와 개수(`.attachment-count`), 고른 것이 놓이는 목록(`.attachment-rows`), 새 파일 한 줄의 본보기(`<template>` 안의 `.attachment-thumb`, `.attachment-sheet`, `.attachment-name`, `small`, `.attachment-remove`, `.attachment-turn`), 이미 있던 파일(`.attachment-existing`과 그 안의 `removeFiles` 체크, `.attachment-name`, `.attachment-remove`), 안내(`.attachment-notice`)를 찾아 씁니다. 이 조각을 복사해 고칠 때는 이 클래스들을 남겨 두세요.

바닥글의 약관·포인트 정책 링크는 `${@siteFooter.links()}`로 그립니다(포인트 정책은 포인트를 켰을 때만). 링크를 코드로 더하려면 `FooterLinkSource` 빈을 하나 만듭니다.

복사해 고칠 때 남겨 둘 것:

- 내 정보(`my/info.html`)의 AI 앱(MCP) 줄: `button#ai-copy`(`data-copy`)를 `copy-text.js`가 씁니다.
- 마이페이지 화면의 메뉴 `fragments/my :: tabs`: 링크 id `my-home-link`·`my-boards-link`·`my-articles-link`·`my-comments-link`·`my-scraps-link`·`my-points-link`·`my-info-link`.
- 배너 조각(`fragments/banner.html`): 새 클래스·파일 이름에 banner·ad·sponsor 같은 낱말을 쓰지 마세요. 광고 차단기가 숨깁니다.

## 3. 화면 만들 때 지켜야 할 규칙

javaboard는 엄격한 Content-Security-Policy를 보냅니다. 아래를 어기면 브라우저가 막고 콘솔에 오류가 납니다. 사이트 저장소(4절)는 테스트에서 `TemplatePolicy`로 미리 찾을 수 있습니다.

- `<script>…</script>`, `<style>…</style>` 처럼 **HTML 안에 직접 쓴 스크립트·스타일 금지**. 파일(`custom.js`, `custom.css`, 또는 `/site-ui/` 아래 새 파일)로 빼세요.
- `style="…"`, `onclick="…"` 같은 **속성 금지**. 클래스와 스크립트 파일의 `addEventListener`로 바꿉니다.
- **외부 CDN(다른 도메인의 스크립트·CSS·폰트) 금지**. 필요한 파일은 `custom/static/site-ui/`에 받아 두고 씁니다. (영상은 youtube-nocookie만 허용)
- 정적 파일은 꼭 `th:src="@{/site-ui/파일}"`, `th:href="@{/site-ui/파일}"`로 씁니다. 그래야 해시 주소가 붙습니다.
- 전체 페이지 템플릿은 `<html lang="ko" th:lang="${@siteLanguage.tag()}">`로 사이트 언어를 따릅니다(레이아웃을 쓰면 자동).
- 빈(`@이름`)을 `th:attr`, `th:data-*`, 조각 인자(`th:replace`·`th:insert`의 `~{… :: 조각(${@…})}`)에서 바로 읽지 않습니다. Thymeleaf 3.1.7부터 이 자리는 보안상 막혀 화면이 500 오류가 됩니다. 먼저 `th:with`로 받아 넘깁니다. 예: `<html th:with="siteThemeName=${@siteTheme.current()}" th:data-theme="${siteThemeName}">`, 조각은 바깥 `<th:block th:with="links=${@siteFooter.links()}">` 안에서 `list(${links})`. `TemplatePolicy`(사이트 저장소의 정책 테스트도)가 이를 잡습니다.
- 화면에 시각을 직접 찍지 말고 기본 템플릿이 쓰는 값(이미 서비스 시간대로 바뀐 값)을 그대로 씁니다.
- 홈·게시판·글·검색처럼 방문자가 보는 공개 화면에는 **요청마다 바뀌는 값(지금 시각, 무작위 값 등)을 넣지 않습니다**. 화면이 같으면 서버가 "바뀌지 않음"(304)만 보내 전송량을 줄이는데, 이런 값이 있으면 매번 전체를 보냅니다. 지금 시각이 필요하면 바닥글처럼 스크립트로 채웁니다(`fragments/footer.html`의 `data-zone`, `site-ui/common.js`).

### Tailwind 클래스

기본 화면의 클래스는 `site.css`(Tailwind로 미리 빌드)에 들어 있습니다. **기본 템플릿에 이미 쓰인 클래스만 동작**합니다. `custom/` 템플릿에 새 Tailwind 클래스(예: 기본에 없던 `bg-emerald-700`)를 넣으면 스타일이 없습니다. 이럴 때는 내 클래스 이름을 만들고 `custom.css`에 직접 씁니다.

```css
/* custom/static/site-ui/custom.css */
.my-brand-bar { background: #0f766e; color: #fff; }
```

화면 테마는 관리자 > 사이트 설정 > 사이트 기본의 "사이트 테마"(`site.theme`)에서 고릅니다. 배치는 그대로 두고 색·모서리와 카드·입력칸·페이지 번호 모양만 바뀝니다. 관리자 화면도 같은 테마의 색과 모서리를 따릅니다(배치·부품 모양은 그대로, 왼쪽 메뉴는 밝은 바탕에 고른 메뉴만 옅은 대표 색, 로그인 화면의 어두운 바탕은 어느 테마에서나 어둡게: `--jb-ink`). 사이트 테마의 색은 `custom.css`에서 선택자가 `[data-theme="아이디"]`나 `:root` 하나뿐인 규칙의 변수(`--이름: 값`)만 골라 관리자 화면에 전합니다(`AdminThemeVariables`, `/site-ui/admin-theme.css`). `custom.css`의 다른 규칙은 관리자 화면에 닿지 않습니다. 회원순위·출석체크·미니 게임·마이페이지 같은 부가 화면도 같은 색 클래스를 써서 함께 바뀝니다(버튼·고른 탭은 대표 색 `bg-indigo-600`, 진한 회색 채움은 쓰지 않음, `TemplateThemeColorTest`).

| 테마 | 모양 |
|---|---|
| `javaboard`(기본) | 지금 색(남색, 흰 카드, 푸른 회색 바탕) |
| `dark`, `dim` | daisyUI 어두운 테마, 부드러운 어두운 테마 |
| `corporate`, `nord`, `winter`, `emerald`, `cupcake` | daisyUI 차분한 파랑(각진 모서리), 북유럽, 겨울 파랑, 초록, 파스텔 |
| `flowbite` | Flowbite 모양: 진한 파랑, 회색 바탕, 테두리 카드, 이어 붙인 페이지 번호 |
| `tailadmin` | TailAdmin 모양: 밝은 파랑, 그림자 없는 둥근 카드, 알약 배지 |
| `hyperui` | HyperUI 모양: 남색, 얇은 테두리 카드, 작은 모서리, 표 머리 아래 굵은 줄 |
| `merakiui` | Meraki UI 모양: 파랑, 그림자 있는 부드러운 카드, 옅은 파랑 테두리의 입력칸 |

기본 화면의 색 클래스(`slate-*`, `indigo-*`, `emerald-*` 등)는 테마의 CSS 변수를 읽습니다. 색은 [daisyUI](https://github.com/saadeghi/daisyui)(MIT) 테마로 만들고(`scripts/build-site-themes.sh`, Node 필요, 테마를 더하거나 바꿀 때만; Tailwind 3·daisyUI 4와 그 아래 패키지는 `scripts/site-themes/package-lock.json`으로 고정하고 `npm ci`로 받음. Tailwind 4는 오래된 브라우저를 지원하지 않아 올리지 않음, 설계 검토 05 R06), Flowbite·TailAdmin·HyperUI·Meraki UI(모두 MIT) 모양은 `src/main/tailwind/themes.css`에 있습니다. 기본 테마는 `site.css`에, 나머지는 `/site-ui/themes.css`에 들어 있고 그 테마를 쓰는 화면만 받습니다: 전체 페이지 템플릿을 새로 만들면 `<head>`에 `<th:block th:replace="~{fragments/site-style :: links(${siteThemeName})}"></th:block>`를 넣습니다. 예전에 복사해 둔 `fragments/head.html`처럼 `site.css`만 불러오는 화면은 기본이 아닌 내장 테마를 고르면 색이 나오지 않으니 그 줄을 바꿉니다. 키트의 자바스크립트(flowbite.js, Alpine.js 등)는 쓰지 않습니다.

모든 테마가 함께 쓰는 모양(`src/main/tailwind/site.css`): 대표 색 버튼(`bg-indigo-600`인 버튼·링크: 글쓰기, 댓글, 로그인 등)은 다른 버튼과 같은 모양(바탕색, 회색 테두리, 진한 글자)이고 고른 탭·눌린 버튼만 옅은 대표 색입니다. 글자는 제목·본문·버튼 모두 14px 한 크기(`--jb-text-size`)이고 제목은 굵기로만 구분합니다. 버튼 글자는 `--jb-button-size` 한 곳에서 따로 바꿀 수 있습니다. 작은 표시(레벨, 바로가기 이름, 게시판 이름 옆 글 수, 댓글 수, N)만 12px·10px입니다. 입력칸은 `--jb-field-size`로 글자와 같은 14px이고, 아이폰·아이패드에서만 화면이 확대되지 않게 16px입니다. 넓은 화면(1024px 이상)은 여백의 기준이 15px이라 버튼·입력칸·목록 줄이 낮고, 휴대폰은 16px과 44px 높이 그대로입니다. 휴대폰과 세운 태블릿은 상자 없는 한 장이라(`src/main/tailwind/phone-sheet.css`·`phone-pages.css`, `docs/features/02-phone-pages.md`) 테마가 상자에 준 테두리·바탕·제목 띠가 나오지 않습니다. 새 화면은 이름에 `page-name`, 할 일에 `at-name`을 붙이면 휴대폰에서 이름 줄 오른쪽 끝에 놓입니다. 새 화면에서 글자 크기를 따로 정하지 않습니다. 글꼴은 한글 시스템 글꼴 먼저(웹폰트 없음). 사이트가 다르게 하려면 `custom.css`에서 같은 선택자로 덮어씁니다.

**내 사이트 테마 더하기**: 사이트 저장소의 `custom/application.yml`에 테마 이름을 더하고(`"아이디|이름"`, 여럿이면 쉼표), `custom.css`에 `[data-theme="아이디"]`로 그 테마의 색과 모양을 씁니다. 목록에 "(사이트 테마)"로 함께 나옵니다. `default-theme`은 새 사이트가 처음 쓰는 테마입니다(그 뒤로는 설정 값).

```yaml
# custom/application.yml
javaboard:
  site:
    themes: "mysite|우리 사이트"
    default-theme: mysite
```

**관리자 "도움말" 링크 바꾸기**: 관리자 사이드바 맨 아래 "도움말"(새 탭으로 열림)은 `javaboard.admin.help-links`(`"이름|주소"`, 여럿이면 쉼표, http·https 주소만)입니다. 기본은 javaboard 매뉴얼·설치·업데이트(INSTALL.md)·FAQ이고, 사이트 저장소에서 자기 매뉴얼을 더하려면 목록 전체를 다시 씁니다(비우면 숨김).

```yaml
# custom/application.yml
javaboard:
  admin:
    help-links: >-
      매뉴얼|https://2cpukr.github.io/javaboard/,
      우리 사이트 매뉴얼|https://github.com/me/my-site/blob/main/MANUAL.md,
      설치·업데이트|https://github.com/2cpukr/javaboard/blob/main/INSTALL.md,
      FAQ|https://github.com/2cpukr/javaboard/blob/main/FAQ.md
```

테마에서 바꿀 수 있는 변수(값은 아무 CSS 색):
- `--brand-50`~`--brand-950`: 대표 색(버튼·링크·표시). 600이 버튼 기본색, 500은 마우스를 올렸을 때, 700은 진한 글자, 50~200은 옅은 바탕과 테두리. 비우면 테마의 primary 색에서 만듭니다.
- `--jb-page`(카드·머리글 바탕), `--jb-text`(글자). 회색 단계 `--jb-slate-50`~`--jb-slate-950`은 이 둘을 섞어 만들므로 둘만 바꿔도 되고, 단계마다 따로 줄 수도 있습니다(`--jb-slate-100`이 페이지 바탕, 200이 테두리).

```css
/* custom/static/site-ui/custom.css: "mysite" 테마, 대표 색을 파란색(#336699)으로 */
[data-theme="mysite"] {
    --brand-50: #f0f5fa; --brand-100: #e0eaf4; --brand-200: #c2d5e8; --brand-300: #99b8d6;
    --brand-400: #6693bf; --brand-500: #477aad; --brand-600: #336699; --brand-700: #285580;
    --brand-800: #214569; --brand-900: #1b3854; --brand-950: #112436;
}
```

어느 테마에서든 같은 색을 쓰려면 `[data-theme="..."]` 대신 `:root`에 씁니다.

사이트 이름은 관리자 > 사이트 설정의 "사이트 제목"(`site.title`)입니다. 탭 제목, 기본 머리글의 로고 글자와 이름, 바닥글 저작권 줄에 쓰입니다. 내 템플릿에서는 `${@generalSiteSettings.title()}`로 읽습니다(탭 제목은 `<title th:text="'화면 이름 | ' + ${@generalSiteSettings.title()}">`).

로고는 관리자 > 로고 관리에서 기간을 정해 바꿀 수 있습니다(기간이 끝나면 기본 로고로 돌아옴). 기본 로고도 같은 화면에서 그림을 올려 바꿀 수 있고, 올리지 않으면 내 머리글의 로고가 나옵니다. 기본 머리글에는 이미 들어 있고, 내 `fragments/header.html`에서는 `<a th:with="logo=${@siteLogos.url() ?: '/site-ui/logo.svg'}" ...><img th:src="@{${logo}}" ...></a>`처럼 `@siteLogos.url()`을 먼저 씁니다. 관리자가 휴대폰 로고를 따로 올렸으면 `@siteLogos.phoneUrl()`이 그 주소이고(없으면 `null`), `<img>`를 `<picture th:with="phone=${@siteLogos.phoneUrl()}">`로 감싸 그 안에 `<source th:if="${phone}" media="(max-width: 639px)" th:srcset="@{${phone}}">`를 먼저 두면 휴대폰에서 그 그림이 보입니다. 그 화면의 "기본 로고" 줄(그림을 올리기 전)과 미리보기 높이는 내 `application.yml`에 적습니다.

```yaml
javaboard:
  site:
    logo:
      own: /site-ui/logo.svg   # 내 머리글의 로고 그림
      height: 56               # 머리글에 그리는 높이(px)
      phone-height: 32         # 휴대폰에서
```

명절 장식(관리자 > 명절 장식)은 `fragments/restriction :: bar`가 그리므로, 내 레이아웃이나 첫 화면도 이 조각을 부르면 나옵니다. 맨 위 그림은 `id="site-header"`인 머리글 안에 놓이므로 내 머리글에도 그 id를 둡니다. 본문의 너비가 72rem(Tailwind `max-w-6xl`)이 아니면 내 `custom.css`에 `:root { --site-width: 80rem; }`처럼 적어야 양옆 그림이 본문 가장자리에 맞습니다(안쪽 여백 1.5rem씩을 넣은 너비).

### 템플릿 구조

| 파일 | 역할 |
|---|---|
| `layouts/default.html` | 머리글 + 본문(좌 3/4) + 사이드바(우 1/4) + 바닥글. 대부분의 화면. 읽기 전용 안내 띠, 휴대폰 맨 위의 게시판 이름 줄과 아래 막대, 팝업도 여기서 그리므로 되도록 복사하지 않습니다 |
| `layouts/narrow.html` | 좁은 한 칸 화면(로그인, 회원가입, 약관 등). 머리글 아래 간격은 이 틀이 주므로 화면의 `<main>`에는 위아래 여백을 두지 않음 |
| `fragments/head.html` | `<head>`: 제목, `site.css`와 고른 테마의 `themes.css`(`fragments/site-style.html`), 공통 스크립트, 화면별 파일, 마지막에 `custom.css`·`custom.js`(`fragments/custom.html`) |
| `fragments/header.html`, `footer.html`, `sidebar.html` | 머리글·바닥글·사이드바(배치만, 내용은 아래 조각) |
| `fragments/phone-bar.html` | 휴대폰 화면 아래의 막대(`bar`): 홈, 게시판(메뉴를 엶, `#board-menu-toggle`), 알림, 쪽지, 마이페이지 또는 로그인. 레이아웃이 그리므로 사이트가 `header.html`을 바꿔도 나옴(이 파일은 바꾸지 않고 모양은 `custom.css`에서 `.phone-bar`·`.phone-bar-item`) |
| `fragments/sidebar-parts.html` | 사이드바 부품: `loginCard`, `profileCard`, `menuNav`(메뉴: 휴대폰은 접힘, 아래 막대의 "게시판"으로 엶. 회원이 고른 "내 게시판"과, 게시판을 맡은 사람에게는 맨 위 "할 일"의 남은 신고·문의 수가 함께 나옴), `menu`(같은 메뉴의 옛 이름), `siteInfo`(휴대폰 메뉴 안 "사이트 정보": 누르면 바닥글 내용을 받아 펼침), `stats`. 사이트가 `sidebar.html`을 바꿔도 이 부품은 그대로 씀(이 파일은 바꾸지 않음) |
| `fragments/profile-name.html` | 프로필 카드를 펼쳤을 때의 이름 줄(`name`). 접힌 한 줄에는 닉네임이 늘 나옴. 아이디를 빼는 등 이 줄만 바꿀 때 이 파일만 덮어씀. 레벨은 `fragments/level :: own(level)`(흐린 "Lv 2", 이름이나 아이콘을 정한 레벨은 그것), 그 옆 "관리자"는 `fragments/sidebar-parts :: adminBadge`. 포인트 숫자는 카드가 이 줄들의 첫 줄 오른쪽 끝에 붙이므로 적지 않음 |
| `fragments/attendance.html` | 출석 화면 카드: `calendarCard`(달력), `todayCard`(오늘 출석), `rankingCard`(명예의 전당), `rulesCard`(출석체크 방법). 배치를 바꿀 때는 `attendance.html`만 덮어쓰고 이 카드는 그대로 씀(이 파일은 바꾸지 않음) |
| `fragments/footer-links.html` | 바닥글 링크 목록 `list(links)`. 사이트 바닥글은 `${@siteFooter.links()}`나 그중 일부를 넘김 |
| `fragments/quick-icons.html` | 사이드바 바로가기 아이콘 줄 `row`(출석체크, 켠 미니 게임, 회원순위) |
| `fragments/phone-top.html` | 휴대폰 목록 화면 맨 위의 게시판 이름 줄 `strip`, 글 화면의 맨 위 줄 `post` |
| `fragments/today-links.html` | "오늘의 링크" 상자 `box`(첫 화면과 사이드바) |
| `index.html` | 첫 화면. 관리자가 "첫 화면 배치"(`home.rows`)를 적었으면 그대로(`@homeLayout.sections`), 비웠으면 최근 게시글과 게시판마다 최신글 상자. 휴대폰은 최근 게시글과 배너만(`@homeLayout.phone`) |
| `board/list.html`, `view.html`, `write.html` | 게시판 목록·글·쓰기의 틀. 목록 모양은 스킨(`board/skins/*.html`) |
| `board/recent.html` | 최근 게시글(`/recent`): 모든 게시판의 새 글 목록. 첫 화면 "최근 게시글"의 "더보기"가 엶 |
| `board/report.html`, `board/reports.html` | 글·댓글 신고 화면, 게시판 관리자의 신고 처리 화면(목록 머리의 "신고 관리" 버튼, 신고된 글을 그 자리에서 삭제) |
| `board/latest/*.html` | 첫 화면 최신글 위젯 스킨 |
| `login.html`, `register.html`, `my/**`, `messages/**`, `notifications/**`, `search/**` | 회원 화면 |
| `attendance.html`, `rankings.html`, `games.html`·`games/**`, `links/**`, `collection/**` | 출석체크, 회원순위, 미니 게임, 오늘의 링크, 모음 |
| `policy.html`, `point-policy.html`, `report-policy.html`, `error.html` | 약관·방침, 포인트 정책, 신고 정책, 오류 화면 |
| `fragments/member.html` | 회원 이름과 회원 메뉴(쪽지 보내기·작성글 보기·프로필 보기). `name(...)`의 끝의 네 값 `profile`(글쓴이가 공개 프로필이 있는지), `icon`(닉네임 아이콘 주소, 없으면 `null`), `gone`(탈퇴한 회원인지), `level`(메뉴 맨 위에 보일 레벨, 없으면 `null`)을 넘겨야 합니다. 스킨의 `namesBesideIcons()`가 true인 게시판(중고장터)에서는 아이콘 옆에 닉네임도 보입니다. 다른 회원은 무작위 공개 ID로만 가리키고, 아이디·회원 번호는 화면에 넣지 않습니다 |

- 화면이 받는 값(`${...}`)은 기본 템플릿에 쓰인 것이 전부입니다. 복사한 템플릿에서 값 이름을 바꾸거나 없는 값을 쓰면 오류가 납니다. 기본 템플릿을 복사해서 **지우거나 옮기는 방식**으로 고치는 것이 안전합니다.
- 버튼·폼의 `id`, `class`, `data-*`, `name`은 스크립트(`/site-ui/*.js`)와 서버가 씁니다. 모양 클래스는 바꿔도 되지만 이 값들은 그대로 두세요.
- `board/view.html`을 복사해 쓰면 `board.js`를 부르는 줄의 `th:data-seen`을 그대로 둡니다. 없으면 미리 받은 글([빠른 첫 반응](docs/features/01-first-response.md))의 조회수가 세어지지 않습니다. "목록" 버튼의 `data-list-button`도 그대로 둡니다. 없으면 보던 쪽·카테고리·검색이 아니라 늘 첫 쪽으로 갑니다. `read-posts.js`를 부르는 줄(`th:data-notifications` 포함)도 그대로 둡니다. 없으면 읽은 글의 새 댓글 표시와 글에서 본 알림의 읽음이 되지 않습니다. 첫 화면(`index.html`)과 `board/list.html`도 이 스크립트를 부릅니다. 댓글 스크립트는 `fragments/comment-scripts :: scripts` 한 줄로 부릅니다(예전처럼 하나씩 적은 복사본은 이 줄로 바꿈). 없으면 알림에서 댓글 자리로 가지 않고, 쓰던 댓글을 묻지 않으며, 댓글을 쓸 때마다 "뒤로"를 한 번 더 눌러야 하고, 댓글에 사진을 넣지 못합니다.
- `messages/write.html`을 복사해 쓰면 `site-ui/unsent-text.js`를 `site-ui/messages.js`보다 먼저 부릅니다. 없으면 쪽지 창의 받는 사람 칸이 움직이지 않습니다.
- `login.html`을 복사해 쓰면 폼의 `id="sign-in"`과 `site-ui/sign-in.js`를 부르는 줄을 그대로 둡니다. 없으면 비밀번호가 틀렸을 때 아이디가 지워지고 SNS 버튼에는 "로그인 유지"가 적용되지 않습니다.
- 폼에는 CSRF 값이 자동으로 들어갑니다(`th:action` 사용 시). `action`을 `th:action` 없이 쓰지 마세요.

## 4. 내 사이트 관리 방법(권장): 사이트 저장소와 합친 빌드

javaboard(코어)는 받은 그대로 두고 `git pull`로 업데이트만 받습니다. 내 사이트에만 필요한 것은 모두 **내 사이트 저장소** 하나에 둡니다. 서버에 올리는 jar는 두 저장소를 합쳐 한 번에 빌드합니다. 이렇게 하면 보안 패치가 나와도 javaboard 쪽은 충돌 없이 받고, 내 사이트 저장소는 그대로 다시 빌드하면 됩니다.

```text
/opt/javaboard/src/
├── javaboard/      ← github의 javaboard (git pull 로 업데이트, 직접 고치지 않음)
└── my-site/        ← 내 사이트 저장소 (내 git 저장소)
    ├── settings.gradle, build.gradle, gradlew  ← 옆의 ../javaboard 를 함께 빌드
    ├── custom/
    │   ├── application.yml       ← 내 사이트 설정 값(비밀값 제외)
    │   ├── templates/            ← 2절과 같음(바꿀 화면만)
    │   └── static/site-ui/       ← 2절과 같음(custom.css, custom.js, 로고 등)
    ├── src/main/java/com/javaboard/sites/<내 사이트>/   ← Java 확장(필요할 때만)
    ├── deploy/nginx/                                    ← 내 장애·정비 화면(필요할 때만, nginx가 직접 보냄)
    └── src/main/resources/db/migration/                 ← 내 마이그레이션 V1000__ 부터(필요할 때만)
```

예시 저장소는 둘입니다. 복사해 이름만 바꿔 시작하면 됩니다.

- [javaboard-custom](https://github.com/2cpukr/javaboard-custom): javaboard.kr 사이트. 첫 화면·머리글·바닥글과 작은 Java 클래스 하나뿐이라 처음 볼 때 좋습니다.
- [2cpu-custom](https://github.com/2cpukr/2cpu-custom): 2cpu 사이트. 사이트만의 관리자 메뉴와 기능까지 있습니다.

복사한 뒤 바꿀 이름: `settings.gradle`의 `rootProject.name`, `build.gradle`의 `group`·`version`·`archiveFileName`, 패키지 `com.javaboard.sites.<사이트>`, `custom/application.yml`의 자기 값, `deploy/`와 스크립트에 적힌 점검 화면 폴더, `README.md`·`AGENTS.md`.

함께 들어 있는 스크립트는 javaboard의 같은 이름 스크립트를 이 폴더에 대해 실행합니다.

| 스크립트 | 하는 일 |
|---|---|
| `create-admin.sh` | 첫 최고 관리자 만들기([INSTALL 6](INSTALL.md#6-첫-관리자-만들기)) |
| `update-build.sh` | 받은 코드를 확인하고 jar 빌드. 켜진 사이트는 그대로([INSTALL 10.1](INSTALL.md#101-업데이트하기)) |
| `update-switch.sh` | 백업하고 새 jar로 바꿔 켜기. `--stop`, `--start`, `--backup`도 있음 |
| `auto-build.sh` | cron용: 새 코드가 있으면 두 폴더를 받아 빌드까지만([INSTALL 8.0](INSTALL.md#자동으로-받고-빌드하기)) |
| `auto-update.sh` | cron용: `auto-build.sh` 뒤에 새 버전으로 다시 켜기까지. javaboard-custom에 있고, 켜는 동안 사이트가 잠깐 멈춤 |

위 그림의 `/opt/javaboard`는 예입니다. 서버 관리자 권한 없이 자기 계정의 폴더에서 바로 켜도 됩니다([INSTALL 8.0](INSTALL.md#80-내-계정에서-켜고-업데이트하기-sudo-없음)). **한 서버에 사이트를 여럿** 두면 `javaboard` 폴더 하나를 옆에 두고 함께 쓰되 아래를 지킵니다(예: javaboard-custom의 `deploy/run-core.sh`).

- `.env`, DB, 포트(`SERVER_PORT`), 점검 화면 폴더(`JAVABOARD_PAGES_DIR`)를 사이트마다 따로 둡니다.
- 같은 서버에 `/opt/javaboard`로 설치한 사이트가 있으면, 자기 폴더에서 켜는 사이트의 스크립트는 `JAVABOARD_HOME`을 없는 폴더로 정합니다. 정하지 않으면 `/opt`의 사이트를 바꿉니다.
- 같은 javaboard 폴더를 받고 빌드하므로 두 사이트를 동시에 빌드하지 않고, cron 시각도 어긋나게 둡니다.

빌드와 실행:

```bash
cd /opt/javaboard/src/my-site && ./gradlew bootJar
```

```bash
java -jar build/libs/<사이트>.jar
```

`java -jar`는 `.env`를 읽지 않습니다. 서버에서는 위의 `update-build.sh`와 `update-switch.sh`로 켜면 그 폴더의 `.env`를 읽습니다.

- 사이트 저장소의 `settings.gradle`이 옆 폴더 `../javaboard`(다른 곳이면 환경변수 `JAVABOARD_DIR`)를 함께 빌드합니다. Spring Boot 버전도 javaboard의 `build.gradle`에서 읽어 맞춥니다.
- jar를 빨리 켜려면 `build.gradle`에 플러그인 `org.springframework.boot.aot`를 넣습니다(버전은 `settings.gradle`에서 javaboard의 것으로, 예시 저장소 참고). 빌드할 때 사이트의 빈까지 미리 정해 둡니다. 그러면 `@ConditionalOnProperty`·`@Profile`은 서버가 아니라 빌드할 때 정해지므로, 서버 설정에 따라 고르는 것은 코드에서 합니다([빠른 첫 반응](docs/features/01-first-response.md)). 넣지 않아도 예전처럼 켜집니다. 만든 jar는 `../javaboard/scripts/check-jar.sh build/libs/<jar>`로 켜 봅니다.
- jar 안의 `custom/templates`, `custom/static/site-ui`는 2절의 폴더와 똑같이 동작합니다(같은 경로면 기본 파일 대신, 관리자 화면은 바뀌지 않음). 화면 파일을 `src/main/resources/templates`나 `static`에 두면 빌드가 실패합니다(관리자 화면을 덮어쓸 수 있어서). `src/main/resources/application.yml`도 javaboard의 설정을 통째로 가리므로 쓸 수 없습니다.
- `custom/application.yml`의 값은 javaboard의 `application.yml` 위에 얹힙니다. 운영 프로필(`application-prod.yml`)과 환경변수(`.env`, 서버 환경)는 이보다 우선합니다. 비밀값은 여기 쓰지 말고 `.env`나 서버 환경변수에 둡니다. 사이트 이름·메뉴·게시판처럼 관리자 화면에서 정하는 값은 DB에 있으므로 관리자 화면에서 바꿉니다.
- Java 확장과 마이그레이션은 7절 규칙을 그대로 따릅니다. 코드는 `com.javaboard` 아래 패키지(`com.javaboard.sites.<사이트>`)에 두어야 javaboard의 빈·엔티티와 함께 찾아집니다.
- 실행은 `.env`와 PostgreSQL이 필요한 것이 javaboard와 같습니다. 개발 중에는 사이트 저장소에서 `./gradlew bootRun`을 쓰는데, 이때는 **사이트 저장소 폴더의 `.env`**만 읽습니다. javaboard 폴더에 `.env`를 만들어 두었다면 사이트 저장소 폴더로 옮기고(`mv ../javaboard/.env .env && chmod 600 .env`) javaboard 폴더의 `.env`는 지웁니다(비밀번호 사본이 두 곳에 남지 않게). 사이트 저장소의 `.gitignore`에 `.env`가 있는지 확인합니다(예시 저장소에는 있음). 첫 관리자 만들기([INSTALL 6](INSTALL.md#6-첫-관리자-만들기))도 사이트 저장소의 `./create-admin.sh`로 합니다(예시 저장소에 있고, 하는 일은 javaboard의 같은 이름 스크립트에 있음).
- javaboard를 업데이트하면 사이트 저장소도 다시 빌드해 배포합니다(5절). javaboard 버전은 태그 등으로 고정하지 않고 옆 폴더의 javaboard를 그대로 씁니다. `git pull`로 언제 올릴지는 운영자가 정하고, 배포할 때 두 저장소의 커밋(`git rev-parse HEAD`)을 적어 두면 문제가 생겼을 때 그 위치로 되돌려 다시 빌드할 수 있습니다.
- nginx가 보이는 장애·정비 화면(`javaboard-error.html`, `javaboard-maintenance.html`)은 jar 밖의 정적 파일이라 `custom/`으로 바뀌지 않습니다. 바꾸려면 javaboard의 `deploy/nginx/`에서 복사해 사이트 저장소의 `deploy/nginx/`에 같은 이름으로 두고 고친 뒤, 서버의 `/var/www/javaboard-pages/`에는 그 파일을 복사합니다([INSTALL.md 8.4 "장애·정비 화면"](INSTALL.md#장애정비-화면)). 앱이 꺼져 있어도 떠야 하므로 CSS·그림은 파일 안에 넣고(그림은 `data:` 주소) 외부 파일을 부르지 않습니다.
- 방문자가 받는 `custom.css`·`custom.js`에서 설명글과 들여쓰기를 빼고 jar에 넣으려면 `build.gradle`에 다음을 더합니다(javaboard의 스크립트에 하는 것과 같음, 소스는 그대로).
  ```groovy
  apply from: "${gradle.includedBuild('javaboard').projectDir}/gradle/slim-assets.gradle"
  tasks.named('processResources') { slimAssets(it, 'static/site-ui/**') }
  ```
- 사이트 저장소의 테스트에서 `custom/`의 템플릿·스크립트가 3절의 CSP 규칙을 어기지 않는지 javaboard와 같은 규칙으로 검사합니다: `assertThat(TemplatePolicy.templateViolations(Path.of("custom/templates"))).isEmpty()`, 스크립트는 `TemplatePolicy.scriptViolations(Path.of("custom/static/site-ui"))`(`com.javaboard.config.TemplatePolicy`). `./gradlew build`가 테스트를 돌리므로 빌드할 때 걸립니다.
- 사이트 저장소에도 합친 화면 테스트를 둡니다(예: 예시 저장소의 `src/test`, 메모리 H2 DB). javaboard의 테스트 기반을 함께 씁니다: `build.gradle`에 `testImplementation(testFixtures('com.javaboard:javaboard'))`를 더하면 HTTP 테스트 바탕 `com.javaboard.support.WebIntegrationTest`(브라우저처럼 쿠키를 기억하는 `browser()`, `get`, 회원·관리자 로그인 `loginMember`·`login`, 폼 제출 `submitForm` 등)와 `TestDatabaseGuard`, 페이지 안 순서 검사 `TextOrder.inOrder`를 쓸 수 있습니다. 테스트 전용 `src/test/resources/META-INF/spring.factories`에 `org.springframework.context.ApplicationContextInitializer=com.javaboard.support.TestDatabaseGuard,com.javaboard.support.CheapPasswordHashing`을 적습니다(앞의 것은 H2 메모리 DB가 아니면 멈춤, 뒤의 것은 테스트 비밀번호 해시를 bcrypt 비용 4로 해 빠르게). 브라우저로 화면을 여는 테스트는 `com.javaboard.support.BrowserTestSupport`를 상속하고 클래스에 `@BrowserTest`를 붙입니다(`testImplementation 'com.microsoft.playwright:playwright:<javaboard와 같은 버전>'`을 더함, `JAVABOARD_BROWSER_TESTS=true`일 때만 돌고 콘솔의 스크립트 오류·CSP 위반은 실패. 브라우저는 예시 저장소의 `./gradlew playwrightInstall`로 한 번 받음). `AllScreensBrowserTestSupport`(모든 화면 열어 보기), `ScreenQueriesTestSupport`(화면마다 쿼리 수), `VisitorAccessTestSupport`(방문자에게 열린 주소, 사이트가 연 주소는 `alsoOpen()`에), `AdminRefusalTestSupport`(모든 관리자 주소가 회원과 메뉴 없는 관리자에게 막히는지)를 상속한 빈 클래스를 두면 사이트의 테마와 화면까지 같은 검사를 받습니다. javaboard를 올린 뒤 `./gradlew test`로 사이트 화면이 깨지지 않았는지 봅니다.

#### 사이트가 기대도 되는 것(호환 약속)

사이트 저장소는 아래 이름에만 기대면 javaboard를 올려도 화면이 그대로 동작합니다. 바뀌면 javaboard 작업 기록(`docs/prompts`)에 사이트가 옮길 내용을 적습니다. 이 밖의 태그 구조(감싸는 `div`, 순서, 모양 클래스)는 바뀔 수 있습니다.

| 종류 | 이름 |
|---|---|
| 레이아웃 id(`layouts/default.html`) | `#site-top`(머리글과 휴대폰의 게시판 이름 줄 묶음), `#site-columns`(본문+사이드바 격자), `#site-main-column`, `#site-sidebar-column`. 사이드바 폭은 이 id로 정합니다(예: `@media (min-width:1024px){#site-columns{grid-template-columns:minmax(0,1fr) 170px}#site-columns>div{grid-column:auto}}`) |
| 색 변수 | `--brand-50`~`--brand-950`(대표 색), `--jb-page`·`--jb-text`·`--jb-slate-50`~`950`(위 "사이트 테마"), 테마 선택자 `[data-theme="아이디"]` |
| 화면 id | `#site-header`, `#site-sidebar`, `#site-footer`, `#login-card`, `#profile-place`(프로필 카드의 자리)·`#profile-card`(접혔을 때 클래스 `hidden`), `#board-menu`·`#board-menu-toggle`(메뉴와 휴대폰 아래 막대의 "게시판", `site-ui/common.js`가 엶), 휴대폰에서 접어 둘 사이트 자기 부분은 `<button data-fold-toggle aria-controls="id" aria-expanded="false" hidden>`과 `class="hidden lg:block"`(같은 스크립트가 여닫음). 휴대폰 구성(기본): 화면 아래의 막대 `#phone-bar`(`.phone-bar-item`), `#login-card`·`#profile-card`는 나오지 않고(막대와 마이페이지에 있음), `#quick-icons`·메뉴·`#site-info`는 "게시판"을 누른 동안 본문(`#site-main-column`) 대신 나옴(`phone-pages.css`). 이름 줄(`.page-name`)이 있는 화면에서는 `#site-top`(머리글)이 숨고, 게시판 이름 줄(`#board-strip`)이 있는 목록 화면에서는 보임. 막대는 읽어 내려가면 `is-away`로 내려가고 조금 올리면 나옴(`site-ui/phone-bar.js`). 레이아웃을 바꾸는 사이트는 `<body>` 바로 안에 막대 조각 `bar(true)`를 둠(메뉴 `#board-menu`가 없는 좁은 틀은 `bar(false)`). 휴대폰 요청(`${@phoneRequest.phone()}`: `Sec-CH-UA-Mobile: ?1` 또는 User-Agent의 "Mobi")의 쪽에는 바닥글이 없고 `#site-info`의 버튼(`data-fold-src="/site-footer"`)이 누를 때 받음(`GET /site-footer`가 `fragments/footer :: content`만 보냄, 방문 수에 안 셈, 브라우저 1분 보관). `footer.html`을 바꾸는 사이트는 내용을 `th:fragment="content"`로 두고 바깥 `<footer>`에 `th:unless="${@phoneRequest.phone()}"`를 줌. `#quick-icons`, `#site-stats` |
| 조각 | `fragments/phone-bar :: bar(메뉴가 있는지)`, `fragments/sidebar-parts :: loginCard`·`profileCard`·`menu`·`menuNav`·`siteInfo`·`stats`·`adminBadge`, `fragments/profile-name :: name`, `fragments/footer-links :: list(links)`, `fragments/quick-icons :: row`, `fragments/member-actions :: buttons`, `fragments/banner :: slot(위치)`, `fragments/level :: mark(level)`(닉네임 옆)·`own(level)`(프로필 카드의 자기 레벨), `fragments/attendance :: calendarCard`·`todayCard`·`rankingCard`·`rulesCard`(값 `attendance`) |
| 화면 값 | `siteMember`(로그인한 회원, `nickname`·`username`·`level`·`groups`·`admin`), `siteBoards`(읽을 수 있는 게시판, 그룹별), `unreadMessages`, `currentVisitors`, `siteVisits`, Spring 빈 `@siteMenu`·`@siteFooter`·`@footerExtras`·`@homeLayout`·`@siteLogos`·`@generalSiteSettings`·`@phoneRequest` |

Java 확장이 필요 없고 화면만 바꾼다면, 사이트 저장소 대신 `custom/` 폴더만 별도 git 저장소로 두고 서버에서 `JAVABOARD_CUSTOM_DIR`로 가리켜도 됩니다(2절).

```bash
cd /opt/javaboard/custom && git init && git add . && git commit -m "내 사이트 화면"
```

- `custom/` 폴더나 사이트 저장소는 업로드 폴더·DB와 함께 백업합니다.
- javaboard 자체(코어)의 동작을 바꿔야 할 때만 javaboard를 **fork**해서 내 저장소로 씁니다. 이것은 javaboard와 결별하는 것이라 이후 업데이트·보안 패치를 직접 합쳐야 합니다. 원본은 `upstream`으로 받아 합칩니다(7절). 필요한 확장 지점이 없으면 fork 대신 javaboard에 확장 지점을 제안해 주세요(10절).

```bash
git remote add upstream https://github.com/2cpukr/javaboard.git
```

```bash
git fetch upstream && git merge upstream/main
```

## 5. 업데이트

1. DB·업로드 폴더·`custom/`을 백업합니다.
2. 업데이트 전 위치를 적어 둡니다.

```bash
git rev-parse HEAD > ../javaboard-before-update.txt
```

3. [INSTALL.md "10. 업데이트"](INSTALL.md#10-업데이트) 순서대로 받고 빌드·재시작합니다(실패했을 때와 되돌리기도 그 절에 있습니다). 사이트 저장소(4절)를 쓰면 javaboard에서 `git pull`만 하고, 빌드와 교체는 사이트 저장소 폴더의 `./update-build.sh`, `./update-switch.sh`로 합니다(손으로 하면 그 폴더에서 `./gradlew bootJar`). 업데이트 전 위치는 javaboard 폴더에서 적습니다. `auto-build.sh`나 `auto-update.sh`로 자동으로 받으면 `HEAD`가 켜진 버전보다 먼저 바뀌므로, 교체가 잘 끝난 뒤 `git rev-parse refs/javaboard/built`의 값을 적어 둡니다([INSTALL 10.1](INSTALL.md#101-업데이트하기)).
4. 6절 방법으로 내가 복사한 템플릿의 원본이 바뀌었는지 확인합니다.
5. 브라우저 개발자 도구 콘솔에 CSP 오류가 없는지, 로그인·글쓰기·댓글이 되는지 확인합니다.

## 6. 기본 화면이 바뀌었는지 확인하기

`custom/`에 복사한 템플릿은 업데이트되지 않습니다. 원본이 바뀌면(새 버튼, 새 값, 보안 수정) 내 복사본에도 옮겨야 할 수 있습니다.
javaboard 폴더에서 아래를 실행하면 **내가 덮어쓴 파일 중 원본이 바뀐 것**과 원본의 바뀐 내용이 나옵니다(인수는 업데이트 전 위치, 두 번째 인수로 custom 폴더를 줄 수 있음, 사이트 저장소면 `../my-site/custom`).

```bash
scripts/custom-changes.sh "$(cat ../javaboard-before-update.txt)"
```

바뀐 내용을 보고 같은 변경을 `custom/`의 파일에 옮깁니다. 크게 바뀌었으면 새 원본을 다시 복사해 내 수정을 다시 하는 편이 쉽습니다.

### 예전에 복사해 둔 화면에서 꼭 바꿀 것

이름이 바뀌거나 없어진 것입니다. 해당하는 파일을 복사해 둔 사이트만 봅니다.

| 복사해 둔 파일 | 바꿀 것 |
|---|---|
| `fragments/share.html` | `site-ui/share.js` 앞에 `site-ui/copy-text.js`를 불러오는 줄을 더합니다. 없으면 "URL" 버튼이 동작하지 않습니다. |
| `index.html`, `board/list.html`, `assets`에 `og:` 태그를 쓴 화면 | 모든 화면의 `head`에 링크 미리보기가 저절로 들어갑니다. 틀을 부를 때 `ownPreview=true`를 넘기세요. 안 넘기면 두 번 나옵니다. |
| `fragments/footer.html` | 약관 링크를 `${@siteFooter.links()}` 반복으로 바꿉니다. 아니면 포인트 정책 링크가 보이지 않습니다. |
| `fragments/head.html` | `site-ui/header.js` 줄을 지우고, 배너 스크립트를 `banner.js`에서 `slots.js`로 바꿉니다. |
| `fragments/header.html` | 계정 링크(마이페이지·쪽지·로그아웃)는 사이드바 프로필 카드에 있어 없앴습니다. `fragments/header-actions.html`을 부르는 줄도 지웁니다(빈 조각만 남음). |
| `login.html`, `register*.html`, `find-*.html`, `board/write.html` 등 칸을 적는 화면 | `<main>`에 `data-no-popups`를 더하면 팝업이 칸을 가리지 않습니다(맨 위 띠는 그대로). |
| `fragments/banner.html` | class `site-slot`·`slot-item`, `data-item`, 클릭 주소 `/go/{id}`, 이미지 `/site-images/`로 바꿉니다(예전 주소 `/banners/{id}/click`·`/banner-images/`도 계속 동작). |
| `oauth/return.html` | 스크립트를 `oauth-return.js`에서 `follow-link.js`로 바꾸고 링크에 `data-follow-link`를 더합니다(`social/continue.html`도 같은 방식). |
| `my/home.html`, `my/profile.html` | 새 파일을 다시 복사해 고칩니다. 마이페이지는 첫 화면 `my/home.html`, 내 정보 `my/info.html`, 내 글·댓글·스크랩 `my/activity.html`로 나뉘었고 `my/profile.html`은 없어졌습니다. |
| `layouts/default.html` | 머리글을 `<div id="site-top">`으로 묶고 그 안에 `fragments/phone-top :: strip`을, `<body>` 바로 안에 `fragments/restriction :: bar`와 `fragments/phone-bar :: bar(true)`를 더합니다(`layouts/narrow.html`은 `restriction`과 `bar(false)`만). 없으면 휴대폰의 막대와 읽기 전용 안내가 나오지 않습니다. 새 파일을 다시 복사하는 편이 쉽습니다. |
| `index.html` | 첫 화면 배치는 `homeLayout.columns`·`inPhoneOrder` 대신 `@homeLayout.sections(home, 휴대폰인지)`와 `@homeLayout.phone(home)`을 씁니다. |
| `board/write.html` | `fragments/board :: contentBox(editor)`를 `contentBox(${editor}, true)`로 바꿉니다. 아니면 글쓰기 화면이 열리지 않습니다. |
| `board/view.html` | 이전 글·다음 글(`article.previous`·`article.next`)과 `fragments/post-action`을 부르는 줄을 지웁니다(값과 파일이 없어져 화면이 열리지 않음). |
| `board/skins/oneline.html` | `@writeWaits.post(permissions)`를 `@writeWaits.line(board.code, permissions)`로 바꿉니다. |
| `my/home.html`, `my/info.html` | 줄 목록 `lines`를 `accountLines`(계정)와 `profileLines`(프로필)로 나눠 그립니다. |
| `games/sutda.html` | 가기·죽기 폼에 숨은 칸 `round`를 더합니다. |
| `index.html`의 `collection/site-parts :: tabs` 줄 | 지웁니다. 첫 화면 위쪽의 모음 줄이 없어져 남겨 두면 화면이 열리지 않습니다. |
| `fragments/header.html` | 휴대폰 로고를 따로 쓰려면 로고 `<img>`를 `<picture>`로 감싸고 `@siteLogos.phoneUrl()`의 `<source>`를 더합니다(3절의 "로고"). 안 고치면 휴대폰에서도 PC 로고가 나옵니다. |
| 직접 만든 스킨의 `BoardSkin.guestName` | 인자를 `Article`에서 `ArticleHead`로 바꿉니다. |

## 7. Java 코드로 확장하기

화면이 아니라 동작을 바꾸려면 Java 코드가 필요합니다. 쇼핑몰처럼 내 사이트에만 있는 새 기능(엔티티·리포지토리·서비스·컨트롤러·마이그레이션)이나 javaboard가 열어 둔 확장 지점(아래 스킨·공유 방식·`FooterLinkSource` 같은 인터페이스 빈, 이벤트)에 새 클래스를 더하는 것은 모두 **사이트 저장소(4절)**에서 javaboard를 고치지 않고 합니다. javaboard의 클래스 자체를 고치는 것(fork)은 javaboard와 결별하는 것이니 피합니다. 어느 쪽이든 아래 규칙을 지키면 원본 업데이트를 받기 쉽습니다.

### 7.1 화면, 주소, 게시판

- **새 화면**: 컨트롤러에 `@SitePage`를 붙이면 머리글·사이드바·바닥글에 필요한 값이 저절로 들어갑니다. 템플릿은 `custom/templates/<사이트>/`에 두고 레이아웃에 제목, 추가 파일, 본문을 넘깁니다(사이드바가 없는 좁은 화면은 `layouts/narrow`).

  ```java
  @SitePage
  public class GuidePageController implements SitePublicPages {

      private final GuideSettings settings;   // 7.3의 예

      public GuidePageController(GuideSettings settings) {
          this.settings = settings;
      }

      @Override
      public List<String> paths() {           // 로그인 없이 여는 주소. 회원만 볼 화면이면 SitePublicPages를 뺌
          return List.of("/guide");
      }

      @GetMapping("/guide")
      public String guide(Model model) {
          model.addAttribute("notice", settings.notice());
          return "mysite/guide";
      }
  }
  ```

  `custom/templates/mysite/guide.html`:

  ```html
  <!doctype html>
  <html lang="ko" xmlns:th="http://www.thymeleaf.org"
        th:replace="~{layouts/default :: layout(title=~{::title}, assets=~{}, content=~{::main})}">
  <head>
      <title th:text="'이용 안내 | ' + ${@generalSiteSettings.title()}">이용 안내</title>
  </head>
  <body>
  <main id="content" class="space-y-4">
      <article class="rounded-2xl bg-white p-5 shadow-sm ring-1 ring-slate-200">
          <h1 class="box-title page-name">이용 안내</h1>
          <p th:unless="${#strings.isEmpty(notice)}" th:text="${notice}">안내</p>
      </article>
  </main>
  </body>
  </html>
  ```

  방문자에게 연 주소는 사이트 저장소의 `VisitorAccessTestSupport` 테스트 `alsoOpen()`에도 적습니다. 구글 애널리틱스와 애드센스를 넣을 공개 화면에는 `@AnalyticsPage`(`com.javaboard.controller.site`)를, 검색엔진에 알릴 화면은 `SitemapPages` 빈을 더합니다. 메뉴에 넣는 것은 코드가 아니라 관리자 > 사이트 설정의 메뉴바(`이름 | /guide`)입니다.
- **방문자에게 여는 사이트 주소**: 사이트 저장소의 화면은 로그인한 회원만 열 수 있습니다(코어가 모르는 주소). 방문자가 열면 로그인 화면으로 가고, 로그인하면 그 화면으로 돌아옵니다. 로그인 없이 열어야 하는 GET 주소(사이트만의 공개 화면, 옛 게시판 주소 넘기기 등)는 `com.javaboard.security.SitePublicPages` 빈이 주소 패턴 목록(`/`로 시작)을 돌려주면 됩니다. 코어 규칙 뒤에 붙으므로 코어가 회원·관리자 전용으로 둔 주소는 열리지 않습니다.
- **로그아웃해도 그대로 있을 화면**: 로그아웃하면 첫 화면으로 가고, 누구나 보는 게시판 글과 목록에서만 그대로 있습니다. 사이트만의 공개 화면에서도 그대로 있게 하려면 `com.javaboard.security.PagesForEveryone` 빈의 `shows(경로)`가 비회원도 지금 그 화면을 볼 수 있을 때 `true`를 돌려주면 됩니다. 주소가 방문자에게 열려 있어도 내용은 회원만 볼 수 있으면 `false`여야 합니다.
- **읽기 전용에도 받을 주소**: 관리자가 "이용 제한"에서 읽기 전용을 켜면 회원과 방문자가 보내는 요청(GET이 아닌 것)은 사이트 저장소의 것도 모두 막힙니다. 그동안에도 받아야 하는 것(예: 전에 한 주문의 결제 회사 답)은 `com.javaboard.security.restriction.OpenWhileReadOnly` 빈이 주소 패턴 목록(`/`로 시작)을 돌려주면 됩니다.
- **게시판 스킨**: 목록 모양만 다르면 `custom/templates/board/skins/<스킨>.html`을 덮어쓰면 됩니다. 새 스킨(관리자 화면 스킨 목록에 추가)은 `BoardSkin` 빈 클래스와 `templates/board/skins/<이름>.html`을 더합니다(사이트 저장소에서는 클래스는 `com.javaboard.sites.<사이트>`, 템플릿은 `custom/templates/board/skins/`). 글마다 값이 필요하면 `articles`의 여분 칸(`SkinField`), 게시판마다 값은 `SkinOption`을 씁니다(새 테이블 칸 대신). 자세한 내용은 [docs/FEATURES.md](docs/FEATURES.md) "Skins", "Skin fields", "Skin settings". 비회원 글쓴이 이름을 주는 `BoardSkin.guestName`은 글 전체(`Article`)가 아닌 `ArticleHead`를 받습니다(목록이 본문 없이 읽으므로).
- **목록 맨 위의 글**: 값을 내고 목록 맨 위에 보이는 글처럼 사이트가 고른 글을 첫 쪽의 공지 아래에 두려면 `com.javaboard.service.board.TopPosts` 빈을 더합니다. `of(게시판)`이 돌려준 번호의 글이 그 순서로 "광고" 표시와 함께 보입니다(웹과 앱). 목록을 열 때마다 불리므로 쿼리 없이 답합니다(`KeptValue`).
- **글쓰기의 다른 결제 수단**: 글을 쓸 때 포인트가 드는 게시판에서 포인트 대신 쿠폰 같은 것으로 내게 하려면 `com.javaboard.service.point.WritePayment` 빈을 더합니다. `pays(이벤트, 드는 포인트)`가 글과 같은 트랜잭션에서 값을 치르고 `true`를 돌려주면 포인트를 빼지 않습니다(`false`면 전처럼 포인트). `note(게시판, 회원 id, 드는 포인트)`는 글쓰기 버튼 옆의 한 줄(`WriteCost`)입니다. `covers(...)`는 지금 그것으로 낼 수 있는지로, `false`이고 포인트도 모자라면 쓰기 화면을 열지 않고 알립니다(정하지 않으면 낼 수 있다고 보고 보낼 때 거절). 그때 함께 말할 값과 남은 것은 `means(...)`입니다. 새 글·답글·장터의 끌어 올리기에, 웹과 앱에 똑같이 걸립니다.
- **장터 글의 판매자 링크**: 거래 중인 장터 글에서 판매자에게만 "끌어 올리기" 옆에 링크를 더하려면 `com.javaboard.service.market.TradeLinks` 빈을 더합니다. `of(게시판, 글)`이 이름, 주소, 옆에 붙일 흐린 한 줄을 돌려줍니다(웹에만).
- **글 공유 방식**: 기본은 "URL"만 있습니다. 새 방식은 `com.javaboard.service.board.share.ShareTarget` 빈(키, 버튼 이름, 순서)과, 필요하면 `custom/static/site-ui/share/<키>.js`(빈의 `script()`가 그 주소 `/site-ui/share/<키>.js`를 돌려줌, `window.javaboardShare.register("<키>", share => …)`, `share.url`·`share.title`·`share.text`·`share.done(메시지)`)를 더하면 글 아래 버튼이 생깁니다. 외부 SDK를 쓰려면 Content-Security-Policy 예외가 필요하므로 따로 검토하세요.
- **출석 게임**: 출석하는 방법(덕담 글자수 맞히기, 가위바위보)은 게임 하나가 맡습니다. 사이트 저장소에 `com.javaboard.service.attendance.AttendanceGame` 빈(키 `key()`는 소문자·숫자·`-`·`_` 40자 이하, 사이트 이름으로 시작 권장, 예: `twocpu-dice`; 이름 `label()`; 템플릿 `template()`; 회원 입력 검사 `read`, 한 판 `play`, 결과·목록 한 줄 `resultView`·`rowNote`, 오늘 점수 옆에 붙일 말 `pointsNote`(없으면 비움), 포인트 정책 문장 `ruleLines`)과 템플릿(`custom/templates/fragments/attendance-games/<키>.html`, 조각 `form(view)`: `/attendance`로 `greeting`(글)과 `choice`(고른 것)를 보내는 폼, `greeting` 칸 오류도 보임; `result(view)`; `rules(view)`; 목록에서 결과를 그림으로 그리려면 `drawsRows()`와 `row(view, initial)`, 덕담 앞에 두 줄 높이로 나옴)을 더하면 사이트 설정 `attendance.mode`(출석체크 방식) 목록에 나오고 고르면 그 게임으로 출석합니다. 무작위 값은 서버의 `play`에서 뽑습니다(화면에서 뽑지 않음). 하루 한 번·순번·출석 시간·포인트 주고 회수·지우기는 코어가 맡고, 게임이 남길 짧은 결과(100자 이하)는 `attendance_checks.game_result`에 들어가므로 새 테이블이 필요 없습니다. 예: `RpsGame`과 `fragments/attendance-games/rps.html`(FEATURES "Attendance").

### 7.2 회원

- **마이페이지 메뉴**: 사이트의 회원 화면을 마이페이지 메뉴에 넣으려면 `com.javaboard.service.member.MyPageMenu` 빈을 더합니다. `items(회원 id)`가 그 회원에게 보일 것(키, 주소, 짧은 이름)만 돌려주면 포인트와 내 정보 사이에 나옵니다. 화면은 `<main id="content" class="my-page ...">`에 `fragments/my :: tabs('<키>')`를 둡니다. 휴대폰에서 메뉴가 한 줄이라 두 글자쯤의 이름 하나만 권합니다.
- **회원그룹 이름의 링크**: 사이트에 어떤 회원그룹을 설명하는 화면이 있으면 `com.javaboard.service.member.MemberGroupPage` 빈을 더합니다. `path(그룹)`이 주소를 돌려준 그룹은 로그인 상자(프로필 카드)와 내 정보에서 이름이 그 화면으로 가는 링크가 되고, 나머지는 글자 그대로입니다. 그룹이 있는 회원의 모든 화면에서 불리므로 쿼리 없이 답합니다(`KeptValue`에 두고 `EntityChanges`로 비움).
- **오래 안 온 회원 남기기**: 사이트에서 돈을 내고 아직 다 쓰지 않은 것이 있는 회원처럼 저절로 정리하면 안 되는 회원이 있으면 `com.javaboard.service.member.idle.IdleMemberKeeper` 빈을 더합니다. `kept(회원 번호들, 기준 시각)`이 돌려준 회원은 안내도 정리도 하지 않습니다(FEATURES "Idle members").
- **옮겨 온 비밀번호**: 다른 게시판에서 회원을 옮길 때 옛 비밀번호로 로그인되게 하려면, 옛 해시 계산을 `com.javaboard.security.password.MigratedPasswordHash` 빈(`id()`는 소문자·숫자·`-`, `hash(비밀번호)`는 옛 DB에 저장된 모양 그대로)으로 더하고, 변환기가 `MigratedPasswordEncoder.migrated(id, 옛 해시)`를 저장합니다. 첫 로그인에 보통 bcrypt로 바뀝니다. MySQL `PASSWORD()`·`OLD_PASSWORD()`는 코어에 있습니다(FEATURES "Migrated passwords").
- **회원에 딸린 테이블**: 내 테이블에 회원 번호가 있으면 `com.javaboard.service.member.MemberDataCleaner` 빈을 꼭 더합니다. 회원을 완전히 지울 때 `entities()`에 적은 엔티티의 그 회원 행을 `clean(회원 번호)`이 지우거나 회원과 끊습니다. 없으면 지운 회원의 기록이 남거나, 외래 키 때문에 완전 삭제가 실패합니다.

### 7.3 관리자

- **관리자 메뉴 추가**: 사이트 저장소에 컨트롤러를 만들고 `@AdminMenu`(메뉴 키·이름·아이콘·그룹·순서)와 `@AdminPage`를 붙이면 관리자 사이드바와 관리자 권한 설정에 메뉴가 생기고, 로그인·OTP·메뉴 권한 검사도 기본 메뉴와 똑같이 걸립니다. 이미 쓰는 사이트에 나중에 더한 메뉴는 사이드바 맨 위 "미분류"에 나오고, 메뉴 관리에서 그룹을 고릅니다(`after`에 다른 메뉴의 키를 적으면 그 메뉴 바로 뒤). 메뉴 키는 다른 메뉴와 겹치지 않게 사이트 이름으로 시작합니다(예: `twocpu-home`). 메뉴의 첫 화면 주소는 꼭 `/admin/<메뉴 키>`입니다(관리자 사이드바가 그 주소로 연결, 예: `/admin/twocpu-home`). API는 `/api/admin/<사이트>/...`.
- **그 메뉴의 화면**: `custom/templates/admin/<사이트>/<화면>.html`에 두고 컨트롤러가 `admin/<사이트>/<화면>`을 돌려줍니다. 사이트 저장소의 jar 안에서만, javaboard에 없는 새 이름만 쓰입니다(기본 관리자 화면은 바꿀 수 없고, 서버의 custom 폴더에 둔 관리자 화면은 쓰이지 않음). 틀은 `admin/layout :: layout(제목, 추가 파일, 본문, '<메뉴 키>')`. 관리자 화면 CSS에는 기본 관리자 화면에 쓰인 Tailwind 클래스만 있으니 그 클래스를 씁니다. 예: 메뉴 키 `twocpu-shop`이면 `/admin/twocpu-shop` 컨트롤러와 `custom/templates/admin/twocpu/shop.html`.
- **관리자 화면 로고**: 관리자 화면 왼쪽 위와 관리자 로그인 화면의 "javaboard Admin"은 사이트 저장소의 jar에 `custom/templates/admin/site-brand.html`(조각 `brand(dark)`, `dark`는 로그인 화면의 어두운 배경일 때 true)을 두면 그것으로 바뀝니다(`AdminBrand`). 다른 관리자 화면처럼 jar 안에서만 쓰이고 서버의 custom 폴더에 둔 것은 쓰이지 않습니다. 관리자 CSS 클래스와 사이트의 `/site-ui/` 그림을 씁니다. 예: 2cpu-custom의 `custom/templates/admin/site-brand.html`.
- **관리자가 바꾸는 설정 값**: 기능에 쓰는 값은 코드나 `application.yml`보다 관리자 화면에서 바꾸게 합니다. `com.javaboard.service.settings.SiteSettingDefinitions` 빈으로 선언하면 관리자 "사이트 설정"에 나오고 저장할 때 검사됩니다. 값은 `SettingCache`로 읽습니다(저장하면 바로 새 값, 서버가 여러 대면 다른 서버는 1분 안에).

  ```java
  @Component
  public class GuideSettings implements SiteSettingDefinitions {

      private static final SiteSettingDefinition NOTICE =
              SiteSettingDefinition.text("mysite.guide_notice", "어서 오세요.", "이용 안내 첫 줄: 비우면 보이지 않음");

      private final CachedSetting<String> notice;

      public GuideSettings(SettingCache settings) {
          this.notice = settings.text(NOTICE);
      }

      @Override
      public List<SiteSettingDefinition> siteSettings() {
          return List.of(NOTICE);
      }

      @Override
      public String settingGroup() {          // 설정 화면의 그룹. 정하지 않으면 "기타"
          return "우리 사이트";
      }

      public String notice() {
          return notice.get();
      }
  }
  ```

  켜고 끄기는 `SiteSettingDefinition.bool`과 `settings.flag`, 범위가 있는 정수는 `NumberSetting`과 `settings.number`, 고르기는 `SiteSettingDefinition.choice`입니다. 키는 사이트 이름으로 시작합니다. 저장을 막을 조건은 `SiteSettingChangeCheck` 빈, 저장 전에 보일 경고는 `SiteSettingChangeWarning` 빈입니다.
- **사이트 설정 이름**: 사이트 저장소가 더한 설정(`SiteSettingDefinitions` 빈)은 관리자 "사이트 설정"에 저절로 나오고, 설명의 첫 마디가 이름이 됩니다. 짧은 이름, 작은 제목, 숫자의 단위, "위 스위치를 켜야 보임", "다른 설정이 그 값일 때만 보임"을 정하려면 사이트 저장소의 `src/main/resources/setting-names/<사이트>.txt`에 적습니다(형식은 javaboard `src/main/resources/setting-names/core.txt` 맨 위).
- **감사 로그 작업 종류**: 사이트 메뉴에서 바꾼 것도 코어와 같은 감사 로그에 남깁니다. 작업 종류를 enum으로 만들어 `com.javaboard.domain.audit.AuditActionType`(이름, 표 `kind()`: ADMIN·MEMBER·BOARD, HTTP 방식·주소·대상 종류, 선택 `badgeClasses()`)을 구현하고, `com.javaboard.service.audit.AuditActionSource` 빈이 그 목록을 돌려주면 됩니다. 기록은 코어와 같은 `AuditRecorder.recordAdminAction(작업, 대상 id, 상세)`(업무와 같은 트랜잭션)이고, 감사 로그 화면의 "작업 구분"과 배지 색에도 나옵니다. 화면에 보일 한국어 이름은 `src/main/resources/audit-names/<사이트>.txt`에 `[actions]` 아래 `코드 = 이름`, `[targets]` 아래 `대상 종류 = 이름`으로 적습니다(없으면 코드 그대로, `audit-names/core.txt` 참고). 대상의 지금 이름까지 보이려면 `AuditTargetName` 빈을 더합니다. 이름은 코어 작업과 겹치지 않게 사이트 이름으로 시작합니다(예: `TWOCPU_SETTING_UPDATE`, 60자 이하). 보안 로그(로그인·거부) 작업은 코어만 씁니다. 등록하지 않은 작업은 기록할 때 거부됩니다.
- **대시보드 할 일**: 관리자가 처리해야 할 것이 있는 기능은 `com.javaboard.service.admin.dashboard.AdminTodoSource` 빈을 더합니다. `waiting()`이 지금 로그인한 관리자가 볼 수 있는 것만 이름, 수, 주소(`AdminTodo`)로 돌려주면 대시보드 맨 위 "할 일" 줄에 나옵니다(0은 보이지 않음). 대시보드를 열 때마다 부르므로 가벼운 쿼리만 씁니다.
- **메뉴의 남은 수**: 게시판을 맡은 사람이 처리해야 할 것이 있는 기능은 `com.javaboard.service.board.BoardTodoSource` 빈을 더합니다. `waitingByBoard()`가 게시판 번호마다 수를, `kind()`가 그 일의 짧은 이름(예: `신고`), `handledAt(게시판)`이 처리하는 화면의 주소를 돌려주면 맡은 사람에게만 메뉴 맨 위 "할 일"에 게시판마다 한 줄로 나옵니다. 수가 바뀌는 곳에서 `BoardTodos.changed()`를 부르면 바로 다시 셉니다(부르지 않으면 최대 30초 뒤).
- **마케팅 발송 방법**: 관리자 "마케팅·공지 발송"에서 javaboard는 알림·쪽지만 보내고 이메일·SMS는 "(준비 중)"입니다. 사이트 저장소에 `com.javaboard.service.marketing.MarketingSender` 빈(방법 `channel()`과 한 회원에게 보내는 `send`, 못 보내면 `MarketingRefusal`)을 더하면 그 방법을 고를 수 있게 되고 큐에서 그 빈으로 보냅니다(FEATURES "Marketing mailings").
- **돈을 받고 내는 배너**: 사이트에서 배너 자리를 팔면 `com.javaboard.service.banner.PlacedBanners`로 배너를 올리고(`place`, 관리자 없이 입금 뒤 저절로), 그림을 바꾸고(`change`), 내립니다(`takeDown`). 모두 업무와 같은 트랜잭션에서 부르고, 감사 로그에는 시스템이 한 일로 남습니다. `com.javaboard.service.banner.PaidBanners` 빈이 돌려준 번호의 배너에는 사이트와 앱이 "광고" 표시를 붙입니다. 아직 배너로 올리지 않은 그림은 `BannerFolderUse` 빈으로 알려야 밤 청소에 지워지지 않습니다. `BannerSales` 빈을 더하면 팔린 배너는 배너 관리에서 잠기고(파는 메뉴에서만 바꿈), 파는 그룹에는 `offers`의 판매 상태가 나오고(못 팔 때는 까닭 `why`와 고치러 갈 곳 `fix`를 함께 줌), 그 광고가 나오는 위치나 그룹을 끄기 전에 묻습니다. 배너 그룹을 복사하면 배너를 두 그룹이 함께 쓰고, 바꿔 켜면 `moveTo(옛 그룹, 새 그룹)`을 부릅니다. 여기서 상품도 새 그룹을 팔게 바꾸고 `true`를 돌려주면 복사한 뒤에 판 배너까지 새 그룹에 넣습니다(기본은 넣지 않음). 팔아도 되는지는 `BannerRooms.of`(아무에게도 안 보일 까닭, 함께 번갈아 나올 배너), 판 것이 지금 나오는지는 `BannerRooms.hidden`으로 봅니다.
- **모듈 전용 관리자 입구**: 쇼핑몰처럼 따로 관리하는 모듈은 `AdminEntrance` 빈(주소 한 단어 예 `shop-admin`, 메뉴 키 앞부분 예 `shop-`, 이름 예 `쇼핑몰 관리`)을 더하면 `/<주소>/...`(비밀 경로를 쓰면 `/<비밀 경로>/<주소>/...`)에 그 모듈 메뉴만 보이는 관리자 화면이 열립니다. 계정·2단계 인증·메뉴 권한·감사 로그는 같고, 그 모듈 메뉴는 그 입구에서만 열립니다(`/admin/shop-...`으로 오면 그 입구로 보냄). 최고 관리자처럼 양쪽 메뉴가 있으면 머리글의 "쇼핑몰 관리 →"·"사이트 관리 →"로 오갑니다. 기능 문서 `docs/features/01-admin-access.md`.
- **모듈이 따로 남기는 기록**: 따로 관리하는 모듈의 기록을 사이트 기록과 섞지 않으려면 `com.javaboard.service.modulelog.ModuleLogs` 빈(`ownsPath`: 모듈의 주소, `jobPackage`: 정기 작업의 패키지, `write`: 받아 적기, `signInFailuresSince`)을 더합니다. 그 주소와 작업의 서버 오류·없는 주소·공격 시도·로그인·거부·스로틀링·느린 쿼리·작업 결과가 코어 대신 모듈로 갑니다. 보관 기간과 관리자에게 알리기는 모듈이 맡습니다. 기능 문서 `docs/features/01-module-logs.md`.

### 7.4 그 밖의 확장 자리

모두 그 인터페이스의 빈을 하나 더하면 됩니다. 자세한 것은 인터페이스의 설명 글(`src/main/java/com/javaboard/` 아래)에 있습니다.

| 하고 싶은 것 | 인터페이스 |
|---|---|
| 사이드바 바로가기 아이콘(회원의 "내 게시판"에도 나옴) | `service.board.home.QuickIconSource` |
| 첫 화면 최신글 상자의 새 모양(최신글 스킨) | `service.board.skin.LatestSkin`과 `custom/templates/board/latest/<이름>.html` |
| 바닥글 링크 | `service.footer.FooterLinkSource` |
| 사이트맵에 화면 더하기 | `service.board.sitemap.SitemapPages` |
| 내 정보와 마이페이지에 내 화면으로 가는 줄 | `controller.member.MyInfoLine` |
| 회원이 쓸 수 없는 닉네임(사이트가 쓰는 이름) | `service.member.ReservedName` |
| 미니 게임 | `service.minigame.MiniGame`(게임 목록)과 `MiniGameSettings`(관리자 "미니 게임"의 설정) |
| 포인트 정책 화면에 내 기능의 규칙 | `service.point.policy.PointPolicySection` |
| 첨부 폴더에 두는 내 파일(밤 청소에 지워지지 않게) | `service.attachment.AttachmentFolderUse` |
| 달마다 나눈 로그 테이블의 보관 기간과 정리 | `service.partition.RetainedLogs` |
| 긴급 알림의 새 종류 | `service.emergency.EmergencyAlertKind` |
| 금지어로 이미 쓴 글 찾기에 내 데이터 | `service.wordfilter.WordScanSource` |
| "IP 모아 보기"에 내 기록 | `service.address.AddressTrail` |
| 관리자 "DB 테이블" 화면에 내 테이블 설명 | `service.dbtable.TableDescriptions` |

정기 작업(`@Scheduled`)에는 `@JobLabel("하는 일")`(`service.system.JobLabel`)을 붙입니다. 관리자 시스템 상태 화면에 그 이름으로 나옵니다.

### 7.5 코드와 DB 규칙

- 새 기능은 기존 클래스에 `if`를 더하지 말고 새 클래스(빈)로 더합니다. 공통 코드는 [docs/COMMON_CODE.md](docs/COMMON_CODE.md)에서 먼저 찾습니다.
- DB 변경은 `src/main/resources/db/migration`에 **새 번호**의 마이그레이션으로 더합니다. 원본과 번호가 겹치지 않게 내 마이그레이션은 큰 번호(예: `V1000__...`)를 쓰고, 뒤에 받는 원본 마이그레이션(작은 번호)도 적용되도록 `spring.flyway.out-of-order: true`를 둡니다(사이트 저장소는 `custom/application.yml`, fork는 `application.yml`). 적용된 마이그레이션은 고치지 않습니다.
- 시각은 `Instant.now()`, 날짜는 `LocalDate.now(zone)`만 씁니다(서버 시간대 사용 금지).
- 관리자 화면을 더하면 컨트롤러에 `@AdminMenu`가 필요합니다.
- 코드 규칙 전체는 [AGENTS.md](AGENTS.md), 구조는 [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## 8. 빌드와 테스트

```bash
./gradlew test                      # 전체
python3 scripts/test-changed.py     # 바뀐 파일로 고른 테스트만(화면을 고쳤으면 --browser도)
```

- 테스트는 메모리 DB(H2)에서 돌아 PostgreSQL이 필요 없습니다. **`.env`를 불러온 셸에서 테스트를 돌리지 마세요**(실제 DB가 지워질 수 있음, 보호 장치가 있지만 습관으로).
- 템플릿 규칙 검사(`TemplateContentSecurityPolicyTest`)는 기본 템플릿만 봅니다. 사이트 저장소의 `custom/`은 그 저장소의 테스트(`TemplatePolicy`, 4절)가 봅니다. 사이트 저장소 없이 `custom/` 폴더만 쓰면 브라우저 콘솔에서 CSP 오류가 없는지 직접 확인하세요.
- 사이트 저장소는 그 폴더에서 `./gradlew build`로 javaboard와 함께 컴파일하고 사이트 저장소의 테스트를 돌립니다(javaboard의 테스트는 javaboard 폴더에서).
- Tailwind로 기본 CSS를 다시 만드는 방법(fork에서 기본 템플릿을 고친 경우): `scripts/build-admin-css.sh` 머리 주석 참고.
- 편집기 번들: `scripts/build-editor.sh`(Node 필요).

## 9. AI 코딩 도구로 고치기

AI 코딩 도구로 고쳐도 됩니다. 아래 공통 사항과 쓰는 도구의 절을 보면 됩니다.

웹 채팅(ChatGPT, Gemini, Claude.ai 등의 웹 화면)에 파일을 붙여 넣고 고친 코드를 다시 복사해 넣는 방식은 권하지 않습니다. 웹 채팅은 저장소를 보지 못해 이 프로젝트의 규칙과 다른 파일을 모르고, 테스트도 돌리지 않습니다. 그래서 화면 보안 규칙에 막혀 동작하지 않는 코드, 원본 파일을 고친 코드가 나오기 쉽고, 붙여 넣는 내용에 비밀값이 섞일 수 있습니다. 아래 코딩 도구를 쓰세요.

어느 도구든 지킬 것:

- 실제 DB: `.env`를 불러온 셸(`source .env` 등)에서 테스트를 돌리면 실제 DB가 지워질 수 있습니다(8절). "테스트는 `.env`를 불러오지 않은 셸에서만 돌린다"고 말해 둡니다. 운영 서버와 운영 DB에서는 쓰지 않습니다.
- 비밀값: "`.env`는 읽지 마"라고 말해 두고, 실제 키와 비밀번호는 대화에 붙여 넣지 않습니다. 도구별로 막는 방법은 아래 절에 있습니다.
- 고칠 곳: 사이트 저장소 폴더에서 도구를 열고 "javaboard는 고치지 말고 사이트 저장소의 `custom/`(화면·설정)이나 `src/main/java`(새 기능·관리자 메뉴)에서 만들어 줘, DB 변경은 `V1000__`처럼 큰 번호의 새 마이그레이션으로"(4절·7절)라고 먼저 말합니다. 사이트 저장소의 `AGENTS.md`(예시 저장소에 있음)에 이 규칙을 적어 두면 매번 말하지 않아도 됩니다. 말하지 않으면 원본을 고쳐 업데이트 때 충돌이 납니다.
- 따르지 않아도 되는 규칙: AGENTS.md의 작업 기록(`docs/prompts`)과 관리자 매뉴얼(`manual/`) 화면 사진은 원 저장소 메인테이너용입니다. "작업 기록과 매뉴얼 규칙은 따르지 않는다"고 말합니다.
- 그 밖에: 기본 템플릿의 Tailwind 클래스나 웹편집기 소스를 고치면 Node.js가 필요합니다(8절). 전체 테스트 대신 바뀐 부분만 `--tests`로 돌리게 하면 사용량이 줄어듭니다.

### 9.1 Claude Code로 고칠 때

- 규칙: 저장소의 `CLAUDE.md`가 [AGENTS.md](AGENTS.md)를 불러오므로, 이 프로젝트의 규칙(스키마, 화면 보안 규칙, 시간대, 비밀값 등)을 스스로 읽고 지킵니다.
- 비밀값: 내 PC에만 있는 `.claude/settings.local.json`(git에 올라가지 않음)으로 `.env`를 읽거나 고치지 못하게 막습니다. 셸 명령(`cat .env` 등)까지 모두 막지는 못하므로 말로도 당부합니다.

  ```json
  {
    "permissions": {
      "deny": ["Read(./.env)", "Edit(./.env)"]
    }
  }
  ```

### 9.2 Codex·Gemini로 고칠 때

- 규칙: Codex는 저장소의 [AGENTS.md](AGENTS.md)를 자동으로 읽습니다. Gemini CLI는 스스로 읽지 않으므로 시작할 때 "AGENTS.md를 먼저 읽고 그 규칙대로 고쳐 줘"라고 말합니다. 이 말이 없으면 스키마·화면 보안·시간대 규칙을 모른 채 고칠 수 있습니다.
- 비밀값: 명령과 파일 접근을 승인하고 실행하는 모드로 두고, `.env`를 열거나 출력하려 하면 거절합니다.

## 10. 기여하기

버그 수정이나 모두에게 쓸모 있는 기능, 사이트 저장소가 코어를 고치지 않고 붙는 데 필요한 확장 지점은 javaboard에 Pull Request로 보내 주세요. 내 사이트 전용 화면(`custom/`)은 보내지 않습니다. 기본 템플릿을 바꾸는 변경은 `custom/`에 복사해 쓰는 사람에게 영향을 주므로, PR 설명에 바뀐 템플릿과 이유를 적어 주세요.
