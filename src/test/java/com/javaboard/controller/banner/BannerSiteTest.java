package com.javaboard.controller.banner;

import com.javaboard.config.PageContentSecurityPolicy;
import com.javaboard.config.SecurityConfig;
import com.javaboard.domain.banner.BannerSlot;
import com.javaboard.domain.board.Article;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.repository.board.BoardRepository;
import com.javaboard.service.banner.SiteBanners;
import com.javaboard.service.board.home.HomeLayout;
import com.javaboard.service.visitor.PreviewRequest;
import com.jayway.jsonpath.JsonPath;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.http.HttpHeaders;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;

import static com.javaboard.support.TestPictures.noise;
import static com.javaboard.support.TestPictures.png;
import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Banners on the site: which ones each slot shows (period, device, active), how impressions and clicks are counted
 * into the daily statistics, and the page policy that lets Google's ad script run only while AdSense is showing.
 */
class BannerSiteTest extends BannerTestSupport {

    @Autowired
    private ArticleRepository articleRepository;
    @Autowired
    private BoardRepository boardRepository;
    @Autowired
    private TransactionTemplate transactionTemplate;
    @Autowired
    private SiteBanners siteBanners;

    private static final String PHONE = "Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) Mobile/15E148";
    private static final String ROBOT = "Mozilla/5.0 (compatible; Googlebot/2.1; +http://www.google.com/bot.html)";

    @Override
    protected String admin() {
        return "banner-site-admin";
    }

    private HttpResponse<String> page(String path, String userAgent) throws Exception {
        return send(htmlRequest(path).setHeader(HttpHeaders.USER_AGENT, userAgent));
    }

    /** The page as the banner form's preview asks for it ({@code device}: pc, phone). */
    private String preview(String path, String device) throws Exception {
        return send(htmlRequest(path).header(PreviewRequest.HEADER, device)).body();
    }

    private HttpResponse<String> page(String path) throws Exception {
        return send(htmlRequest(path));
    }

    /** The markup of one slot: from its data-slot up to the next slot or the end of its column. */
    private static String slot(String html, String name) {
        int start = html.indexOf("data-slot=\"" + name + "\"");
        if (start < 0) {
            return "";
        }
        int end = html.length();
        for (var stop : new String[]{"data-slot=", "</main>", "</aside>"}) {
            int at = html.indexOf(stop, start + 1);
            if (at >= 0) {
                end = Math.min(end, at);
            }
        }
        return html.substring(start, end);
    }

    private Map<String, Object> stats(long bannerId) {
        return jdbcTemplate.queryForMap("SELECT COALESCE(SUM(impressions), 0) AS impressions, COALESCE(SUM(clicks), 0) "
                + "AS clicks FROM banner_daily_stats WHERE banner_id = ?", bannerId);
    }

    private static long number(Object value) {
        return ((Number) value).longValue();
    }

