# 함께 배포되는 라이브러리의 라이선스

javaboard 자체는 [Apache License 2.0](../LICENSE)입니다. 배포 jar(`./gradlew bootJar`)에 들어가는 라이브러리와 화면 파일에 들어간 코드의 라이선스를 모았습니다. jar를 재배포할 때 이 목록의 라이선스 조건(대부분 라이선스 사본·저작권 표시 유지)을 따릅니다.

- 목록은 2026-12-20 `build.gradle` 기준입니다. `build.gradle`의 의존성을 바꾸면 `scripts/list-licenses.sh`를 돌려 아래 "Java 라이브러리" 표를 바꿉니다(Gradle이 받은 POM 파일에서 라이선스를 읽음).
- 테스트·빌드에만 쓰는 것(JUnit, Playwright, H2, Tailwind CSS 빌드 도구, esbuild 등)은 jar에 들어가지 않아 넣지 않았습니다.
- 두 라이선스 중 고르는 라이브러리(예: "EPL-2.0, GPL-2.0 with Classpath")는 그중 하나(보통 첫째)를 따르면 됩니다.

## 화면 파일에 들어간 코드

| 파일 | 들어간 코드 | 라이선스 |
|---|---|---|
| `static/site-ui/editor.js` (웹편집기 번들) | Tiptap 3 (`@tiptap/*`), ProseMirror (`prosemirror-*`, `orderedmap`, `rope-sequence`, `w3c-keyname`), linkifyjs | MIT |
| `static/site-ui/site.css`, `static/admin/common-ui/admin.css` | Tailwind CSS 3 (기본 규칙 preflight) | MIT |
| `static/site-ui/site.css` (사이트 테마) | daisyUI 4 테마, Flowbite·TailAdmin·HyperUI·Meraki UI를 본뜬 색 | MIT (README "라이선스") |

## Java 라이브러리

