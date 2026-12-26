package com.javaboard.browser;

import com.javaboard.support.BrowserTest;
import com.jayway.jsonpath.JsonPath;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.options.FilePayload;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Random;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static com.javaboard.support.TextOrder.inOrder;
import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Banners and popups as sales and support staff make them: days instead of times, a sentence that says what saving will do,
 * everything missing told at once, pictures as large as the designer sent them, and the numbers of one ad.
 */
@BrowserTest
class AdminAdsBrowserTest extends AdminBrowserTestSupport {

    private static final int TWO_MEGABYTES = 2 * 1024 * 1024;

    @AfterEach
    void removeAds() {
        for (var table : List.of("banner_daily_stats", "deleted_banners", "banners", "banner_group_slots", "banner_groups", "popup_daily_stats", "deleted_popups", "popups")) {
            jdbcTemplate.update("DELETE FROM " + table);
        }
    }

    private long post(String path, String body) throws Exception {
        var response = sendJson("POST", path, SUPER_ADMIN, PASSWORD, body);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return JsonPath.parse(response.body()).read("$.id", Long.class);
    }

    private long group(String code, String... more) throws Exception {
        return post("/api/admin/banner-groups", """
                {"code":"%s","name":"메인 상단","slots":["%s"],"sortOrder":0,"active":true}"""
                .formatted(code, String.join("\",\"", Stream.concat(Stream.of("HOME_TOP"), Stream.of(more)).toList())));
    }

    private long banner(long group, String name, String startsAt, String endsAt) throws Exception {
        var image = uploadFile("/api/admin/banners/images", SUPER_ADMIN, PASSWORD, "ad.png", "image/png", picture(728, 90, false));
        assertThat(image.statusCode()).as(image.body()).isEqualTo(201);
        return post("/api/admin/banners", """
                {"groupId":%d,"name":"%s","type":"IMAGE","imageFile":"%s","openInNewWindow":true,"sortOrder":0,"active":true,
                 "startsAt":"%s","endsAt":"%s"}""".formatted(group, name, JsonPath.parse(image.body()).read("$.imageFile", String.class), startsAt, endsAt));
    }

    /** A PNG; one of {@code noise} does not compress, so it is about three bytes a pixel. */
    private static byte[] picture(int width, int height, boolean noise) throws Exception {
        var picture = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        if (noise) {
            var pixels = new Random(1).ints((long) width * height, 0, 1 << 24).toArray();
            picture.setRGB(0, 0, width, height, pixels, 0, width);
        }
        var out = new ByteArrayOutputStream();
        ImageIO.write(picture, "png", out);
        return out.toByteArray();
    }

    private static Locator field(Locator form, String name) {
        return form.locator("input[name=" + name + "]");
    }