    @Test
    void slotsShowBannersInTheirPeriodForTheVisitorsDevice() throws Exception {
        long home = createGroup("site_home", "HOME_TOP");
        long side = createGroup("site_side", "SIDEBAR_BOTTOM");
        long board = createGroup("site_header", "HEADER_LARGE");
        long live = createBanner(imageBanner(home, "지금", uploadPng(), "https://example.com/now", ""));
        long noLink = createBanner(imageBanner(board, "링크없음", uploadPng(), null, ""));
        long future = createBanner(imageBanner(home, "예정", uploadPng(), null, ",\"startsAt\":\"2099-01-01T00:00\""));
        long ended = createBanner(imageBanner(home, "종료", uploadPng(), null,
                ",\"startsAt\":\"2000-01-01T00:00\",\"endsAt\":\"2000-01-02T00:00\""));
        long off = createBanner(imageBanner(home, "꺼짐", uploadPng(), null, "").replace("\"active\":true", "\"active\":false"));
        long pc = createBanner(imageBanner(side, "PC전용", uploadPng(), null, ",\"device\":\"PC\""));
        long mobile = createBanner(imageBanner(side, "모바일전용", uploadPng(), null, ",\"device\":\"MOBILE\""));

        var desktop = page("/");
        assertThat(desktop.statusCode()).isEqualTo(200);
        String top = slot(desktop.body(), "HOME_TOP");
        // Ad blockers' filter lists hide addresses and classes that say "banner" or "ad"; the site's own banners
        // avoid them (EasyList, AdGuard Base, uBlock filters and List-KR were checked against this markup).
        assertThat(top).doesNotContainIgnoringCase("banner").doesNotContain("/ad", "\"ad", " ad-", "ads/");
        assertThat(desktop.body()).doesNotContain("/site-ui/banner");
        assertThat(top).contains("data-item=\"" + live + "-HOME_TOP\"", "href=\"/go/" + live + "-HOME_TOP\"",
                        "target=\"_blank\"", "rel=\"nofollow sponsored noopener\"", "alt=\"지금 안내\"")
                .doesNotContain("data-item=\"" + future + "-",
                        "data-item=\"" + ended + "-", "data-item=\"" + off + "-");
        assertThat(slot(desktop.body(), "HEADER_LARGE")).contains("data-item=\"" + noLink + "-HEADER_LARGE\"").doesNotContain("/go/" + noLink);
        assertThat(slot(desktop.body(), "SIDEBAR_BOTTOM")).contains("data-item=\"" + pc + "-")
                .doesNotContain("data-item=\"" + mobile + "-");
        assertThat(desktop.body()).satisfies(inOrder("data-slot=\"HOME_TOP\"", "data-slot=\"SIDEBAR_BOTTOM\""));

        var phone = page("/", PHONE);
        assertThat(slot(phone.body(), "SIDEBAR_BOTTOM")).contains("data-item=\"" + mobile + "-")
                .doesNotContain("data-item=\"" + pc + "-");

        // Behind an administrator's preview empty places are marked too, and the device is the one it shows.
        assertThat(page("/").body()).doesNotContain("data-slot=\"HEADER_SMALL\"");
        assertThat(preview("/", "pc")).contains("data-slot=\"HEADER_SMALL\"", "data-slot=\"HEADER_LARGE\"",
                "data-item=\"" + live + "-HOME_TOP\"", "data-item=\"" + pc + "-").doesNotContain("data-item=\"" + mobile + "-");
        assertThat(preview("/", "phone")).contains("data-item=\"" + mobile + "-").doesNotContain("data-item=\"" + pc + "-");

        // A switched-off group shows nothing.
        call("PUT", GROUPS + "/" + home, """
                {"name":"꺼진 그룹","slots":["HOME_TOP"],"active":false}""");
        assertThat(page("/").body()).doesNotContain("data-slot=\"HOME_TOP\"");
    }

    /** The browser keeps a picture's room by it until the picture arrives, so nothing on the page moves then. */
    @Test
    void aPicturesOwnSizeIsToldWithIt() throws Exception {
        createBanner(imageBanner(createGroup("site_size", "HOME_TOP"), "링크 있음", uploadPng(png(1640, 200)), "https://example.com/", ""));
        createBanner(imageBanner(createGroup("site_size_side", "SIDEBAR_BOTTOM"), "링크 없음", uploadPng(png(800, 300)), null, ""));
        createBanner(imageBanner(createGroup("site_size_none", "HEADER_LARGE"), "크기 모름", uploadPng(), null, ""));
        var html = page("/").body();
        assertThat(picture(html, "HOME_TOP")).contains("width=\"01640\"", "height=\"0200\"");
        assertThat(picture(html, "SIDEBAR_BOTTOM")).contains("width=\"0800\"", "height=\"0300\"");
        assertThat(picture(html, "HEADER_LARGE")).contains("src=").doesNotContain("width=", "height=");
    }

    /** A banner is often the heaviest thing on a page, so pages take its smaller file and administrators the uploaded one. */
    @Test
    void aPageShowsTheSmallerFileOfAPicture() throws Exception {
        var uploaded = uploadPng(noise(300, 60));
        createBanner(imageBanner(createGroup("site_smaller", "HOME_TOP"), "작은 파일", uploaded, null, ""));
        var smaller = "/site-images/" + uploaded.replace(".png", ".webp");
        assertThat(picture(page("/").body(), "HOME_TOP")).contains("src=\"" + smaller + "\"", "width=\"0300\"", "height=\"060\"");
        assertThat(page(smaller).headers().firstValue("Content-Type")).hasValue("image/webp");
        assertThat(send(request("/admin/banners", admin(), PASSWORD).header("Accept", "text/html")).body()).contains("/site-images/" + uploaded).doesNotContain(smaller);
    }

    /** Ad blockers hide pictures whose attributes say one of the usual ad sizes (img[width="728"][height="90"]). */
    @Test
    void aPictureOfAnAdsSizeDoesNotSaySoTheWayAdBlockersLookForIt() throws Exception {
        createBanner(imageBanner(createGroup("site_ad_size", "HEADER_LARGE"), "광고 크기", uploadPng(png(728, 90)), "https://example.com/", ""));
        assertThat(picture(page("/").body(), "HEADER_LARGE")).contains("width=\"0728\"", "height=\"090\"")
                .doesNotContain("\"728\"", "\"90\"");
    }

