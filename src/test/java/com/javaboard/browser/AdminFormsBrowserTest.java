package com.javaboard.browser;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.repository.board.BoardRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.support.BrowserTest;
import com.jayway.jsonpath.JsonPath;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Route;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The forms of the admin area as an administrator uses them: they show what is stored, however long the page behind them
 * has been open, and nothing typed is lost without being asked about.
 */
@BrowserTest
class AdminFormsBrowserTest extends AdminBrowserTestSupport {

    private static final String FIRST = "browser_form_a";
    private static final String SECOND = "browser_form_b";
    private static final String MEMBER = "browser-form-member";
    private static final String RULES = "alert.rate_limit_rules";

    /**
     * Every dialog of the admin area with something to write or choose in it: the template it is in, the screen that has
     * it, what opens it, and a box in it. {@link #everyDialogWithABoxIsListed} finds one that is missing here.
     */
    private static final List<Dialog> DIALOGS = List.of(
            dialog("boards", "board-dialog", "#open-create", "[name=name]"),
            dialog("boards", "board-dialog", ".edit-board", "[name=name]"),
            dialog("boards", "points-dialog", ".edit-points", "[name=write]"),
            dialog("boards", "write-texts-dialog", ".edit-write-texts", "[name=notice]"),
            dialog("boards", "skin-options-dialog", ".edit-skin-options", "[type=number]"),
            new Dialog("acl", "acl-dialog", "boards", press(".edit-acl"), ".acl-level"),
            new Dialog("acl", "acl-dialog", "board-groups", press(".edit-acl"), ".acl-level"),
            new Dialog("acl", "acl-dialog", "acl", press(".edit-acl"), ".acl-level"),
            new Dialog("board-notices", "site-notice-dialog", "boards/{board}/notices", press(".site-notice-edit"), ".when-choice:has-text('나중에') input"),
            dialog("board-groups", "group-dialog", ".edit-group", "[name=name]"),
            dialog("banners", "banner-dialog", ".edit-banner", "[name=name]"),
            dialog("banner-groups", "group-dialog", ".edit-group", "[name=description]"),
            dialog("policies", "publish-dialog", ".policy-publish", "[name=when][value=day]"),
            dialog("members", "create-dialog", "#open-create", "[name=nickname]"),
            dialog("members", "info-dialog", ".edit-info", "[name=nickname]"),
            dialog("members", "groups-dialog", ".edit-groups", "[name=groupCodes]"),
            dialog("members", "block-dialog", ".toggle-status", "[name=reason]"),
            dialog("members", "bulk-level-dialog", "#open-bulk-level", "[name=from]"),
            dialog("member-groups", "group-dialog", ".edit-group", "[name=description]"),
            dialog("member-levels", "level-dialog", ".edit-level", "[name=name]"),
            new Dialog("member-levels", "lower-dialog", "member-levels", AdminFormsBrowserTest::lowerTheHighestLevel, "select"),
            dialog("users", "create-dialog", "#open-create", "[name=nickname]"),
            dialog("users", "edit-dialog", ".edit-user", "[name=nickname]"),
            dialog("users", "appoint-dialog", "#open-appoint", "[name=nickname]"),
            dialog("users", "standing-dialog", ".edit-standing", "[name=active]"),
            dialog("points", "grant-dialog", "#open-grant", "[name=reason]"),
            dialog("ip-blocks", "block-dialog", ".edit-block", "[name=reason]"),
            dialog("ip-blocks", "protected-dialog", "#open-protected", "[name=addresses]"),
            dialog("email-domain-blocks", "block-dialog", ".edit-block", "[name=reason]"),
            dialog("emergency-alerts", "recipient-dialog", ".edit-recipient", "[name=name]"),
            dialog("site-collections", "collection-dialog", "#new-collection", "[name=title]"),
            new Dialog("site-settings", "setting-dialog", "settings", press("[data-key='site.title'] .edit-setting"), "[name=settingValue]"),
            new Dialog("groups", "group-dialog", "settings", press("#new-group"), "[name=name]"),
            new Dialog("groups", "group-dialog", "menus", AdminFormsBrowserTest::addAGroupOfMenus, "[name=name]"));

