package com.javaboard.config;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * On a menu the administrator may only view, the admin CSS hides the buttons and links that start a change by their
 * {@code data-manage} attribute (docs/FEATURES.md, 보기만 있는 메뉴). This finds such a button or link outside a dialog,
 * named {@code open-}, {@code edit-}, {@code delete-} and the like by its id or class, without the attribute.
 */
class AdminManageButtonsTest {

    private static final Path ADMIN_TEMPLATES = Path.of("src/main/resources/templates/admin");
    private static final Pattern TAG = Pattern.compile("<(?:button|a)\\b[^>]*>", Pattern.DOTALL);
    private static final Pattern DIALOG = Pattern.compile("<dialog\\b.*?</dialog>", Pattern.DOTALL);
    private static final Pattern NAMES = Pattern.compile("\\s(?:id|class)=\"([^\"]*)\"");
    private static final Pattern CHANGE = Pattern.compile("^(?:open|edit|delete|new|block|unblock|remove|add|create)-.*");
    /**
     * Shown on a view-only menu on purpose: the permission table opens read-only ({@code data-read-only}), and a popup's
     * edit page shows the popup with its form locked.
     */
    private static final Set<String> VIEWABLE = Set.of("edit-acl", "edit-popup");

    @Test
    void buttonsThatStartAChangeAreHiddenOnViewOnlyMenus() throws IOException {
        var missing = new ArrayList<String>();
        try (var files = Files.walk(ADMIN_TEMPLATES)) {
            for (var file : files.filter(path -> path.toString().endsWith(".html")).toList()) {
                missing.addAll(missing(ADMIN_TEMPLATES.relativize(file).toString(), Files.readString(file)));
            }
        }
        assertThat(missing).isEmpty();
    }

    @Test
    void theCheckFindsWhatItDescribes() {
        assertThat(missing("a", "<button type=\"button\" id=\"open-create\">추가</button>")).hasSize(1);
        assertThat(missing("a", "<button data-manage type=\"button\"\n class=\"delete-row x\">삭제</button>")).isEmpty();
        assertThat(missing("a", "<dialog id=\"d\"><button class=\"delete-confirm\">삭제</button></dialog>")).isEmpty();
        assertThat(missing("a", "<a class=\"edit-acl\">권한</a>")).isEmpty();
        assertThat(missing("a", "<a href=\"/admin/x\" class=\"view-row\">보기</a>")).isEmpty();
    }

    private static List<String> missing(String name, String html) {
        var dialogs = new ArrayList<int[]>();
        var dialog = DIALOG.matcher(html);
        while (dialog.find()) {
            dialogs.add(new int[] {dialog.start(), dialog.end()});
        }
        var found = new ArrayList<String>();
        var tag = TAG.matcher(html);
        while (tag.find()) {
            int at = tag.start();
            if (tag.group().contains("data-manage") || dialogs.stream().anyMatch(range -> range[0] <= at && at < range[1])) {
                continue;
            }
            var names = NAMES.matcher(tag.group());
            while (names.find()) {
                Arrays.stream(names.group(1).split("\\s+"))
                        .filter(token -> CHANGE.matcher(token).matches() && !VIEWABLE.contains(token)).findFirst()
                        .ifPresent(token -> found.add(name + ":" + (html.substring(0, at).split("\n", -1).length) + " " + token));
            }
        }
        return found;
    }
}