    /** A picture that waits is blank for a moment at every page; a phone does not fetch the ones its page hides. */
    @Test
    void aPictureInViewAsThePageOpensDoesNotWait() throws Exception {
        for (var slot : List.of("HEADER_SMALL", "HEADER_LARGE", "HOME_TOP", "SIDEBAR_BOTTOM", "HOME_COLUMN")) {
            createBanner(imageBanner(createGroup("site_wait_" + slot.toLowerCase(Locale.ROOT), slot), slot, uploadPng(), null, ""));
        }
        try {
            siteSettings().put(HomeLayout.ROWS, "recent\nbanner:site_wait_home_column");
            assertThat(waiting(page("/").body())).as("a computer").isEmpty();
            assertThat(waiting(page("/", PHONE).body())).as("a phone").containsExactlyInAnyOrder("HEADER_SMALL", "HEADER_LARGE", "SIDEBAR_BOTTOM", "HOME_COLUMN");
        } finally {
            siteSettings().put(HomeLayout.ROWS, "");
        }
        assertThat(siteBanners.waits("COMMENTS_BOTTOM", false)).as("under a post's comments").isTrue();
    }

    /** The slots whose picture is fetched only as it comes into view. */
    private static List<String> waiting(String html) {
        return Arrays.stream(BannerSlot.values()).map(BannerSlot::name).filter(slot -> html.contains("data-slot=\"" + slot + "\""))
                .filter(slot -> picture(html, slot).contains("loading=\"lazy\"")).toList();
    }

    /** The tag of the picture in a slot. */
    private static String picture(String html, String slot) {
        var markup = slot(html, slot);
        int start = markup.indexOf("<img");
        return markup.substring(start, markup.indexOf('>', start));
    }

    /** What is chosen for computers, phones and the app is each one's alone. */
    @Test
    void aGroupShowsOnlyOnTheScreensItIsPutInItsPlacesFor() throws Exception {
        String desk = "data-item=\"" + createBanner(imageBanner(createGroup("site_desk", "HOME_TOP:PC,SIDEBAR_BOTTOM"), "책상", uploadPng(), null, "")) + "-";
        String hand = "data-item=\"" + createBanner(imageBanner(createGroup("site_hand", "HOME_TOP:PHONE,HOME_COLUMN"), "손", uploadPng(), null, "")) + "-";
        long app = createBanner(imageBanner(createGroup("site_app", "HOME_TOP:APP"), "앱", uploadPng(), null, ""));
        for (int again = 0; again < 5; again++) { // Never in turn with one of another screen.
            assertThat(slot(page("/").body(), "HOME_TOP")).contains(desk);
            assertThat(slot(page("/", PHONE).body(), "HOME_TOP")).contains(hand);
            assertThat(JsonPath.<List<Integer>>read(send(request("/api/v1/banners?slot=HOME_TOP")).body(), "$.banners[*].id")).containsExactly((int) app);
        }
        assertThat(slot(preview("/", "pc"), "HOME_TOP")).contains(desk);
        assertThat(slot(preview("/", "phone"), "HOME_TOP")).contains(hand);
        assertThat(slot(page("/", PHONE).body(), "SIDEBAR_BOTTOM")).as("a tablet as wide as a computer has the places a phone has not").contains(desk);
        try {
            siteSettings().put(HomeLayout.ROWS, "recent\nbanner:site_hand:phone\n| banner:site_hand:pc");
            assertThat(page("/").body()).doesNotContain("home-wide\" data-slot").satisfies(inOrder("id=\"recent-posts\"", "md:grid-cols-2", hand));
            assertThat(page("/", PHONE).body().split(hand, -1)).as("on top and between the boxes").hasSize(3);
            assertThat(preview("/", "pc").split("data-group=\"site_hand\"", -1)).hasSize(2);
            assertThat(preview("/", "phone").split("data-group=\"site_hand\"", -1)).hasSize(2);
        } finally {
            siteSettings().put(HomeLayout.ROWS, "");
        }
    }

