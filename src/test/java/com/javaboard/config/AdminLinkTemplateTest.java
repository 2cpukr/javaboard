package com.javaboard.config;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A link on an admin screen to another menu, or from a list to the page of one row, opens in a new tab, so the work on
 * the screen stays (user requests 2027-01-02). Left as they are: the menu itself, the dashboard (only links), links
 * back, tabs of one screen and the other pages of the same menu. Links whose address only the server knows are not
 * seen here.
 */
class AdminLinkTemplateTest {

    private static final Path ADMIN = Path.of("src/main/resources/templates/admin");
    private static final Pattern COMMENT = Pattern.compile("<!--.*?-->", Pattern.DOTALL);
    private static final Pattern MENU = Pattern.compile("~\\{::main}, '([a-z0-9-]+)'\\)");
    private static final Pattern LINK = Pattern.compile("<a\\b(?:\"[^\"]*\"|[^\">])*>");
    private static final Pattern ADDRESS = Pattern.compile("href=\"[^\"]*?/admin/([a-z0-9-]+)(/(?:\\{|'))?");
    private static final Set<String> ONLY_LINKS = Set.of("dashboard.html", "error.html", "layout.html", "nav.html", "sign-in-parts.html");
    private static final List<String> STAYS = List.of("target=\"_blank\"", "aria-current", "admin-head-back", "data-close");

    @Test
    void linksToAnotherMenuOrToOneRowOpenInANewTab() throws IOException {
        var moving = new ArrayList<String>();
        int newTabs = 0;
        try (Stream<Path> files = Files.walk(ADMIN)) {
            for (var file : files.filter(path -> path.toString().endsWith(".html")).sorted().toList()) {
                if (ONLY_LINKS.contains(file.getFileName().toString())) {
                    continue;
                }
                var html = COMMENT.matcher(Files.readString(file)).replaceAll("");
                var menu = MENU.matcher(html);
                var own = menu.find() ? menu.group(1) : "";
                for (var link : LINK.matcher(html).results().map(found -> found.group()).toList()) {
                    var address = ADDRESS.matcher(link);
                    if (!address.find() || address.group(1).equals(own) && address.group(2) == null) {
                        continue;
                    }
                    if (STAYS.stream().noneMatch(link::contains)) {
                        moving.add(file.getFileName() + ": " + link);
                    } else if (link.contains("target=\"_blank\"")) {
                        newTabs++;
                    }
                }
            }
        }
        assertThat(moving).as("links to another menu or to one row need target=\"_blank\" rel=\"noopener\"").isEmpty();
        assertThat(newTabs).as("links found at all").isGreaterThan(30);
    }
}
