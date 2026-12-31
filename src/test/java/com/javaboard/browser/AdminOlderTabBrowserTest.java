package com.javaboard.browser;

import com.javaboard.support.BrowserTest;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import org.junit.jupiter.api.AfterAll;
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
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Two tabs, or two administrators: a form opened before something was saved elsewhere puts no older value back. It is
 * refused and says how to see the values of now, or only what was changed in it is saved.
 */
@BrowserTest
class AdminOlderTabBrowserTest extends AdminFormsTestSupport {

    private static final String REFUSED = "그사이 다른 창에서 값이 바뀌어 저장하지 않았습니다.";

    /** A member's dialogs send what was there before too, and the server takes only what was changed (MemberEditMerge). */
    private static final Set<String> TAKES_ONLY_CHANGES = Set.of("members#info-dialog", "members#groups-dialog");

    /** Every form that is part of a page itself and saved by a script. {@link #everyFormOfAPageIsListed} finds one that is missing. */
    private static final List<Form> PAGE_FORMS = List.of(
            form("ad-check", "settings-form", "[name=dailyLimit]", "499"),
            form("ad-check", "prompt-openai", "[name=prompt]", "- 다른 탭 기준").in("ai-prompts").openedBy(tab("prompts")),
            form("ai", "choice-form", "[name=second]", "claude/claude-haiku-5-5"),
            form("ai", "prices-form", "[name='openai/gpt-6-luna-input']", "0.7"),
            form("ai-answers", "boards-form", "select", "ADMINS"),
            form("ai-answers", "limits-form", "[name='ai_answer.member_daily_limit']", "6"),
            form("ai-answers", "prompts-form", "[name='ai_answer.prompt.openai']", "- 다른 탭 프롬프트").openedBy(tab("prompts")),
            form("attendance", "attendance-settings", "[name='attendance.page_size']", "25"),
            form("banner-slots", "blocked-form", "[name=text]", "다른 탭 문구"),
            form("banners", "settings-form", "[name=flushSeconds]", "65"),
            form("bot-block", "bot-block-form", "[name=userAgents]", "OtherTabBot"),
            form("bot-block", "turnstile-form", "[name=passHours]", "28").openedBy(tab("turnstile")),
            form("editor", "editor-policy-form", "[name=allowed]", ANOTHER),
            form("emergency-alerts", "alert-settings", "[name='alert.rate_limit_repeat_minutes']", "34").openedBy(tab("settings")),
            form("link-summary", "settings-form", "[name=dailyLimit]", "299"),
            form("link-summary", "prompt-openai", "[name=prompt]", "- 다른 탭 프롬프트").in("ai-prompts").openedBy(tab("prompts")),
            form("mail", "server-form", "[name=host]", "smtp.example.net"),
            form("mail", "verification-form", "[name=hours]", "28").openedBy(tab("verification")),
            form("mail", "template-reauth", "[name=subject]", "다른 탭 제목").openedBy(tab("reauth")),
            form("marketing", "footer-form", "[name=footer]", "다른 탭 문구"),
            form("marketing", "notice-form", "[name=subject]", "다른 탭 제목"),
            form("mcp", "mcp-boards-form", "[name=open]", ANOTHER).openedBy(tab("boards")),
            form("mcp", "mcp-settings", "[name='mcp.comment_max']", "29"),
            form("member-levels", "highest-form", "[name=highest]", "11"),
            form("minigames", "game-snail", "[name='minigame.snail.daily_plays']", "24").openedBy(tab("snail")),
            form("policies", "policy-terms-draft", "[name=content]", "다른 탭 초안"),
            form("policies", "policy-terms-typo", "[name=content]", "다른 탭 공식본").openedBy(tab -> {
                tab.locator("#policy-terms .policy-versions summary").click();
                tab.locator("#policy-terms .policy-typo").click();
            }),
            form("popups/{popup}/edit", "popup-form", "[name=name]", "다른 탭 팝업").in("popup-edit"),
            form("reports", "reasons-form", "[name=reasons]", "다른 탭 항목"),
            form("restrictions", "restrictions-form", "[name=notice]", "다른 탭 안내"),
            form("visit-stats", "sidebar-form", "[name=show]", ANOTHER),
            form("word-filter", "word-filter-form", "[name=content]", "다른탭금지어"));