    @Test
    void aGroupPlacedInAHomeColumnShowsWhereItsCodeIsWritten() throws Exception {
        long placed = createBanner(imageBanner(createGroup("site_column", "HOME_COLUMN"), "칸 배너", uploadPng(), null, ""));
        long unplaced = createBanner(imageBanner(createGroup("site_column2", "HOME_COLUMN"), "안 놓은 배너", uploadPng(), null, ""));
        createBanner(imageBanner(createGroup("site_top", "HOME_TOP"), "상단 배너", uploadPng(), null, ""));
        createGroup("site_empty", "HOME_COLUMN");
        assertThat(page("/").body()).as("not placed").doesNotContain("data-slot=\"HOME_COLUMN\"");
        try {
            siteSettings().put(HomeLayout.ROWS, "banner:site_column | popular\nrecent | banner:site_top\nbanner:site_empty | banner:nowhere");
            var wide = page("/").body();
            assertThat(slot(wide, "HOME_COLUMN")).contains("data-item=\"" + placed + "-")
                    .doesNotContain("data-item=\"" + unplaced + "-");
            assertThat(wide.split("data-slot=\"HOME_COLUMN\"", -1)).as("another slot's group and an unknown code draw nothing").hasSize(2);
            assertThat(wide.split("data-slot=\"HOME_TOP\"", -1)).as("only in its own place").hasSize(2);
            assertThat(wide).contains("md:grid-cols-2")
                    .satisfies(inOrder("id=\"home-columns\"", "data-slot=\"HOME_COLUMN\"", "id=\"recent-posts\"", "id=\"popular-posts\""));

            assertThat(wide).as("a group's code is told only behind a preview").doesNotContain("data-group=");
            assertThat(preview("/", "pc")).contains("data-group=\"site_column\"", "data-group=\"site_empty\"", "md:grid-cols-2")
                    .as("no place for a group that is not there").doesNotContain("data-group=\"nowhere\"", "data-group=\"site_top\"");
            assertThat(preview("/", "phone")).doesNotContain("md:grid-cols-2");

            assertThat(page("/", PHONE).body()).as("one column, as written").doesNotContain("md:grid-cols-2")
                    .satisfies(inOrder("id=\"home-columns\"", "data-slot=\"HOME_COLUMN\"", "id=\"popular-posts\"", "id=\"recent-posts\""));

            // A row of its own as wide as both columns, or half of one; a group with no banner now leaves no row.
            siteSettings().put(HomeLayout.ROWS, "recent\nbanner:site_column\nbanner:site_empty\nbanner:site_column2 | popular");
            var rows = page("/").body();
            assertThat(rows.split("home-wide", -1)).as("the newest posts and one banner").hasSize(3);
            assertThat(rows).satisfies(inOrder("id=\"recent-posts\"", "home-wide", "data-item=\"" + placed + "-",
                    "md:grid-cols-2", "data-item=\"" + unplaced + "-", "id=\"popular-posts\""));
            assertThat(page("/", PHONE).body()).as("a phone: as written").satisfies(inOrder("id=\"recent-posts\"",
                    "data-item=\"" + placed + "-", "data-item=\"" + unplaced + "-", "id=\"popular-posts\""));
            assertThat(preview("/", "pc")).as("a place to choose, also an empty one").contains("data-group=\"site_empty\"");
        } finally {
            siteSettings().put(HomeLayout.ROWS, "");
        }
    }

    @Test
    void theBoardSlotShowsAboveBoardPages() throws Exception {
        var group = call("POST", "/api/admin/board-groups", "{\"code\":\"banner_boards\",\"name\":\"배너 게시판\",\"sortOrder\":1}");
        assertThat(group.statusCode()).as(group.body()).isEqualTo(201);
        long groupId = JsonPath.parse(group.body()).read("$.id", Long.class);
        var board = call("POST", "/api/admin/boards", """
                {"groupId":%d,"code":"banner_free","name":"배너 자유","description":" ","pageRows":20,
                 "deletedCommentDisplay":"SHOW_TEXT","sortOrder":0}""".formatted(groupId));
        assertThat(board.statusCode()).as(board.body()).isEqualTo(201);
        long banner = createBanner(imageBanner(createGroup("site_board", "BOARD_TOP"), "게시판 배너", uploadPng(), null, ""));

        var list = page("/boards/banner_free");
        assertThat(list.statusCode()).isEqualTo(200);
        assertThat(slot(list.body(), "BOARD_TOP")).contains("data-item=\"" + banner + "-");
        assertThat(slot(page("/").body(), "BOARD_TOP")).isEmpty();
        assertThat(slot(list.body(), "COMMENTS_BOTTOM")).as("no banner placed there yet").isEmpty();

        long post = transactionTemplate.execute(status -> {
            var author = userRepository.save(new User("banner-post-writer", passwordEncoder.encode(PASSWORD)));
            var saved = articleRepository.saveAndFlush(Article.post(boardRepository.findByCode("banner_free").orElseThrow(),
                    author, "배너 아래 글", "본문", false));
            saved.startThread();
            return saved.getId();
        });
        var view = page("/boards/banner_free/" + post);
        assertThat(view.statusCode()).isEqualTo(200);
        assertThat(view.body()).as("an empty slot draws nothing").doesNotContain("data-slot=\"COMMENTS_BOTTOM\"");
        assertThat(view.body()).as("the list's place is not the post's").doesNotContain("data-item=\"" + banner + "-");
        long above = createBanner(imageBanner(createGroup("site_posts", "ARTICLE_TOP"), "글 위 배너", uploadPng(), null, ""));
        assertThat(page("/boards/banner_free/" + post).body())
                .satisfies(inOrder("data-slot=\"ARTICLE_TOP\"", "data-item=\"" + above + "-", "배너 아래 글"));
        assertThat(page("/boards/banner_free").body()).doesNotContain("data-item=\"" + above + "-");
        // Looked at behind the banner form's preview: its place is marked, and nobody has read the post.
        int views = views(post);
        assertThat(preview("/boards/banner_free/" + post, "pc")).contains("data-slot=\"COMMENTS_BOTTOM\"");
        assertThat(views(post)).isEqualTo(views);
        long below = createBanner(imageBanner(createGroup("site_comments", "COMMENTS_BOTTOM"), "댓글 아래 배너", uploadPng(), null, ""));
        view = page("/boards/banner_free/" + post);
        assertThat(view.body()).as("under the comments, before the last 목록")
                .satisfies(inOrder("배너 아래 글", "id=\"comments\"", "data-slot=\"COMMENTS_BOTTOM\"", "data-item=\"" + below + "-", "data-list-button"));
        assertThat(slot(page("/boards/banner_free").body(), "COMMENTS_BOTTOM")).as("not on the list").isEmpty();
    }

