package com.javaboard.config;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A form of the admin pages sends everything it shows. Opened before something was saved in another tab or by another
 * administrator, it would put the older values back without a word, so it is saved by what looks first
 * (admin/common-ui/dialogs.js and api.js): {@code adminDialogs.editor} and {@code loaded}, and {@code adminApi.saveForm}
 * for a form of the page itself, which it knows by its id ({@code adminSettingForms.add} on a screen of several). Only what
 * is listed here is saved otherwise.
 */
class AdminSaveRulesTest {

    private static final Path SCRIPTS = Path.of("src/main/resources/static/admin");
    private static final Path TEMPLATES = Path.of("src/main/resources/templates/admin");
    private static final Pattern SAVES = Pattern.compile("method:[^,}\\n]*\"(?:PUT|PATCH)\"");
    /** They look first; a switch saves its one value. */
    private static final Pattern LOOKS_FIRST = Pattern.compile("(adminDialogs\\.(editor|loaded)|adminApi\\.(saveForm|switches)|adminSettingForms\\.add)$");

    /** The script and how many things it saves another way. */
    private static final Map<String, Integer> OTHERWISE = new TreeMap<>(Map.ofEntries(
            // One value, or one step, saved as soon as it is pressed.
            Map.entry("common-ui/api.js", 1), // up and down
            Map.entry("common-ui/groups.js", 3), // a group's name; up and down; a thing's place
            Map.entry("menus-ui/menus.js", 2), // hidden; a group's place
            Map.entry("banner-slots-ui/banner-slots.js", 1),
            Map.entry("banners-ui/banner-places.js", 1), // a place added to a group
            Map.entry("boards-ui/board-notices.js", 2), // notice or secret; 전체 공지 해제 and 수정 (adminDialogs.editor)
            Map.entry("collection-ui/site-collections.js", 1), // who looks after it
            Map.entry("reports-ui/reports.js", 1),
            Map.entry("members-ui/block.js", 1),
            // They look for themselves (adminApi.requireSame, requireDrawn).
            Map.entry("common-ui/acl.js", 1), Map.entry("menus-ui/permissions.js", 1), Map.entry("settings-ui/settings.js", 1),
            Map.entry("settings-file-ui/settings-file.js", 1), // sent with the mark of what was shown (SettingsFileService)
            Map.entry("member-levels-ui/member-levels.js", 1), // the highest level
            Map.entry("policies-ui/policies.js", 3), // the draft; 사용 (one value); the ways to receive marketing
            Map.entry("popups-ui/popup-edit.js", 1),
            // Only what was changed is sent, with what was there before (MemberEditMerge).
            Map.entry("members-ui/members.js", 3), Map.entry("members-ui/member-profile.js", 1), Map.entry("members-ui/member-account.js", 1)));

    /** The template and how many forms without an id it has: single choices, saved at once by the scripts above. */
    private static final Map<String, Integer> WITHOUT_AN_ID = Map.of("badges.html", 1, "banner-slots.html", 3,
            "minigame-vote-questions.html", 1);

    @Test
    void whatIsSavedOverIsLookedAtFirst() throws IOException {
        var otherwise = new TreeMap<String, Integer>();
        for (var script : files(SCRIPTS, ".js")) {
            var text = Files.readString(script);
            var code = withoutTexts(text);
            for (var save : SAVES.matcher(text).results().toList()) {
                if (callsAround(code, save.start()).stream().noneMatch(call -> LOOKS_FIRST.matcher(call).find())) {
                    otherwise.merge(SCRIPTS.relativize(script).toString().replace('\\', '/'), 1, Integer::sum);
                }
            }
        }
        assertThat(otherwise).as("saves (PUT, PATCH) that do not look first whether the values are still the ones shown")
                .containsExactlyEntriesOf(OTHERWISE);
    }

    /** {@code saveForm} finds what the server draws now by the form's id. */
    @Test
    void theFormsOfAPageHaveAnId() throws IOException {
        var dialogs = Pattern.compile("<dialog\\b.*?</dialog>|<!--.*?-->", Pattern.DOTALL);
        var form = Pattern.compile("<form\\b(?![^>]*(?:\\bid=|action=|th:replace))[^>]*>");
        var found = new TreeMap<String, Integer>();
        for (var template : files(TEMPLATES, ".html")) {
            int without = (int) form.matcher(dialogs.matcher(Files.readString(template)).replaceAll("")).results().count();
            if (without > 0) {
                found.put(TEMPLATES.relativize(template).toString(), without);
            }
        }
        assertThat(found).as("forms sent by a script that have no id").containsExactlyInAnyOrderEntriesOf(WITHOUT_AN_ID);
    }

    private static List<Path> files(Path root, String ending) throws IOException {
        try (var files = Files.walk(root)) {
            return files.filter(file -> file.toString().endsWith(ending)).sorted().toList();
        }
    }

    /** The script with its comments and texts blanked out, every other character where it was. */
    private static String withoutTexts(String script) {
        var text = Pattern.compile("//[^\\n]*|/\\*.*?\\*/|\"(?:\\\\.|[^\"\\\\\\n])*\"|'(?:\\\\.|[^'\\\\\\n])*'|`(?:\\\\.|[^`\\\\])*`", Pattern.DOTALL);
        return text.matcher(script).replaceAll(match -> " ".repeat(length(match)));
    }

    private static int length(MatchResult match) {
        return match.end() - match.start();
    }

    /** The names of the functions whose parentheses the place is in, from the inside out. */
    private static List<String> callsAround(String code, int place) {
        var calls = new ArrayList<String>();
        int closed = 0;
        for (int at = place - 1; at >= 0; at--) {
            if (code.charAt(at) == ')') {
                closed++;
            } else if (code.charAt(at) == '(' && closed-- == 0) {
                closed = 0;
                calls.add(Pattern.compile("[\\w.]*$").matcher(code.substring(Math.max(0, at - 80), at)).results().findFirst()
                        .map(MatchResult::group).orElse(""));
            }
        }
        return calls;
    }
}