    @Test
    void aBannerIsBookedInDaysAndSaysWhatSavingWillDo() throws Exception {
        long group = group("ads_days");
        banner(group, "누리호스팅", "2099-02-01T00:00", "2099-03-01T00:00");
        page.navigate("/admin/banners");
        page.locator("#open-create").click();
        var form = page.locator("#banner-form");
        var says = form.locator("[data-says]");
        assertThat(says).containsText("저장하면 지금부터 끌 때까지 계속 첫 화면 맨 위에 나옵니다.");
        assertThat(field(form, "openInNewWindow")).isChecked();

        field(form, "startsDay").fill("2099-01-01");
        field(form, "endsDay").fill("2099-01-31");
        assertThat(says).hasText("저장하면 2099년 1월 1일(목)부터 2099년 1월 31일(토)까지 첫 화면 맨 위에 나옵니다.");
        assertThat(form.locator("#share-note")).hasText("이 기간에 이 자리에는 이 배너만 나옵니다.");
        // Another one booked for some of the days is told, not refused.
        field(form, "endsDay").fill("2099-02-10");
        assertThat(says).containsText("이 기간에 누리호스팅도 예약되어 있어 겹치는 동안 번갈아 나옵니다.");
        assertThat(form.locator("#share-note")).containsText("이 배너 50%, 누리호스팅 50%");

        // Times are asked for only when they are wanted.
        assertThat(field(form, "endsTime")).isHidden();
        form.locator("[data-period-times]").click();
        field(form, "endsTime").fill("18:00");
        assertThat(says).containsText("2099년 2월 10일(화) 오후 6시까지");
        screenshot("admin-banner-days");
        form.locator("[data-period-times]").click();
        assertThat(field(form, "endsTime")).hasValue("");
        assertThat(says).containsText("2099년 2월 10일(화)까지");

        // Everything missing or half written at once, each box marked until it is put right.
        field(form, "startsDay").fill("");
        field(form, "startsDay").pressSequentially("01");
        page.locator("#banner-submit").click();
        var errors = page.locator("#banner-errors");
        assertThat(errors.locator("li")).hasText(new String[]{"이름: 적어 주세요.", "이미지: 파일을 골라 주세요.", "시작하는 날: 날짜를 끝까지 적어 주세요."});
        assertThat(form.locator(".admin-invalid[aria-invalid=true]")).hasCount(3);
        assertThat(says).hasText("시작하는 날: 날짜를 끝까지 적어 주세요.");
        screenshot("admin-banner-missing");
        field(form, "startsDay").fill("2099-01-01");
        field(form, "name").fill("한빛메모리 1월");
        assertThat(form.locator(".admin-invalid")).hasCount(1);
        field(form, "imageUpload").setInputFiles(new FilePayload("ad.png", "image/png", picture(728, 90, false)));
        assertThat(errors).isHidden();

        field(form, "linkUrl").fill("www.example.com/sale");
        page.locator("#banner-submit").click();
        expectNotice("배너 '한빛메모리 1월'을(를) 등록했습니다.");
        var row = page.locator("tr.banner-row:has-text('한빛메모리 1월')");
        assertThat(row).containsText("https://www.example.com/sale");
        assertThat(row).containsText(Pattern.compile("2099-01-01\\s+~ 2099-02-10까지"));
        assertThat(row.locator(".showing-status")).hasText("예정");
        row.locator(".edit-banner").click();
        assertThat(field(form, "startsDay")).hasValue("2099-01-01");
        assertThat(field(form, "endsDay")).hasValue("2099-02-10");
        assertThat(field(form, "endsTime")).isHidden();
        assertThat(form.locator("[data-unsaved]")).isEmpty();
    }

    /** Of a group in several places, what differs is told with the place's name and what is alike once. */
    @Test
    void aBannerInSeveralPlacesSaysWhatDiffersByPlace() throws Exception {
        long both = group("ads_places", "BOARD_TOP", "SIDEBAR_BOTTOM");
        banner(group("ads_one_place"), "누리호스팅", "2099-02-01T00:00", "2099-03-01T00:00");
        page.navigate("/admin/banners");
        page.locator("#open-create").click();
        var form = page.locator("#banner-form");
        var says = form.locator("[data-says]");
        form.locator("select[name=groupId]").selectOption(String.valueOf(both));
        assertThat(says).containsText("지금부터 끌 때까지 계속 첫 화면 맨 위, 사이드바 하단, 게시판 상단에 나옵니다.");
        field(form, "startsDay").fill("2099-02-01");
        field(form, "endsDay").fill("2099-02-10");
        assertThat(says).containsText("첫 화면 맨 위: 이 기간에 누리호스팅도");
        assertThat(form.locator("#share-note")).containsText("첫 화면 맨 위: ");
        assertThat(form.locator("#share-note")).containsText("사이드바 하단, 게시판 상단: 이 기간에 이 자리에는 이 배너만 나옵니다.");
        assertThat(form.locator("#image-size")).containsText("· 게시판 상단: ");
        screenshot("admin-banner-several-places");
        // The side column is not on a phone: only what is left out is told, the rest still shows.
        form.locator("input[name=device][value=MOBILE], select[name=device]").first().evaluate("""
                one => {
                    if (one.type === "radio") { one.checked = true; } else { one.value = "MOBILE"; }
                    one.dispatchEvent(new Event("input", { bubbles: true }));
                    one.dispatchEvent(new Event("change", { bubbles: true }));
                }""");
        assertThat(says).containsText("첫 화면 맨 위, 게시판 상단에 나옵니다(모바일에만).");
    }

