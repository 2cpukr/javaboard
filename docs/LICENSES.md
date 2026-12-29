# 함께 배포되는 라이브러리의 라이선스

javaboard 자체는 [Apache License 2.0](../LICENSE)이고, 저작권 표시는 [NOTICE](../NOTICE)에 있습니다. 빌드한 jar(`./gradlew bootJar`)에는 아래 파일이 함께 들어 있어 jar 하나만 재배포해도 라이선스 조건(라이선스 사본·저작권 표시 유지)을 지킬 수 있습니다.

| jar 안 파일 | 내용 | 만드는 곳 |
|---|---|---|
| `META-INF/LICENSE` | javaboard의 Apache License 2.0 | 저장소의 `LICENSE` |
| `META-INF/NOTICE` | javaboard 저작권 표시 | 저장소의 `NOTICE` |
| `META-INF/THIRD-PARTY-NOTICES.txt` | jar에 들어가는 Java 라이브러리(`runtimeClasspath`)마다 버전·라이선스·라이브러리 안의 라이선스 원문 | 빌드 때 자동(`com.github.jk1.dependency-license-report`, `./gradlew generateLicenseReport`로 `build/reports/dependency-license/`에도) |
| `META-INF/BUNDLED-NOTICES.txt` | Gradle 라이브러리가 아닌 것: 웹편집기 번들, CSS, 아이콘, 네이티브 WebP, 두 라이선스 중 고른 것 | 손으로: [src/main/licenses/BUNDLED-NOTICES.txt](../src/main/licenses/BUNDLED-NOTICES.txt) |

- 사이트 저장소(예: 2cpu-custom)가 만드는 합친 jar에는 javaboard jar가 통째로 들어가므로 같은 파일이 그 안에 있습니다. 사이트 저장소가 더하는 라이브러리는 그 저장소에서 따로 적습니다.
- `build.gradle`의 의존성을 바꾸면 `THIRD-PARTY-NOTICES.txt`는 저절로 바뀝니다. 웹편집기(`src/main/editor`)·사이트 테마(`scripts/site-themes`)의 npm 패키지 버전을 바꾸거나, 다른 곳의 아이콘·코드·그림을 넣거나, 네이티브 라이브러리가 바뀌면 `BUNDLED-NOTICES.txt`를 함께 고칩니다.
- 테스트·빌드에만 쓰는 것(JUnit, Playwright, Tailwind CSS 빌드 도구, esbuild, Closure Compiler 등)은 jar에 들어가지 않아 넣지 않습니다. H2는 새 jar의 기동 캐시를 미리 만들 때(`deploy/javaboard-start.sh --prepare`) 쓰여 jar에 들어갑니다(MPL-2.0 또는 EPL-1.0, 고치지 않고 씀).
- 두 라이선스 중 고르는 라이브러리는 `BUNDLED-NOTICES.txt` 5절대로 따릅니다(logback·Jakarta는 EPL-2.0 등).

## 화면 파일과 네이티브 라이브러리에 들어간 코드

| 파일 | 들어간 코드 | 라이선스 |
|---|---|---|
| `static/site-ui/editor.js` (웹편집기 번들) | Tiptap 3 (`@tiptap/*`), ProseMirror (`prosemirror-*`, `orderedmap`, `rope-sequence`, `w3c-keyname`), linkifyjs | MIT |
| `static/site-ui/code-view.js` (글 속 코드의 색) | highlight.js 11 | BSD-3-Clause |
| `static/site-ui/site.css`, `static/admin/common-ui/admin.css` | Tailwind CSS 3 (기본 규칙 preflight) | MIT |
| `static/site-ui/site.css`, `static/site-ui/themes.css` (사이트 테마) | daisyUI 4 테마, Flowbite·TailAdmin·HyperUI·Meraki UI를 본뜬 색 | MIT (README "라이선스") |
| 템플릿 안 SVG 아이콘 | Heroicons | MIT |
| `static/site-ui/editor.js`와 관리자 `static/admin/editor-ui/phone-picker.js`의 유튜브·틱톡 로고 | Simple Icons(로고는 각 회사의 상표) | CC0-1.0 |
| `static/site-ui/editor.js`와 관리자 `static/admin/editor-ui/phone-picker.js`의 나머지 도구 아이콘, `code-view.js`의 복사 아이콘 | Lucide(링크 아이콘은 Feather에서 온 것) | ISC(Feather는 MIT) |
| `com.github.usefulness:webp-imageio` 안 `native/*` | libwebp (WebP 저장) | BSD-3-Clause + Google 특허 허락 |
| `static/site-ui/icons/` (사이트 아이콘) | javaboard용으로 만든 것 | Apache-2.0 |

압축한 세 번들(`editor.js`, `code-view.js`, `phone-picker.js`)은 맨 윗줄에 들어간 코드의 저작권자와 라이선스를 적고 전문은 `BUNDLED-NOTICES.txt`를 가리킵니다(`scripts/build-editor.sh`의 `--banner`). 들어간 코드를 바꾸면 그 줄도 함께 고칩니다.

글꼴 파일은 넣지 않았습니다(방문자 기기의 글꼴을 씀).