    /** The other forms of a page without an address of their own, and why nothing stored is saved over, or where that is tested. */
    private static final Map<String, String> SAVES_OVER_NOTHING = Map.ofEntries(
            Map.entry("ad-check#try-form", "asks about a text"),
            Map.entry("google-analytics-setup#property-form", "refused as the others are, by its script"),
            Map.entry("ai-answers#try-form", "asks about a search"),
            Map.entry("link-summary#try-form", "asks about a link"),
            Map.entry("mail#test-form", "sends a mail"),
            Map.entry("marketing-edit#marketing-form", "adds a sending"),
            Map.entry("word-filter#word-scan-form", "looks for words"),
            Map.entry("minigame-vote-questions#vote-question-new", "adds a question"),
            Map.entry("minigame-vote-questions#", "refused as the others are: DailyVoteQuestionsTest.aWaitingOneIsChangedUnlessItSaysSomethingElseByNow"),
            Map.entry("badges#", "one switch"),
            Map.entry("banner-slots#", "one choice each, saved at once"),
            Map.entry("site-settings#settings-form", "refused as the others are: onlyASettingChangedHereCanBeOlder"),
            Map.entry("editor#phone-tools-form", "refused as the others are: aPhonesToolsChosenElsewhereStay"));

    private static Form form(String screen, String id, String box, String stores) {
        return new Form(screen, id, screen, null, null, box, stores);
    }

    /** A form on a tab of its screen. */
    private static java.util.function.Consumer<Page> tab(String id) {
        return screen -> screen.locator(".opt-tabs [data-tab='" + id + "']").click();
    }

    AdminOlderTabBrowserTest() {
        super(2);
    }

    @BeforeAll
    void aPopupAndAPolicy() throws Exception {
        siteSettings().keep("policy.terms", "mail.security");
        make("popup", "popups", """
                {"name":"창 시험","type":"LAYER","width":420,"height":360,"contentFormat":"TEXT","content":"내용","hideDays":1,"active":false}""");
        call("PUT", "policies/terms", "{\"content\":\"창 시험 약관\"}");
        call("POST", "policies/terms/publish", "{\"effectiveDate\":null}");
    }

    @AfterAll
    void withoutThePolicy() {
        jdbcTemplate.update("DELETE FROM policy_versions");
        jdbcTemplate.update("DELETE FROM policy_drafts");
    }

    @Test
    void everyFormOfAPageIsListed() throws IOException {
        var dialog = Pattern.compile("<dialog\\b.*?</dialog>|<!--.*?-->", Pattern.DOTALL);
        var form = Pattern.compile("<form\\b(?![^>]*(?:action=|th:replace))[^>]*>");
        var id = Pattern.compile("\\bid=\"([^\"]*)\"");
        var found = new ArrayList<String>();
        try (var templates = Files.list(Path.of("src/main/resources/templates/admin"))) {
            for (var template : templates.filter(file -> file.toString().endsWith(".html")).toList()) {
                form.matcher(dialog.matcher(Files.readString(template)).replaceAll("")).results().map(match -> id.matcher(match.group()))
                        .forEach(match -> found.add(template.getFileName().toString().replace(".html", "#") + (match.find() ? match.group(1) : "")));
            }
        }
        // Of an id the template puts together, any one of them is listed.
        var listed = Stream.concat(PAGE_FORMS.stream().map(one -> one.template() + "#" + one.id()), SAVES_OVER_NOTHING.keySet().stream())
                .toList();
        assertThat(found.stream().distinct()).as("forms in the templates, all of them listed here").allSatisfy(one ->
                assertThat(listed).as(one).anyMatch(Pattern.compile(one.replaceAll("[|']|\\s\\+\\s", "").replaceAll("\\$\\{[^}]*}", ".+")).asMatchPredicate()));
    }

