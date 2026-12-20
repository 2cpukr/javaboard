package com.javaboard.config;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * What the Content-Security-Policy ({@link SecurityConfig#CONTENT_SECURITY_POLICY}: {@code script-src 'self';
 * style-src 'self'}) silently breaks in a template or a script: inline scripts, inline styles, {@code on*} handlers,
 * assets not linked through Thymeleaf (no content hash) and outside scripts; also a bean read where Thymeleaf's
 * restricted expressions refuse it (th:attr, th:data-*, fragment parameters). javaboard's own test checks its templates
 * with these rules, and a site repository checks its {@code custom/} folder the same way (DEVELOPMENT.md "4"):
 * <pre>{@code assertThat(TemplatePolicy.templateViolations(Path.of("custom/templates"))).isEmpty();}</pre>
 * Not used at run time.
 */
public final class TemplatePolicy {

    /** A forbidden pattern (case-insensitive regex) and what to say when it is found. */
    public record Rule(String description, String regex) {
        public Pattern pattern() {
            return Pattern.compile(regex, Pattern.CASE_INSENSITIVE);
        }
    }

    /** Rules for {@code .html} templates. */
    public static final List<Rule> TEMPLATE_RULES = List.of(
            new Rule("inline <script> (use th:src to a file under static/)", "<script(?![^>]*\\bth:src=)[^>]*>"),
            new Rule("<style> element (add classes instead)", "<style\\b"),
            new Rule("style attribute", "\\s(?:th:)?style="),
            new Rule("on* event handler attribute (bind it in the page script)", "\\s(?:th:)?on[a-z]+="),
            new Rule("asset not linked with th:src/th:href (no content hash)", "\\s(?:src|href)=\"/[^\"]*\\.(?:css|js)\""),
            new Rule("external script or stylesheet", "<(?:script|link)\\b[^>]*(?:src|href)=\"(?:https?:)?//"),
            new Rule("bean (@name) in th:attr, th:data-* or fragment parameters (Thymeleaf 3.1.7 refuses it with a 500;"
                    + " read it into th:with first)",
                    "\\sth:(?:attr|data-[a-z-]+|replace|insert)=\"[^\"]*\\$\\{[^}\"]*@[a-z]"));

    /** Rules for {@code .js} scripts that build HTML. */
    public static final List<Rule> SCRIPT_RULES = List.of(
            new Rule("style attribute in generated HTML (set classes instead)", "\\sstyle=[\"']"),
            new Rule("on* handler in generated HTML (use addEventListener)", "\\son[a-z]+=[\"']"),
            new Rule("eval or string code", "\\beval\\(|new Function\\("));

    private TemplatePolicy() {
    }

    /** Every line of the {@code .html} files under {@code root} that breaks a rule; none when the folder is not there. */
    public static List<String> templateViolations(Path root) {
        return violations(root, ".html", TEMPLATE_RULES);
    }

    /** Every line of the {@code .js} files under {@code root} that breaks a rule; none when the folder is not there. */
    public static List<String> scriptViolations(Path root) {
        return violations(root, ".js", SCRIPT_RULES);
    }

    /** Whether a piece of text breaks one of the rules. */
    public static boolean matches(List<Rule> rules, String text) {
        return rules.stream().anyMatch(rule -> rule.pattern().matcher(text).find());
    }

    /** Every line under the root (files ending in the extension) that matches a rule, as "file:line rule: text". */
    public static List<String> violations(Path root, String extension, List<Rule> rules) {
        var found = new ArrayList<String>();
        if (!Files.isDirectory(root)) {
            return found;
        }
        try (Stream<Path> files = Files.walk(root)) {
            for (var file : files.filter(path -> path.toString().endsWith(extension)).sorted().toList()) {
                var lines = Files.readAllLines(file);
                for (int i = 0; i < lines.size(); i++) {
                    for (var rule : rules) {
                        if (rule.pattern().matcher(lines.get(i)).find()) {
                            found.add(file + ":" + (i + 1) + " " + rule.description() + ": " + lines.get(i).strip());
                        }
                    }
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return found;
    }
}
