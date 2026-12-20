package com.javaboard.config;

import com.javaboard.support.SourceRules.Rule;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;

import static com.javaboard.support.SourceRules.matches;
import static com.javaboard.support.SourceRules.violations;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Module boundaries that the code keeps (AGENTS.md "3"): services do not reach into the web layer, member accounts are
 * read through the member module ({@code MemberRecords}), and settings are read through {@code SettingCache}, which
 * empties every cached value once a setting is saved. No two service packages import each other beyond the pairs
 * already known ({@link #KNOWN_CYCLES}, to untangle later); a board skin that pays points lives in its own package
 * ({@code service.qna}, {@code service.market}) and marketing reaches members by the {@code MarketingSender} beans.
 */
class ModuleBoundaryTest {

    private static final Path MAIN_JAVA = Path.of("src/main/java/com/javaboard");

    /** Service packages that still import each other (docs/prompts/README.md "2"); none may be added. */
    private static final Set<String> KNOWN_CYCLES = Set.of("app-member", "audit-board", "audit-member", "audit-settings",
            "board-editor", "board-notification", "board-popular", "mail-member");

    private static final Pattern SERVICE_IMPORT = Pattern.compile("^import com\\.javaboard\\.service\\.([a-z]+)\\.");

    @Test
    void servicesDoNotImportControllers() throws IOException {
        assertThat(violations(MAIN_JAVA.resolve("service"), ".java",
                List.of(new Rule("service imports a controller", "^import com\\.javaboard\\.controller\\.")))).isEmpty();
    }

    /** Authentication, administrator accounts and the point balance (a column of the account) keep their own queries. */
    @Test
    void otherFeaturesReadMembersThroughTheMemberModule() throws IOException {
        var rule = List.of(new Rule("reads member accounts directly (use MemberRecords)",
                "^import com\\.javaboard\\.repository\\.member\\.UserRepository;"));
        var allowed = List.of("service/member/", "service/point/", "service/admin/");
        var found = violations(MAIN_JAVA.resolve("service"), ".java", rule).stream()
                .filter(line -> allowed.stream().noneMatch(line::contains)).toList();
        assertThat(found).isEmpty();
    }

    @Test
    void settingsAreCachedThroughTheSettingCache() throws IOException {
        var rule = List.of(new Rule("makes its own CachedSetting (use SettingCache)", "new CachedSetting<"));
        var found = violations(MAIN_JAVA, ".java", rule).stream()
                .filter(line -> !line.contains("service/settings/SettingCache.java")).toList();
        assertThat(found).isEmpty();
    }

    @Test
    void servicePackagesDoNotImportEachOther() throws IOException {
        Map<String, Set<String>> imports = new TreeMap<>();
        var services = MAIN_JAVA.resolve("service");
        try (var files = Files.walk(services)) {
            for (var file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
                var relative = services.relativize(file);
                if (relative.getNameCount() < 2) {
                    continue;
                }
                var from = relative.getName(0).toString();
                for (var line : Files.readAllLines(file)) {
                    var match = SERVICE_IMPORT.matcher(line);
                    if (match.find() && !match.group(1).equals(from)) {
                        imports.computeIfAbsent(from, key -> new TreeSet<>()).add(match.group(1));
                    }
                }
            }
        }
        var cycles = new TreeSet<String>();
        imports.forEach((from, targets) -> targets.stream()
                .filter(to -> from.compareTo(to) < 0 && imports.getOrDefault(to, Set.of()).contains(from))
                .forEach(to -> cycles.add(from + "-" + to)));
        assertThat(cycles).isSubsetOf(KNOWN_CYCLES);
    }

    @Test
    void theRulesCatchWhatTheyDescribe() {
        assertThat(matches(List.of(new Rule("", "new CachedSetting<")),
                "this.size = new CachedSetting<>(repository, KEY, parser, 10, ttl);")).isTrue();
        assertThat(matches(List.of(new Rule("", "^import com\\.javaboard\\.controller\\.")),
                "import com.javaboard.controller.board.AttachmentController;")).isTrue();
    }
}