    /** The other dialogs with a box, and why nothing written there can be lost. */
    private static final Map<String, String> WRITES_NOTHING = Map.of(
            "boards#copy-dialog", "적용 only fills the board's form, which asks",
            "mail#preview-dialog", "a mail to look at; all one types is where to send it to see it",
            "site-settings#site-icon", "a picked picture is stored at once",
            "site-settings#share-picture", "a picked picture is stored at once",
            "withdrawn-members#purge-dialog", "the number typed there only confirms the purge");

    private record Dialog(String template, String id, String screen, Consumer<Page> opens, String box) {
    }

    private static Dialog dialog(String screen, String id, String button, String box) {
        return new Dialog(screen, id, screen, press(button), box);
    }

    private static Consumer<Page> press(String button) {
        return page -> page.locator(button + ":visible").first().click();
    }

    private static void lowerTheHighestLevel(Page page) {
        page.locator("#highest-level").fill("5");
        page.locator("#highest-submit").click();
    }

    /** The menus' places are locked until one unlocks them. */
    private static void addAGroupOfMenus(Page page) {
        if (!page.locator("#new-group").isVisible()) {
            page.locator("#layout-lock").click();
        }
        page.locator("#new-group").click();
    }

    @Autowired
    private BoardRepository boards;

    @Autowired
    private ArticleRepository articles;

    @Autowired
    private UserRepository users;

    @Autowired
    private TransactionTemplate transaction;

    private final List<String> made = new ArrayList<>();
    private Long first;
    private Long second;

    /** A row for each of the dialogs that open for one. */
    @BeforeAll
    void oneOfEach() throws Exception {
        boardForVisitors(FIRST, "창 시험 첫째");
        boardForVisitors(SECOND, "창 시험 둘째");
        first = boards.findByCode(FIRST).orElseThrow().getId();
        second = boards.findByCode(SECOND).orElseThrow().getId();
        jdbcTemplate.update("UPDATE boards SET skin = 'jobs' WHERE id = ?", first);
        var member = members().member(MEMBER, PASSWORD, "창여는회원").getId();
        members().admin("browser-form-admin", PASSWORD, AdminRole.ADMIN);
        transaction.executeWithoutResult(status -> articles.saveAndFlush(Article.post(boards.findById(first).orElseThrow(),
                users.findById(member).orElseThrow(), "창 시험 글", "내용", false)).startThread());
        siteSettings().set("block.min_level", "9"); // Lowering the highest level asks where it goes.
        siteSettings().set(RULES, "1분 5");
        make("ip-blocks", "{\"address\":\"203.0.113.200\"}");
        make("email-domain-blocks", "{\"domains\":\"browser-forms.example\"}");
        make("emergency-alerts/recipients", "{\"name\":\"창 시험\",\"chatId\":\"1234567\",\"kinds\":[]}");
        var group = make("banner-groups", "{\"code\":\"browser_forms\",\"name\":\"창 시험\",\"slots\":[\"ARTICLE_TOP:PC\"],"
                + "\"active\":false}");
        make("banners", "{\"groupId\":" + group + ",\"name\":\"창 시험\",\"type\":\"ADSENSE\",\"adsenseClient\":\"ca-pub-1234567890123456\","
                + "\"adsenseSlot\":\"1234567890\",\"sortOrder\":0,\"active\":false}");
    }

    private Number make(String what, String json) throws Exception {
        var answer = sendJson("POST", "/api/admin/" + what, SUPER_ADMIN, PASSWORD, json);
        assertThat(answer.statusCode()).as(what + " " + answer.body()).isEqualTo(201);
        Number id = what.equals("email-domain-blocks") ? jdbcTemplate.queryForObject("SELECT MAX(id) FROM access_blocks", Long.class)
                : JsonPath.read(answer.body(), "$.id");
        made.addFirst(what + "/" + id);
        return id;
    }