    /** The banner form offers the pages a visitor sees: a board they may list, and a post there they may read. */
    @Test
    void theFormOffersPagesVisitorsMayOpen() throws Exception {
        var group = call("POST", "/api/admin/board-groups", "{\"code\":\"banner_samples\",\"name\":\"본보기\",\"sortOrder\":1}");
        long groupId = JsonPath.parse(group.body()).read("$.id", Long.class);
        for (var code : new String[]{"banner_open", "banner_closed"}) {
            assertThat(call("POST", "/api/admin/boards", """
                    {"groupId":%d,"code":"%s","name":"%s","description":" ","pageRows":20,
                     "deletedCommentDisplay":"SHOW_TEXT","sortOrder":0}""".formatted(groupId, code, code)).statusCode()).isEqualTo(201);
        }
        createGroup("site_sample", "HOME_TOP");
        var writer = userRepository.save(new User("banner-sample-writer", passwordEncoder.encode(PASSWORD)));
        long open = write("banner_open", writer);
        long closed = write("banner_closed", writer);
        var board = boardRepository.findByCode("banner_closed").orElseThrow();
        aclPolicyRepository.save(AclPolicy.allow("BOARD", String.valueOf(board.getId()), AclPermission.READ, AclSubjectType.LEVEL, "2"));
        var form = send(request("/admin/banners", admin(), PASSWORD).header("Accept", "text/html")).body();
        assertThat(form).contains("data-address=\"/boards/banner_open/" + open + "\"", "data-address=\"/boards/banner_open\"",
                "data-code=\"site_sample\"").doesNotContain("/" + closed + "\"");
    }

    private long write(String board, User writer) {
        return transactionTemplate.execute(status -> {
            var saved = articleRepository.saveAndFlush(Article.post(boardRepository.findByCode(board).orElseThrow(), writer, "본보기 글", "본문", false));
            saved.startThread();
            return saved.getId();
        });
    }

    private int views(long post) {
        return jdbcTemplate.queryForObject("SELECT view_count FROM articles WHERE id = ?", Integer.class, post);
    }

