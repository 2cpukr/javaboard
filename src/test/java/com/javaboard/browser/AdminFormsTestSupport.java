package com.javaboard.browser;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.repository.board.BoardRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.support.TestPictures;
import com.jayway.jsonpath.JsonPath;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The forms of the admin area, with a row of each kind that one opens for. The number of the class is in the names of its
 * rows: the browser tests share a database.
 */
abstract class AdminFormsTestSupport extends AdminBrowserTestSupport {

    /** What is stored in a box to choose in: another choice than now. */
    protected static final String ANOTHER = "another";

    /**
     * Every dialog of the admin area with something to write or choose in it. One that is saved over what is stored says
     * what another tab stores there ({@link AdminOlderTabBrowserTest}); the others add something, or do one thing.
     * {@link AdminFormsBrowserTest#everyDialogWithABoxIsListed} finds one that is missing here.
     */
    protected static final List<Form> DIALOGS = List.of(
            dialog("boards", "board-dialog", "#open-create", "[name=name]"),
            dialog("boards", "board-dialog", ".edit-board[data-id='{board}']", "[name=name]").storing("다른 탭 게시판"),
            dialog("boards", "points-dialog", ".edit-points[data-id='{board}']", "[name=write]").storing("18"),
            dialog("boards", "write-texts-dialog", ".edit-write-texts[data-id='{board}']", "[name=notice]").storing("다른 탭 안내"),
            dialog("boards", "skin-options-dialog", ".edit-skin-options[data-id='{board}']", "[type=number]").storing("18"),
            dialog("boards", "acl-dialog", ".edit-acl[data-key='{board}']", ".acl-level").in("acl").storing(ANOTHER),
            dialog("board-groups", "acl-dialog", ".edit-acl[data-key='{boardGroup}']", ".acl-level").in("acl").storing(ANOTHER),
            dialog("acl", "acl-dialog", ".edit-acl[data-type=BOARD][data-key='{board}']", ".acl-level").storing(ANOTHER),
            dialog("boards/{board}/notices", "site-notice-dialog", ".site-notice-edit", ".when-choice:has-text('나중에') input")
                    .in("board-notices"), // Two boxes hold what the buttons choose: aNoticesPeriodChosenElsewhereStays.
            dialog("board-groups", "group-dialog", ".edit-group[data-id='{boardGroup}']", "[name=name]").storing("다른 탭 그룹"),
            dialog("banners", "banner-dialog", ".edit-banner[data-id='{banner}']", "[name=name]").storing("다른 탭 배너"),
            dialog("banner-groups", "group-dialog", ".edit-group[data-id='{bannerGroup}']", "[name=description]").storing("다른 탭 메모"),
            dialog("site-logos", "logo-dialog", ".edit-logo[data-id='{logo}']", "[name=name]").storing("다른 탭 로고"),
            dialog("site-decorations", "decoration-dialog", ".edit-decoration[data-id='{decoration}']", "[name=name]").storing("다른 탭 장식"),
            dialog("policies", "publish-dialog", ".policy-publish", "[name=when][value=day]"),
            dialog("members", "create-dialog", "#open-create", "[name=nickname]"),
            dialog("members", "info-dialog", ".edit-info[data-id='{member}']", "[name=nickname]").storing("다른탭회원"),
            dialog("members", "groups-dialog", ".edit-groups[data-id='{member}']", "[name=groupCodes]").storing(ANOTHER),
            dialog("members", "block-dialog", ".toggle-status[data-id='{member}']", "[name=reason]"),
            dialog("members", "bulk-level-dialog", "#open-bulk-level", "[name=from]"),
            dialog("member-groups", "group-dialog", ".edit-group", "[name=description]").storing("다른 탭 설명"),
            dialog("member-levels", "level-dialog", ".edit-level", "[name=name]").storing("다른 탭 레벨"),
            dialog("member-levels", "lower-dialog", null, "select").openedBy(AdminFormsTestSupport::lowerTheHighestLevel),
            dialog("users", "create-dialog", "#open-create", "[name=nickname]"),
            dialog("users", "edit-dialog", ".edit-user[data-username='{admin}']", "[name=nickname]").storing("다른탭직원"),
            dialog("users", "appoint-dialog", "#open-appoint", "[name=nickname]"),
            dialog("users", "standing-dialog", ".edit-standing[data-username='{admin}']", "[name=active]").storing(ANOTHER),
            dialog("points", "grant-dialog", "#open-grant", "[name=reason]"),
            dialog("ip-blocks", "block-dialog", ".edit-block[data-id='{ipBlock}']", "[name=reason]").storing("다른 탭 이유"),
            dialog("ip-blocks", "reasons-dialog", "#open-reasons", "[name=reasons]").storing("호스팅 업체"),
            dialog("ip-blocks", "protected-dialog", "#open-protected", "[name=addresses]").storing("203.0.113.250"),
            dialog("email-domain-blocks", "block-dialog", ".edit-block[data-id='{domainBlock}']", "[name=reason]").storing("다른 탭 이유"),
            dialog("marketing", "settings-dialog", "#open-settings", "[name=footer]").storing("다른 탭 문구"),
            dialog("emergency-alerts", "recipient-dialog", ".edit-recipient[data-id='{recipient}']", "[name=email]").storing("other-tab@example.test"),
            dialog("ai", "model-dialog", "#open-create", "[name=name]"),
            dialog("settings", "setting-group-dialog", null, "[name=groupId]").in("site-settings")
                    .openedBy(tab -> arranging(tab, ".setting-order[data-key='site.title'] .move-setting")),
            dialog("settings", "group-dialog", null, "[name=name]").in("groups").openedBy(tab -> arranging(tab, "#new-group")),
            dialog("menus", "group-dialog", null, "[name=name]").in("groups").openedBy(AdminFormsTestSupport::addAGroupOfMenus));

