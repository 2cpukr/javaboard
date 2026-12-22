# 설계 검토 24: javaboard 라이선스와 외부 배포 준비 점검

- 날짜: 2026-12-20, 점검만 함(코드·문서 수정 없음, 사용자 결정 뒤 고침)
- 기준(점검 당시): javaboard main `152974a`(0.1.90-beta), 2cpu-custom main `a0b962c`
- 방법: `./gradlew bootJar`로 실제 배포 jar를 만들어 안의 라이브러리 136개와 파일을 확인, Gradle이 받은 POM의 라이선스, npm `package-lock.json`대로 설치한 패키지의 `package.json`·LICENSE 파일, 각 프로젝트의 해당 버전 태그 라이선스 원문을 대조
- 상황 가정: 다른 개인·기업·커뮤니티가 javaboard를 받아 쓰고, 고치고, 재배포(소스 또는 jar)
- 구분: **[의무]** 라이선스 문구로 확인된 의무, **[권장]** 의무는 아니지만 하면 좋은 것, **[법률 확인]** 법률 전문가 판단이 필요한 것

## 한눈에 보기

javaboard는 Apache-2.0이고, jar에 들어가는 라이브러리는 모두 Apache-2.0·MIT·BSD·EPL-2.0·EDL 같은 허용형(또는 그것과 이중) 라이선스라 **GPL·AGPL처럼 쓰는 쪽 코드를 공개해야 하는 라이선스는 없습니다.** 이미 `docs/LICENSES.md`와 `scripts/list-licenses.sh`가 있어 기반은 좋습니다.

모자란 것은 "저작권 표시를 실제로 함께 건네는가"입니다.

| # | 발견 | 구분 | 중요도 |
|---|---|---|---|
| A | 배포 jar 안에 javaboard 라이선스·NOTICE·제3자 라이선스 문서가 하나도 없음 | 의무 | 높음 |
| B | `editor.js`(Tiptap·ProseMirror 번들)에 MIT 저작권·허락 문구가 없음(한 줄 요약 배너뿐) | 의무 | 높음 |
| C | `site.css`·`admin.css`는 압축하며 daisyUI 저작권 주석이 사라짐(원본 `daisyui-themes.css`에는 있음) | 의무 | 중간 |
| D | webp-imageio 안의 네이티브 libwebp(BSD-3-Clause + Google 특허 허락)가 목록에 없음 | 의무 | 중간 |
| E | `docs/LICENSES.md`에 PostgreSQL JDBC(BSD-2-Clause)·flyway-database-postgresql·spring-boot-jarmode-tools가 빠짐(`list-licenses.sh` 정규식 버그) | 의무 | 중간 |
| F | Heroicons(MIT, 템플릿 안 SVG)가 `docs/LICENSES.md`·README에 없음 | 의무 | 낮음 |
| G | 2cpu-custom은 공개 저장소인데 LICENSE가 없음(법적으로는 "모든 권리 보유", 다른 운영자의 예시로 쓰기 어려움) | 결정 필요 | 중간 |
| H | 저작권자 이름이 어디에도 없음(LICENSE 부록의 `Copyright [yyyy] [name]` 그대로, NOTICE 없음) | 권장 | 중간 |
| I | 라이선스 목록·SBOM이 손으로 갱신됨, 바뀐 것을 PR에서 자동으로 볼 방법 없음 | 권장 | 중간 |

## 1. 프로젝트 자체 라이선스

- `LICENSE`는 Apache License 2.0 원문 그대로이고 GitHub도 `Apache-2.0`으로 인식합니다. 근거: https://www.apache.org/licenses/LICENSE-2.0 (전문), https://github.com/2cpukr/javaboard/blob/main/LICENSE
- **[의무: 재배포하는 사람]** 4조 (a) 라이선스 사본을 함께 줄 것, (b) 고친 파일에 고쳤다는 표시, (c) 원래의 저작권·특허·상표·출처 표시 유지, (d) NOTICE 파일이 있으면 그 내용을 함께. README "라이선스" 절이 이를 잘 요약하고 있습니다.
- **[권장]** 부록의 `Copyright [yyyy] [name of copyright owner]`는 채우는 칸이 아니라 "각 파일 머리에 붙일 예"라서 비워 둬도 됩니다. 다만 저작권자 이름이 저장소 어디에도 없어, 받는 사람이 4조 (c)의 "유지할 저작권 표시"를 알 수 없습니다. 루트에 `NOTICE`(예: `javaboard` / `Copyright 2026 javaboard 기여자`)를 두는 것을 권합니다(→ 12).
- **[권장]** 소스 파일마다 라이선스 머리말은 Apache-2.0에서 의무가 아닙니다. 지금처럼 두고, 대신 SPDX 한 줄(`SPDX-License-Identifier: Apache-2.0`)을 원하면 나중에 일괄로 넣을 수 있습니다(급하지 않음).
- **[법률 확인]** 상당 부분이 AI 도구(Claude, Codex)로 작성됐습니다. AI가 만든 부분의 저작권 성립 여부와 저작권자 표기는 나라마다 다르고 아직 정리 중인 분야라, NOTICE에 저작권자를 어떻게 적을지는 법률 전문가 확인을 권합니다.
- **[법률 확인]** "javaboard" 이름 상표: Apache-2.0 6조는 상표 사용을 허락하지 않습니다. 이름을 지키려면 상표 검색·출원은 별도 판단입니다.

