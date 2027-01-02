package com.javaboard.controller.admin.menu;

import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.menu.AdminMenuGroupRepository;
import com.javaboard.repository.menu.AdminMenuPositionRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.security.menu.AdminMenuRegistry;
import com.javaboard.service.admin.menu.AdminMenuLayoutChangedEvent;
import com.javaboard.service.admin.menu.AdminMenuPlacement;
import com.javaboard.support.WebIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Map;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The admin sidebar in groups: menus start in their declared groups (dashboard above them), super administrators
 * arrange groups and menus on 메뉴 관리, every administrator's sidebar follows it with only the menus they may open,
 * and 관리자 관리 sets each administrator's menus in the same groups. Places are restored after each test (shared
 * context); groups made here start with "배치".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AdminMenuLayoutTest extends WebIntegrationTest {

    private static final String PASSWORD = "Layout!pass1";

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private AdminMenuGroupRepository groups;

    @Autowired
    private AdminMenuPositionRepository positions;

    @Autowired
    private AdminMenuRegistry registry;

    @Autowired
    private AdminMenuPlacement placement;

    @Autowired
    private TransactionTemplate transactions;

    @Autowired
    private ApplicationEventPublisher events;

    private AdminUser reader;
    private List<Map<String, Object>> savedPlaces;

    @BeforeAll
    void seedAccounts() {
        admin("layout-super", AdminRole.SUPER_ADMIN);
        reader = admin("layout-reader", AdminRole.ADMIN);
    }

    @BeforeEach
    void rememberPlaces() {
        savedPlaces = jdbcTemplate.queryForList("SELECT menu_key, group_id, sort_order, hidden FROM admin_menu_positions");
    }

    @AfterEach
    void restorePlaces() {
        // Starting over makes the groups anew: the saved places point to the old ones, but the arrangement is the same.
        if (savedPlaces.stream().anyMatch(place -> place.get("group_id") != null
                && !groups.existsById(((Number) place.get("group_id")).longValue()))) {
            savedPlaces = List.of();
        }
        for (var place : savedPlaces) {
            jdbcTemplate.update("UPDATE admin_menu_positions SET group_id = ?, sort_order = ?, hidden = ? WHERE menu_key = ?",
                    place.get("group_id"), place.get("sort_order"), place.get("hidden"), place.get("menu_key"));
        }
        jdbcTemplate.update("DELETE FROM admin_menu_groups WHERE name LIKE '배치%'");
        jdbcTemplate.update("DELETE FROM acl_policies WHERE subject_type = 'ADMIN' AND subject_key = ?", String.valueOf(reader.getId()));
        events.publishEvent(new AdminMenuLayoutChangedEvent());
    }

    private AdminUser admin(String username, AdminRole role) {
        return adminUserRepository.save(new AdminUser(userRepository.save(
                new User(username, passwordEncoder.encode(PASSWORD))), role));
    }

    private String page(String username, String path) throws Exception {
        var client = browser();
        login(client, username, PASSWORD);
        var response = get(client, path);
        assertThat(response.statusCode()).as(path).isEqualTo(200);
        return response.body();
    }

    private int status(String username, String path) throws Exception {
        var client = browser();
        login(client, username, PASSWORD);
        return get(client, path).statusCode();
    }

    private String sidebar(String username) throws Exception {
        return menuOf(page(username, "/admin/dashboard"));
    }

    private static String menuOf(String html) {
        return html.substring(html.indexOf("aria-label=\"관리자 메뉴\""), html.indexOf("</nav>"));
    }

    private Long groupOf(String key) {
        return positions.findById(key).orElseThrow().getGroupId();
    }

    private List<String> keysIn(Long groupId) {
        return positions.findInGroup(groupId).stream().map(position -> position.getMenuKey()).toList();
    }

    private Long createGroup(String name) throws Exception {
        var response = sendJson("POST", "/api/admin/menus/groups", "layout-super", PASSWORD, "{\"name\":\"" + name + "\"}");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return JsonPath.parse(response.body()).read("$.id", Long.class);
    }

    private int place(String key, String body) throws Exception {
        return sendJson("PATCH", "/api/admin/menus/" + key + "/place", "layout-super", PASSWORD, body).statusCode();
    }

    @Test
    void menusStartInTheirGroupsAndTheSidebarShowsThemInOrder() throws Exception {
        assertThat(keysIn(null)).containsExactly("dashboard", "menus");
        assertThat(keysIn(groupOf("settings"))).containsExactly("settings", "settings-file", "policies", "word-filter", "site-logos",
                "site-decorations", "mail",
                "restrictions");
        assertThat(keysIn(groupOf("ip-blocks"))).containsExactly("block-alerts", "ip-blocks", "bot-block", "email-domain-blocks",
                "rate-limits", "reports", "attack-logs", "error-logs");
        assertThat(groups.findById(groupOf("settings")).orElseThrow().getName()).isEqualTo("사이트");
        assertThat(keysIn(groupOf("members"))).containsExactly("member-groups", "members", "member-levels", "acl", "member-blocks", "current-visitors", "withdrawn-members", "points", "attendance", "marketing", "marketing-stats", "minigames");
        assertThat(keysIn(groupOf("boards"))).containsExactly("board-groups", "boards", "editor", "attachment-downloads",
                "upload-usage", "mcp", "popular-articles", "polls", "site-collections");
        assertThat(keysIn(groupOf("popups"))).containsExactly("popups", "popup-stats");
        assertThat(keysIn(groupOf("banners"))).containsExactly("banner-groups", "banner-slots", "banners", "banner-stats");
        assertThat(keysIn(groupOf("users"))).containsExactly("users", "partitions", "db-tables", "system-status", "system-alerts", "job-runs", "emergency-alerts");
        assertThat(groups.findAllByOrderBySortOrderAscIdAsc()).extracting(group -> group.getName())
                .startsWith("사이트", "차단", "회원", "게시판", "통계", "AI", "팝업", "배너", "관리자", "감사 기록");
        assertThat(positions.count()).isEqualTo(registry.all().size());

        assertThat(sidebar("layout-super")).satisfies(inOrder("href=\"/admin/dashboard\"", "href=\"/admin/menus\"", ">사이트</span>",
                "href=\"/admin/settings\"", "href=\"/admin/policies\"", ">회원</span>", "href=\"/admin/members\"",
                ">관리자</span>", "href=\"/admin/users\"", ">감사 기록</span>",
                "href=\"/admin/security-logs\""));
    }

    /** Menus of a kind the site did not have come in a group of their own (user request 2026-12-29: AI). */
    @Test
    void aWholeNewGroupComesWithAnUpdateAsAGroup() throws Exception {
        assertThat(keysIn(groupOf("ai"))).containsExactly("ai", "link-summary", "ad-check", "ai-answers", "ai-usage");
        jdbcTemplate.update("DELETE FROM admin_menu_positions WHERE menu_key IN ('ai', 'link-summary', 'ad-check', 'ai-answers', 'ai-usage')");
        transactions.executeWithoutResult(status -> placement.placeMissing());
        events.publishEvent(new AdminMenuLayoutChangedEvent());
        assertThat(keysIn(groupOf("ai"))).containsExactly("ai", "link-summary", "ad-check", "ai-answers", "ai-usage");
        assertThat(sidebar("layout-super")).doesNotContain(">미분류</span>").contains(">AI</span>");
    }

    /** An update's menu that names the one it belongs behind joins its group on a site already in use, if that is there. */
    @Test
    void aMenuOfAnUpdateThatBelongsBehindAnotherJoinsItsGroup() throws Exception {
        jdbcTemplate.update("DELETE FROM admin_menu_positions WHERE menu_key = 'google-analytics'");
        transactions.executeWithoutResult(status -> placement.placeMissing());
        events.publishEvent(new AdminMenuLayoutChangedEvent());

        assertThat(sidebar("layout-super")).doesNotContain(">미분류</span>").satisfies(inOrder(">통계</span>",
                "href=\"/admin/visit-stats\"", "href=\"/admin/google-analytics\"", "href=\"/admin/app-traffic\""));

        jdbcTemplate.update("DELETE FROM admin_menu_positions WHERE menu_key = 'google-analytics'");
        jdbcTemplate.update("UPDATE admin_menu_groups SET name = '배치 통계' WHERE name = '통계'");
        try {
            transactions.executeWithoutResult(status -> placement.placeMissing());
            events.publishEvent(new AdminMenuLayoutChangedEvent());
            assertThat(sidebar("layout-super")).satisfies(inOrder(">미분류</span>", "href=\"/admin/google-analytics\""));
        } finally {
            jdbcTemplate.update("UPDATE admin_menu_groups SET name = '통계' WHERE name = '배치 통계'");
        }
    }

    /** A menu that came with an update, on a site already in use: above everything under 미분류 until it is put in a group. */
    @Test
    void aMenuThatComesWithAnUpdateIsShownFirstUnderUngroupedUntilItIsPutInAGroup() throws Exception {
        Long group = groupOf("banner-slots");
        assertThat(sidebar("layout-super")).doesNotContain(">미분류</span>");
        jdbcTemplate.update("DELETE FROM admin_menu_positions WHERE menu_key = 'banner-slots'");
        transactions.executeWithoutResult(status -> placement.placeMissing());
        events.publishEvent(new AdminMenuLayoutChangedEvent());

        assertThat(keysIn(null)).containsExactly("dashboard", "menus", "banner-slots");
        assertThat(sidebar("layout-super")).satisfies(inOrder(">미분류</span>", "href=\"/admin/banner-slots\"",
                "href=\"/admin/dashboard\"", "href=\"/admin/menus\"", ">사이트</span>"));
        assertThat(page("layout-super", "/admin/menus")).satisfies(inOrder(">미분류 <span class=\"menu-count\">1</span></strong>", "data-key=\"banner-slots\"", "data-group-name=\"사이트\""));
        // Only for those who may open it.
        assertThat(sidebar("layout-reader")).doesNotContain(">미분류</span>", "href=\"/admin/banner-slots\"");

        assertThat(place("banner-slots", "{\"groupId\":" + group + "}")).isEqualTo(204);
        assertThat(sidebar("layout-super")).doesNotContain(">미분류</span>");
    }

    @Test
    void anAdministratorSeesOnlyTheirMenusAndGroupsAndNeverTheMenuScreen() throws Exception {
        var saved = sendJson("PUT", "/api/admin/users/" + reader.getId() + "/menu-permissions", "layout-super", PASSWORD,
                "{\"menus\":{\"members\":\"READ\"}}");
        assertThat(saved.statusCode()).isEqualTo(200);
        assertThat(JsonPath.parse(saved.body()).read("$.menus[*].key", List.class)).doesNotContain("menus", "dashboard");

        assertThat(sidebar("layout-reader")).contains("href=\"/admin/dashboard\"", ">회원</span>", "href=\"/admin/members\"")
                .doesNotContain(">사이트</span>", ">관리자</span>", "href=\"/admin/menus\"", "href=\"/admin/member-groups\"");
        // Help (the manual, installing, FAQ) is for every administrator, in a new tab.
        assertThat(sidebar("layout-reader")).contains(">도움말</span>", "href=\"https://2cpukr.github.io/javaboard/\" target=\"_blank\" rel=\"noopener\"",
                "href=\"https://github.com/2cpukr/javaboard/blob/main/INSTALL.md\"", "href=\"https://github.com/2cpukr/javaboard/blob/main/FAQ.md\"");
        assertThat(status("layout-reader", "/admin/menus")).isEqualTo(403);
        assertThat(page("layout-super", "/admin/dashboard")).satisfies(inOrder(" dashboard-link ", " menus-link ", "로그인 계정:"));
        assertThat(page("layout-reader", "/admin/dashboard")).contains(" dashboard-link ").doesNotContain("menus-link");
        assertThat(sendJson("POST", "/api/admin/menus/groups", "layout-reader", PASSWORD, "{\"name\":\"배치 거부\"}")
                .statusCode()).isEqualTo(403);
        assertThat(sendJson("PATCH", "/api/admin/menus/members/place", "layout-reader", PASSWORD, "{\"direction\":\"UP\"}")
                .statusCode()).isEqualTo(403);
    }

    /** A long sidebar opens folded to its group names, except where the page is; a short one is whole and has nothing to search. */
    @Test
    void onlyALongSidebarIsFoldedExceptTheGroupOfThePage() throws Exception {
        var html = page("layout-super", "/admin/members");
        assertThat(html).contains("id=\"admin-menu-search\"");
        assertThat(entry(html, "members")).doesNotContain("hidden");
        assertThat(entry(html, "points")).doesNotContain("hidden");
        assertThat(entry(html, "settings")).contains("hidden");
        assertThat(entry(html, "dashboard")).as("on phones; wide screens have it in the header").doesNotContain(" hidden");
        assertThat(menuOf(html).split("aria-expanded=\"true\"", -1)).as("only one group is open").hasSize(2);

        sendJson("PUT", "/api/admin/users/" + reader.getId() + "/menu-permissions", "layout-super", PASSWORD,
                "{\"menus\":{\"members\":\"READ\",\"settings\":\"READ\"}}");
        var few = page("layout-reader", "/admin/dashboard");
        assertThat(few).doesNotContain("admin-menu-search", "aria-expanded=\"true\"");
        assertThat(entry(few, "members")).doesNotContain("hidden");
        assertThat(entry(few, "settings")).doesNotContain("hidden");
    }

    /** The pin of a group: open on every page of the administrator who pinned it. */
    @Test
    void aPinnedGroupIsOpenOnEveryPageOfThatAdministratorOnly() throws Exception {
        Long group = createGroup("배치 압정");
        assertThat(place("search-stats", "{\"groupId\":" + group + "}")).isEqualTo(204);
        assertThat(entry(page("layout-super", "/admin/dashboard"), "search-stats")).contains("hidden");
        assertThat(pin("layout-super", group, true)).isEqualTo(204);
        assertThat(pin("layout-super", group, true)).as("the same again").isEqualTo(204);
        assertThat(entry(page("layout-super", "/admin/dashboard"), "search-stats")).doesNotContain("hidden");
        assertThat(entry(page("layout-super", "/admin/members"), "search-stats")).doesNotContain("hidden");
        assertThat(sidebar("layout-super")).contains("data-pin=\"" + group + "\"");

        // Every administrator has their own.
        assertThat(pin("layout-reader", group, true)).isEqualTo(204);
        assertThat(pin("layout-super", group, false)).isEqualTo(204);
        assertThat(entry(page("layout-super", "/admin/dashboard"), "search-stats")).contains("hidden");
        assertThat(pinsOf(group)).isEqualTo(1);

        assertThat(pin("layout-super", 999_999L, true)).isEqualTo(404);
        assertThat(pin("layout-reader", group, false)).isEqualTo(204);
        assertThat(pinsOf(group)).isZero();
    }

    private int pin(String username, Long group, boolean pinned) throws Exception {
        return sendJson("PUT", "/api/admin/menu-pins/" + group, username, PASSWORD, "{\"pinned\":" + pinned + "}").statusCode();
    }

    private int pinsOf(Long group) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM admin_menu_pins WHERE group_id = ?", Integer.class, group);
    }

    /** The opening tag of a menu's line in the sidebar. */
    private static String entry(String html, String key) {
        var sidebar = menuOf(html);
        var line = sidebar.lastIndexOf("<li", sidebar.indexOf("href=\"/admin/" + key + "\""));
        return sidebar.substring(line, sidebar.indexOf('>', line));
    }

    @Test
    void superAdministratorsArrangeGroupsAndMenusAndTheSidebarFollows() throws Exception {
        Long group = createGroup("배치 자주 쓰는 메뉴");
        assertThat(sendJson("POST", "/api/admin/menus/groups", "layout-super", PASSWORD, "{\"name\":\"사이트\"}")
                .statusCode()).isEqualTo(409);
        assertThat(place("search-stats", "{\"groupId\":" + group + "}")).isEqualTo(204);
        assertThat(place("members", "{\"groupId\":" + group + "}")).isEqualTo(204);
        assertThat(keysIn(group)).containsExactly("search-stats", "members");
        assertThat(place("members", "{\"direction\":\"UP\"}")).isEqualTo(204);
        assertThat(keysIn(group)).containsExactly("members", "search-stats");
        assertThat(place("no-such-menu", "{\"direction\":\"UP\"}")).isEqualTo(404);

        // The new group is last; moved up it comes before 감사 기록.
        assertThat(sendJson("PATCH", "/api/admin/menus/groups/" + group, "layout-super", PASSWORD, "{\"direction\":\"UP\"}")
                .statusCode()).isEqualTo(204);
        assertThat(sidebar("layout-super")).satisfies(inOrder(">관리자</span>", ">배치 자주 쓰는 메뉴</span>",
                "href=\"/admin/members\"", "href=\"/admin/search-stats\"", ">감사 기록</span>"));

        var screen = page("layout-super", "/admin/menus");
        assertThat(screen).contains("id=\"new-group\"", "id=\"group-dialog\"", "data-group-name=\"배치 자주 쓰는 메뉴\"",
                "menus-ui/menus-", "common-ui/groups-");

        assertThat(sendJson("DELETE", "/api/admin/menus/groups/" + group, "layout-super", PASSWORD, "").statusCode())
                .isEqualTo(204);
        assertThat(groupOf("members")).isNull();
        assertThat(keysIn(null)).containsExactly("dashboard", "menus", "members", "search-stats");
        assertThat(jdbcTemplate.queryForList("SELECT action FROM admin_audit_logs WHERE action LIKE 'ADMIN_MENU_%'",
                String.class)).contains("ADMIN_MENU_GROUP_CREATE", "ADMIN_MENU_PLACE", "ADMIN_MENU_GROUP_UPDATE",
                "ADMIN_MENU_GROUP_DELETE");
    }

    @Test
    void aMenuIsPutInFrontOfAnotherAndAGroupAtAPlace() throws Exception {
        Long group = createGroup("배치 자리");
        for (var key : List.of("search-stats", "members", "polls")) {
            assertThat(place(key, "{\"groupId\":" + group + "}")).isEqualTo(204);
        }
        assertThat(place("polls", "{\"groupId\":" + group + ",\"before\":\"search-stats\"}")).isEqualTo(204);
        assertThat(keysIn(group)).containsExactly("polls", "search-stats", "members");
        assertThat(place("mail", "{\"groupId\":" + group + ",\"before\":\"members\"}")).isEqualTo(204);
        assertThat(keysIn(group)).containsExactly("polls", "search-stats", "mail", "members");
        assertThat(place("polls", "{\"groupId\":" + group + "}")).isEqualTo(204);
        assertThat(keysIn(group)).containsExactly("search-stats", "mail", "members", "polls");
        // Someone else moved that menu away meanwhile, and an unknown group.
        assertThat(place("polls", "{\"groupId\":" + group + ",\"before\":\"settings\"}")).isEqualTo(409);
        assertThat(place("polls", "{\"groupId\":999999}")).isEqualTo(404);

        assertThat(moveGroup(group, 1)).isEqualTo(204);
        assertThat(groups.findAllByOrderBySortOrderAscIdAsc()).extracting(found -> found.getName())
                .startsWith("사이트", "배치 자리", "차단");
        assertThat(moveGroup(group, -1)).isEqualTo(400);
    }

    private int moveGroup(Long id, int position) throws Exception {
        return sendJson("PATCH", "/api/admin/menus/groups/" + id, "layout-super", PASSWORD, "{\"position\":" + position + "}")
                .statusCode();
    }

    private int hide(String username, String key, boolean hidden) throws Exception {
        return sendJson("PUT", "/api/admin/menus/" + key + "/hidden", username, PASSWORD, "{\"hidden\":" + hidden + "}").statusCode();
    }

    @Test
    void aHiddenMenuLeavesTheSidebarButKeepsItsPageAndPermissions() throws Exception {
        assertThat(hide("layout-super", "minigames", true)).isEqualTo(204);
        assertThat(sidebar("layout-super")).doesNotContain("href=\"/admin/minigames\"").contains("href=\"/admin/marketing\"");
        assertThat(status("layout-super", "/admin/minigames")).isEqualTo(200);
        assertThat(page("layout-super", "/admin/menus"))
                .satisfies(inOrder("data-hidden-menus", "data-key=\"minigames\"", "name=\"level-minigames\""));

        assertThat(hide("layout-super", "minigames", false)).isEqualTo(204);
        assertThat(sidebar("layout-super")).contains("href=\"/admin/minigames\"");
        // Moving a hidden menu shows it again.
        assertThat(hide("layout-super", "minigames", true)).isEqualTo(204);
        assertThat(place("minigames", "{\"groupId\":" + groupOf("minigames") + "}")).isEqualTo(204);
        assertThat(sidebar("layout-super")).contains("href=\"/admin/minigames\"");

        assertThat(hide("layout-super", "no-such-menu", true)).isEqualTo(404);
        assertThat(jdbcTemplate.queryForList("SELECT detail FROM admin_audit_logs WHERE action = 'ADMIN_MENU_HIDE'",
                String.class)).contains("username=layout-super, hidden=true", "username=layout-super, hidden=false");
    }

    /** 대시보드 and 메뉴 관리 stay on top, also on a site that had put them in a group before. */
    @Test
    void theDashboardAndTheMenuScreenAlwaysStayOnTop() throws Exception {
        Long group = groupOf("settings");
        for (var key : List.of("dashboard", "menus")) {
            assertThat(hide("layout-super", key, true)).isEqualTo(400);
            assertThat(place(key, "{\"groupId\":" + group + "}")).isEqualTo(400);
            jdbcTemplate.update("UPDATE admin_menu_positions SET group_id = ? WHERE menu_key = ?", group, key);
        }
        events.publishEvent(new AdminMenuLayoutChangedEvent());
        assertThat(sidebar("layout-super")).satisfies(inOrder("href=\"/admin/dashboard\"", "href=\"/admin/menus\"", ">사이트</span>",
                "href=\"/admin/settings\"")).doesNotContain(">미분류</span>");
        assertThat(page("layout-super", "/admin/menus")).doesNotContain("data-key=\"dashboard\"", "data-key=\"menus\"");
    }

    @Test
    void startingOverPutsEverythingBackAsOnANewSite() throws Exception {
        var starting = arrangement();
        Long group = createGroup("배치 되돌리기");
        assertThat(place("members", "{\"groupId\":" + group + "}")).isEqualTo(204);
        assertThat(hide("layout-super", "polls", true)).isEqualTo(204);
        assertThat(sendJson("PATCH", "/api/admin/menus/groups/" + groupOf("banners"), "layout-super", PASSWORD,
                "{\"name\":\"배치 광고\"}").statusCode()).isEqualTo(204);

        assertThat(sendJson("POST", "/api/admin/menus/reset", "layout-super", PASSWORD, "").statusCode()).isEqualTo(204);
        assertThat(arrangement()).isEqualTo(starting);
        assertThat(positions.findHiddenKeys()).isEmpty();
        assertThat(sidebar("layout-super")).contains(">배너</span>", "href=\"/admin/polls\"").doesNotContain("배치 ");
        assertThat(jdbcTemplate.queryForList("SELECT action FROM admin_audit_logs WHERE action = 'ADMIN_MENU_RESET'",
                String.class)).isNotEmpty();
    }

    /** Each group's name with its menus, in order. */
    private Map<String, List<String>> arrangement() {
        var arranged = new java.util.LinkedHashMap<String, List<String>>();
        arranged.put("", keysIn(null));
        groups.findAllByOrderBySortOrderAscIdAsc().forEach(group -> arranged.put(group.getName(), keysIn(group.getId())));
        return arranged;
    }

    /** The administrators whose menus are set on the board, and the levels on every menu that can be granted. */
    @Test
    void superAdministratorsSetEachAdministratorsMenusOnTheBoard() throws Exception {
        assertThat(page("layout-super", "/admin/menus"))
                .contains("<option value=\"" + reader.getId() + "\">layout-reader</option>")
                .satisfies(inOrder("data-group-name=\"사이트\"", "name=\"level-settings\"", "data-group-name=\"회원\"", "name=\"level-members\""))
                .doesNotContain(">layout-super</option>", "name=\"level-menus\"", "name=\"level-dashboard\"", "name=\"level-mail\"");
        assertThat(hide("layout-reader", "banners", true)).isEqualTo(403);
        assertThat(sendJson("POST", "/api/admin/menus/reset", "layout-reader", PASSWORD, "").statusCode()).isEqualTo(403);

        var html = page("layout-super", "/admin/users");
        assertThat(html).contains("href=\"/admin/menus#admin-" + reader.getId() + "\"");
        var row = html.substring(html.indexOf("data-username=\"layout-super\""));
        assertThat(row.substring(0, row.indexOf("</tr>"))).doesNotContain("menu-permissions");

        var admin = browser();
        login(admin, "layout-reader", PASSWORD);
        sendJson("PUT", "/api/admin/users/" + reader.getId() + "/menu-permissions", "layout-super", PASSWORD,
                "{\"menus\":{\"users\":\"READ\"}}");
        assertThat(get(admin, "/admin/users").body()).doesNotContain("menu-permissions");
    }
}
