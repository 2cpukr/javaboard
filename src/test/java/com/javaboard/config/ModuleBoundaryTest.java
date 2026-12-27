package com.javaboard.config;

import com.javaboard.support.SourceRules.Rule;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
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
 * empties every cached value once a setting is saved. No service packages import each other in a loop, however long; a board skin that
 * pays points lives in its own package ({@code service.qna}, {@code service.market}) and marketing reaches members by
 * the {@code MarketingSender} beans.
 */
class ModuleBoundaryTest {

    private static final Path MAIN_JAVA = Path.of("src/main/java/com/javaboard");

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

    /** Whether an account is an administrator is asked through AdminAccounts, outside authentication and admin. */
    @Test
    void otherFeaturesAskAboutAdministratorsThroughAdminAccounts() throws IOException {
        var rule = List.of(new Rule("reads administrator accounts directly (use AdminAccounts)",
                "^import com\\.javaboard\\.repository\\.security\\.AdminUserRepository;"));
        var found = violations(MAIN_JAVA.resolve("service"), ".java", rule).stream()
                .filter(line -> !line.contains("service/admin/")).toList();
        assertThat(found).isEmpty();
    }

    /** Settings are read through SettingCache (cached) or StoredSettings (read now); only the settings module saves them. */
    @Test
    void otherFeaturesReadSettingsThroughTheSettingsModule() throws IOException {
        var rule = List.of(new Rule("reads site settings directly (use SettingCache or StoredSettings)",
                "^import com\\.javaboard\\.repository\\.settings\\.SiteSettingRepository;"));
        var found = violations(MAIN_JAVA, ".java", rule).stream()
                .filter(line -> !line.contains("service/settings/") && !line.contains("initializer/settings/")
                        && !line.contains("repository/settings/")).toList();
        assertThat(found).isEmpty();
    }

    /** Spring's TransactionTemplate bean, or NewTransaction for a separate commit: no template made per class. */
    @Test
    void transactionTemplatesAreInjected() throws IOException {
        var rule = List.of(new Rule("makes its own TransactionTemplate (inject it, or NewTransaction)",
                "new TransactionTemplate\\("));
        var found = violations(MAIN_JAVA, ".java", rule).stream()
                .filter(line -> !line.contains("repository/common/NewTransaction.java")).toList();
        assertThat(found).isEmpty();
    }

    @Test
    void settingsAreCachedThroughTheSettingCache() throws IOException {
        var rule = List.of(new Rule("makes its own CachedSetting (use SettingCache)", "new CachedSetting<"));
        var found = violations(MAIN_JAVA, ".java", rule).stream()
                .filter(line -> !line.contains("service/settings/SettingCache.java")).toList();
        assertThat(found).isEmpty();
    }

    /** The inquiries know their skins and keep a skin that needs them (InquiryBoardSkin), so the two form no loop. */
    @Test
    void skinsDoNotKnowTheInquiries() throws IOException {
        assertThat(violations(MAIN_JAVA.resolve("service/board/skin"), ".java", List.of(
                new Rule("a skin that needs the inquiries belongs in service/board/inquiry",
                        "^import (static )?com\\.javaboard\\.service\\.board\\.inquiry\\.")))).isEmpty();
    }

    /** No loop of any length between service packages (a→b→a, a→b→c→a, ...): each feature can be read on its own. */
    @Test
    void servicePackagesFormNoLoop() throws IOException {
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
        assertThat(loop(imports)).isEmpty();
    }

    /** One loop among the packages (its packages in order, the first again at the end), or empty when there is none. */
    static List<String> loop(Map<String, Set<String>> imports) {
        var done = new TreeSet<String>();
        for (var start : imports.keySet()) {
            var path = new ArrayList<String>();
            var found = loopFrom(start, imports, path, new TreeSet<>(), done);
            if (!found.isEmpty()) {
                return found;
            }
        }
        return List.of();
    }

    private static List<String> loopFrom(String at, Map<String, Set<String>> imports, List<String> path,
                                         Set<String> onPath, Set<String> done) {
        if (onPath.contains(at)) {
            var loop = new ArrayList<>(path.subList(path.indexOf(at), path.size()));
            loop.add(at);
            return loop;
        }
        if (!done.add(at)) {
            return List.of();
        }
        path.add(at);
        onPath.add(at);
        for (var next : imports.getOrDefault(at, Set.of())) {
            var found = loopFrom(next, imports, path, onPath, done);
            if (!found.isEmpty()) {
                return found;
            }
        }
        path.removeLast();
        onPath.remove(at);
        return List.of();
    }

    @Test
    void theLoopCheckFindsLongLoops() {
        assertThat(loop(new TreeMap<>(Map.of("a", Set.of("b"), "b", Set.of("c"), "c", Set.of("a"))))).containsExactly("a", "b", "c", "a");
        assertThat(loop(new TreeMap<>(Map.of("a", Set.of("b"), "b", Set.of("a"))))).containsExactly("a", "b", "a");
        assertThat(loop(new TreeMap<>(Map.of("a", Set.of("b", "c"), "b", Set.of("c"))))).isEmpty();
    }

    @Test
    void theRulesCatchWhatTheyDescribe() {
        assertThat(matches(List.of(new Rule("", "new CachedSetting<")),
                "this.size = new CachedSetting<>(repository, KEY, parser, 10, ttl);")).isTrue();
        assertThat(matches(List.of(new Rule("", "^import com\\.javaboard\\.controller\\.")),
                "import com.javaboard.controller.board.AttachmentController;")).isTrue();
    }
}