    @Test
    void aPopupTakesALargePictureAndIsNeverEmpty() throws Exception {
        page.setViewportSize(1280, 632); // A notebook's window.
        page.navigate("/admin/popups/new");
        var form = page.locator("#popup-form");
        var names = (String) form.locator("[name]").evaluateAll("all => [...new Set(all.map(one => one.name))].join(' ')");
        assertThat(names).as("what matters most first").satisfies(inOrder("name", "backgroundUpload", "plainText", "startsDay", "endsDay",
                "placement", "type", "width", "positionTop", "linkUrl", "active"));
        var says = page.locator("#popup-actions [data-says]");
        assertThat(says).hasText("저장하면 지금부터 끌 때까지 계속 첫 화면에 뜹니다.");
        field(form, "name").fill("연말 휴무 안내");
        page.locator("#popup-submit").click();
        assertThat(page.locator("#popup-errors li")).hasText(new String[]{"그림: 그림을 올리거나 글을 적어 주세요."});
        form.locator("textarea[name=plainText]").fill("안내");
        assertThat(page.locator("#popup-errors")).isHidden();
        form.locator("textarea[name=plainText]").fill("");

        var status = page.locator("#background-status");
        var moving = new byte[TWO_MEGABYTES + 100_000];
        System.arraycopy("GIF89a".getBytes(java.nio.charset.StandardCharsets.US_ASCII), 0, moving, 0, 6);
        field(form, "backgroundUpload").setInputFiles(new FilePayload("moving.gif", "image/gif", moving));
        assertThat(status).hasText("움직이는 그림은 줄여서 올릴 수 없습니다. 2MB 이하로 만들어 다시 골라 주세요(지금 2.1MB).");
        var large = picture(1200, 900, true);
        assertThat(large.length).isGreaterThan(TWO_MEGABYTES);
        field(form, "backgroundUpload").setInputFiles(new FilePayload("large.png", "image/png", large));
        assertThat(status).hasText(Pattern.compile("3\\.[0-9]MB라서 2MB 아래로 줄여 올렸습니다\\."));
        assertThat(page.locator("#background-preview")).isVisible();
        assertThat(field(form, "backgroundImage")).hasValue(Pattern.compile("[0-9a-f]{32}\\.jpg"));

        // The preview's buttons are never under the page's header, not even at the end of the page.
        page.evaluate("window.scrollTo(0, document.documentElement.scrollHeight)");
        for (var screen : List.of("pc", "phone")) {
            var button = page.locator("#popup-preview [data-screen=" + screen + "]");
            assertThat((boolean) button.evaluate("""
                    one => {
                        const { left, top, width, height } = one.getBoundingClientRect();
                        return document.elementFromPoint(left + width / 2, top + height / 2) === one;
                    }""")).as(screen).isTrue();
        }
        screenshot("admin-popup-end-of-page");
        page.locator("#popup-enlarge").click();
        assertThat(page.locator("#popup-large [data-preview-top]")).hasCSS("position", "static");
        page.locator("#popup-enlarge").click();
        page.locator("#popup-submit").click();
        expectNotice("팝업 '연말 휴무 안내'을(를) 등록했습니다.");
        assertThat(page.locator("tr.popup-row:has-text('연말 휴무 안내')")).containsText("끌 때까지 계속");
    }

    @Test
    void theStatisticsOfAnAdAreItsOwn() throws Exception {
        long group = group("ads_stats");
        long ad = banner(group, "한빛메모리", "2020-01-01T00:00", "2099-01-01T00:00");
        banner(group, "누리호스팅", "2020-01-01T00:00", "2099-01-01T00:00");
        jdbcTemplate.update("INSERT INTO banner_daily_stats (banner_id, stat_date, slot, impressions, clicks) VALUES (?, ?, 'HOME_TOP', 1234, 56)",
                ad, java.sql.Date.valueOf(java.time.LocalDate.now(java.time.ZoneId.of("Asia/Seoul")).minusDays(1)));
        page.navigate("/admin/banners");
        page.locator("tr.banner-row:has-text('한빛메모리') a:has-text('통계')").click();
        assertThat(page.locator("#item-name")).hasText("한빛메모리");
        assertThat(page.locator("#item-days")).containsText("(광고가 나간 기간 전체)");
        assertThat(page.locator("#item-total")).containsText("1,234");
        assertThat(page.locator("#item-total")).containsText("4.54%");
        assertThat(page.locator("main")).not().containsText("누리호스팅");
        screenshot("admin-banner-stats-one");
        page.locator("#show-all").click();
        assertThat(page.locator("#banner-totals tr")).hasCount(2);
        expectNoSidewaysScroll("admin-banner-stats");
    }
}