    /**
     * A form: the template it is in, the screen that has it, the button that opens it (or what else does), a box in it and what
     * may be stored there. "{board}" and the like stand for the rows made here.
     */
    protected record Form(String template, String id, String screen, String button, Consumer<Page> opens, String box, String stores) {

        Form in(String template) {
            return new Form(template, id, screen, button, opens, box, stores);
        }

        Form openedBy(Consumer<Page> opens) {
            return new Form(template, id, screen, button, opens, box, stores);
        }

        Form storing(String value) {
            return new Form(template, id, screen, button, opens, box, value);
        }

        @Override
        public String toString() {
            return screen + "#" + id;
        }
    }

    private static Form dialog(String screen, String id, String button, String box) {
        return new Form(screen, id, screen, button, null, box, null);
    }

    private static void arranging(Page tab, String button) {
        if (tab.locator("#new-group").isHidden()) {
            tab.locator("#arrange-settings").click();
        }
        tab.locator(button).click();
    }

    private static void lowerTheHighestLevel(Page tab) {
        tab.locator("#highest-level").fill("5");
        tab.locator("#highest-submit").click();
    }

    /** The menus' places are locked until one unlocks them. */
    private static void addAGroupOfMenus(Page tab) {
        if (!tab.locator("#new-group").isVisible()) {
            tab.locator("#layout-lock").click();
        }
        tab.locator("#new-group").click();
    }

    @Autowired
    protected BoardRepository boards;

    @Autowired
    protected UserRepository users;

    @Autowired
    private ArticleRepository articles;

    @Autowired
    private TransactionTemplate transaction;

    private final int number;
    /** What "{board}" and the like stand for. */
    protected final Map<String, Object> rows = new HashMap<>();
    private final List<String> made = new ArrayList<>();
    protected Long first;
    protected Long second;
    protected final String member;

    AdminFormsTestSupport(int number) {
        this.number = number;
        member = "browser-form-member" + number;
    }