    @TestFactory
    Stream<DynamicTest> anOlderFormPutsNothingBack() {
        return Stream.concat(DIALOGS.stream().filter(form -> form.stores() != null), PAGE_FORMS.stream())
                .map(form -> DynamicTest.dynamicTest(form.toString(), () -> {
                    visit(page, form);
                    open(page, form);
                    var box = box(page, form);
                    var before = held(box);
                    var others = otherBoxes(form);

                    var now = saveInAnotherTab(form, form.stores());
                    assertThat(now).isNotEqualTo(before);
                    if (TAKES_ONLY_CHANGES.contains(form.toString())) {
                        save(page, form);
                        visit(page, form);
                    } else {
                        // One with a bar that saves what was changed has nothing to save before.
                        if (hasBar(form)) {
                            put(box, isChoice(box) ? ANOTHER : before.equals("7") ? "8" : "7");
                        }
                        submit(page, form).click();
                        assertThat(page.getByText(REFUSED)).isVisible();
                        if (hasBar(form)) {
                            page.locator("#settings-bar [type=reset]").click();
                        }
                        leaveAndLoadAgain(isDialog(form) ? () -> page.keyboard().press("Escape") : page::reload);
                    }
                    open(page, form);
                    assertThat(held(box)).as("saved in the other tab").isEqualTo(now);
                    assertThat(otherBoxes(form)).as("what the other tab left alone").isEqualTo(others);

                    if (isDialog(form)) {
                        page.keyboard().press("Escape");
                        saveInAnotherTab(form, before);
                        open(page, form);
                        assertThat(held(box)).as("opened from the list of before that").isEqualTo(before);
                    } else {
                        put(box, before);
                        save(page, form);
                    }
                }));
    }

    /** Whether the bar of a screen of settings saves the form, with every other one that was changed. */
    private boolean hasBar(Form form) {
        return !isDialog(form) && page.locator("#settings-bar").count() > 0;
    }

    private static boolean isChoice(Locator box) {
        return (Boolean) box.evaluate("box => box.type === 'checkbox' || Boolean(box.options)");
    }

    private static boolean isDialog(Form form) {
        return form.id().endsWith("-dialog");
    }

    /** What the box holds in the other tab as it is saved there. */
    private String saveInAnotherTab(Form form, String value) {
        var tab = context.newPage();
        visit(tab, form);
        open(tab, form);
        put(box(tab, form), value);
        var saved = held(box(tab, form));
        save(tab, form);
        tab.close();
        return saved;
    }

    /** The settings screen saves only what was changed on it, whatever else was changed elsewhere. */
    @Test
    void onlyASettingChangedHereCanBeOlder() throws Exception {
        siteSettings().keep("site.title", "site.description");
        page.navigate("/admin/settings#setting-site.title");
        page.locator("[name='site.title']").fill("이 창 제목");
        call("PUT", "settings", "{\"settingKey\":\"site.description\",\"settingValue\":\"다른 창 설명\"}");
        page.locator("#settings-submit").click();
        assertThat(page.locator("#settings-bar")).isHidden();
        assertThat(page.locator("[name='site.title']")).hasValue("이 창 제목");
        assertThat(page.locator("[name='site.description']")).hasValue("다른 창 설명");

        page.locator("[name='site.title']").fill("늦은 제목");
        call("PUT", "settings", "{\"settingKey\":\"site.title\",\"settingValue\":\"다른 창 제목\"}");
        page.locator("#settings-submit").click();
        assertThat(page.locator("#settings-errors")).containsText(REFUSED);
        page.locator("#settings-bar button[type=reset]").click();
        leaveAndLoadAgain(page::reload);
        assertThat(page.locator("[name='site.title']")).hasValue("다른 창 제목");
    }