    /** The other tests of this database look at the banner places and lists too. */
    @AfterAll
    void withoutThem() throws Exception {
        for (var path : made) {
            sendJson("DELETE", "/api/admin/" + path, SUPER_ADMIN, PASSWORD, "");
        }
    }

    @Test
    void everyDialogWithABoxIsListed() throws IOException {
        var dialog = Pattern.compile("<dialog[^>]*\\bid=\"([^\"]+)\"(.*?)</dialog>", Pattern.DOTALL);
        var box = Pattern.compile("<(form|input|select|textarea)\\b");
        var found = new ArrayList<String>();
        try (var templates = Files.list(Path.of("src/main/resources/templates/admin"))) {
            for (var template : templates.filter(file -> file.toString().endsWith(".html")).toList()) {
                dialog.matcher(Files.readString(template)).results().filter(match -> box.matcher(match.group(2)).find())
                        .forEach(match -> found.add(template.getFileName().toString().replace(".html", "#") + match.group(1)));
            }
        }
        var listed = Stream.concat(DIALOGS.stream().map(one -> one.template() + "#" + one.id()), WRITES_NOTHING.keySet().stream());
        assertThat(listed.distinct()).as("dialogs with a box, here (DIALOGS, WRITES_NOTHING) and in the templates")
                .containsExactlyInAnyOrderElementsOf(found);
    }

    /** As it was opened a dialog closes at Esc; once something was changed it asks, and stays as it is until that is answered. */
    @TestFactory
    Stream<DynamicTest> escAsksBeforeWhatWasTypedIsLost() {
        return DIALOGS.stream().map(dialog -> DynamicTest.dynamicTest(dialog.screen() + "#" + dialog.id(), () -> {
            page.navigate("/admin/" + dialog.screen().replace("{board}", first.toString()));
            var shown = page.locator("#" + dialog.id());
            var box = shown.locator(dialog.box()).first();
            dialog.opens().accept(page);
            assertThat(box).isVisible();
            page.keyboard().press("Escape");
            assertThat(shown).isHidden();

            dialog.opens().accept(page);
            assertThat(box).isVisible();
            var stored = held(box);
            change(box);
            var typed = held(box);
            assertThat(typed).isNotEqualTo(stored);
            page.keyboard().press("Escape");
            assertThat(page.locator(".ask-box")).containsText("저장하지 않고 닫을까요?");
            page.locator(".ask-box-no").click();
            assertThat(shown).isVisible();
            assertThat(held(box)).isEqualTo(typed);
            page.keyboard().press("Escape");
            agree();
            assertThat(shown).isHidden();
        }));
    }

    /** What a box holds, as text. */
    private static String held(Locator box) {
        return (String) box.evaluate("box => ['checkbox', 'radio'].includes(box.type) ? String(box.checked) : box.value");
    }

    private static void change(Locator box) {
        switch ((String) box.evaluate("box => box.type")) {
            case "checkbox", "radio" -> box.click();
            case "select-one" -> box.selectOption((String) box.evaluate(
                    "box => [...box.options].find(option => option.value && option.value !== box.value).value"));
            case "number" -> box.fill("17");
            case "datetime-local" -> box.fill("2099-12-31T18:00");
            default -> box.fill("고쳐 쓰던 값");
        }
    }

    /** Saving one thing loads the page again; what was typed in its other forms is still there, and not saved. */
    @Test
    void whatIsTypedInAnotherFormOutlivesASave() {
        page.navigate("/admin/emergency-alerts");
        var rules = page.locator("#rules-form [name=rules]");
        var minutes = page.locator("#rules-form [name=repeatMinutes]");
        var stored = rules.inputValue();
        var storedMinutes = minutes.inputValue();
        rules.fill("3분 77");
        rename("쓰던 글 지키기");
        assertThat(rules).hasValue("3분 77");
        assertThat(minutes).hasValue(storedMinutes);

        // It is typed, not stored: another page starts from what is stored.
        page.navigate("/admin/emergency-alerts");
        assertThat(rules).hasValue(stored);
        rules.fill("3분 77");
        page.locator("#rules-form button[type=submit]").click();
        expectNotice("스로틀링 급증 조건을 저장했습니다.");
        assertThat(rules).hasValue("3분 77");
        rules.fill("4분 88");
        rename("한 번 더 지키기");
        assertThat(rules).hasValue("4분 88");
    }

