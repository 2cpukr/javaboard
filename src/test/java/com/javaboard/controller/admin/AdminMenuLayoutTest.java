package com.javaboard.controller.admin;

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
        savedPlaces = jdbcTemplate.queryForList("SELECT menu_key, group_id, sort_order FROM admin_menu_positions");
    }

    @AfterEach
    void restorePlaces() {
        for (var place : savedPlaces) {
            jdbcTemplate.update("UPDATE admin_menu_positions SET group_id = ?, sort_order = ? WHERE menu_key = ?",
                    place.get("group_id"), place.get("sort_order"), place.get("menu_key"));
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
        var html = page(username, "/admin/dashboard");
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
        assertThat(keysIn(groupOf("settings"))).containsExactly("settings", "policies", "word-filter", "mail");
        assertThat(keysIn(groupOf("ip-blocks"))).containsExactly("ip-blocks", "bot-block", "email-domain-blocks",
                "rate-limits", "reports", "error-logs");
        assertThat(groups.findById(groupOf("settings")).orElseThrow().getName()).isEqualTo("사이트");
        assertThat(keysIn(groupOf("members"))).containsExactly("member-groups", "members", "member-levels", "acl", "member-blocks", "current-visitors", "withdrawn-members", "points", "attendance", "marketing", "minigames");
        assertThat(keysIn(groupOf("boards"))).containsExactly("board-groups", "boards", "editor", "attachment-downloads",
                "upload-usage", "mcp", "popular-articles", "polls", "site-collections");
        assertThat(keysIn(groupOf("popups"))).containsExactly("popups", "popup-stats");
        assertThat(keysIn(groupOf("banners"))).containsExactly("banner-groups", "banner-slots", "banners", "banner-stats");
        assertThat(keysIn(groupOf("users"))).containsExactly("users", "partitions", "db-tables", "system-status", "job-runs", "emergency-alerts");
        assertThat(groups.findAllByOrderBySortOrderAscIdAsc()).extracting(group -> group.getName())
                .startsWith("사이트", "차단", "회원", "게시판", "통계", "팝업", "배너", "관리자", "감사 기록");
        assertThat(positions.count()).isEqualTo(registry.all().size());

        assertThat(sidebar("layout-super")).satisfies(inOrder("href=\"/admin/dashboard\"", "href=\"/admin/menus\"", ">사이트</li>",
                "href=\"/admin/settings\"", "href=\"/admin/policies\"", ">회원</li>", "href=\"/admin/members\"",
                ">관리자</li>", "href=\"/admin/users\"", ">감사 기록</li>",
                "href=\"/admin/security-logs\""));
    }

    /** A menu that came with an update, on a site already in use: above everything under 미분류 until it is put in a group. */
    @Test
    void aMenuThatComesWithAnUpdateIsShownFirstUnderUngroupedUntilItIsPutInAGroup() throws Exception {
        Long group = groupOf("banner-slots");
        assertThat(sidebar("layout-super")).doesNotContain(">미분류</li>");
        jdbcTemplate.update("DELETE FROM admin_menu_positions WHERE menu_key = 'banner-slots'");
        transactions.executeWithoutResult(status -> placement.placeMissing());
        events.publishEvent(new AdminMenuLayoutChangedEvent());

        assertThat(keysIn(null)).containsExactly("dashboard", "menus", "banner-slots");
        assertThat(sidebar("layout-super")).satisfies(inOrder(">미분류</li>", "href=\"/admin/banner-slots\"",
                "href=\"/admin/dashboard\"", "href=\"/admin/menus\"", ">사이트</li>"));
        // Only for those who may open it.
        assertThat(sidebar("layout-reader")).doesNotContain(">미분류</li>", "href=\"/admin/banner-slots\"");

        assertThat(place("banner-slots", "{\"groupId\":" + group + "}")).isEqualTo(204);
        assertThat(sidebar("layout-super")).doesNotContain(">미분류</li>");
    }

    @Test
    void anAdministratorSeesOnlyTheirMenusAndGroupsAndNeverTheMenuScreen() throws Exception {
        var saved = sendJson("PUT", "/api/admin/users/" + reader.getId() + "/menu-permissions", "layout-super", PASSWORD,
                "{\"menus\":{\"members\":\"READ\",\"menus\":\"MANAGE\"}}");
        assertThat(saved.statusCode()).isEqualTo(200);
        assertThat(JsonPath.parse(saved.body()).read("$.menus[*].key", List.class)).doesNotContain("menus", "dashboard");

        assertThat(sidebar("layout-reader")).contains("href=\"/admin/dashboard\"", ">회원</li>", "href=\"/admin/members\"")
                .doesNotContain(">사이트</li>", ">관리자</li>", "href=\"/admin/menus\"", "href=\"/admin/member-groups\"");
        // Help (the manual, installing, FAQ) is for every administrator, in a new tab.
        assertThat(sidebar("layout-reader")).contains(">도움말</li>", "href=\"https://2cpukr.github.io/javaboard/\" target=\"_blank\" rel=\"noopener\"",
                "href=\"https://github.com/2cpukr/javaboard/blob/main/INSTALL.md\"", "href=\"https://github.com/2cpukr/javaboard/blob/main/FAQ.md\"");
        assertThat(status("layout-reader", "/admin/menus")).isEqualTo(403);
        assertThat(sendJson("POST", "/api/admin/menus/groups", "layout-reader", PASSWORD, "{\"name\":\"배치 거부\"}")
                .statusCode()).isEqualTo(403);
        assertThat(sendJson("PATCH", "/api/admin/menus/members/place", "layout-reader", PASSWORD, "{\"direction\":\"UP\"}")
                .statusCode()).isEqualTo(403);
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
        assertThat(sidebar("layout-super")).satisfies(inOrder(">관리자</li>", ">배치 자주 쓰는 메뉴</li>",
                "href=\"/admin/members\"", "href=\"/admin/search-stats\"", ">감사 기록</li>"));

        var screen = page("layout-super", "/admin/menus");
        assertThat(screen).contains("id=\"new-group\"", "id=\"group-dialog\"", "class=\"menu-group ",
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
    void theUsersScreenSetsMenusInTheSidebarGroupsForSuperAdministratorsOnly() throws Exception {
        var html = page("layout-super", "/admin/users");
        assertThat(html).contains("id=\"permission-dialog\"", "class=\"menu-permissions ")
                .satisfies(inOrder(">사이트</legend>", "name=\"level-settings\"", ">회원</legend>", "name=\"level-members\""))
                .doesNotContain("name=\"level-menus\"", "name=\"level-dashboard\"");
        var row = html.substring(html.indexOf("data-username=\"layout-super\""));
        assertThat(row.substring(0, row.indexOf("</tr>"))).doesNotContain("menu-permissions");

        var admin = browser();
        login(admin, "layout-reader", PASSWORD);
        sendJson("PUT", "/api/admin/users/" + reader.getId() + "/menu-permissions", "layout-super", PASSWORD,
                "{\"menus\":{\"users\":\"READ\"}}");
        var readerView = get(admin, "/admin/users").body();
        assertThat(readerView).doesNotContain("id=\"permission-dialog\"", "class=\"menu-permissions ");
    }
}
