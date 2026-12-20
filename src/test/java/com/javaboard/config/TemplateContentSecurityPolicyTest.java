package com.javaboard.config;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static com.javaboard.config.TemplatePolicy.SCRIPT_RULES;
import static com.javaboard.config.TemplatePolicy.TEMPLATE_RULES;
import static com.javaboard.config.TemplatePolicy.matches;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Pages are served with {@link SecurityConfig#CONTENT_SECURITY_POLICY} ({@code script-src 'self'; style-src 'self'}),
 * so the browser silently ignores inline scripts, inline styles and {@code on*} handlers. This scans every template
 * and admin script for them, and for assets not linked through Thymeleaf (which adds the content hash), with the rules
 * site repositories also use ({@link TemplatePolicy}).
 */
class TemplateContentSecurityPolicyTest {

    private static final Path TEMPLATES = Path.of("src/main/resources/templates");
    private static final Path ADMIN_SCRIPTS = Path.of("src/main/resources/static/admin");

    @Test
    void templatesHaveNoInlineScriptsStylesOrUnhashedAssets() {
        assertThat(TEMPLATES).isDirectory();
        assertThat(TemplatePolicy.templateViolations(TEMPLATES)).isEmpty();
    }

    @Test
    void adminScriptsDoNotGenerateInlineStylesOrHandlers() {
        assertThat(ADMIN_SCRIPTS).isDirectory();
        assertThat(TemplatePolicy.scriptViolations(ADMIN_SCRIPTS)).isEmpty();
    }

    @Test
    void theRulesCatchWhatTheyDescribe() {
        assertThat(matches(TEMPLATE_RULES, "<script>alert(1)</script>")).isTrue();
        assertThat(matches(TEMPLATE_RULES, "<script defer th:src=\"@{/admin/a.js}\"></script>")).isFalse();
        assertThat(matches(TEMPLATE_RULES, "<div style=\"color:red\">")).isTrue();
        assertThat(matches(TEMPLATE_RULES, "<button onclick=\"go()\">")).isTrue();
        assertThat(matches(TEMPLATE_RULES, "<link rel=\"stylesheet\" href=\"/admin/common-ui/admin.css\">")).isTrue();
        assertThat(matches(TEMPLATE_RULES, "<link rel=\"stylesheet\" th:href=\"@{/admin/common-ui/admin.css}\">")).isFalse();
        assertThat(matches(TEMPLATE_RULES, "<script th:src=\"@{x}\" src=\"https://cdn.example.com/x.js\"></script>")).isTrue();
        assertThat(matches(TEMPLATE_RULES, "<html th:attr=\"data-theme=${@siteTheme.current()}\">")).isTrue();
        assertThat(matches(TEMPLATE_RULES, "<p th:replace=\"~{f :: count('a', ${@limit.max()})}\"></p>")).isTrue();
        assertThat(matches(TEMPLATE_RULES, "<html th:with=\"t=${@siteTheme.current()}\" th:data-theme=\"${t}\">")).isFalse();
        assertThat(matches(TEMPLATE_RULES, "<a th:data-src=\"${phone} ? @{/site-footer}\">")).isFalse();
        assertThat(matches(SCRIPT_RULES, "row.innerHTML = '<td style=\"x\">'")).isTrue();
        assertThat(matches(SCRIPT_RULES, "button.addEventListener('click', go)")).isFalse();
        assertThat(TemplatePolicy.templateViolations(Path.of("no/such/folder"))).isEmpty();
    }
}
