package com.javaboard.controller.board;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.settings.SiteSetting;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.board.inquiry.InquiryViewLimit;
import com.javaboard.service.board.skin.GuestInquiryBoardSkin;
import com.javaboard.service.member.PersonalViewPace;
import com.javaboard.support.InParallel;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;

import java.net.CookieManager;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Security: the name and contact of a 상담 문의 leave the server whole only when a board manager presses "개인정보 보기",
 * which is recorded without them and limited per account ({@link InquiryViewLimit}), so a stolen manager account
 * cannot collect them all. Usernames start with "inqview-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class InquiryPersonalInfoSecurityTest extends BoardWebTest {

    private static final String LIST = "/boards/inqview_desk";
    private static final String FORM = LIST + "/" + GuestInquiryBoardSkin.FORM;
    private static final String POLICY = "policy.inquiry";
    private static final String NAME = "남궁민수";
    private static final String PHONE = "010-2345-6789";

    @Autowired private SiteSettingRepository settings;
    @Autowired private StorageTimeZone storageTimeZone;

    private Board desk;

    @BeforeAll
    void seed() {
        members(Map.of("inqview-asker", "묻는회원", "inqview-manager", "상담담당", "inqview-hour", "한시간담당",
                "inqview-day", "하루담당", "inqview-rush", "급한담당"));
        var group = openGroup("inqview_group", "문의 보기 그룹");
        desk = board(group, "inqview_desk", "상담 창구", true);
        grantDefaults("BOARD", desk.getId());
        allow("BOARD", desk.getId(), AclPermission.WRITE, AclSubjectType.LEVEL, "1");
        for (var manager : List.of("inqview-manager", "inqview-hour", "inqview-day", "inqview-rush")) {
            allow("BOARD", desk.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId(manager));
        }
        jdbcTemplate.update("UPDATE boards SET skin = ?, secret_mode = 'ALWAYS', list_scope = 'OWN' WHERE id = ?",
                GuestInquiryBoardSkin.ID, desk.getId());
        transactionTemplate.executeWithoutResult(status -> {
            var text = "상담 문의에 답하려고 이름과 연락처를 받습니다.";
            var setting = settings.findById(POLICY).orElseGet(() -> new SiteSetting(POLICY, text, "STRING", null));
            setting.setSettingValue(text);
            settings.save(setting);
        });
    }

    /** Visitor posts count toward the all-visitors writing limit of every class sharing this context. */
    @AfterEach
    void forgetVisitorPosts() {
        jdbcTemplate.update("DELETE FROM board_audit_logs WHERE board_id = ? AND user_id IS NULL", desk.getId());
    }

    @Test
    void whatTheServerSendsAManagerIsMaskedUntilTheyAsk() throws Exception {
        long id = ask(browser(), "가려진 문의", NAME, PHONE);
        var manager = member("inqview-manager");
        assertThat(page(manager, LIST)).contains("가려진 문의", "(비회원)")
                .doesNotContain(NAME, "010-2345", "2345-6789");
        assertThat(page(manager, LIST + "/" + id)).contains("010-****-6789", "data-personal-view", "개인정보 보기")
                .doesNotContain(NAME, "2345-6789");
        var token = appToken("inqview-manager", PASSWORD);
        assertThat(appCall("GET", "/api/v1/boards/inqview_desk/articles/" + id, token, null).body())
                .contains("010-****-6789").doesNotContain(NAME, "2345-6789");
        assertThat(appCall("GET", "/api/v1/boards/inqview_desk/articles", token, null).body())
                .contains("가려진 문의").doesNotContain(NAME, "2345-6789");
        assertThat(sights("inqview-manager", id)).isEmpty();

        var shown = view(manager, id);
        assertThat(shown.statusCode()).isEqualTo(200);
        assertThat(shown.headers().firstValue(HttpHeaders.CACHE_CONTROL)).hasValue("no-store");
        assertThat(JsonPath.<List<String>>read(shown.body(), "$.values")).containsExactly(NAME, PHONE);
        assertThat(JsonPath.<String>read(shown.body(), "$.author")).isEqualTo(NAME + " (비회원)");

        assertThat(sights("inqview-manager", id)).singleElement().asString()
                .contains(String.valueOf(id), "board=inqview_desk").doesNotContain(NAME, "2345");
        assertThat(page(manager, LIST + "/" + id)).as("hidden again on the next visit").doesNotContain(NAME, "2345-6789");
    }

    @Test
    void anEmailIsMaskedAndTheAskerSeesTheirOwnWhole() throws Exception {
        var asker = member("inqview-asker");
        long id = ask(asker, "회원이 한 문의", "묻는회원", "asker.long@example.com");
        assertThat(page(asker, LIST + "/" + id)).contains("asker.long@example.com").doesNotContain("data-personal-view");
        var manager = member("inqview-manager");
        assertThat(page(manager, LIST + "/" + id)).contains("data-personal-view").doesNotContain("asker.long@");
        var shown = view(manager, id);
        assertThat(JsonPath.<List<String>>read(shown.body(), "$.values")).containsExactly("묻는회원", "asker.long@example.com");
        assertThat(JsonPath.<Object>read(shown.body(), "$.author")).as("the member's name stays").isNull();
    }

    @Test
    void onlyTheBoardsManagersMayAskAndOnlyWhereSomethingIsHidden() throws Exception {
        long id = ask(browser(), "남이 못 볼 문의", NAME, PHONE);
        var refused = view(member("inqview-asker"), id);
        assertThat(refused.statusCode()).isEqualTo(403);
        assertThat(refused.body()).doesNotContain(NAME, "6789");
        assertThat(view(browser(), id).statusCode()).as("a visitor").isIn(302, 303, 401, 403);
        assertThat(view(member("inqview-manager"), 999_999_999L).statusCode()).isEqualTo(404);

        var plain = board(openGroup("inqview_plain_group", "일반"), "inqview_plain", "일반 게시판", true);
        grantDefaults("BOARD", plain.getId());
        allow("BOARD", plain.getId(), AclPermission.WRITE, AclSubjectType.LEVEL, "1");
        allow("BOARD", plain.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("inqview-manager"));
        var manager = member("inqview-manager");
        long post = write(manager, plain, "일반 글", "숨길 것이 없습니다.");
        assertThat(view(manager, "/boards/inqview_plain/" + post).statusCode()).isEqualTo(404);
        // Another board's address does not open this one's inquiry.
        assertThat(view(manager, "/boards/inqview_plain/" + id).statusCode()).isEqualTo(404);
    }

    @Test
    void theThirtyFirstInquiryInAnHourIsRefusedAndAlerted() throws Exception {
        long first = ask(browser(), "한도 문의 1", NAME, PHONE);
        long second = ask(browser(), "한도 문의 2", NAME, PHONE);
        seen("inqview-hour", 1, 29, Duration.ofMinutes(20));
        var manager = member("inqview-hour");
        assertThat(view(manager, first).statusCode()).as("the 30th").isEqualTo(200);
        var refused = view(manager, second);
        assertThat(refused.statusCode()).isEqualTo(429);
        assertThat(JsonPath.<String>read(refused.body(), "$.error")).contains("1시간 30건까지", "부터 다시 볼 수 있습니다");
        assertThat(refused.body()).doesNotContain(NAME, "6789");
        assertThat(view(manager, first).statusCode()).as("one already seen").isEqualTo(200);
        assertThat(alerts("inqview-hour")).singleElement().asString().contains("inqview-hour", "1시간 30건", "게시판 감사 로그");

        // A super administrator allows more in the site settings.
        set(InquiryViewLimit.HOUR_KEY, "31");
        try {
            assertThat(view(manager, second).statusCode()).isEqualTo(200);
        } finally {
            set(InquiryViewLimit.HOUR_KEY, "30");
        }
    }

    @Test
    void theDayHasItsOwnLimit() throws Exception {
        long first = ask(browser(), "하루 문의 1", NAME, PHONE);
        long second = ask(browser(), "하루 문의 2", NAME, PHONE);
        seen("inqview-day", 1000, 239, Duration.ofHours(5));
        seen("inqview-day", 2000, 50, Duration.ofHours(25));
        var manager = member("inqview-day");
        assertThat(view(manager, first).statusCode()).as("the 240th today").isEqualTo(200);
        assertThat(view(manager, second).body()).contains("하루 240건까지");
    }

    @Test
    void askingInParallelDoesNotPassTheLimit() throws Exception {
        long[] ids = new long[8];
        for (int i = 0; i < ids.length; i++) {
            ids[i] = ask(browser(), "동시 문의 " + i, NAME, PHONE);
            forgetVisitorPosts();
        }
        seen("inqview-rush", 1, 27, Duration.ofMinutes(10));
        var manager = member("inqview-rush");
        var statuses = InParallel.run(ids.length, n -> view(manager, ids[n]).statusCode());
        assertThat(statuses).containsOnly(200, 429);
        assertThat(statuses.stream().filter(status -> status == 200)).hasSize(3);
    }

    private long ask(HttpClient client, String title, String name, String contact) throws Exception {
        var fields = new LinkedHashMap<String, String>();
        fields.put("title", title);
        fields.put("extras[name]", name);
        fields.put("extras[contact]", contact);
        fields.put("content", "상담을 받고 싶습니다.");
        fields.put("password", "inqview-pass1");
        fields.put("agreeInquiry", "true");
        assertThat(location(submitForm(client, FORM, FORM, fields))).isEqualTo(FORM + "?sent");
        return jdbcTemplate.queryForObject("SELECT MAX(id) FROM articles WHERE board_id = ?", Long.class, desk.getId());
    }

    private HttpResponse<String> view(HttpClient client, long id) throws Exception {
        return view(client, LIST + "/" + id);
    }

    /** What the page's script sends. */
    private HttpResponse<String> view(HttpClient client, String post) throws Exception {
        if (((CookieManager) client.cookieHandler().orElseThrow()).getCookieStore().getCookies().isEmpty()) {
            get(client, "/login");
        }
        return client.send(request(post + "/personal").header("X-XSRF-TOKEN", xsrfToken(client))
                .POST(HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString());
    }

    private void set(String key, String value) {
        jdbcTemplate.update("UPDATE site_settings SET setting_value = ? WHERE setting_key = ?", value, key);
    }

    /** {@code count} other inquiries (ids not in use, from {@code -from} down) the manager saw {@code ago}. */
    private void seen(String username, int from, int count, Duration ago) {
        var at = LocalDateTime.ofInstant(Instant.now().minus(ago), storageTimeZone.zone());
        for (int i = 0; i < count; i++) {
            jdbcTemplate.update("""
                    INSERT INTO board_audit_logs (user_id, action, board_id, target_type, target_id, created_at)
                    VALUES (?, 'ARTICLE_PERSONAL_VIEW', ?, 'ARTICLE', ?, ?)""",
                    Long.valueOf(userId(username)), desk.getId(), String.valueOf(-from - i), at);
        }
    }

    private List<String> sights(String username, long id) {
        return jdbcTemplate.query("SELECT target_id, detail FROM board_audit_logs WHERE action = 'ARTICLE_PERSONAL_VIEW' "
                + "AND user_id = ? AND target_id = ?", (row, n) -> row.getString(1) + " " + row.getString(2),
                Long.valueOf(userId(username)), String.valueOf(id));
    }

    private List<String> alerts(String username) {
        return jdbcTemplate.query("SELECT title, message FROM admin_alerts WHERE kind = ? AND alert_key = ?",
                (row, n) -> row.getString(1) + " / " + row.getString(2), PersonalViewPace.KIND,
                "inquiry-hour:" + userId(username));
    }
}
