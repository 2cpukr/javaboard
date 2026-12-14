package com.javaboard.config;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Permission rules are changed only through {@code AclRuleStore}, which forgets the rules it keeps in memory; a change
 * made straight through the repository would leave old rules in use until the cache time runs out.
 */
class AclRuleWritesTest {

    private static final Path MAIN_JAVA = Path.of("src/main/java");
    private static final Pattern WRITE = Pattern.compile(
            "\\b(?!ruleStore\\b)\\w+\\.(replaceDefaultAllow|deleteBySubject|deleteByResource)\\(");
    private static final Pattern REPOSITORY_WRITE = Pattern.compile(
            "AclPolicyRepository\\b[\\s\\S]*?\\b(rules|policies|repository)\\.(save|saveAll|delete|deleteAll\\w*)\\(");

    @Test
    void onlyTheRuleStoreChangesRules() throws IOException {
        try (Stream<Path> files = Files.walk(MAIN_JAVA)) {
            var offenders = files.filter(path -> path.toString().endsWith(".java"))
                    .filter(path -> !path.endsWith("AclRuleStore.java") && !path.endsWith("AclPolicyRepository.java"))
                    .filter(path -> {
                        var text = read(path);
                        return (text.contains("AclPolicyRepository") && WRITE.matcher(text).find())
                                || REPOSITORY_WRITE.matcher(text).find();
                    })
                    .map(Path::toString).toList();
            assertThat(offenders).isEmpty();
        }
    }

    private static String read(Path path) {
        try {
            return Files.readString(path);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