    @BeforeAll
    void oneOfEach() throws Exception {
        first = board("a", "창 시험 첫째");
        second = board("b", "창 시험 둘째");
        jdbcTemplate.update("UPDATE boards SET skin = 'jobs' WHERE id = ?", first);
        var group = jdbcTemplate.queryForObject("SELECT board_group_id FROM boards WHERE id = ?", Long.class, first);
        call("PUT", "acl/BOARD_GROUP/" + group, "{\"grants\":[{\"subjectType\":\"LEVEL\",\"subjectKey\":\"1\",\"permission\":\"LIST\"}]}");
        var account = members().member(member, PASSWORD, "창여는회원" + number).getId();
        members().admin("browser-form-admin" + number, PASSWORD, AdminRole.ADMIN);
        members().nickname("browser-form-admin" + number, "창여는직원" + number);
        transaction.executeWithoutResult(status -> articles.saveAndFlush(Article.post(boards.findById(first).orElseThrow(),
                users.findById(account).orElseThrow(), "창 시험 글", "내용", false)).startThread());
        siteSettings().set("block.min_level", "9"); // Lowering the highest level asks where it goes.
        call("PUT", "boards/" + first + "/points", "{\"enabled\":true,\"write\":0,\"read\":0,\"comment\":0,\"articleDelete\":0,"
                + "\"commentDelete\":0,\"recommended\":0}"); // Off, its numbers are not shown.
        call("PUT", "boards/" + first + "/write-texts", "{\"templateEnabled\":false,\"template\":\"\",\"noticePosition\":\"TOP\","
                + "\"notice\":\"창 시험 안내\"}");
        rows.putAll(Map.of("board", first, "boardGroup", group, "member", account, "admin", "browser-form-admin" + number));
        make("ipBlock", "ip-blocks", "{\"address\":\"203.0.113.20" + number + "\"}");
        make("domainBlock", "email-domain-blocks", "{\"domains\":\"browser-forms" + number + ".example\"}");
        make("recipient", "emergency-alerts/recipients", "{\"email\":\"browser-forms" + number + "@example.test\",\"kinds\":[]}");
        make("bannerGroup", "banner-groups", "{\"code\":\"browser_forms" + number + "\",\"name\":\"창 시험\","
                + "\"slots\":[\"ARTICLE_TOP:PC\"],\"active\":false}");
        make("banner", "banners", "{\"groupIds\":[" + rows.get("bannerGroup") + "],\"name\":\"창 시험\",\"type\":\"ADSENSE\","
                + "\"adsenseClient\":\"ca-pub-1234567890123456\",\"adsenseSlot\":\"1234567890\",\"sortOrder\":0,\"active\":false}");
        var picture = uploadFile("/api/admin/site-logos/images", SUPER_ADMIN, PASSWORD, "logo.png", "image/png", TestPictures.png(90, 30));
        make("logo", "site-logos", "{\"name\":\"창 시험\",\"imageFile\":\""
                + JsonPath.<String>read(picture.body(), "$.imageFile") + "\",\"active\":false}");
        make("decoration", "site-decorations", "{\"name\":\"창 시험\",\"leftImage\":\""
                + JsonPath.<String>read(picture.body(), "$.imageFile") + "\",\"active\":false}");
    }

    private Long board(String letter, String name) {
        var code = "browser_form" + number + "_" + letter;
        boardForVisitors(code, name);
        return boards.findByCode(code).orElseThrow().getId();
    }

    /** Adds one through the admin API, to be taken away again after the tests, and calls it {@code {name}}. */
    protected void make(String name, String what, String json) throws Exception {
        var answer = call("POST", what, json);
        Number id = what.equals("email-domain-blocks") ? jdbcTemplate.queryForObject("SELECT MAX(id) FROM access_blocks", Long.class)
                : JsonPath.read(answer, "$.id");
        made.addFirst(what + "/" + id);
        rows.put(name, id);
    }

    protected String call(String method, String path, String json) throws Exception {
        var answer = sendJson(method, "/api/admin/" + path, SUPER_ADMIN, PASSWORD, json);
        assertThat(answer.statusCode()).as(path + " " + answer.body()).isBetween(200, 204);
        return answer.body();
    }

    /** The other tests of this database look at the banner places and lists too. */
    @AfterAll
    void withoutThem() throws Exception {
        for (var path : made) {
            sendJson("DELETE", "/api/admin/" + path, SUPER_ADMIN, PASSWORD, "");
        }
    }

    private String row(String text) {
        for (var row : rows.entrySet()) {
            text = text.replace("{" + row.getKey() + "}", String.valueOf(row.getValue()));
        }
        return text;
    }

    protected void visit(Page tab, Form form) {
        tab.navigate("/admin/" + row(form.screen()));
    }

    /** Opens the form on its screen. */
    protected void open(Page tab, Form form) {
        if (form.opens() != null) {
            form.opens().accept(tab);
        } else if (form.button() != null) {
            tab.locator(row(form.button()) + ":visible").first().click();
        }
        com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat(box(tab, form)).isVisible();
    }

    protected static Locator box(Page tab, Form form) {
        return tab.locator("#" + form.id()).locator(form.box()).first();
    }

    /** What a box holds, as text. */
    protected static String held(Locator box) {
        return (String) box.evaluate("box => ['checkbox', 'radio'].includes(box.type) ? String(box.checked) : box.value");
    }

    /** Writes in a box; of one to choose in it takes that choice, or the other one. */
    protected static void put(Locator box, String value) {
        var type = (String) box.evaluate("box => box.type");
        if (type.equals("checkbox") || type.equals("radio")) {
            box.click();
        } else if (type.equals("select-one")) {
            box.selectOption(value.equals(ANOTHER) ? (String) box.evaluate(
                    "box => [...box.options].find(option => option.value && option.value !== box.value).value") : value);
        } else {
            box.fill(value);
        }
    }
}
