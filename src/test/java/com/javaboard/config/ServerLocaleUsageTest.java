package com.javaboard.config;

import com.javaboard.support.SourceRules.Rule;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import static com.javaboard.support.SourceRules.matches;
import static com.javaboard.support.SourceRules.violations;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The server's default locale must not change values that code or other programs read (keys, addresses, codes, file
 * names). A Turkish server lower-cases {@code "ARTICLES"} to {@code "artıcles"}, and an Arabic or Thai one writes
 * {@code String.format("%06d", n)} in its own digits (design review 06, {@code TotpCodes}). Text that people read
 * ({@code "%,d점"}) may follow the locale. This scans the application code for the machine-value forms; pass
 * {@code Locale.ROOT}.
 */
class ServerLocaleUsageTest {

    private static final Path MAIN_JAVA = Path.of("src/main/java");

    private static final List<Rule> RULES = List.of(
            new Rule("case change in the server locale (pass Locale.ROOT)", "\\.to(?:Lower|Upper)Case\\(\\s*\\)"),
            new Rule("zero-padded or hex number in the server locale (String.format(Locale.ROOT, ...))",
                    "String\\.format\\(\\s*\"[^\"]*%0?\\d*[xX]|String\\.format\\(\\s*\"[^\"]*%0\\d+d"
                            + "|\"[^\"]*%0?\\d*[xX][^\"]*\"\\.formatted\\(|\"[^\"]*%0\\d+d[^\"]*\"\\.formatted\\("),
            new Rule("decimal format in the server locale (give DecimalFormatSymbols for Locale.ROOT)",
                    "new\\s+(?:java\\.text\\.)?DecimalFormat\\(\\s*\"[^\"]*\"\\s*\\)"));

    @Test
    void machineValuesNeverFollowTheServerLocale() throws IOException {
        assertThat(violations(MAIN_JAVA, ".java", RULES)).isEmpty();
    }

    @Test
    void theRulesCatchWhatTheyDescribe() {
        assertThat(matches(RULES, "return name().toLowerCase();")).isTrue();
        assertThat(matches(RULES, "var key = value.strip().toUpperCase( );")).isTrue();
        assertThat(matches(RULES, "var code = String.format(\"%06d\", number);")).isTrue();
        assertThat(matches(RULES, "var hex = String.format(\"%02x\", b);")).isTrue();
        assertThat(matches(RULES, "var name = \"part_%04d\".formatted(n);")).isTrue();
        assertThat(matches(RULES, "var size = new DecimalFormat(\"#,##0.0\");")).isTrue();

        assertThat(matches(RULES, "return name().toLowerCase(Locale.ROOT);")).isFalse();
        assertThat(matches(RULES, "var code = String.format(Locale.ROOT, \"%06d\", number);")).isFalse();
        assertThat(matches(RULES, "return String.format(\"%,d\", points) + \"점\";")).isFalse();
        assertThat(matches(RULES, "var text = \"%,d자까지\".formatted(max);")).isFalse();
    }
}