| 라이브러리 | 버전 | 라이선스 |
|---|---|---|
| ch.qos.logback:logback-classic | 1.5.21 | EPL-1.0, LGPL-2.1 |
| ch.qos.logback:logback-core | 1.5.21 | EPL-1.0, LGPL-2.1 |
| com.beust:jcommander | 1.72 | Apache-2.0 |
| com.fasterxml.jackson.core:jackson-annotations | 2.20 | Apache-2.0 |
| com.fasterxml.jackson.core:jackson-core | 2.20.1 | Apache-2.0 |
| com.fasterxml.jackson.core:jackson-databind | 2.20.1 | Apache-2.0 |
| com.fasterxml.jackson:jackson-bom | 2.20.1 | Apache-2.0 |
| com.fasterxml:classmate | 1.7.1 | Apache-2.0 |
| com.github.jai-imageio:jai-imageio-core | 1.4.0 | BSD-3-Clause |
| com.github.stephenc.jcip:jcip-annotations | 1.0-1 | Apache-2.0 |
| com.github.usefulness:webp-imageio | 0.11.0 | Apache-2.0 |
| com.google.zxing:core | 3.4.0 | Apache-2.0 |
| com.google.zxing:javase | 3.4.0 | Apache-2.0 |
| com.nimbusds:content-type | 2.3 | Apache-2.0 |
| com.nimbusds:lang-tag | 1.7 | Apache-2.0 |
| com.nimbusds:nimbus-jose-jwt | 10.4 | Apache-2.0 |
| com.nimbusds:oauth2-oidc-sdk | 11.26.1 | Apache-2.0 |
| com.sun.istack:istack-commons-runtime | 4.1.2 | EDL-1.0 |
| com.twelvemonkeys.common:common-image | 3.15.3 | BSD-3-Clause |
| com.twelvemonkeys.common:common-io | 3.15.3 | BSD-3-Clause |
| com.twelvemonkeys.common:common-lang | 3.15.3 | BSD-3-Clause |
| com.twelvemonkeys.imageio:imageio-core | 3.15.3 | BSD-3-Clause |
| com.twelvemonkeys.imageio:imageio-metadata | 3.15.3 | BSD-3-Clause |
| com.twelvemonkeys.imageio:imageio-webp | 3.15.3 | BSD-3-Clause |
| com.zaxxer:HikariCP | 7.0.2 | Apache-2.0 |
| commons-codec:commons-codec | 1.19.0 | Apache-2.0 |
| commons-logging:commons-logging | 1.3.5 | Apache-2.0 |
| dev.samstevens.totp:totp | 1.7.1 | MIT |
| io.lettuce:lettuce-core | 6.8.1.RELEASE | MIT |
| io.micrometer:micrometer-commons | 1.16.0 | Apache-2.0 |
| io.micrometer:micrometer-observation | 1.16.0 | Apache-2.0 |
| io.netty:netty-buffer | 4.2.7.Final | Apache-2.0 |
| io.netty:netty-codec-base | 4.2.7.Final | Apache-2.0 |
| io.netty:netty-codec-dns | 4.2.7.Final | Apache-2.0 |
| io.netty:netty-common | 4.2.7.Final | Apache-2.0 |
| io.netty:netty-handler | 4.2.7.Final | Apache-2.0 |
| io.netty:netty-resolver-dns | 4.2.7.Final | Apache-2.0 |
| io.netty:netty-resolver | 4.2.7.Final | Apache-2.0 |
| io.netty:netty-transport-native-unix-common | 4.2.7.Final | Apache-2.0 |
| io.netty:netty-transport | 4.2.7.Final | Apache-2.0 |
| io.projectreactor:reactor-core | 3.8.0 | Apache-2.0 |
| io.swagger.core.v3:swagger-annotations-jakarta | 2.2.47 | Apache-2.0 |
| jakarta.activation:jakarta.activation-api | 2.1.4 | EDL-1.0 |
| jakarta.annotation:jakarta.annotation-api | 3.0.0 | EPL-2.0, GPL-2.0 with Classpath |
| jakarta.inject:jakarta.inject-api | 2.0.1 | Apache-2.0 |
| jakarta.mail:jakarta.mail-api | 2.1.5 | EDL-1.0, EPL-2.0, GPL-2.0 with Classpath |
| jakarta.persistence:jakarta.persistence-api | 3.2.0 | EDL-1.0, EPL-2.0 |
| jakarta.transaction:jakarta.transaction-api | 2.0.1 | EPL-2.0, GPL-2.0 with Classpath |
| jakarta.validation:jakarta.validation-api | 3.1.1 | Apache-2.0 |
| jakarta.xml.bind:jakarta.xml.bind-api | 4.0.4 | EDL-1.0 |
| net.bytebuddy:byte-buddy | 1.17.8 | Apache-2.0 |
| net.minidev:accessors-smart | 2.6.0 | Apache-2.0 |
| net.minidev:json-smart | 2.6.0 | Apache-2.0 |
| org.antlr:antlr4-runtime | 4.13.2 | BSD-3-Clause |
| org.apache.logging.log4j:log4j-api | 2.25.2 | Apache-2.0 |
| org.apache.logging.log4j:log4j-to-slf4j | 2.25.2 | Apache-2.0 |
| org.apache.tomcat.embed:tomcat-embed-core | 11.0.14 | Apache-2.0 |
| org.apache.tomcat.embed:tomcat-embed-el | 11.0.14 | Apache-2.0 |
| org.apache.tomcat.embed:tomcat-embed-websocket | 11.0.14 | Apache-2.0 |
| org.aspectj:aspectjweaver | 1.9.25 | EPL-2.0 |
| org.attoparser:attoparser | 2.0.7.RELEASE | Apache-2.0 |
| org.checkerframework:checker-qual | 3.49.5 | MIT |
| org.eclipse.angus:angus-activation | 2.0.3 | EDL-1.0 |
| org.eclipse.angus:angus-mail | 2.0.5 | EDL-1.0, EPL-2.0, GPL-2.0 with Classpath |
| org.flywaydb:flyway-core | 11.14.1 | Apache-2.0 |
| org.glassfish.jaxb:jaxb-core | 4.0.6 | EDL-1.0 |
| org.glassfish.jaxb:jaxb-runtime | 4.0.6 | EDL-1.0 |
| org.glassfish.jaxb:txw2 | 4.0.6 | EDL-1.0 |
| org.hibernate.models:hibernate-models | 1.0.1 | Apache-2.0 |
| org.hibernate.orm:hibernate-core | 7.1.8.Final | Apache-2.0 |
| org.hibernate.validator:hibernate-validator | 9.0.1.Final | Apache-2.0 |
| org.jboss.logging:jboss-logging | 3.6.1.Final | Apache-2.0 |
| org.jetbrains.kotlin:kotlin-stdlib | 2.2.21 | Apache-2.0 |
| org.jetbrains:annotations | 13.0 | Apache-2.0 |
| org.jspecify:jspecify | 1.0.0 | Apache-2.0 |
| org.ow2.asm:asm | 9.7.1 | BSD-3-Clause |
| org.reactivestreams:reactive-streams | 1.0.4 | MIT-0 |
| org.slf4j:jul-to-slf4j | 2.0.17 | MIT |
| org.slf4j:slf4j-api | 2.0.17 | MIT |
| org.springframework.boot:spring-boot-autoconfigure | 4.0.0 | Apache-2.0 |
| org.springframework.boot:spring-boot-data-commons | 4.0.0 | Apache-2.0 |
| org.springframework.boot:spring-boot-data-jpa | 4.0.0 | Apache-2.0 |
| org.springframework.boot:spring-boot-data-redis | 4.0.0 | Apache-2.0 |
| org.springframework.boot:spring-boot-flyway | 4.0.0 | Apache-2.0 |
| org.springframework.boot:spring-boot-hibernate | 4.0.0 | Apache-2.0 |
| org.springframework.boot:spring-boot-http-converter | 4.0.0 | Apache-2.0 |
| org.springframework.boot:spring-boot-jackson | 4.0.0 | Apache-2.0 |
| org.springframework.boot:spring-boot-jdbc | 4.0.0 | Apache-2.0 |
| org.springframework.boot:spring-boot-jpa | 4.0.0 | Apache-2.0 |
| org.springframework.boot:spring-boot-mail | 4.0.0 | Apache-2.0 |
| org.springframework.boot:spring-boot-netty | 4.0.0 | Apache-2.0 |
| org.springframework.boot:spring-boot-persistence | 4.0.0 | Apache-2.0 |
| org.springframework.boot:spring-boot-security-oauth2-client | 4.0.0 | Apache-2.0 |
| org.springframework.boot:spring-boot-security | 4.0.0 | Apache-2.0 |
| org.springframework.boot:spring-boot-servlet | 4.0.0 | Apache-2.0 |
| org.springframework.boot:spring-boot-session-jdbc | 4.0.0 | Apache-2.0 |
| org.springframework.boot:spring-boot-session | 4.0.0 | Apache-2.0 |
| org.springframework.boot:spring-boot-sql | 4.0.0 | Apache-2.0 |
| org.springframework.boot:spring-boot-starter-jackson | 4.0.0 | Apache-2.0 |
| org.springframework.boot:spring-boot-starter-jdbc | 4.0.0 | Apache-2.0 |
| org.springframework.boot:spring-boot-starter-logging | 4.0.0 | Apache-2.0 |
| org.springframework.boot:spring-boot-starter-security | 4.0.0 | Apache-2.0 |
| org.springframework.boot:spring-boot-starter-tomcat-runtime | 4.0.0 | Apache-2.0 |
| org.springframework.boot:spring-boot-starter-tomcat | 4.0.0 | Apache-2.0 |
| org.springframework.boot:spring-boot-starter | 4.0.0 | Apache-2.0 |
| org.springframework.boot:spring-boot-thymeleaf | 4.0.0 | Apache-2.0 |
| org.springframework.boot:spring-boot-tomcat | 4.0.0 | Apache-2.0 |
| org.springframework.boot:spring-boot-transaction | 4.0.0 | Apache-2.0 |
| org.springframework.boot:spring-boot-validation | 4.0.0 | Apache-2.0 |
| org.springframework.boot:spring-boot-web-server | 4.0.0 | Apache-2.0 |
| org.springframework.boot:spring-boot-webmvc | 4.0.0 | Apache-2.0 |
| org.springframework.boot:spring-boot | 4.0.0 | Apache-2.0 |
| org.springframework.data:spring-data-commons | 4.0.0 | Apache-2.0 |
| org.springframework.data:spring-data-jpa | 4.0.0 | Apache-2.0 |
| org.springframework.data:spring-data-keyvalue | 4.0.0 | Apache-2.0 |
| org.springframework.data:spring-data-redis | 4.0.0 | Apache-2.0 |
| org.springframework.security:spring-security-config | 7.0.0 | Apache-2.0 |
| org.springframework.security:spring-security-core | 7.0.0 | Apache-2.0 |
| org.springframework.security:spring-security-crypto | 7.0.0 | Apache-2.0 |
| org.springframework.security:spring-security-oauth2-client | 7.0.0 | Apache-2.0 |
| org.springframework.security:spring-security-oauth2-core | 7.0.0 | Apache-2.0 |
| org.springframework.security:spring-security-oauth2-jose | 7.0.0 | Apache-2.0 |
| org.springframework.security:spring-security-web | 7.0.0 | Apache-2.0 |
| org.springframework.session:spring-session-core | 4.0.0 | Apache-2.0 |
| org.springframework.session:spring-session-jdbc | 4.0.0 | Apache-2.0 |
| org.springframework:spring-aop | 7.0.1 | Apache-2.0 |
| org.springframework:spring-aspects | 7.0.1 | Apache-2.0 |
| org.springframework:spring-beans | 7.0.1 | Apache-2.0 |
| org.springframework:spring-context-support | 7.0.1 | Apache-2.0 |
| org.springframework:spring-context | 7.0.1 | Apache-2.0 |
| org.springframework:spring-core | 7.0.1 | Apache-2.0 |
| org.springframework:spring-expression | 7.0.1 | Apache-2.0 |
| org.springframework:spring-jdbc | 7.0.1 | Apache-2.0 |
| org.springframework:spring-orm | 7.0.1 | Apache-2.0 |
| org.springframework:spring-oxm | 7.0.1 | Apache-2.0 |
| org.springframework:spring-tx | 7.0.1 | Apache-2.0 |
| org.springframework:spring-web | 7.0.1 | Apache-2.0 |
| org.springframework:spring-webmvc | 7.0.1 | Apache-2.0 |
| org.thymeleaf:thymeleaf-spring6 | 3.1.3.RELEASE | Apache-2.0 |
| org.thymeleaf:thymeleaf | 3.1.3.RELEASE | Apache-2.0 |
| org.unbescape:unbescape | 1.1.6.RELEASE | Apache-2.0 |
| org.yaml:snakeyaml | 2.5 | Apache-2.0 |
| redis.clients.authentication:redis-authx-core | 0.1.1-beta2 | MIT |
| tools.jackson.core:jackson-core | 3.0.2 | Apache-2.0 |
| tools.jackson.core:jackson-databind | 3.0.2 | Apache-2.0 |
| tools.jackson:jackson-bom | 3.0.2 | Apache-2.0 |