## 2. Gradle 직접 의존성

`build.gradle`의 직접 의존성(배포 jar에 들어가는 것):

| 의존성 | 버전 | 라이선스 | 근거 |
|---|---|---|---|
| Spring Boot 스타터(webmvc, security, oauth2-client, thymeleaf, data-jpa, flyway, validation, mail, session-jdbc, data-redis) | 4.2.0 | Apache-2.0 | https://github.com/spring-projects/spring-boot/blob/v4.2.0/LICENSE.txt |
| io.swagger.core.v3:swagger-annotations-jakarta | 2.2.56 | Apache-2.0 | POM |
| org.flywaydb:flyway-core, flyway-database-postgresql | 12.11.0 | Apache-2.0 | POM |
| com.github.bastiaanjansen:otp-java | 3.0.0 | MIT | POM |
| com.google.zxing:core | 3.6.0 | Apache-2.0 | POM |
| com.twelvemonkeys.imageio:imageio-webp | 3.15.3 | BSD-3-Clause | POM |
| com.github.usefulness:webp-imageio | 0.11.0 | Apache-2.0 (+ 안의 libwebp는 BSD-3-Clause, 9 참고) | https://github.com/usefulness/webp-imageio/blob/v0.11.0/LICENSE |
| org.postgresql:postgresql | 42.7.14 | BSD-2-Clause | https://github.com/pgjdbc/pgjdbc/blob/REL42.7.14/LICENSE, https://jdbc.postgresql.org/license/ |

- **[의무]** BSD 계열(PostgreSQL JDBC, TwelveMonkeys)은 "바이너리로 재배포할 때 저작권 표시·조건·면책 문구를 문서 등에 함께" 넣어야 합니다. PostgreSQL JDBC는 `docs/LICENSES.md`에서 빠져 있습니다(E).

## 3. Gradle 간접 의존성

