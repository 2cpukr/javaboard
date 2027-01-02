package com.javaboard.config;

import com.javaboard.support.SourceRules;
import com.javaboard.support.SourceRules.Rule;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static java.util.stream.Collectors.counting;
import static java.util.stream.Collectors.groupingBy;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * A form dialog of the admin pages asks before what was typed in it is lost (Esc, 닫기, another page), which
 * {@code adminDialogs} does for every one it opens (admin/common-ui/dialogs.js). Only the scripts listed here call
 * {@code showModal()} themselves, each for a dialog in which nothing waits to be saved.
 */
class AdminDialogRulesTest {

    private static final Path SCRIPTS = Path.of("src/main/resources/static/admin");
    private static final List<Rule> OPENING = List.of(new Rule("open it with adminDialogs.open(dialog)", "\\.showModal\\(\\)"));

    /** The script and how many dialogs it opens itself. */
    private static final Map<String, Long> THEMSELVES = Map.of(
            "banner-groups-ui/group-preview.js", 1L, // shows a group's banners
            "common-ui/dialogs.js", 3L, // adminDialogs: the form dialogs, the small boxes that only ask, and those with something to type
            "common-ui/acl.js", 1L, // open while the permissions are read, watched (adminDialogs.watch) from then on
            "boards-ui/boards.js", 1L, // what to copy, taken into the board's own dialog
            "mcp-ui/written.js", 1L, // only asks, for the number to delete
            "settings-ui/site-pictures.js", 1L, // a picture is saved as soon as it is chosen
            "mail-ui/mail.js", 1L, "marketing-ui/marketing-settings.js", 1L, "policies-ui/policies.js", 1L, // show a text
            "popups-ui/popup-preview.js", 1L); // shows the page's own preview larger

    @Test
    void formDialogsAreOpenedSoThatTheyAskBeforeClosing() throws IOException {
        var opened = SourceRules.violations(SCRIPTS, ".js", OPENING).stream()
                .collect(groupingBy(line -> line.substring(SCRIPTS.toString().length() + 1, line.indexOf(".js:") + 3), counting()));
        assertThat(opened).containsExactlyInAnyOrderEntriesOf(THEMSELVES);
    }
}