    private void rename(String recipient) {
        page.locator(".edit-recipient").first().click();
        page.locator("#recipient-dialog [name=name]").fill(recipient);
        page.locator("#recipient-submit").click();
        expectNotice(recipient + "을(를) 수정했습니다.");
    }

    /** Back shows what is stored by then, not what the page showed when it was left; what was typed is still there. */
    @Test
    void aPageShownAgainShowsWhatIsStored() {
        page.navigate("/admin/emergency-alerts");
        var rules = page.locator("#rules-form [name=rules]");
        var minutes = page.locator("#rules-form [name=repeatMinutes]");
        minutes.fill("33");
        siteSettings().set(RULES, "5분 55");
        showAgain(page);
        assertThat(rules).hasValue("5분 55");
        assertThat(minutes).hasValue("33");

        // A dialog with something in it stays as it was left.
        page.locator("#open-create").click();
        page.locator("#recipient-dialog [name=name]").fill("쓰던 이름");
        siteSettings().set(RULES, "6분 66");
        assertThat(opensAnew(page)).isFalse();
        assertThat(page.locator("#recipient-dialog [name=name]")).hasValue("쓰던 이름");
        assertThat(rules).hasValue("5분 55");
        page.keyboard().press("Escape");
        agree();
        showAgain(page);
        assertThat(rules).hasValue("6분 66");
    }

    /** The same when the server is asked again: then the browser itself puts back what every box held, touched or not. */
    @Test
    void aPageComeBackToShowsWhatIsStored() {
        siteSettings().set("attendance.enabled", "true");
        siteSettings().set("attendance.streak_days", "7");
        page.navigate("/admin/attendance");
        var on = page.locator("#attendance-enabled");
        var days = page.locator("#attendance-streak-days");
        var bonus = page.locator("#attendance-streak-bonus");
        assertThat(on).isChecked();
        days.fill("9");
        bonus.fill("77");
        page.navigate("/admin/dashboard");
        assertThat(typedAndWaiting(page)).contains("streakBonus");
        siteSettings().set("attendance.enabled", "false");
        siteSettings().set("attendance.streak_days", "8");
        comeBack(page);
        assertThat(on).not().isChecked();
        assertThat(days).hasValue("8"); // Stored anew since it was typed in.
        assertThat(bonus).hasValue("77");

        page.locator("form.logout button[type=submit]").click();
        page.waitForURL("**/admin/login?logout");
        assertThat(typedAndWaiting(page)).doesNotContain("streakBonus");
    }

    /** A filter says what the list below it is of; one sent as soon as something is picked must not send the reader on again. */
    @Test
    void aFilteredListIsLeftByBack() {
        page.navigate("/admin/members");
        var level = page.locator("#member-filter [name=level]");
        level.selectOption("1");
        page.waitForURL("**/admin/members?*level=1*");
        comeBack(page);
        assertThat(level).hasValue("");
        assertThat(page).hasURL(Pattern.compile("/admin/members$"));
        comeBack(page);
        assertThat(page).hasURL(Pattern.compile("/admin/dashboard$"));
    }