- 배포 jar(`BOOT-INF/lib`)에 실제로 136개 jar가 들어갑니다. `docs/LICENSES.md` 표와 대조하니 **3개가 빠졌습니다**: `postgresql-42.7.14`, `flyway-database-postgresql-12.11.0`, `spring-boot-jarmode-tools-4.2.0`. 원인: `scripts/list-licenses.sh`가 `그룹:이름:버전` 세 칸만 잡는데, 버전 없이 선언한 의존성은 Gradle이 `그룹:이름 -> 버전`으로 출력해 걸러집니다. (반대로 표에는 jar가 없는 빈 스타터·BOM 9줄이 있음, 해는 없음)
- 라이선스 분포: Apache-2.0 대부분, MIT(slf4j, lettuce, checker-qual, otp-java, redis-authx-core), MIT-0(reactive-streams), BSD-3-Clause(ASM, ANTLR, TwelveMonkeys), BSD-2-Clause(PostgreSQL JDBC), EDL-1.0(= BSD-3 형식, Jakarta XML·Activation·Angus), 이중 라이선스(logback EPL-2.0/LGPL-2.1, jakarta.annotation·transaction EPL-2.0/GPL-2.0+Classpath 예외, jakarta.mail EDL/EPL/GPL+CPE), EPL-2.0 단독(aspectjweaver).
- GPL 단독·AGPL·SSPL·상업 전용 라이선스는 **없습니다.**
- **[의무]** EPL-2.0(aspectjweaver, 그리고 logback을 EPL로 쓰는 경우)은 바이너리로 배포할 때 "소스를 구할 수 있다는 것과 그 방법"을 알려야 합니다(EPL-2.0 3.2조). Maven Central의 소스 jar나 프로젝트 저장소 링크를 제3자 문서에 적으면 됩니다. 근거: https://www.eclipse.org/legal/epl-2.0/ , logback https://logback.qos.ch/license.html (원문 https://github.com/qos-ch/logback/blob/v_1.6.6/LICENSE.txt)
- **[의무]** jar 136개 중 40개는 자기 jar 안에 LICENSE·NOTICE 파일이 없습니다(예: HikariCP, Netty 9개, Thymeleaf, logback, nimbus-jose-jwt, snakeyaml, kotlin-stdlib, TwelveMonkeys). Apache-2.0 4조 (a)는 "받는 사람에게 라이선스 사본"을 요구하므로, 합친 jar를 남에게 배포할 때는 우리가 따로 라이선스 문서를 넣어야 합니다(A).
- **[법률 확인]** Netty는 저장소 루트에 `NOTICE.txt`가 있지만 Maven jar에는 들어 있지 않습니다(https://github.com/netty/netty/blob/netty-4.2.20.Final/NOTICE.txt). 수정 없이 jar만 재배포할 때 그 NOTICE까지 옮겨야 하는지는 해석이 갈립니다. 넣어 두면 안전합니다(권장).
- 이중 라이선스는 하나를 고르면 됩니다(`docs/LICENSES.md`에 이미 안내). 표에 "우리가 고른 쪽"(logback → EPL-2.0, jakarta → EPL-2.0)을 적어 두면 더 분명합니다(권장).

## 4. npm 직접·간접 의존성

두 곳이고, 둘 다 `private: true`라 npm에 올리지 않습니다. `package.json`의 `"license": "UNLICENSED"`는 "npm에 공개하지 않음"이라는 뜻으로 읽히지만, 저장소 전체는 Apache-2.0이라 헷갈릴 수 있습니다 → **[권장]** `"license": "Apache-2.0"`으로 맞춤.

| 폴더 | 직접 | 설치되는 전체 | 라이선스 | 결과물에 들어가나 |
|---|---|---|---|---|
| `src/main/editor` | @tiptap/* 3.35.1 7개, esbuild 0.28.2(개발) | 73개 | 실제 설치해 확인: 번들에 들어가는 47개 모두 MIT, esbuild MIT | Tiptap·ProseMirror·linkifyjs 등이 `editor.js`에 들어감 |
| `scripts/site-themes` | daisyui 4.12.24, tailwindcss 3.4.17(둘 다 개발) | 78개 | MIT 68, ISC 7, Apache-2.0 2, BSD-3-Clause 1 | daisyUI 테마 CSS만 `daisyui-themes.css` → `site.css`에 들어감, 나머지는 빌드 도구 |

- `src/main/editor/package-lock.json`에는 `license` 칸이 없습니다(옛 npm 형식). 그래서 lock 파일만 보고 라이선스를 셀 수 없습니다 → 자동화 때 `npm ci` 뒤 검사하거나 lock을 새 npm으로 다시 만들면 됩니다(권장).
- 근거: Tiptap https://github.com/ueberdosis/tiptap/blob/v3.35.1/LICENSE.md (MIT, Copyright (c) 2025, Tiptap GmbH), ProseMirror https://www.npmjs.com/package/prosemirror-model/v/1.25.13 (MIT, Copyright (C) 2015-2016 by Marijn Haverbeke and others), linkifyjs https://www.npmjs.com/package/linkifyjs/v/4.4.0 (MIT, Copyright (c) 2024 Nick Frasser)

## 5. JavaScript·CSS 번들에 들어간 라이브러리

| 파일(jar 안 `static/`) | 들어간 것 | 지금 파일 안의 표시 | 판단 |
|---|---|---|---|
| `site-ui/editor.js` | Tiptap 3.35.1, ProseMirror 13개, orderedmap, rope-sequence, w3c-keyname, linkifyjs 4.4.0 | `/*! javaboard post editor: Tiptap and ProseMirror (MIT licensed) ... */` 한 줄. `--legal-comments=eof`를 쓰지만 원본에 `/*!`·`@license` 주석이 없어 아무것도 남지 않음 | **[의무]** MIT는 "모든 사본에 저작권 표시와 허락 문구"를 요구. 지금은 저작권자도 허락 문구도 없음(B) |
| `site-ui/site.css` | Tailwind CSS 3.4.17 preflight, daisyUI 4.12.24 테마 | `/*! tailwindcss v3.4.17 \| MIT License \| https://tailwindcss.com*/`만. daisyUI 주석은 압축 때 사라짐 | **[의무]** daisyUI 저작권 표시가 배포물에 없음(C). Tailwind는 저작권자 줄이 없는 요약이라 제3자 문서로 보완 |
| `admin/common-ui/admin.css` | Tailwind preflight | 표시 없음 | 제3자 문서로 보완 |
| `site-ui/rich.css` 및 나머지 JS | 직접 쓴 코드 | - | 해당 없음 |

근거: Tailwind https://github.com/tailwindlabs/tailwindcss/blob/v3.4.17/LICENSE , daisyUI https://github.com/saadeghi/daisyui/blob/v4.12.24/LICENSE , MIT 원문 https://opensource.org/license/mit

- 방문자 브라우저로 보내는 `editor.js`·`site.css`도 "사본 전달"로 볼 여지가 있으므로, 파일 안에 짧은 표시를 남기고(`/*! ... see /site-ui/THIRD-PARTY-NOTICES.txt */`) 전체 문구는 별도 파일로 두는 것이 흔한 방법입니다.
- **[법률 확인]** 웹으로 서비스만 하는 경우(파일을 내려받게 하지 않는 SaaS 운영)에 MIT 표시 의무가 어디까지 생기는지는 해석이 갈립니다. 표시를 남기는 비용이 아주 작아 "남긴다"를 권합니다.

## 6. Tailwind, daisyUI, 외부 디자인 리소스

- Tailwind 3.4.17·daisyUI 4.12.24: MIT(위 링크). 빌드 도구(Tailwind standalone CLI)는 저장소에 넣지 않고 `.tools/`에 받아 체크섬 확인 → 좋음.
- Flowbite·TailAdmin·HyperUI·Meraki UI: 코드를 가져오지 않고 "색과 모양을 본뜬" 테마로, 원본 CSS 주석(`themes.css`, `daisyui-themes.css`)과 README에 출처·MIT·저작권자를 적어 두었습니다. 근거: https://github.com/themesberg/flowbite/blob/main/LICENSE , https://github.com/TailAdmin/tailadmin-free-tailwind-dashboard-template/blob/main/LICENSE , https://github.com/markmead/hyperui/blob/main/LICENSE , https://github.com/merakiuilabs/merakiui/blob/main/LICENSE
- Preline UI(MIT + Fair Use 이중)는 이미 제외(사용자 결정) → 좋음.
- **[권장]** 테마 이름 "flowbite", "tailadmin" 등은 다른 회사의 제품 이름입니다. "Flowbite 풍" 정도의 설명은 문제가 적지만, 그 회사가 만든·인정한 것처럼 보이지 않게 관리자 설정 화면 설명에 "본뜬 예제"라고 적어 두는 것을 권합니다.
- **[법률 확인]** "색·모양을 본뜸"은 대개 저작권 대상이 아니지만, 특정 회사의 고유 디자인을 그대로 흉내 내는 범위가 커지면 판단이 필요합니다(지금 수준은 낮은 위험으로 보임).

## 7. 이미지, 아이콘, 폰트

- 폰트: **넣은 폰트 파일 없음.** 시스템 글꼴 이름만 씀(`Apple SD Gothic Neo`, `Malgun Gothic`, `Noto Sans KR` 등, 방문자 기기에 있는 것 사용) → 라이선스 의무 없음.
- 아이콘: 템플릿 31개에 Heroicons(MIT, Copyright (c) Tailwind Labs, Inc.) SVG를 직접 넣음. 주석에 "Heroicons (MIT)"는 있으나 `docs/LICENSES.md`·README 목록에는 없음 → **[의무]** 제3자 문서에 추가(F). 근거: https://github.com/tailwindlabs/heroicons/blob/master/LICENSE
- 파비콘(`static/site-ui/icons/`)·앱 아이콘·로고: 이 프로젝트에서 만든 것(작업 기록 `docs/prompts/2026-12-10-site-favicon.txt`). **[권장]** 만든 방법(직접 그림/생성 도구)과 권리를 `docs/LICENSES.md`에 한 줄 적어 두면 다른 운영자가 안심하고 씀. **[법률 확인]** 이미지 생성 도구로 만든 경우 그 도구의 이용 약관과 저작권 성립 여부.
- SNS 로그인 버튼: 로고 그림 없이 글자 표시(`N` 등)와 브랜드 색만 씀 → 라이선스 문제 없음. **[권장]** 네이버·카카오·구글·애플은 각자 로그인 버튼 디자인 가이드가 있고, 특히 앱 심사(애플 "Sign in with Apple")에서 지적받을 수 있어 출시 전에 각 가이드를 확인.
- 매뉴얼 사진(`manual/`, 6.2MB): 자체 화면 캡처. 시험 데이터만 찍혔는지 확인 권장.

## 8. 웹 에디터와 확장 기능

- 쓰는 것: `@tiptap/core`, `starter-kit`, `extension-table`, `extension-highlight`, `extension-list`(TaskList), `extension-details` — 모두 3.35.1, **모두 MIT 공개판**입니다(Tiptap Pro·유료 확장이나 Tiptap Cloud 서비스는 쓰지 않음). `extension-details`는 예전에 Pro였다가 v3에서 공개 MIT로 옮겨졌고, 설치된 패키지의 LICENSE.md도 MIT로 확인했습니다.
- **[권장]** 앞으로 확장을 더할 때 `@tiptap-pro/*`나 비공개 레지스트리 패키지가 들어오지 않게 자동 검사에 막는 규칙을 둠(→ 16).

## 9. 이미지 처리 네이티브 라이브러리

- `webp-imageio 0.11.0` jar 안에 운영체제별 네이티브 파일 11개(Linux x86_64·aarch64·arm·armv6·armv7·ppc64·x86, macOS 2, Windows 2)가 있고, 그 안에 **libwebp가 정적으로 들어 있습니다**(WebPEncode 등 기호 확인).
- jar 안의 LICENSE는 webp-imageio의 Apache-2.0, NOTICE는 Luciad·Mateusz Kwieciński 표시뿐이고 **libwebp의 BSD-3-Clause 문구와 특허 허락(PATENTS)은 없습니다.**
- **[의무]** libwebp BSD-3-Clause 2항: 바이너리 재배포 시 저작권 표시·조건·면책 문구를 문서 등에 함께. 근거: https://chromium.googlesource.com/webm/libwebp/+/refs/heads/main/COPYING , 특허 허락 https://chromium.googlesource.com/webm/libwebp/+/refs/heads/main/PATENTS , 서브모듈 위치 https://github.com/usefulness/webp-imageio/blob/v0.11.0/.gitmodules
- TwelveMonkeys(WebP 읽기)는 순수 Java, BSD-3-Clause.
- **[권장]** jar에 들어 있는 libwebp 버전이 jar에 적혀 있지 않습니다. 보안 패치 추적(SBOM)에서도 안 보이므로, webp-imageio 릴리스 노트로 libwebp 버전을 확인해 기록하거나 SBOM에 수동 항목으로 넣는 것을 권합니다(2023년 libwebp 취약점 CVE-2023-4863 같은 사례 때문에).

## 10. 테스트와 개발 전용 도구

배포 jar에 들어가지 않음을 jar 목록으로 확인했습니다(`FakeSocialServer`·테스트 클래스·H2·Playwright 없음).

| 도구 | 라이선스 | 비고 |
|---|---|---|
| JUnit 5 / Spring Boot Test(AssertJ, Mockito 등) | EPL-2.0 / Apache-2.0 / MIT | 배포 안 함 |
| H2 | MPL-2.0 또는 EPL-1.0 | 테스트 DB만 |
| Playwright Java 1.66.0 | Apache-2.0 | 받는 Chromium은 각 개발자 PC에 따로 설치 |
| Tailwind standalone CLI, esbuild | MIT | 저장소에 넣지 않음 |
| Gradle Wrapper(`gradle/wrapper/gradle-wrapper.jar`) | Apache-2.0 | 저장소에 들어 있음(소스 배포물에 포함되지만 같은 Apache-2.0) |
| GitHub Actions(checkout, setup-java, gradle/actions 등) | MIT 등 | CI에서만 |

- 의무 없음. **[권장]** 테스트 픽스처를 사이트 저장소에 넘기는 `testFixtures`도 배포 jar에 안 들어가는 지금 구조를 유지.

## 11. 배포 파일과 소스 코드에 필요한 저작권 표시

배포 방식이 두 가지입니다(지금 GitHub Releases는 0개, 운영자가 소스를 받아 직접 jar를 만듦).

| 배포 방식 | 지금 들어 있는 것 | 모자란 것 |
|---|---|---|
| 소스(저장소 그대로) | LICENSE, README 라이선스 절, `docs/LICENSES.md`, 번들 파일 원본 주석 | Tiptap·ProseMirror·Heroicons·daisyUI 등 MIT 전체 문구와 저작권자 줄 |
| jar(운영자가 만든 것을 남에게 주거나, 앞으로 Releases로 배포) | 라이브러리 jar 자체의 META-INF(96개만) | javaboard LICENSE, NOTICE, 제3자 라이선스 문서 전부(A) |

- **[의무: 남에게 jar를 줄 때]** jar 안에 `META-INF/LICENSE`(javaboard Apache-2.0), `META-INF/NOTICE`, `META-INF/THIRD-PARTY-NOTICES`(또는 `licenses/` 폴더에 라이브러리별 원문)를 넣으면 jar 하나로 의무가 해결됩니다. Gradle에서 `bootJar { from('LICENSE') { into 'META-INF' } }`처럼 몇 줄입니다.
- **[권장]** 관리자 화면 "시스템 상태"나 바닥글이 아닌 곳(예: `/licenses` 또는 관리자 메뉴 "오픈소스 라이선스")에서 제3자 문서를 볼 수 있게 하면 앱 스토어·기업 감사에 편합니다. 앱(javaboard-flutter)은 Flutter의 `showLicensePage`가 이미 있으니 이번 범위 밖입니다.

## 12. NOTICE와 제3자 라이선스 문서 필요성

- **NOTICE(javaboard 자체)**: Apache-2.0은 NOTICE를 **만들 의무는 없습니다.** 다만 만들면 재배포하는 사람이 4조 (d)로 그것을 유지해야 하므로, "출처 표시를 지키게 하는" 가장 가벼운 수단입니다 → **[권장]**. 내용은 짧게(프로젝트 이름, 저작권 줄, 저장소 주소). 제3자 목록을 NOTICE에 넣지 않습니다(ASF 지침: NOTICE에는 꼭 필요한 표시만). 근거: https://www.apache.org/legal/src-headers.html#notice , https://infra.apache.org/licensing-howto.html
- **제3자 라이선스 문서**: MIT·BSD·libwebp 때문에 **[의무]**. 지금 `docs/LICENSES.md`는 "이름과 라이선스 종류" 표라서 MIT·BSD가 요구하는 "저작권 줄 + 허락 문구 원문"이 빠져 있습니다. 해결: 라이선스 원문(Apache-2.0, MIT, BSD-2, BSD-3, EPL-2.0, EDL-1.0, MIT-0, ISC)을 한 번씩 싣고, 라이브러리마다 저작권 줄을 붙인 `THIRD-PARTY-NOTICES`를 자동 생성(→ 16).
- 2cpu-custom 합친 jar에도 같은 문서가 들어가게 javaboard 쪽에서 만들면, 사이트 저장소는 따로 할 일이 없습니다.

## 13. 외부 기여자가 제출한 소스 관리

- 지금: CONTRIBUTING.md 5절과 README에 "기여는 Apache License 2.0으로 배포됩니다(라이선스 5조)". Apache-2.0 5조는 별도 약정이 없으면 기여도 같은 라이선스로 들어온다고 정하므로 기본은 갖췄습니다.
- **[권장]** DCO(Developer Certificate of Origin, https://developercertificate.org/ ): 커밋마다 `Signed-off-by:` 줄로 "내가 낼 권리가 있다"를 확인. GitHub 앱(DCO)으로 자동 검사 가능. CLA(기여자 라이선스 계약)보다 가볍고, 라이선스를 나중에 바꿀 계획이 없다면 DCO로 충분한 경우가 많습니다.
- **[권장]** PR 템플릿에 "다른 프로젝트 코드·그림을 복사했다면 출처와 라이선스" 칸 한 줄. 외부 코드가 들어오면 `docs/LICENSES.md`에 같이 기록.
- **[권장]** AI 도구로 만든 기여는 지금처럼 `Co-Authored-By`로 남기는 방식을 유지(출처 추적).
- **[법률 확인]** 나중에 라이선스를 바꾸거나 이중 라이선스(상업용)를 할 가능성이 있으면 CLA가 필요합니다. 그 가능성 여부는 사용자 결정, 계약서 문구는 법률 전문가.

## 14. 사이트 저장소와 코어의 라이선스 관계

- Apache-2.0은 "고친 코어를 공개하라"고 요구하지 않습니다. 그래서 사이트 저장소(화면·설정·Java 확장)는 **어떤 라이선스든(비공개 포함)** 될 수 있고, javaboard와 합친 jar를 자기 서버에서만 돌리면 재배포가 아니라 추가 의무도 없습니다.
- 합친 jar를 **남에게 주면** javaboard 부분의 Apache-2.0 의무(LICENSE·NOTICE·제3자 문서)가 따라갑니다 → 11의 jar 안 문서가 있으면 자동 해결.
- **2cpu-custom**: 공개 저장소인데 LICENSE가 없습니다. 라이선스가 없으면 법적으로 "모든 권리 보유"라 남이 복사·수정할 수 없습니다. 그런데 javaboard 문서는 2cpu-custom을 "다른 운영자용 예시"로 소개합니다(CONTRIBUTING 1절, DEVELOPMENT "4"). → **[결정 필요]** 둘 중 하나:
  1. (추천) 코드(Java·템플릿·CSS·설정)는 Apache-2.0, **2cpu 로고(`2cpu-logo.jpg`)·이름·브랜드 색은 제외**한다고 README에 명시. 예시로 쓰기 좋고 브랜드는 지킴.
  2. 라이선스 없이 두고 "예시로 읽기만 가능"이라고 명시. 이 경우 javaboard 문서의 "예시" 소개를 그에 맞게.
- 2cpu-custom 합친 jar에는 **MariaDB Connector/J(LGPL-2.1)**가 더 들어갑니다(옛 2cpu.co.kr 변환기용 runtimeOnly). 자기 서버에서만 쓰면 의무 없음. **[법률 확인]** 이 jar를 남에게 배포하면 LGPL 의무(라이선스 사본, 사용자가 그 라이브러리를 바꿀 수 있어야 함; 중첩 jar라 바꾸기는 가능)가 생깁니다. 변환이 끝나면 의존성을 빼는 것도 방법(권장). 근거: https://central.sonatype.com/artifact/org.mariadb.jdbc/mariadb-java-client (POM: LGPL-2.1), https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html
- **[법률 확인]** 옛 2cpu.co.kr 글·댓글을 옮기는 것은 소프트웨어 라이선스가 아니라 회원 게시물 저작권·이용약관 문제입니다(변환기 코드는 그누보드 코드를 복사하지 않고 DB 칸만 읽는 자체 구현으로 확인).

## 15. 배포 파일에 들어가면 안 되는 개발 자료와 설정

배포 jar를 풀어 확인했습니다.

- jar에 **없음(좋음)**: `.env`, `.env.bak`, `docs/`, `manual/`, `docs/prompts/`(작업 기록 501개), 테스트·`FakeSocialServer`, `node_modules`, `.tools/`, `.claude/`, `deploy/`.
- jar에 있음: 클래스, 템플릿, `static/`, 마이그레이션, `application.yml`·`application-prod.yml`(비밀값 없이 `${...}` 자리만, 확인함). 정상.
- 소스 저장소(공개)에는 `docs/prompts`(2.9MB), `manual/` 사진(6.2MB), `.claude/settings.json`, `.env.bak`(가짜 값)가 있습니다. 비밀값은 없고 의도된 것이라 문제는 아닙니다. **[권장]** 코드 예시·주석의 실제처럼 보이는 이메일(`MemberMask.java`·`Masked.java` 주석의 `...@naver.com`·`...@gmail.com`)은 `example.com`으로 바꾸면 우연히 실존 주소일 위험이 사라집니다.
- **[권장]** 앞으로 Releases에 jar를 올린다면, jar 안 목록을 검사하는 테스트(예: `.env`·`docs/`·`Fake*`가 없을 것, `META-INF/LICENSE`가 있을 것)를 CI에 둠.

## 16. 패키지 업데이트 때 라이선스 목록·SBOM 자동 생성과 변경 확인

지금은 `scripts/list-licenses.sh`를 손으로 돌려 표를 붙여 넣는 방식이라, Dependabot PR(매주)에서 라이선스가 바뀌어도 알 수 없습니다. 제안(사용자 선택):

| 도구 | 하는 일 | 근거 |
|---|---|---|
| **CycloneDX Gradle 플러그인** `org.cyclonedx.bom` 3.6.1 | 배포 jar 기준 SBOM(CycloneDX JSON) 생성. Spring Boot 4 Gradle 플러그인이 이 플러그인을 알아서 **SBOM을 jar 안 `META-INF/sbom/`에 넣음** | https://plugins.gradle.org/plugin/org.cyclonedx.bom , https://docs.spring.io/spring-boot/gradle-plugin/reacting.html |
| **jk1 dependency-license-report** 3.1.6 | Gradle 의존성의 라이선스 보고서·`THIRD-PARTY-NOTICES` 생성, 허용 목록(`allowed-licenses.json`) 밖이면 빌드 실패 | https://plugins.gradle.org/plugin/com.github.jk1.dependency-license-report , https://github.com/jk1/Gradle-License-Report |
| **@cyclonedx/cyclonedx-npm** 7.0.1 | 편집기·테마 npm 폴더의 SBOM | https://www.npmjs.com/package/@cyclonedx/cyclonedx-npm |
| **GitHub dependency-review-action** | PR에서 새로 들어오거나 바뀐 의존성의 라이선스를 보여 주고, `allow-licenses` 밖이면 실패. Gradle은 `gradle/actions/dependency-submission`으로 의존성 그래프를 올려야 함 | https://github.com/actions/dependency-review-action , https://github.com/gradle/actions/blob/main/docs/dependency-submission.md |
| GitHub 기본 SBOM 내보내기 | 저장소 Insights → Dependency graph → Export SBOM(SPDX), 설치 없음 | https://docs.github.com/en/code-security/supply-chain-security/understanding-your-software-supply-chain/exporting-a-software-bill-of-materials-for-your-repository |

추천 구성(가볍게, 코어 javaboard에만):
1. `org.cyclonedx.bom` 적용 → jar 안에 SBOM이 자동으로 들어감(외부 배포 준비 + 보안 패치 추적).
2. `dependency-license-report`로 `THIRD-PARTY-NOTICES`를 빌드 때 만들어 jar `META-INF/`에 넣고, 허용 라이선스 목록(Apache-2.0, MIT, MIT-0, BSD-2/3, ISC, EPL-2.0, EDL-1.0, 이중 라이선스 GPL+CPE·LGPL 선택형)을 둬서 벗어나면 실패. `scripts/list-licenses.sh`·`license-rows.py`는 이것으로 대체(지금 3개 누락 버그도 함께 사라짐).
3. npm 두 곳은 빌드 스크립트(`build-editor.sh`, `build-site-themes.sh`)에서 번들에 들어간 패키지의 LICENSE 원문을 모아 `static/site-ui/THIRD-PARTY-NOTICES.txt`로 쓰고, esbuild 배너가 그 파일을 가리키게.
4. PR마다 `dependency-review-action`(라이선스 허용 목록, 변경 요약을 PR 댓글로). Dependabot PR에서 라이선스가 바뀌면 바로 보임.
5. 손으로 넣은 것(Heroicons SVG, 본뜬 테마, libwebp 네이티브)은 자동 도구가 못 찾으므로 `docs/LICENSES.md`에 "수동 항목" 절로 유지.

- 주의: 도구를 더하면 빌드 시간·의존성이 조금 늘어납니다(CycloneDX·라이선스 보고서는 빌드 때만, jar 실행에는 영향 없음). 사용자의 "의존성 정리 안 함·작은 부하도 줄이기" 기준에 비추어, 1·2만 먼저 하고 4는 선택도 가능합니다.

## 결정할 것(사용자)

1. jar 안에 LICENSE·NOTICE·THIRD-PARTY-NOTICES 넣기(A~F 해결) — 추천: 함
2. NOTICE의 저작권자 표기(예: "javaboard 기여자" / 개인 이름 / 단체 이름) — 법률 확인 권장
3. 2cpu-custom 라이선스: (추천) 코드 Apache-2.0 + 로고·브랜드 제외 / 라이선스 없이 읽기 전용
4. 자동화 범위: CycloneDX SBOM + 라이선스 보고서(추천) / + PR 라이선스 검사 / 지금처럼 수동
5. 기여 관리: DCO 도입 여부(추천: 도입), CLA는 라이선스 변경 계획이 있을 때만
6. MariaDB 커넥터: 옛 DB 변환이 끝나면 2cpu-custom에서 빼기 여부

## 최종 결정 (메인테이너, 2026-12-20~21)

| 항목 | 결정 | 근거·내용 |
|---|---|---|
| 2cpu-custom 라이선스(G) | 채택 | 코드는 Apache-2.0, 2cpu 로고·이름·브랜드 제외(2cpu-custom #48, 2026-12-20 머지) |
| jar 안 LICENSE·NOTICE·제3자 문서(A~F) | 채택(2026-12-21) | GitHub 릴리스에 jar를 올려 누구나 받게 하기로 해서 함께 함. NOTICE 저작권자는 "The javaboard contributors" |
| 라이선스 목록·SBOM 자동 생성(I) | 라이선스 목록만 채택(간단하게) | `dependency-license-report`로 `THIRD-PARTY-NOTICES.txt`. SBOM은 넣지 않음("복잡하게 안 해도"). `list-licenses.sh`·`license-rows.py`는 지움(빠지던 3개 문제도 사라짐). 허용 라이선스 검사·PR 라이선스 검사(dependency-review)는 하지 않음("복잡하게 안 해도") |
| 릴리스 | 채택 | main 머지마다 테스트 통과 커밋으로 `v<version>` 릴리스(jar, SHA-256) |
| 체험판 | 채택(새 요청) | DB 설정·`.env`·prod 없이 jar를 켜면 H2 파일로, 첫 관리자만 묻고 바로 사이트. 체험판 코드는 `com.javaboard.trial` 한 곳, 지우는 법은 그 `package-info.java`. 두 글자 검색·파티션 정리는 따로 처리하지 않음 |
| DCO·CLA(13) | 하지 않음 | 지금은 Apache-2.0 5조(CONTRIBUTING 안내)로 충분 |
| `--setup`(.env 만들기) | 하지 않음 | 체험판으로 바꿈("postgres 설정도 필요 없고") |
| 법률 확인 항목 | 보류 | AI 작성 코드의 저작권자 표기, 상표, MariaDB(LGPL) 재배포, 옛 게시물 저작권은 필요할 때 전문가에게 |

## 구현·검증 결과

- 개선 PR: javaboard (이 작업의 PR), 작업 기록 `docs/prompts/2026-12-21-release-jar-trial.txt`.
- 확인: `bootJar`로 만든 jar에 `META-INF/LICENSE`·`NOTICE`·`THIRD-PARTY-NOTICES.txt`(라이브러리 153개, PostgreSQL JDBC·webp-imageio 포함)·`BUNDLED-NOTICES.txt`가 있음. 빈 폴더에서 `java -jar javaboard.jar`로 체험판이 켜지고 관리자를 만든 뒤 관리자 화면에 로그인됨(OTP 없음), 사이트 화면 콘솔 오류 없음.
- 이후 결정(2026-12-22): 체험판은 없앰(설정을 잃은 채 켜면 빈 사이트로 보여 위험함). DB 설정이 없으면 켜지 않는다. 작업 기록 `docs/prompts/2026-12-22-remove-trial.txt`.
- 이후 결정(2026-12-22): GitHub 릴리스에 jar를 올리는 것도 없앰(서버에서 소스를 받아 빌드하는 것이 맞음). jar 안의 라이선스 파일은 그대로 둔다. 작업 기록 `docs/prompts/2026-12-22-remove-release-jar.txt`.
