package com.javaboard.config;

import org.springframework.boot.diagnostics.AbstractFailureAnalyzer;
import org.springframework.boot.diagnostics.FailureAnalysis;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.util.StringUtils;

/**
 * Stops the start, and says why, when no database is set ({@code SPRING_DATASOURCE_URL}). Without this Spring Boot would
 * start on an empty in-memory H2 database (the jar carries H2 for javaboard-start.sh --prepare), and a server that lost
 * its settings would look like a site with everything gone. Added in main, before any bean is made; the tests set
 * their own database and do not go through main.
 */
public class DatabaseSettings implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    /** Spring sets it while the beans are worked out at the build (processAot), which needs no database. */
    private static final String AT_THE_BUILD = "spring.aot.processing";

    @Override
    public void initialize(ConfigurableApplicationContext context) {
        if (!Boolean.getBoolean(AT_THE_BUILD)) {
            check(context.getEnvironment());
        }
    }

    static void check(Environment environment) {
        if (!StringUtils.hasText(environment.getProperty("spring.datasource.url"))) {
            throw new MissingException();
        }
    }

    static class MissingException extends RuntimeException {
        MissingException() {
            super("SPRING_DATASOURCE_URL is not set");
        }
    }

    /** What the console says instead of a stack trace (META-INF/spring.factories). */
    static class Analyzer extends AbstractFailureAnalyzer<MissingException> {
        @Override
        protected FailureAnalysis analyze(Throwable rootFailure, MissingException cause) {
            return new FailureAnalysis("""
                    DB 설정(SPRING_DATASOURCE_URL)이 없어 켜지 않았습니다. 데이터는 그대로입니다.""", """
                    PostgreSQL 주소, 계정, 비밀번호를 넣고 다시 켜세요(INSTALL.md "4. 환경 설정").
                    - ./gradlew bootRun: 명령을 실행한 폴더의 .env에 SPRING_DATASOURCE_ 세 줄이 있는지 확인하세요.
                    - java -jar: .env를 저절로 읽지 않습니다. systemd 서비스의 EnvironmentFile로 넣으세요(INSTALL.md "8.3").""",
                    cause);
        }
    }
}