    @Test
    void impressionsAreCountedWhenTheBrowserReportsTheBannerShowedButNotForRobots() throws Exception {
        long group = createGroup("site_count", "HOME_TOP");
        long banner = createBanner(imageBanner(group, "집계", uploadPng(), null, ""));
        long other = createBanner(imageBanner(group, "다른 배너", uploadPng(), null, ""));
        counter.flush();

        // Drawing the page counts nothing: a banner hidden for the screen's width is never reported (design review 03).
        assertThat(page("/").body()).contains("data-seen=\"/go/seen\"");
        page("/", PHONE);
        counter.flush();
        assertThat(number(stats(banner).get("impressions"))).isZero();

        // The first report only gives the browser its mark for the day; the next ones count, once each.
        var pc = browser();
        var first = seen(pc, "i=" + banner + "," + banner + "," + other, null);
        assertThat(first.statusCode()).as("no CSRF token").isEqualTo(202);
        assertThat(first.headers().allValues(HttpHeaders.SET_COOKIE)).anyMatch(cookie -> cookie.startsWith("daily_mark="));
        for (int again = 0; again < 5; again++) {
            assertThat(seen(pc, "i=" + banner + "," + banner + "," + other, null).statusCode()).isEqualTo(204);
        }
        var phone = browser();
        seen(phone, "i=" + banner, PHONE);
        seen(phone, "i=" + banner, PHONE);
        // Called again and again without keeping the mark, with a made-up one, or by a robot: nothing.
        for (int again = 0; again < 5; again++) {
            assertThat(seen(browser(), "i=" + banner, null).statusCode()).isEqualTo(202);
        }
        assertThat(send(request("/go/seen?i=" + banner).header(HttpHeaders.COOKIE, "daily_mark=20991231.a.b")
                .POST(HttpRequest.BodyPublishers.noBody())).statusCode()).isEqualTo(202);
        assertThat(seen(pc, "i=" + banner, ROBOT).statusCode()).isEqualTo(204);
        assertThat(seen(browser(), "i=" + banner, ROBOT).headers().allValues(HttpHeaders.SET_COOKIE))
                .noneMatch(cookie -> cookie.startsWith("daily_mark="));
        seen(pc, "i=999999", null);
        assertThat(seen(pc, "i=abc", null).statusCode()).isEqualTo(400);
        assertThat(stats(banner).get("impressions")).as("counted only in memory until the batch").satisfies(value ->
                assertThat(number(value)).isZero());

        counter.flush();
        assertThat(number(stats(banner).get("impressions"))).as("once per browser, robots not").isEqualTo(2);
        assertThat(number(stats(other).get("impressions"))).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM banner_daily_stats WHERE banner_id = ?",
                Integer.class, banner)).as("one row per day").isEqualTo(1);

        // A report of a banner that has ended does not count.
        call("PUT", BANNERS + "/" + other, imageBanner(group, "다른 배너", jdbcTemplate.queryForObject(
                "SELECT image_file FROM banners WHERE id = ?", String.class, other), null, "")
                .replace("\"active\":true", "\"active\":false"));
        seen(phone, "i=" + other, null);
        counter.flush();
        assertThat(number(stats(other).get("impressions"))).isEqualTo(1);
    }

    /** What site-ui/slots.js sends by itself (no CSRF token, no body), from {@code browser} with its cookies. */
    private HttpResponse<String> seen(HttpClient browser, String query, String userAgent) throws Exception {
        var request = request("/go/seen?" + query).POST(HttpRequest.BodyPublishers.noBody());
        if (userAgent != null) {
            request.setHeader(HttpHeaders.USER_AGENT, userAgent);
        }
        return browser.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void aClickGoesToTheLinkAndIsCountedOnceADayInEachBrowser() throws Exception {
        long group = createGroup("site_click", "HOME_TOP");
        long banner = createBanner(imageBanner(group, "클릭", uploadPng(), "https://example.com/landing?from=banner", ""));
        long noLink = createBanner(imageBanner(group, "링크없음", uploadPng(), null, ""));

        // The browser's first click of the day goes round once to get its mark.
        var browser = browser();
        var marking = get(browser, "/go/" + banner);
        assertThat(marking.statusCode()).isEqualTo(302);
        assertThat(marking.headers().firstValue(HttpHeaders.LOCATION)).hasValue("/go/" + banner + "?marked=true");
        var click = get(browser, "/go/" + banner + "?marked=true");
        assertThat(click.statusCode()).isEqualTo(302);
        assertThat(click.headers().firstValue(HttpHeaders.LOCATION)).hasValue("https://example.com/landing?from=banner");
        assertThat(click.headers().firstValue(HttpHeaders.CACHE_CONTROL)).hasValueSatisfying(value ->
                assertThat(value).contains("no-store"));
        // Clicked again today: followed, not counted.
        for (int again = 0; again < 5; again++) {
            assertThat(get(browser, "/go/" + banner).headers().firstValue(HttpHeaders.LOCATION))
                    .hasValue("https://example.com/landing?from=banner");
        }
        // Another browser behind the same address counts apart; the address used before still counts and redirects.
        var other = browser();
        get(other, "/banners/" + banner + "/click");
        get(other, "/go/" + banner + "?marked=true");
        // Called again and again without keeping cookies, or by a robot: followed, not counted.
        for (int again = 0; again < 5; again++) {
            assertThat(send(request("/go/" + banner + "?marked=true").GET()).headers().firstValue(HttpHeaders.LOCATION))
                    .hasValue("https://example.com/landing?from=banner");
        }
        assertThat(send(request("/go/" + banner).GET().setHeader(HttpHeaders.USER_AGENT, ROBOT)).headers()
                .firstValue(HttpHeaders.LOCATION)).hasValue("https://example.com/landing?from=banner");
        counter.flush();
        assertThat(number(stats(banner).get("clicks"))).isEqualTo(2);

        assertThat(send(request("/go/" + noLink).GET()).statusCode()).isEqualTo(404);
        assertThat(send(request("/go/999999").GET()).statusCode()).isEqualTo(404);
        assertThat(send(request("/go/abc").GET()).statusCode()).isIn(400, 404);

        // A page shown before the banner ended still leads to its link, without counting.
        call("PUT", BANNERS + "/" + banner, imageBanner(group, "클릭", jdbcTemplate.queryForObject(
                "SELECT image_file FROM banners WHERE id = ?", String.class, banner), "https://example.com/landing", "")
                .replace("\"active\":true", "\"active\":false"));
        var late = send(request("/go/" + banner + "?marked=true").GET());
        assertThat(late.statusCode()).isEqualTo(302);
        counter.flush();
        assertThat(number(stats(banner).get("clicks"))).isEqualTo(2);
    }

    /** A group in several places: a visitor counts once a day in each, and only where the banner shows. */
    @Test
    void eachPlaceOfABannerCountsApart() throws Exception {
        long group = createGroup("site_places", "HOME_TOP,BOARD_TOP");
        long banner = createBanner(imageBanner(group, "두 곳", uploadPng(), "https://example.com/two", ""));
        assertThat(slot(page("/").body(), "HOME_TOP")).contains("data-item=\"" + banner + "-HOME_TOP\"", "href=\"/go/" + banner + "-HOME_TOP\"");
        var browser = browser();
        String both = "i=" + banner + "-HOME_TOP," + banner + "-BOARD_TOP";
        assertThat(seen(browser, both, null).statusCode()).isEqualTo(202);
        for (int again = 0; again < 3; again++) {
            assertThat(seen(browser, both, null).statusCode()).isEqualTo(204);
        }
        // Not one of its places, or not told which.
        assertThat(seen(browser, "i=" + banner + "-SIDEBAR_BOTTOM," + banner, null).statusCode()).isEqualTo(204);
        assertThat(seen(browser, "i=" + banner + "-NOWHERE", null).statusCode()).isEqualTo(400);
        for (var place : List.of("-BOARD_TOP", "-BOARD_TOP", "-SIDEBAR_BOTTOM", "")) {
            assertThat(get(browser, "/go/" + banner + place).headers().firstValue(HttpHeaders.LOCATION)).hasValue("https://example.com/two");
        }
        assertThat(get(browser(), "/go/" + banner + "-HOME_TOP").headers().firstValue(HttpHeaders.LOCATION))
                .hasValue("/go/" + banner + "-HOME_TOP?marked=true");
        counter.flush();
        assertThat(jdbcTemplate.queryForList("SELECT slot || ' ' || impressions || ' ' || clicks FROM banner_daily_stats "
                + "WHERE banner_id = ? ORDER BY slot", String.class, banner)).containsExactly("BOARD_TOP 1 1", "HOME_TOP 1 0");
    }

    /** What the browser shows where an ad blocker blocks the unit (site-ui/slots.js, SiteFeaturesBrowserTest). */
    @Test
    void anAdSenseUnitComesWithTheSlotsOwnPictureOrTheLineThatAsksToAllowTheSite() throws Exception {
        long group = createGroup("site_blocked", "HOME_TOP");
        long ads = createBanner(adSenseBanner(group, "막힐 광고"));
        String alone = slot(page("/").body(), "HOME_TOP");
        assertThat(alone).contains("data-note=\"이 사이트는 광고로 운영됩니다.", "data-help=\"/site-ui/slot-help").doesNotContain("<template");

        long ended = createBanner(imageBanner(group, "끝난", uploadPng(), null, ",\"sortOrder\":1,\"endsAt\":\"2026-01-01T00:00\""));
        assertThat(slot(page("/").body(), "HOME_TOP")).doesNotContain("<template", "data-item=\"" + ended + "-");

        long own = createBanner(imageBanner(group, "직접", uploadPng(), "https://example.com/own", ",\"sortOrder\":2"));
        try {
            // The first one stays: the unit always shows, with the slot's first picture beside it.
            assertThat(call("PUT", "/api/admin/banner-slots/HOME_TOP/turns", "{\"turns\":false}").statusCode()).isEqualTo(204);
            assertThat(slot(page("/").body(), "HOME_TOP")).doesNotContain("data-note")
                    .satisfies(inOrder("data-item=\"" + ads + "-HOME_TOP\"", "<template>", "href=\"/go/" + own + "-HOME_TOP\"",
                            "data-item=\"" + own + "-HOME_TOP\"", "</template>"));
        } finally {
            call("PUT", "/api/admin/banner-slots/HOME_TOP/turns", "{\"turns\":true}");
        }
    }

    @Test
    void sitePagesLetTheAdScriptRunOnlyWhileAdSenseIsShowing() throws Exception {
        assertThat(page("/").headers().firstValue("Content-Security-Policy"))
                .hasValue(SecurityConfig.CONTENT_SECURITY_POLICY);

        long group = createGroup("site_ads", "HOME_TOP");
        long ads = createBanner(adSenseBanner(group, "애드센스"));
        var home = page("/");
        assertThat(home.headers().firstValue("Content-Security-Policy")).hasValue(PageContentSecurityPolicy.AD_PAGE_POLICY);
        assertThat(slot(home.body(), "HOME_TOP")).contains("class=\"slot-item adsbygoogle", "data-item=\"" + ads + "-",
                "data-ad-client=\"ca-pub-1234567890123456\"", "data-ad-slot=\"9876543210\"");
        assertThat(home.body()).contains("/site-ui/slots").doesNotContain("pagead2.googlesyndication.com/pagead/js");
        // Only public pages run Google's ad script: a sign-in, link, search or member page keeps the strict policy
        // and draws no AdSense unit, even in a slot of the header that every page has (Google never gets its address).
        long header = createGroup("site_ads_header", "HEADER_SMALL");
        long headerAds = createBanner(adSenseBanner(header, "머리글 애드센스"));
        assertThat(slot(page("/").body(), "HEADER_SMALL")).contains("data-item=\"" + headerAds + "-");
        for (var path : List.of("/login", "/find-password", "/search?q=banner")) {
            var other = page(path);
            assertThat(other.headers().firstValue("Content-Security-Policy")).as(path)
                    .hasValue(SecurityConfig.CONTENT_SECURITY_POLICY);
            assertThat(other.body()).as(path).doesNotContain("adsbygoogle", "data-slot=\"HEADER_SMALL\"");
        }
        call("DELETE", BANNERS + "/" + headerAds, "");

        try (var client = browser()) {
            login(client, admin(), PASSWORD);
            assertThat(get(client, "/admin/banners").headers().firstValue("Content-Security-Policy"))
                    .hasValue(SecurityConfig.CONTENT_SECURITY_POLICY);
        }

        call("DELETE", BANNERS + "/" + ads, "");
        assertThat(page("/").headers().firstValue("Content-Security-Policy"))
                .hasValue(SecurityConfig.CONTENT_SECURITY_POLICY);
    }

    /** 내 정보 "구글 광고": off until the member ticks it, and then only their own pages tell slots.js to keep one unit. */
    @Test
    void aMemberChoosesToSeeOneAdSenseUnit() throws Exception {
        members().member("banner-one-unit", "Member!pass1", "하나만회원");
        members().member("banner-all-units", "Member!pass1", "모두회원");
        try (var one = browser(); var all = browser()) {
            loginMember(one, "banner-one-unit", "Member!pass1");
            loginMember(all, "banner-all-units", "Member!pass1");
            assertThat(get(one, "/my/profile").body()).as("no AdSense on the site").doesNotContain("id=\"one-unit\"");

            long banner = createBanner(adSenseBanner(createGroup("site_one_unit", "HOME_TOP"), "하나만"));
            assertThat(get(one, "/my/profile").body()).contains("한 화면에 하나만 보기", "/site-ui/send-when-picked").doesNotContainPattern(TICKED_BOX);
            assertThat(slot(get(one, "/").body(), "HOME_TOP")).contains("data-ad-client").doesNotContain("data-one");

            assertThat(location(submitForm(one, "/my/profile", "/my/one-unit", Map.of("one", "true"))))
                    .isEqualTo("/my/profile?saved#my-account");
            assertThat(get(one, "/my/profile").body().replaceAll("\\s+", " ")).containsPattern(TICKED_BOX);
            assertThat(get(one, "/").body()).contains("data-one=\"true\"");
            assertThat(get(all, "/").body()).doesNotContain("data-one");
            assertThat(page("/").body()).as("a visitor").doesNotContain("data-one");

            submitForm(one, "/my/profile", "/my/one-unit", Map.of());
            assertThat(get(one, "/").body()).doesNotContain("data-one");
            call("DELETE", BANNERS + "/" + banner, "");
        }
    }

    private static final String TICKED_BOX = "id=\"one-unit\"[^>]* checked=\"checked\"";
}
