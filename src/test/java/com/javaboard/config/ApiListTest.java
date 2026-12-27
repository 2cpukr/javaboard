package com.javaboard.config;

import com.javaboard.security.menu.AdminMenu;
import com.javaboard.security.menu.AdminMenuRegistry;
import com.javaboard.support.SiteAddresses;
import com.javaboard.support.SiteAddresses.Address;
import com.javaboard.support.VisitorAccessTestSupport;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.method.HandlerMethod;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.TreeSet;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

/**
 * docs/API.md lists every address that answers something other than a page, with the permission it needs: the admin
 * menu its table stands under, or whether one signs in. A new, removed or moved address fails here until the list says so.
 */
class ApiListTest extends WebIntegrationTest {

    private static final Path LIST = Path.of("docs/API.md");
    private static final Pattern ROW = Pattern.compile("^\\| `([A-Z]+ /[^`]*)` \\| ([^|]+) \\|(?: ([^|]+) \\|)?$");
    private static final String SIGN_IN = "로그인";

    @Autowired
    private ApplicationContext context;

    @Autowired
    private AdminMenuRegistry menus;

    @Test
    void theListIsWhatTheSiteAnswers() throws Exception {
        var listed = new TreeSet<String>();
        var heading = "";
        for (var line : Files.readAllLines(LIST)) {
            var row = ROW.matcher(line);
            if (line.startsWith("#")) {
                heading = line.replaceFirst("^#+ ", "");
            } else if (row.matches()) {
                var needs = row.group(3) == null ? heading : row.group(3).equals(SIGN_IN) ? SIGN_IN : "";
                assertThat(listed.add(entry(row.group(1), needs))).as("listed twice: " + line).isTrue();
            }
        }
        var answered = new TreeSet<String>();
        SiteAddresses.handlers(context).forEach((address, handlers) -> {
            if (address.pattern().startsWith("/api/") || handlers.stream().anyMatch(ApiListTest::answersData)) {
                answered.add(entry(address.toString(), needs(address, handlers.getFirst())));
            }
        });
        var missing = new TreeSet<>(answered);
        missing.removeAll(listed);
        listed.removeAll(answered);
        assertSoftly(both -> {
            both.assertThat(missing).as("answered, but not in docs/API.md (address -> its menu's heading, or 로그인)").isEmpty();
            both.assertThat(listed).as("in docs/API.md, but not answered or with another permission").isEmpty();
        });
    }

    private static String entry(String address, String needs) {
        return needs.isEmpty() ? address : address + " -> " + needs;
    }

    private static boolean answersData(HandlerMethod handler) {
        return AnnotatedElementUtils.hasAnnotation(handler.getMethod(), ResponseBody.class)
                || AnnotatedElementUtils.hasAnnotation(handler.getBeanType(), ResponseBody.class);
    }

    /** An admin address: the heading of its menu's table. Others: {@link #SIGN_IN}, or empty when open to visitors. */
    private String needs(Address address, HandlerMethod handler) {
        if (!address.admin()) {
            return VisitorAccessTestSupport.open(address) ? "" : SIGN_IN;
        }
        var menu = menus.menuOf(handler.getBeanType()).orElseThrow().value();
        if (menu.equals(AdminMenu.CHECKED_BY_SERVICE)) {
            return "여러 메뉴에서 함께 씀";
        }
        return menus.label(menu) + " (`" + menu + "`" + (menus.superAdminOnly(menu) ? ", 최고 관리자만" : "") + ")";
    }
}
