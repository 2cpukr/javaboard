package com.javaboard.config.custom;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AdminThemeVariablesTest {

    @Test
    void onlyTheVariablesOfThemeRulesAreKept() {
        var css = AdminThemeVariables.variablesOf("""
                /* [data-theme="commented"] { --brand-600: red; } */
                html { font-size: 15px; }
                [data-theme="mysite"] {
                    --brand-600: #2e66d0; --jb-page: #ffffff;
                    --rounded-btn: 0.5rem;
                    display: none;
                    --bad: url(https://example.com/x.png);
                }
                [data-theme="mysite"] .bg-white { --brand-600: red; background: black; }
                @media (min-width: 1024px) { [data-theme="mysite"] { --brand-600: green; } }
                :root, [data-theme=other] { --jb-ink: rgb(10 20 30) }
                """);
        assertThat(css).isEqualTo("""
                [data-theme="mysite"]{--brand-600:#2e66d0;--jb-page:#ffffff;--rounded-btn:0.5rem;}
                :root,[data-theme=other]{--jb-ink:rgb(10 20 30);}
                """);
    }

    @Test
    void aStylesheetWithoutThemeVariablesGivesNothing() {
        assertThat(AdminThemeVariables.variablesOf("")).isEmpty();
        assertThat(AdminThemeVariables.variablesOf("body { color: red; } [data-theme=\"a\"] { color: red; }")).isEmpty();
    }
}
