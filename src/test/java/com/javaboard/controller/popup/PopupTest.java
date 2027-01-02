package com.javaboard.controller.popup;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.popup.PopupCounter;
import com.javaboard.service.popup.PopupImageService;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Popup notices: the admin API and screens (V41), what site pages draw for whom and where, the popup window and the
 * administrator's preview, web editor bodies with their own images, and the daily counts the popup script reports.
 * Popups show on every site page of the shared context, so each test removes its popups. Usernames start with "pop-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PopupTest extends BoardWebTest {

    private static final String ADMIN = "pop-admin";
    private static final String MEMBER = "pop-member";
    private static final String POPUPS = "/api/admin/popups";
    private static final String ROBOT = "Mozilla/5.0 (compatible; Googlebot/2.1; +http://www.google.com/bot.html)";
    /** The smallest valid PNG start: the signature, then anything. */
    private static final byte[] PNG_HEAD = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13, 'I', 'H', 'D', 'R'};

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private PopupCounter counter;

    @Autowired
    private PopupImageService images;

    @BeforeAll
    void seed() {
        members(Map.of(MEMBER, "팝업회원"));
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(userRepository.save(
                new User(ADMIN, passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
    }

    @AfterEach
    void removePopups() {
        counter.flush();
        jdbcTemplate.update("DELETE FROM popup_daily_stats");
        jdbcTemplate.update("DELETE FROM popup_images");
        jdbcTemplate.update("DELETE FROM popups");
    }

    private HttpResponse<String> call(String method, String path, String body) throws Exception {
        return sendJson(method, path, ADMIN, PASSWORD, body);
    }

    /** Draws an unsaved popup the way the form's preview asks for it. */
    private HttpResponse<String> draft(String username, String query, String body) throws Exception {
        return send(withCsrf(request(POPUPS + "/draft" + query, username, PASSWORD)
                .setHeader("Accept", "text/html, application/problem+json").header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)), username, PASSWORD));
    }

    private static String popup(String name, String extra) {
        return """
                {"name":"%s","type":"LAYER","width":420,"height":360,"contentFormat":"TEXT","content":"%s 내용",
                 "hideDays":1,"active":true%s}""".formatted(name, name, extra);
    }

    private long create(String body) throws Exception {
        var response = call("POST", POPUPS, body);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return JsonPath.parse(response.body()).read("$.id", Long.class);
    }

    private String visitorPage(String path) throws Exception {
        return page(browser(), path);
    }

    private HttpClient admin() throws Exception {
        var client = browser();
        login(client, ADMIN, PASSWORD);
        return client;
    }

    private int post(HttpClient browser, String path, String userAgent) throws Exception {
        return browser.send(request(path).setHeader(HttpHeaders.USER_AGENT, userAgent)
                .POST(HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString()).statusCode();
    }

    private Map<String, Object> stats(long id) {
        return jdbcTemplate.queryForMap("SELECT COALESCE(SUM(impressions), 0) AS impressions, COALESCE(SUM(clicks), 0) AS clicks, "
                + "COALESCE(SUM(hides), 0) AS hides FROM popup_daily_stats WHERE popup_id = ?", id);
    }

    private static long number(Object value) {
        return ((Number) value).longValue();
    }

    /** The list's order is the order on the screen; a new popup comes first, ▲▼ move one place. */
    @Test
    void theOrderIsChangedInTheListAndANewPopupComesFirst() throws Exception {
        long first = create(popup("zqorderone", ""));
        long second = create(popup("zqordertwo", ""));
        long third = create(popup("zqorderthree", ""));
        assertThat(order()).containsExactly(third, second, first);

        assertThat(move(first, "UP")).isEqualTo(204);
        assertThat(order()).containsExactly(third, first, second);
        assertThat(lastAudit("POPUP_PLACE")).containsEntry("target_id", String.valueOf(first));
        assertThat(move(third, "DOWN")).isEqualTo(204);
        assertThat(order()).containsExactly(first, third, second);
        assertThat(move(first, "UP")).as("already first").isEqualTo(204);
        assertThat(order()).containsExactly(first, third, second);
        assertThat(visitorPage("/")).satisfies(inOrder("zqorderone 내용", "zqorderthree 내용", "zqordertwo 내용"));

        assertThat(call("PUT", POPUPS + "/" + third, popup("zqorderthree", "")).statusCode()).isEqualTo(200);
        assertThat(order()).as("saving a popup keeps its place").containsExactly(first, third, second);
        assertThat(move(first, "SIDEWAYS")).isEqualTo(400);
        assertThat(call("PATCH", POPUPS + "/" + first + "/place", "{}").statusCode()).isEqualTo(400);
        assertThat(move(999_999, "UP")).isEqualTo(404);
    }

    private int move(long id, String direction) throws Exception {
        return call("PATCH", POPUPS + "/" + id + "/place", "{\"direction\":\"" + direction + "\"}").statusCode();
    }

    private java.util.List<Long> order() {
        return jdbcTemplate.queryForList("SELECT id FROM popups ORDER BY sort_order, id DESC", Long.class);
    }

    @Test
    void popupsShowWhereWhenAndToWhomTheyAreMeantFor() throws Exception {
        long home = create(popup("zqpophome", ""));
        long everywhere = create(popup("zqpopall", ",\"placement\":\"ALL\",\"positionTop\":40,\"offsetX\":-60,\"hideDays\":7"));
        long members = create(popup("zqpopmember", ",\"placement\":\"ALL\",\"audience\":\"MEMBER\""));
        long visitors = create(popup("zqpopvisitor", ",\"audience\":\"VISITOR\",\"hideDays\":0"));
        long ended = create(popup("zqpopended", ",\"startsAt\":\"2020-01-01T00:00\",\"endsAt\":\"2020-02-01T00:00\""));
        long later = create(popup("zqpoplater", ",\"startsAt\":\"2999-01-01T00:00\""));
        long off = create(popup("zqpopoff", ",\"active\":false"));
        assertThat(lastAudit("POPUP_CREATE")).containsEntry("target_id", String.valueOf(off));

        var visitorHome = visitorPage("/");
        assertThat(visitorHome).contains("data-popup=\"" + home + "\"", "zqpophome 내용", "오늘 하루 보지 않기",
                        "data-popup=\"" + everywhere + "\"", "data-top=\"40\"", "data-offset-x=\"-60\"", "7일 동안 보지 않기",
                        "data-popup=\"" + visitors + "\"", "site-ui/popup", "data-report=\"/popups/" + home + "\"")
                .doesNotContain("zqpopmember", "zqpopended", "zqpoplater", "zqpopoff", "style=");
        var visitorBox = visitorHome.substring(visitorHome.indexOf("data-popup=\"" + visitors + "\""));
        assertThat(visitorBox.substring(0, visitorBox.indexOf("</dialog>"))).as("no box for 0 days")
                .doesNotContain("popup-hide");
        var memberHome = page(member(MEMBER), "/");
        assertThat(memberHome).contains("zqpophome", "zqpopall", "zqpopmember").doesNotContain("zqpopvisitor");

        var search = visitorPage("/search?q=x");
        assertThat(search).contains("zqpopall").doesNotContain("zqpophome", "zqpopvisitor");
        assertThat(visitorPage("/login")).as("narrow pages too").contains("zqpopall");

        var list = page(admin(), "/admin/popups");
        assertThat(list).contains("zqpophome", "게시 중", "예정", "종료", "꺼짐", "가운데에서 왼쪽 60", "/admin/popups/" + home + "/edit",
                "/admin/popups/" + home + "/preview");
        assertThat(page(admin(), "/admin/popups/" + home + "/edit")).contains("zqpophome 내용", "data-rich-editor",
                "data-upload-url=\"/admin/popup-images\"", "site-ui/rich");
        assertThat(page(admin(), "/admin/popups/new")).contains("popup-form", "data-rich-editor");
        assertThat(members).isPositive();
        assertThat(ended).isPositive();
        assertThat(later).isPositive();
    }

    @Test
    void aTopBarIsABarNotADialog() throws Exception {
        long bar = create(popup("zqpopbar", ",\"type\":\"TOP_BAR\",\"placement\":\"ALL\""));
        var home = visitorPage("/");
        var start = home.indexOf("data-popup=\"" + bar + "\"");
        assertThat(start).isPositive();
        var tag = home.substring(home.lastIndexOf("<", start), start);
        assertThat(tag).startsWith("<div").contains("site-popup-top", "hidden");
        assertThat(home).contains("data-type=\"TOP_BAR\"", "zqpopbar 내용", "site-ui/popup");
        assertThat(page(admin(), "/admin/popups/new")).contains("value=\"TOP_BAR\"", "맨 위 띠");
        assertThat(page(admin(), "/admin/popups")).contains("사이트 맨 위 띠");
    }

    @Test
    void aDraftIsDrawnLikeTheSavedPopupButNothingIsKept() throws Exception {
        long mine = JsonPath.parse(uploadFile("/admin/popup-images", ADMIN, PASSWORD, "mine.png", "image/png",
                png(30, 20)).body()).read("$.id", Long.class);
        long other = JsonPath.parse(uploadFile("/admin/popup-images", ADMIN, PASSWORD, "other.png", "image/png",
                png(5, 5)).body()).read("$.id", Long.class);
        long saved = create(popup("zqpopsaved", ""));
        jdbcTemplate.update("UPDATE popup_images SET popup_id = ? WHERE id = ?", saved, other);
        var doc = """
                {"type":"doc","content":[{"type":"paragraph","content":[{"type":"text","text":"zqpopdraft <b>"}]},
                 {"type":"image","attrs":{"id":%d}},{"type":"image","attrs":{"id":%d}}]}""".formatted(mine, other);
        var rich = popup("x", ",\"positionTop\":40,\"linkUrl\":\"https://example.com\",\"contentFormat\":\"RICH\",\"contentDoc\":\""
                + doc.replace("\"", "\\\"").replace("\n", " ") + "\"");

        var drawn = draft(ADMIN, "", rich);
        assertThat(drawn.statusCode()).as(drawn.body()).isEqualTo(200);
        assertThat(drawn.body()).contains("data-popup-drawing", "zqpopdraft &lt;b&gt;", "data-width=\"420\"", "data-top=\"40\"",
                        "오늘 하루 보지 않기", "width=\"30\"")
                .doesNotContain("width=\"5\"", "example.com", "data-click", "style=");
        assertThat(draft(ADMIN, "?id=" + saved, rich).body()).as("its own images too").contains("width=\"5\"");
        assertThat(draft(ADMIN, "", popup("zqpopbardraft", ",\"type\":\"TOP_BAR\"")).body())
                .contains("site-popup-top").doesNotContain("<dialog");

        var refused = draft(ADMIN, "", popup("x", "").replace("\"width\":420", "\"width\":50"));
        assertThat(refused.statusCode()).isEqualTo(400);
        assertThat(refused.body()).contains("팝업 크기는 100~2000px이어야 합니다.");
        assertThat(draft(MEMBER, "", rich).statusCode()).isNotEqualTo(200);

        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM popups", Integer.class)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("SELECT popup_id FROM popup_images WHERE id = ?", Long.class, mine)).isNull();
        assertThat(visitorPage("/")).doesNotContain("zqpopdraft");
    }

    @Test
    void wrongValuesAreRefused() throws Exception {
        assertThat(call("POST", POPUPS, popup("x", ",\"startsAt\":\"2026-12-10T00:00\",\"endsAt\":\"2026-12-09T00:00\""))
                .statusCode()).isEqualTo(400);
        assertThat(call("POST", POPUPS, popup("x", ",\"linkUrl\":\"javascript:alert(1)\"")).statusCode()).isEqualTo(400);
        assertThat(call("POST", POPUPS, popup("x", "").replace("\"width\":420", "\"width\":50")).statusCode()).isEqualTo(400);
        assertThat(call("POST", POPUPS, popup("x", "").replace("\"hideDays\":1", "\"hideDays\":400")).statusCode()).isEqualTo(400);
        assertThat(call("POST", POPUPS, popup("x", ",\"positionTop\":-1")).statusCode()).isEqualTo(400);
        assertThat(call("POST", POPUPS, popup("x", ",\"offsetX\":-5001")).statusCode()).isEqualTo(400);
        assertThat(call("POST", POPUPS, popup("x", ",\"backgroundImage\":\"0123456789abcdef0123456789abcdef.png\""))
                .statusCode()).as("not uploaded").isEqualTo(400);
        assertThat(call("PUT", POPUPS + "/999999", popup("x", "")).statusCode()).isEqualTo(404);
        // Neither a picture nor any text: an empty box would open on every visitor's screen.
        String typed = "\"contentFormat\":\"TEXT\",\"content\":\"x 내용\"";
        for (var empty : List.of("\"contentFormat\":\"TEXT\",\"content\":\" \"", "\"contentFormat\":\"TEXT\"",
                "\"contentFormat\":\"RICH\",\"contentDoc\":\"{\\\"type\\\":\\\"doc\\\",\\\"content\\\":[{\\\"type\\\":\\\"paragraph\\\"}]}\"")) {
            var refused = call("POST", POPUPS, popup("x", "").replace(typed, empty));
            assertThat(refused.statusCode()).as(empty).isEqualTo(400);
            assertThat(JsonPath.parse(refused.body()).read("$.errors.backgroundImage[0]", String.class)).isEqualTo("그림을 올리거나 글을 적어 주세요.");
        }
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM popups", Integer.class)).isZero();
    }

    @Test
    void editorBodiesShowWithTheirOwnImagesAndBackgrounds() throws Exception {
        assertThat(uploadFile("/admin/popup-images", ADMIN, PASSWORD, "head.png", "image/png", PNG_HEAD).statusCode())
                .as("a picture whose size cannot be read").isEqualTo(400);
        var uploaded = uploadFile("/admin/popup-images", ADMIN, PASSWORD, "event.png", "image/png", png(30, 20));
        assertThat(uploaded.statusCode()).as(uploaded.body()).isEqualTo(200);
        long image = JsonPath.parse(uploaded.body()).read("$.id", Long.class);
        assertThat(JsonPath.parse(uploaded.body()).read("$.width", Integer.class)).isEqualTo(30);
        long stranger = JsonPath.parse(uploadFile("/admin/popup-images", ADMIN, PASSWORD, "other.png", "image/png",
                png(5, 5)).body()).read("$.id", Long.class);
        jdbcTemplate.update("UPDATE popup_images SET popup_id = ? WHERE id = ?", create(popup("zqpopother", "")), stranger);
        var background = uploadFile(POPUPS + "/backgrounds", ADMIN, PASSWORD, "bg.png", "image/png", PNG_HEAD);
        assertThat(background.statusCode()).as(background.body()).isEqualTo(201);
        var backgroundFile = JsonPath.parse(background.body()).read("$.imageFile", String.class);

        var doc = """
                {"type":"doc","content":[{"type":"paragraph","content":[{"type":"text","text":"굵은 안내","marks":[{"type":"bold"}]}]},
                 {"type":"image","attrs":{"id":%d,"alt":"행사"}},{"type":"image","attrs":{"id":%d}},
                 {"type":"script","content":[{"type":"text","text":"zqpopscript"}]}]}""".formatted(image, stranger);
        long id = create(popup("zqpoprich", ",\"contentFormat\":\"RICH\",\"backgroundImage\":\"" + backgroundFile
                + "\",\"contentDoc\":\"" + doc.replace("\"", "\\\"").replace("\n", " ") + "\""));
        var stored = jdbcTemplate.queryForMap("SELECT content, content_format FROM popups WHERE id = ?", id);
        assertThat(stored).containsEntry("content_format", "RICH");
        assertThat((String) stored.get("content")).contains("굵은 안내").doesNotContain("<");
        assertThat(jdbcTemplate.queryForObject("SELECT popup_id FROM popup_images WHERE id = ?", Long.class, image))
                .isEqualTo(id);

        var home = visitorPage("/");
        var storedName = jdbcTemplate.queryForObject("SELECT stored_name FROM popup_images WHERE id = ?", String.class, image);
        assertThat(home).contains("<strong>굵은 안내</strong>", "src=\"/popup-images/" + storedName + "\"",
                        "width=\"30\"", "data-background=\"/popup-images/" + backgroundFile + "\"")
                .doesNotContain("<script>zqpopscript", "/admin/popup-images");
        var strangerName = jdbcTemplate.queryForObject("SELECT stored_name FROM popup_images WHERE id = ?", String.class, stranger);
        assertThat(home).as("only the popup's own images, not another popup's").doesNotContain(strangerName);
        assertThat(send(request("/popup-images/" + storedName).GET()).statusCode()).isEqualTo(200);
        assertThat(send(request("/popup-images/" + backgroundFile).GET()).statusCode()).isEqualTo(200);
        assertThat(send(request("/admin/popup-images/" + image, ADMIN, PASSWORD).GET()).statusCode()).isEqualTo(200);

        String changedAt = jdbcTemplate.queryForObject("SELECT updated_at FROM popups WHERE id = ?", String.class, id);
        Thread.sleep(5);
        var updated = call("PUT", POPUPS + "/" + id, popup("zqpoprich", ""));
        assertThat(updated.statusCode()).as(updated.body()).isEqualTo(200);
        assertThat(lastAudit("POPUP_UPDATE")).containsEntry("target_id", String.valueOf(id));
        assertThat(jdbcTemplate.queryForObject("SELECT updated_at FROM popups WHERE id = ?", String.class, id)).isNotEqualTo(changedAt);
        assertThat(send(request("/popup-images/" + backgroundFile).GET()).statusCode()).as("old background deleted")
                .isEqualTo(404);
        // An image the body no longer shows waits for the cleanup: the form is still open, where it can be put back.
        assertThat(popupOf(image)).isNull();
        var again = call("PUT", POPUPS + "/" + id, popup("zqpoprich", ",\"contentFormat\":\"RICH\",\"contentDoc\":\""
                + doc.replace("\"", "\\\"").replace("\n", " ") + "\""));
        assertThat(again.statusCode()).as(again.body()).isEqualTo(200);
        assertThat(popupOf(image)).isEqualTo(id);
        assertThat(visitorPage("/")).contains("src=\"/popup-images/" + storedName + "\"");
        assertThat(call("PUT", POPUPS + "/" + id, popup("zqpoprich", "")).statusCode()).isEqualTo(200);
        jdbcTemplate.update("UPDATE popup_images SET created_at = ? WHERE id = ?",
                java.sql.Timestamp.from(java.time.Instant.now().minus(java.time.Duration.ofDays(2))), image);
        images.removeLoose();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM popup_images WHERE id = ?", Integer.class, image)).isZero();
        assertThat(send(request("/popup-images/" + storedName).GET()).statusCode()).isEqualTo(404);
    }

    private Long popupOf(long image) {
        return jdbcTemplate.queryForObject("SELECT popup_id FROM popup_images WHERE id = ?", Long.class, image);
    }

    /** The list's switch turns a popup on and off by itself. */
    @Test
    void aPopupIsSwitchedOnAndOffInTheList() throws Exception {
        long id = create(popup("zqpopswitch", ",\"hideDays\":3"));
        assertThat(visitorPage("/")).contains("zqpopswitch 내용");
        int before = switchesAudited();
        for (int again = 0; again < 2; again++) {
            assertThat(turn(id, "false")).isEqualTo(204);
        }
        assertThat(switchesAudited() - before).as("once: it was off already").isEqualTo(1);
        assertThat(lastAudit("POPUP_UPDATE")).containsEntry("target_id", String.valueOf(id))
                .containsEntry("detail", "username=pop-admin, active=false");
        assertThat(visitorPage("/")).doesNotContain("zqpopswitch");
        assertThat(appCall("GET", "/api/v1/popups?home=true", null, null).body()).doesNotContain("zqpopswitch");
        assertThat(page(admin(), "/admin/popups")).contains(">꺼짐<", "zqpopswitch 사이트에 보이기", "3일 보지 않기");

        assertThat(turn(id, "true")).isEqualTo(204);
        assertThat(visitorPage("/")).contains("zqpopswitch 내용", "3일 동안 보지 않기");
        assertThat(turn(id, "null")).isEqualTo(400);
        assertThat(turn(999_999, "true")).isEqualTo(404);
        assertThat(sendJson("PUT", POPUPS + "/" + id + "/on", MEMBER, PASSWORD, "{\"on\":false}").statusCode()).isNotEqualTo(204);
        assertThat(visitorPage("/")).contains("zqpopswitch 내용");
    }

    private int turn(long id, String on) throws Exception {
        return call("PUT", POPUPS + "/" + id + "/on", "{\"on\":" + on + "}").statusCode();
    }

    private int switchesAudited() {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM admin_audit_logs WHERE action = 'POPUP_UPDATE' AND detail LIKE '%active=%'", Integer.class);
    }

    /** "복사": a new popup with everything of this one but its days, and images of its own, saved only by its own form. */
    @Test
    void aCopyIsANewPopupWithImagesOfItsOwn() throws Exception {
        long image = JsonPath.parse(uploadFile("/admin/popup-images", ADMIN, PASSWORD, "event.png", "image/png",
                png(30, 20)).body()).read("$.id", Long.class);
        var background = JsonPath.parse(uploadFile(POPUPS + "/backgrounds", ADMIN, PASSWORD, "bg.png", "image/png", PNG_HEAD)
                .body()).read("$.imageFile", String.class);
        var doc = "{\\\"type\\\":\\\"doc\\\",\\\"content\\\":[{\\\"type\\\":\\\"image\\\",\\\"attrs\\\":{\\\"id\\\":" + image + "}}]}";
        long id = create(popup("zqpopsource", ",\"endsAt\":\"2999-01-01T00:00\",\"linkUrl\":\"https://example.com/source\",\"positionTop\":40,"
                + "\"backgroundImage\":\"" + background + "\",\"contentFormat\":\"RICH\",\"contentDoc\":\"" + doc + "\""));
        assertThat(turn(id, "false")).isEqualTo(204);
        var admin = admin();

        assertThat(page(admin, "/admin/popups")).contains("/admin/popups/" + id + "/copy");
        var copied = copy(ADMIN, id);
        assertThat(copied.statusCode()).as(copied.body()).isEqualTo(200);
        var form = copied.body();
        long own = jdbcTemplate.queryForObject("SELECT MAX(id) FROM popup_images WHERE popup_id IS NULL", Long.class);
        assertThat(own).isNotEqualTo(image);
        assertThat(form).contains("팝업 등록", "value=\"zqpopsource (복사)\"", "https://example.com/source", "/popup-images/",
                        "value=\"40\"", "&quot;id&quot;:" + own)
                .doesNotContain(background, "2999", "&quot;id&quot;:" + image, "data-id=\"" + id + "\"");
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM popups", Integer.class)).as("not saved yet").isEqualTo(1);

        assertThat(call("DELETE", POPUPS + "/" + id, "").statusCode()).isEqualTo(204);
        assertThat(send(request("/admin/popup-images/" + own, ADMIN, PASSWORD).GET()).statusCode()).as("its own file").isEqualTo(200);
        assertThat(copy(ADMIN, id).statusCode()).isEqualTo(404);
        assertThat(copy(MEMBER, id).statusCode()).isNotEqualTo(200);
    }

    private HttpResponse<String> copy(String username, long id) throws Exception {
        return send(withCsrf(request("/admin/popups/" + id + "/copy", username, PASSWORD).setHeader("Accept", "text/html")
                .POST(HttpRequest.BodyPublishers.noBody()), username, PASSWORD));
    }

    @Test
    void thePreviewAndTheDailyCounts() throws Exception {
        long id = create(popup("zqpopcount", ",\"linkUrl\":\"https://example.com/event?from=popup\""));
        long off = create(popup("zqpopcountoff", ",\"active\":false"));
        assertThat(call("POST", POPUPS, popup("zqpopwindow", "").replace("LAYER", "WINDOW")).statusCode()).as("no windows").isEqualTo(400);
        assertThat(page(admin(), "/admin/popups/" + off + "/preview")).contains("zqpopcountoff 내용", "data-popup-drawing", "data-width=");
        assertThat(get(browser(), "/admin/popups/" + off + "/preview").statusCode()).as("administrators only").isNotEqualTo(200);
        assertThat(visitorPage("/")).contains("data-click=\"/popups/" + id + "/click\"");

        // Each browser is given its mark for the day first, then counts once for each.
        var one = browser();
        var two = browser();
        for (var visitor : List.of(one, two)) {
            assertThat(post(visitor, "/popups/" + id + "/seen", "Mozilla/5.0")).as("no CSRF token needed").isEqualTo(202);
            for (int again = 0; again < 3; again++) {
                assertThat(post(visitor, "/popups/" + id + "/seen", "Mozilla/5.0")).isEqualTo(204);
            }
        }
        for (int again = 0; again < 3; again++) {
            assertThat(post(browser(), "/popups/" + id + "/seen", "Mozilla/5.0")).as("no mark kept").isEqualTo(202);
            post(one, "/popups/" + id + "/hidden", "Mozilla/5.0");
            // A link in the body and the popup's own link (below) are one browser's one click.
            assertThat(post(one, "/popups/" + id + "/clicked", "Mozilla/5.0")).isEqualTo(204);
        }
        post(one, "/popups/" + off + "/clicked", "Mozilla/5.0");
        post(one, "/popups/" + id + "/clicked", ROBOT);
        post(one, "/popups/" + id + "/seen", ROBOT);
        post(one, "/popups/" + off + "/seen", "Mozilla/5.0");
        assertThat(get(browser(), "/popups/" + id + "/click").headers().firstValue(HttpHeaders.LOCATION))
                .hasValue("/popups/" + id + "/click?marked=true");
        var click = get(one, "/popups/" + id + "/click");
        assertThat(click.statusCode()).isEqualTo(302);
        assertThat(click.headers().firstValue(HttpHeaders.LOCATION)).hasValue("https://example.com/event?from=popup");
        assertThat(get(one, "/popups/" + id + "/click").headers().firstValue(HttpHeaders.LOCATION))
                .hasValue("https://example.com/event?from=popup");
        // An administrator's preview: followed, not counted.
        assertThat(get(two, "/popups/" + id + "/click?again=true").headers().firstValue(HttpHeaders.LOCATION))
                .hasValue("https://example.com/event?from=popup");
        assertThat(send(request("/popups/" + off + "/click").GET()).statusCode()).as("no link").isEqualTo(404);
        assertThat(number(stats(id).get("impressions"))).as("kept in memory until the batch").isZero();

        counter.flush();
        var counts = stats(id);
        assertThat(number(counts.get("impressions"))).isEqualTo(2);
        assertThat(number(counts.get("clicks"))).as("not the browser's second click today").isEqualTo(1);
        assertThat(number(counts.get("hides"))).isEqualTo(1);
        assertThat(number(stats(off).get("impressions"))).as("not shown now").isZero();
        assertThat(number(stats(off).get("clicks"))).as("not shown now").isZero();

        var statsPage = page(admin(), "/admin/popup-stats?popup=" + id);
        assertThat(statsPage).contains("id=\"item-name\"", "zqpopcount", "첫 화면 · ", "(팝업이 뜬 기간 전체)", "id=\"daily\"", "50.00%", "다시 보지 않기");

        assertThat(page(admin(), "/admin/popup-stats")).contains(">zqpopcount<", "50.00%", "팝업 이름을 누르면 그 팝업만 봅니다.");
        assertThat(page(admin(), "/admin/popup-stats?q=COUNTOFF")).as("part of the name, ignoring case")
                .contains(">zqpopcountoff<").doesNotContain(">zqpopcount<");
        assertThat(page(admin(), "/admin/popup-stats?q=nothing")).contains("찾은 팝업이 없습니다.");
    }

    /** Never while it is shown; its counts go with it, those still in memory too, and the log says who did it. */
    @Test
    void aPopupIsDeletedWithItsCountsOnceItIsNotShown() throws Exception {
        long id = create(popup("zqpopgone", ""));
        long kept = create(popup("zqpopkept", ""));
        var visitor = browser();
        post(visitor, "/popups/" + id + "/seen", "Mozilla/5.0"); // Gives the browser its mark for the day.
        post(visitor, "/popups/" + id + "/seen", "Mozilla/5.0");
        post(visitor, "/popups/" + kept + "/seen", "Mozilla/5.0");
        counter.flush();

        var refused = call("DELETE", POPUPS + "/" + id, "");
        assertThat(refused.statusCode()).isEqualTo(409);
        assertThat(refused.body()).contains("게시 중인 팝업은 삭제할 수 없습니다.");
        assertThat(deleteButton(id)).contains("disabled", "먼저 스위치를 끄세요.");
        assertThat(number(stats(id).get("impressions"))).isEqualTo(1);

        post(visitor, "/popups/" + id + "/hidden", "Mozilla/5.0");
        assertThat(turn(id, "false")).isEqualTo(204);
        assertThat(deleteButton(id)).doesNotContain("disabled", "먼저 스위치를 끄세요.");
        assertThat(sendJson("DELETE", POPUPS + "/" + id, MEMBER, PASSWORD, "").statusCode()).isNotEqualTo(204);
        assertThat(call("DELETE", POPUPS + "/" + id, "").statusCode()).isEqualTo(204);
        counter.flush();
        assertThat(jdbcTemplate.queryForList("SELECT popup_id FROM popup_daily_stats", Long.class)).containsExactly(kept);
        assertThat(lastAudit("POPUP_DELETE")).containsEntry("target_id", String.valueOf(id))
                .containsEntry("user_id", userRepository.findByUsername(ADMIN).orElseThrow().getId());
        assertThat(page(admin(), "/admin/popup-stats")).contains(">zqpopkept<").doesNotContain("zqpopgone");
        assertThat(call("DELETE", POPUPS + "/" + id, "").statusCode()).isEqualTo(404);

        for (var period : List.of(",\"startsAt\":\"2999-01-01T00:00\"", ",\"endsAt\":\"2020-01-01T00:00\"")) {
            long notShown = create(popup("zqpopnotshown", period));
            assertThat(call("DELETE", POPUPS + "/" + notShown, "").statusCode()).as(period).isEqualTo(204);
        }
    }

    /** The popup's 삭제 in the list, its opening tag. */
    private String deleteButton(long id) throws Exception {
        var row = page(admin(), "/admin/popups").split("class=\"popup-row\" data-id=\"" + id + "\"", 2)[1];
        int at = row.indexOf("delete-popup");
        return row.substring(at, row.indexOf('>', at));
    }

    @Test
    void theAppGetsThePopupsOfItsScreenAndVisitor() throws Exception {
        long home = create(popup("zqapphome", ",\"linkUrl\":\"https://example.com/notice\""));
        long everywhere = create(popup("zqappall", ",\"placement\":\"ALL\",\"hideDays\":0"));
        long members = create(popup("zqappmember", ",\"placement\":\"ALL\",\"audience\":\"MEMBER\""));
        create(popup("zqappoff", ",\"active\":false"));

        var visitorHome = appCall("GET", "/api/v1/popups?home=true", null, null);
        assertThat(visitorHome.statusCode()).as(visitorHome.body()).isEqualTo(200);
        var json = JsonPath.parse(visitorHome.body());
        assertThat(json.<List<Integer>>read("$.popups[*].id")).containsExactlyInAnyOrder((int) home, (int) everywhere);
        Map<String, Object> first = json.read("$.popups[?(@.id == " + home + ")]", List.class).isEmpty() ? Map.of()
                : json.<List<Map<String, Object>>>read("$.popups[?(@.id == " + home + ")]").get(0);
        assertThat(first).containsEntry("name", "zqapphome").containsEntry("text", "zqapphome 내용")
                .containsEntry("clickUrl", "/popups/" + home + "/click").containsEntry("hideDays", 1)
                .containsEntry("hideLabel", "오늘 하루 보지 않기").containsEntry("reportPath", "/popups/" + home);
        assertThat(first.get("key")).as("remembered by its number, so an edited popup stays hidden").isEqualTo(String.valueOf(home));

        var visitorElsewhere = appCall("GET", "/api/v1/popups", null, null);
        assertThat(JsonPath.<List<Integer>>read(visitorElsewhere.body(), "$.popups[*].id")).containsExactly((int) everywhere);
        var member = appCall("GET", "/api/v1/popups", appToken(MEMBER, PASSWORD), null);
        assertThat(JsonPath.<List<Integer>>read(member.body(), "$.popups[*].id"))
                .containsExactlyInAnyOrder((int) everywhere, (int) members);
    }
}
