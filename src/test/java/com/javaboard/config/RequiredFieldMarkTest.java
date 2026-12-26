package com.javaboard.config;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Required fields are marked with a small red * after their label ({@code fragments/form :: requiredMark}), and a form
 * that has any explains it ({@code fragments/form :: requiredNote}, in a dialog through {@code admin/dialogs ::
 * requiredActions}, {@code sayingActions} or {@code warningActions}). Site forms get both through the {@code field}
 * fragment; this checks the hand-written admin forms: every control with {@code required} has the mark in the label just
 * before it. The sign-in page is left out: its two fields are obviously both needed, and login forms are not marked by
 * convention. Optional fields carry no mark and no "(선택)" label either: one convention, the * on required fields, so a
 * field without it is optional.
 */
class RequiredFieldMarkTest {

    private static final Path ADMIN_TEMPLATES = Path.of("src/main/resources/templates/admin");
    private static final Pattern FORM = Pattern.compile("<form\\b.*?</form>", Pattern.DOTALL);
    private static final Pattern REQUIRED_CONTROL =
            Pattern.compile("<(?:input|select|textarea)\\b[^>]*\\brequired\\b[^>]*>", Pattern.DOTALL);
    private static final String MARK = "fragments/form :: requiredMark";
    private static final String NOTE = "fragments/form :: requiredNote";
    private static final String PAGE_ACTIONS = "class=\"admin-page-actions\"";
    private static final List<String> NOTED_ACTIONS =
            List.of("admin/dialogs :: requiredActions", "admin/dialogs :: sayingActions", "admin/dialogs :: warningActions");
    private static final String OPTIONAL_LABEL = "(선택)";

    @Test
    void everyRequiredAdminFieldIsMarkedAndItsFormExplainsTheMark() throws IOException {
        var problems = new ArrayList<String>();
        int checked = 0;
        try (Stream<Path> files = Files.walk(ADMIN_TEMPLATES)) {
            for (var file : files.filter(path -> path.toString().endsWith(".html"))
                    .filter(path -> !path.getFileName().toString().equals("login.html")).sorted().toList()) {
                var html = Files.readString(file);
                if (html.contains(OPTIONAL_LABEL)) {
                    problems.add(file + ": optional fields are shown by the missing *, not by " + OPTIONAL_LABEL);
                }
                var forms = FORM.matcher(html);
                while (forms.find()) {
                    var form = forms.group();
                    var controls = REQUIRED_CONTROL.matcher(form);
                    boolean hasRequired = false;
                    int labelEnd = 0;
                    while (controls.find()) {
                        hasRequired = true;
                        checked++;
                        // The label text sits between the previous control and this one.
                        var before = form.substring(labelEnd, controls.start());
                        if (!before.contains(MARK)) {
                            problems.add(file + ": no required mark before " + controls.group().strip().split("\\s+")[1]);
                        }
                        labelEnd = controls.end();
                    }
                    // The buttons of a form that is a page of its own are a bar below it, with the note.
                    int bar = html.indexOf(PAGE_ACTIONS, forms.end());
                    boolean noted = form.contains(NOTE) || NOTED_ACTIONS.stream().anyMatch(form::contains)
                            || bar >= 0 && html.indexOf(NOTE, bar) >= 0;
                    if (hasRequired && !noted) {
                        problems.add(file + ": a form with required fields has no requiredNote");
                    }
                }
            }
        }
        assertThat(checked).as("required admin fields found").isGreaterThanOrEqualTo(13);
        assertThat(problems).isEmpty();
    }
}