    /** It has buttons that move the tools instead of a box to write in. */
    @Test
    void aPhonesToolsChosenElsewhereStay() throws Exception {
        page.navigate("/admin/editor");
        page.locator(".phone-rest [data-key=italic] button").click();
        call("PUT", "editor/phone-tools", "{\"tools\":[\"link\"]}");
        page.locator("#phone-tools-form button[type=submit]").click();
        assertThat(page.locator("#phone-tools-errors")).hasText(REFUSED + " 화면을 새로 고치면 지금 값이 보입니다.");
        leaveAndLoadAgain(page::reload);
        assertThat(page.locator(".phone-first li")).hasText(new String[]{"⋮⋮링크"});
        call("PUT", "editor/phone-tools", "{\"tools\":[\"image\",\"bold\",\"link\",\"youtube\",\"bulletList\"]}");
    }

    /** Of radio buttons, taking one leaves the others: more than one box changes. */
    @Test
    void aChoiceMadeElsewhereStays() {
        var choice = "#server-form [name=security][value=%s]";
        siteSettings().keep("mail.security");
        siteSettings().set("mail.security", "STARTTLS");
        page.navigate("/admin/mail");
        page.locator(choice.formatted("SSL")).check();
        siteSettings().set("mail.security", "NONE");
        page.locator("#settings-submit").click();
        assertThat(page.getByText(REFUSED)).isVisible();
        page.locator("#settings-bar [type=reset]").click();
        leaveAndLoadAgain(page::reload);
        assertThat(page.locator(choice.formatted("NONE"))).isChecked();
    }

    /** Its days are chosen with buttons over the boxes that are saved (site-ui/when-pick.js). */
    @Test
    void aNoticesPeriodChosenElsewhereStays() throws Exception {
        var article = jdbcTemplate.queryForObject("SELECT id FROM articles WHERE board_id = ?", Long.class, first);
        var notice = "boards/" + first + "/articles/" + article + "/siteNotice";
        var dialog = page.locator("#site-notice-dialog");
        page.navigate("/admin/boards/" + first + "/notices");
        page.locator(".site-notice-edit").click();
        assertThat(dialog.locator(".when-says")).hasText("지금부터 내릴 때까지 목록 위에 보입니다.");
        call("PUT", notice, "{\"siteNotice\":true,\"startsAt\":\"\",\"endsAt\":\"2098-12-31T18:00\"}");
        dialog.locator("#site-notice-submit").click();
        assertThat(dialog.locator("#site-notice-errors")).hasText(REFUSED + " 이 창을 닫고 다시 열면 지금 값이 보입니다.");
        leaveAndLoadAgain(() -> page.keyboard().press("Escape"));
        page.locator(".site-notice-edit").click();
        assertThat(dialog.locator(".when-says")).hasText("지금부터 2098년 12월 31일(수) 오후 6시까지 목록 위에 보입니다.");
        call("PUT", notice, "{\"siteNotice\":false}");
    }

    /** It asked where what a level going away has moves to, while the highest one was changed elsewhere. */
    @Test
    void theHighestLevelIsNotLoweredFromAnotherOneThanItSays() throws Exception {
        page.navigate("/admin/member-levels");
        page.locator("#highest-level").fill("5");
        page.locator("#highest-submit").click();
        assertThat(page.locator("#lower-title")).hasText("최고 레벨을 10에서 5(으)로 낮추기");
        call("PUT", "member-levels/highest", "{\"highest\":11}");
        page.locator("#lower-submit").click();
        assertThat(page.locator("#lower-errors")).hasText(REFUSED + " 이 창을 닫고 다시 열면 지금 값이 보입니다.");
        leaveAndLoadAgain(() -> page.keyboard().press("Escape"));
        assertThat(page.locator("#highest-level")).hasValue("11");
        call("PUT", "member-levels/highest", "{\"highest\":10}");
    }

