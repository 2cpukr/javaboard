package com.javaboard.trial;

import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;

/**
 * The trial: {@code java -jar javaboard.jar} with no database settings runs on an H2 file in the run folder
 * ({@code javaboard-trial.mv.db}), open to this computer only, and asks for the first super administrator
 * ({@link TrialWelcome}), so a downloaded jar can be tried without PostgreSQL. Administrators sign in without OTP
 * as on any new install (security.admin_otp_required is off until an administrator turns it on). Never with database settings
 * ({@code SPRING_DATASOURCE_URL} and the like), a {@code .env} file in the run folder, the {@code prod} profile, or outside a jar ({@code bootRun}, tests):
 * a server that lost its settings stops as before instead of quietly running on the trial file. The site shows a
 * notice on every page ({@code fragments/trial}). Unsupported on H2 and left as they are: two-letter search
 * (pg_bigm) and the monthly partition clean-up.
 * Removing it: package-info.java.
 */
@Component("trialMode")
public class TrialMode {

    public static final String PROPERTY = "javaboard.trial.enabled";
    static final String FILE = "javaboard-trial";

    private final Environment environment;

    public TrialMode(Environment environment) {
        this.environment = environment;
    }

    /** Whether this run is the trial (pages show the notice). */
    public boolean enabled() {
        return environment.getProperty(PROPERTY, Boolean.class, false);
    }

    /** The address of this run's site, for the console. */
    public String siteUrl() {
        String host = environment.getProperty("server.address", "localhost");
        return "http://" + ("127.0.0.1".equals(host) ? "localhost" : host) + ":"
                + environment.getProperty("local.server.port", environment.getProperty("server.port", "8080"));
    }

    /**
     * Whether a run with these arguments, environment variables and system properties is the trial; never beside a
     * {@code .env} file, which means the site was set up for PostgreSQL (INSTALL.md "4").
     */
    static boolean applies(String[] args, Map<String, String> env, Properties system, boolean envFile) {
        return !envFile && runningFromJar(system)
                && !given("spring.datasource.url", "SPRING_DATASOURCE_URL", args, env, system)
                && !given("spring.profiles.active", "SPRING_PROFILES_ACTIVE", args, env, system, "prod");
    }

    /** Turns this run into the trial when it applies; the console says so. Called from main only. */
    public static void startIfApplies(String[] args) {
        if (!applies(args, System.getenv(), System.getProperties(), Files.exists(Path.of(".env")))) {
            return;
        }
        // System properties, so they win over application.yml's PostgreSQL defaults; a --server.address=... argument
        // still wins over them (to open the trial to other computers).
        properties().forEach(System::setProperty);
        System.out.println("""
                =================================================================
                 javaboard 체험판으로 켭니다 (DB 설정이 없어서)
                 - 데이터는 이 폴더의 %s.mv.db 파일 하나에 저장돼요.
                 - 체험용이에요. 실제 운영은 PostgreSQL로 하세요(INSTALL.md).
                =================================================================""".formatted(FILE));
    }

    static Map<String, String> properties() {
        Map<String, String> properties = new LinkedHashMap<>();
        properties.put(PROPERTY, "true");
        // PostgreSQL mode, as FlywayMigrationTest runs the real migrations; db/vendor/h2 does not exist, so the
        // PostgreSQL-only partitions are left out.
        properties.put("spring.datasource.url", "jdbc:h2:file:./" + FILE
                + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH");
        properties.put("spring.datasource.username", "sa");
        properties.put("spring.datasource.password", "");
        properties.put("server.address", "127.0.0.1");
        return properties;
    }

    private static boolean runningFromJar(Properties system) {
        String classPath = system.getProperty("java.class.path", "");
        return classPath.endsWith(".jar") && !classPath.contains(File.pathSeparator);
    }

    private static boolean given(String property, String variable, String[] args, Map<String, String> env,
                                 Properties system, String... onlyThese) {
        String value = Arrays.stream(args).filter(arg -> arg.startsWith("--" + property + "="))
                .map(arg -> arg.substring(property.length() + 3)).findFirst()
                .orElseGet(() -> system.getProperty(property, env.getOrDefault(variable, "")));
        if (value.isBlank()) {
            return false;
        }
        return onlyThese.length == 0 || Arrays.stream(value.split(",")).map(String::strip)
                .anyMatch(Arrays.asList(onlyThese)::contains);
    }
}