    /** Two rows pressed one after the other on a slow line: the form is the last one's, whichever answer comes first. */
    @Test
    void ofTwoRowsPressedOnlyTheLastOneOpens() throws Exception {
        points(first, 11);
        points(second, 22);
        page.navigate("/admin/boards");
        var held = new ArrayList<Route>();
        page.route("**/api/admin/boards/*/points", held::add);
        var dialog = page.locator("#points-dialog");
        pressPoints(held, first, second);
        answer(held.get(1));
        assertThat(dialog.locator("#points-title")).hasText("창 시험 둘째 포인트");
        answer(held.get(0));
        assertThat(dialog.locator("#points-title")).hasText("창 시험 둘째 포인트");
        assertThat(dialog.locator("[name=write]")).hasValue("22");
        page.keyboard().press("Escape");

        held.clear();
        pressPoints(held, second, first);
        answer(held.get(0));
        assertThat(dialog).isHidden();
        answer(held.get(1));
        assertThat(dialog.locator("#points-title")).hasText("창 시험 첫째 포인트");
        assertThat(dialog.locator("[name=write]")).hasValue("11");
        page.unroute("**/api/admin/boards/*/points");
        dialog.locator("[name=write]").fill("12");
        page.locator("#points-submit").click();
        expectNotice("'창 시험 첫째' 포인트를 저장했습니다.");
        assertThat(points(first)).isEqualTo(12);
        assertThat(points(second)).isEqualTo(22);
    }

    private void pressPoints(List<Route> held, Long... pressed) {
        for (var board : pressed) {
            page.locator(".edit-points[data-id='" + board + "']").click();
        }
        page.waitForCondition(() -> held.size() == pressed.length);
    }

    /** Lets a held request go and waits until the page has done with its answer. */
    private void answer(Route route) {
        page.waitForResponse(route.request().url(), route::resume).finished();
        page.evaluate("() => new Promise(done => setTimeout(done, 50))");
    }

    private void points(Long board, int write) throws Exception {
        var saved = sendJson("PUT", "/api/admin/boards/" + board + "/points", SUPER_ADMIN, PASSWORD, "{\"enabled\":true,\"write\":" + write
                + ",\"read\":0,\"comment\":0,\"articleDelete\":0,\"commentDelete\":0,\"recommended\":0}");
        assertThat(saved.statusCode()).as(saved.body()).isEqualTo(200);
    }

    private int points(Long board) throws Exception {
        return JsonPath.read(send(request("/api/admin/boards/" + board + "/points", SUPER_ADMIN, PASSWORD)).body(), "$.write");
    }

    /**
     * A member's form saves its parts one after the other. When the line breaks in between, saving again goes on from
     * there; left as it is, the list is loaded again, as part of it was saved.
     */
    @Test
    void aMemberIsSavedOnFromThePartThatFailed() {
        expectBrokenRequest();
        page.navigate("/admin/members");
        var member = users.findByUsername(MEMBER).orElseThrow();
        var edit = page.locator("tr.member-row[data-id='" + member.getId() + "'] .edit-info");
        var info = page.locator("#info-dialog");
        edit.click();
        info.locator("[name=nickname]").fill("이어저장1");
        info.locator("[name=level]").selectOption("3");
        page.route("**/api/admin/members/*/level", Route::abort);
        page.locator("#info-submit").click();
        assertThat(page.locator("#info-errors")).containsText("서버에 연결하지 못했습니다.");
        assertThat(stored(member.getId())).isEqualTo("이어저장1 2");
        page.unroute("**/api/admin/members/*/level");
        info.locator("[name=nickname]").fill("이어저장2");
        page.locator("#info-submit").click();
        expectNotice("회원 '" + MEMBER + "'의 정보를 수정했습니다.");
        assertThat(stored(member.getId())).isEqualTo("이어저장2 3");

        edit.click();
        info.locator("[name=nickname]").fill("이어저장3");
        info.locator("[name=level]").selectOption("4");
        page.route("**/api/admin/members/*/level", Route::abort);
        page.locator("#info-submit").click();
        assertThat(page.locator("#info-errors")).containsText("서버에 연결하지 못했습니다.");
        page.evaluate("window.asItWas = true");
        page.keyboard().press("Escape");
        agree();
        page.waitForFunction("() => !window.asItWas && document.readyState === 'complete'");
        assertThat(stored(member.getId())).isEqualTo("이어저장3 3");
    }

    /** The member's nickname and level. */
    private String stored(Long member) {
        return jdbcTemplate.queryForObject("SELECT p.nickname || ' ' || u.member_level FROM users u "
                + "JOIN user_profiles p ON p.user_id = u.id WHERE u.id = ?", String.class, member);
    }
}