    /** One press saves every way at once, also the ones chosen elsewhere since. */
    @Test
    void theWaysToReceiveMarketingChosenElsewhereStay() {
        siteSettings().set("marketing.channels", "notification");
        page.navigate("/admin/policies");
        page.locator("#policy-tabs [data-tab=marketing]").click();
        var message = page.locator(".marketing-channel[value=message]");
        siteSettings().set("marketing.channels", "email,notification");
        message.click();
        assertThat(page.locator("#marketing-channels-errors")).hasText(REFUSED + " 화면을 새로 고치면 지금 값이 보입니다.");
        assertThat(message).not().isChecked();
        page.reload();
        assertThat(ways()).isEqualTo("email,notification");
        message.click();
        expectNotice("마케팅 정보를 받을 방법을 저장했습니다.");
        page.reload();
        assertThat(ways()).isEqualTo("email,notification,message");
    }

    private String ways() {
        return (String) page.locator(".marketing-channel").evaluateAll("all => all.filter(way => way.checked).map(way => way.value).join()");
    }

    /** Publishing saves what the page shows as the draft first: not over a draft someone else saved since. */
    @Test
    void aDraftChangedElsewhereIsNotPublishedOver() throws Exception {
        page.navigate("/admin/policies");
        page.locator("#policy-terms-content").fill("이 탭에서 쓴 약관");
        call("PUT", "policies/terms", "{\"content\":\"그사이 다른 탭에서 저장한 초안\"}");
        page.locator("#policy-terms .policy-publish").click();
        page.locator("#publish-confirm").click();
        assertThat(page.locator("#publish-errors")).hasText(REFUSED + " 쓰던 글을 복사해 두고 화면을 새로 고치면 지금 값이 보입니다.");
        assertThat(page.locator("#policy-terms-content")).hasValue("이 탭에서 쓴 약관");
        page.reload();
        assertThat(page.locator("#policy-terms-content")).hasValue("그사이 다른 탭에서 저장한 초안");
        call("PUT", "policies/terms", "{\"content\":\"창 시험 약관\"}");
    }

    /** What the refusal says to do: the page behind a dialog is loaded again by itself once that is closed. */
    private void leaveAndLoadAgain(Runnable leaving) {
        page.evaluate("window.older = true");
        leaving.run();
        page.waitForFunction("() => !window.older && document.readyState === 'complete'");
    }

    private static Locator submit(Page tab, Form form) {
        var bar = tab.locator("#settings-submit");
        return bar.count() > 0 && !isDialog(form) ? bar
                : tab.locator("#%1$s button[type=submit], button[type=submit][form=%1$s], #%1$s #acl-save".formatted(form.id())).first();
    }

    /** Saves and waits until the page says so; a form that stays open says it by its button to leave. */
    private static void save(Page tab, Form form) {
        var answer = tab.waitForResponse(response -> Set.of("PUT", "PATCH", "POST").contains(response.request().method()),
                () -> submit(tab, form).click());
        assertThat(answer.ok()).as(() -> form + " " + answer.text()).isTrue();
        assertThat(tab.locator(".site-toast:visible, [data-close]:visible:text-is('닫기')").first()).isVisible();
    }

    /** What the form holds but for the box that is changed. */
    private String otherBoxes(Form form) {
        return (String) page.locator("#" + form.id()).evaluate("""
                (form, changed) => [...form.querySelectorAll("input:not([type=file], [name=_csrf]), select, textarea")]
                    .filter(box => box !== form.querySelector(changed))
                    .map(box => `${box.name || box.id}=${["checkbox", "radio"].includes(box.type) ? box.checked : box.value}`).join("\\n")""",
                form.box());
    }
}
