package com.javaboard.browser;

import com.javaboard.support.BrowserTest;
import com.jayway.jsonpath.JsonPath;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Route;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The forms of the admin area as an administrator uses them: they show what is stored, however long the page behind them
 * has been open, and nothing typed is lost without being asked about.
 */
@BrowserTest
class AdminFormsBrowserTest extends AdminFormsTestSupport {

    private static final String RULES = "alert.rate_limit_rules";

    /** The other dialogs with a box, and why nothing written there can be lost, or where that is tested. */
    private static final Map<String, String> WRITES_NOTHING = Map.of(
            "boards#copy-dialog", "적용 only fills the board's form, which asks",
            "mail#preview-dialog", "a mail to look at; all one types is where to send it to see it",
            "mcp-written#found-dialog", "the number typed there only confirms the deleting",
            "site-logos#own-logo-dialog", "only pictures, asked about as the others are: AdminSiteLogosBrowserTest.theSitesOwnLogoIsChangedCopiedAndPutBack",
            "site-settings#site-icon", "a picked picture is stored at once",
            "site-settings#share-picture", "a picked picture is stored at once",
            "withdrawn-members#purge-dialog", "the username typed there only confirms the purge");

    AdminFormsBrowserTest() {
        super(1);
    }

    @BeforeAll
    void storedRules() {
        siteSettings().set(RULES, "1분 5");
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
        return DIALOGS.stream().map(dialog -> DynamicTest.dynamicTest(dialog.toString(), () -> {
            visit(page, dialog);
            var shown = page.locator("#" + dialog.id());
            var box = box(page, dialog);
            open(page, dialog);
            page.keyboard().press("Escape");
            assertThat(shown).isHidden();

            open(page, dialog);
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

    private static void change(Locator box) {
        put(box, switch ((String) box.evaluate("box => box.type")) {
            case "number" -> "17";
            case "datetime-local" -> "2099-12-31T18:00";
            case "select-one" -> ANOTHER;
            default -> "고쳐 쓰던 값";
        });
    }

    /** Saving one thing loads the page again; what was typed in its other forms is still there, and not saved. */
    @Test
    void whatIsTypedInAnotherFormOutlivesASave() {
        page.navigate("/admin/emergency-alerts#tab-settings");
        var stored = rules().inputValue();
        var storedMinutes = minutes().inputValue();
        type(3, 77);
        readdress("kept-1@example.test");
        assertThat(rules()).hasValue("3분 77");
        assertThat(minutes()).hasValue(storedMinutes);
        assertThat(page.locator(".limit-max")).hasValue("77");

        // It is typed, not stored: another page starts from what is stored.
        page.navigate("/admin/dashboard");
        expectTheBrowserAsked();
        page.navigate("/admin/emergency-alerts#tab-settings");
        assertThat(rules()).hasValue(stored);
        type(3, 77);
        page.locator("#settings-submit").click();
        expectNotice("알리는 기준을 저장했습니다.");
        assertThat(rules()).hasValue("3분 77");
        type(4, 88);
        readdress("kept-2@example.test");
        assertThat(rules()).hasValue("4분 88");
    }

    /** The lines as they are saved; what is typed in is the row of boxes that stands for one. */
    private Locator rules() {
        return page.locator("[name='" + RULES + "']");
    }

    private Locator minutes() {
        return page.locator("[name='alert.rate_limit_repeat_minutes']");
    }

    private void type(int minutes, int times) {
        page.locator(".opt-tabs [data-tab=settings]").click();
        page.locator(".limit-length").fill(String.valueOf(minutes));
        page.locator(".limit-max").fill(String.valueOf(times));
    }

    private void readdress(String recipient) {
        page.locator(".opt-tabs [data-tab=recipients]").click();
        page.locator(".edit-recipient").first().click();
        page.locator("#recipient-dialog [name=email]").fill(recipient);
        page.locator("#recipient-submit").click();
        expectNotice(recipient + "을(를) 수정했습니다.");
    }

    /** Back shows what is stored by then, not what the page showed when it was left; with something unsaved the page stays. */
    @Test
    void aPageShownAgainShowsWhatIsStored() {
        page.navigate("/admin/emergency-alerts#tab-settings");
        siteSettings().set(RULES, "5분 55");
        showAgain(page);
        assertThat(rules()).hasValue("5분 55");
        assertThat(page.locator(".limit-max")).hasValue("55");
        siteSettings().set(RULES, "6분 66");
        var stored = minutes().inputValue();
        minutes().fill("33");
        assertThat(opensAnew(page)).isFalse();
        assertThat(rules()).hasValue("5분 55");
        minutes().fill(stored);

        // A dialog with something in it stays as it was left.
        page.locator("#open-create").click();
        page.locator("#recipient-dialog [name=email]").fill("being-typed");
        assertThat(opensAnew(page)).isFalse();
        assertThat(page.locator("#recipient-dialog [name=email]")).hasValue("being-typed");
        assertThat(rules()).hasValue("5분 55");
        page.keyboard().press("Escape");
        agree();
        showAgain(page);
        assertThat(rules()).hasValue("6분 66");
    }

    /**
     * The same when the server is asked again: then the browser itself puts back what every box held, touched or not. The
     * browser asked before what was typed was left behind, so nothing of it waits (what does: MyPagesBrowserTest).
     */
    @Test
    void aPageComeBackToShowsWhatIsStored() {
        siteSettings().set("ai_answer.member_daily_limit", "7");
        page.navigate("/admin/ai-answers");
        var member = page.locator("#limits-form [name='ai_answer.member_daily_limit']");
        var site = page.locator("#limits-form [name='ai_answer.daily_limit']");
        var stored = site.inputValue();
        assertThat(member).hasValue("7");
        member.fill("9");
        site.fill("77");
        page.navigate("/admin/dashboard");
        expectTheBrowserAsked();
        assertThat(typedAndWaiting(page)).doesNotContain("ai_answer.daily_limit");
        siteSettings().set("ai_answer.member_daily_limit", "8");
        comeBack(page);
        assertThat(member).hasValue("8");
        assertThat(site).hasValue(stored);
        assertThat(page.locator("#settings-bar")).isHidden();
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
        saveAndLeave("#points-submit", "'창 시험 첫째' 포인트를 저장했습니다.");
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
        var member = users.findByUsername(this.member).orElseThrow();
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
        saveAndClose("#info-submit", "회원 '" + this.member + "'의 정보를 수정했습니다.");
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
