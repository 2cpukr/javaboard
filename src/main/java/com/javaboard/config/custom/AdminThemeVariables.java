package com.javaboard.config.custom;

import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * The colour variables of a site's own themes, for the admin pages. The admin pages follow the site theme
 * ({@code <html data-theme>}, admin.css), but never load a site's {@code custom.css}: it could restyle or hide parts of
 * an admin screen ({@link CustomFiles}). So only the custom properties ({@code --brand-600: #2e66d0;}) of its rules
 * whose selector is a theme alone ({@code [data-theme="id"]}) or {@code :root} are taken out of it, once at start-up,
 * and served as {@code /site-ui/admin-theme.css}. A variable can change a colour or a corner, nothing else; values that
 * load something ({@code url(}) or escape the declaration are dropped.
 */
@Component("adminThemeVariables")
public class AdminThemeVariables {

    public static final String PATH = "/site-ui/admin-theme.css";

    private static final Pattern COMMENT = Pattern.compile("/\\*.*?\\*/", Pattern.DOTALL);
    private static final String THEME = "(?:\\[data-theme=\"?[a-z0-9-]+\"?\\]|:root)";
    private static final Pattern RULE = Pattern.compile(
            "(?:^|\\})\\s*(" + THEME + "(?:\\s*,\\s*" + THEME + ")*)\\s*\\{([^{}]*)(?=\\})");
    private static final Pattern VARIABLE = Pattern.compile("(--[a-zA-Z0-9-]+)\\s*:\\s*([^;{}<>\\\\@]+?)\\s*(?:;|$)");

    private final String css;

    public AdminThemeVariables(CustomFiles customFiles) {
        this.css = variablesOf(customFiles.styleText());
    }

    /** The theme rules of this stylesheet with their custom properties only, one rule a line; empty when it has none. */
    static String variablesOf(String stylesheet) {
        var out = new StringBuilder();
        var rule = RULE.matcher(COMMENT.matcher(stylesheet).replaceAll(""));
        while (rule.find()) {
            var declarations = new StringBuilder();
            var variable = VARIABLE.matcher(rule.group(2));
            while (variable.find()) {
                if (!variable.group(2).toLowerCase(Locale.ROOT).contains("url(")) {
                    declarations.append(variable.group(1)).append(':').append(variable.group(2)).append(';');
                }
            }
            if (!declarations.isEmpty()) {
                out.append(rule.group(1).replaceAll("\\s+", "")).append('{').append(declarations).append("}\n");
            }
        }
        return out.toString();
    }

    public boolean present() {
        return !css.isEmpty();
    }

    public String css() {
        return css;
    }

    /** Changes with the contents, for the stylesheet's address (browsers may keep it). */
    public String version() {
        return Integer.toHexString(css.hashCode());
    }
}
