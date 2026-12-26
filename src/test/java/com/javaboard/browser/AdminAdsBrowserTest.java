package com.javaboard.browser;

import com.javaboard.support.BrowserTest;
import com.javaboard.support.TestPictures;
import com.jayway.jsonpath.JsonPath;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Route;
import com.microsoft.playwright.options.FilePayload;
import com.microsoft.playwright.options.WaitUntilState;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.regex.Pattern;

import static com.javaboard.support.TextOrder.inOrder;
import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Banners and popups as sales and support staff make them: days instead of times, a sentence that says what saving will do,
 * everything missing told at once, pictures as large as the designer sent them, the numbers of one ad, and a visitor's page
 * that does not move when the pictures arrive.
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

    private long group(String code, String... slots) throws Exception {
        return post("/api/admin/banner-groups", """
                {"code":"%s","name":"메인 상단","slots":["%s"],"active":true}""".formatted(code, String.join("\",\"", slots)));
    }

    private long banner(long group, String name, String startsAt, String endsAt) throws Exception {
        return banner(group, name, "ALL", startsAt, endsAt);
    }

    private long banner(long group, String name, String device, String startsAt, String endsAt) throws Exception {
        return banner(group, name, TestPictures.png(728, 90), device, startsAt, endsAt);
    }

    private long banner(long group, String name, byte[] picture, String device, String startsAt, String endsAt) throws Exception {
        var image = uploadFile("/api/admin/banners/images", SUPER_ADMIN, PASSWORD, "ad.png", "image/png", picture);
        assertThat(image.statusCode()).as(image.body()).isEqualTo(201);
        return post("/api/admin/banners", """
                {"groupId":%d,"name":"%s","type":"IMAGE","imageFile":"%s","linkUrl":"https://www.example.com/event","openInNewWindow":true,
                 "device":"%s","sortOrder":0,"active":true,"startsAt":"%s","endsAt":"%s"}""".formatted(group, name,
                JsonPath.parse(image.body()).read("$.imageFile", String.class), device, startsAt, endsAt));
    }

    /** A PNG that does not compress, so it is about three bytes a pixel. */
    private static byte[] noise(int width, int height) throws Exception {
        var picture = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        var pixels = new Random(1).ints((long) width * height, 0, 1 << 24).toArray();
        picture.setRGB(0, 0, width, height, pixels, 0, width);
        var out = new ByteArrayOutputStream();
        ImageIO.write(picture, "png", out);
        return out.toByteArray();
    }

    /** The first visit, before anything is kept: the pictures' room is there while they are on their way. */
    @Test
    void nothingMovesOnThePageWhenThePicturesArrive() throws Exception {
        banner(group("ads_room", "HOME_TOP", "SIDEBAR_BOTTOM"), "넓은 그림", TestPictures.png(1640, 200), "ALL", "", "");
        banner(group("ads_room_large", "HEADER_LARGE"), "높은 그림", TestPictures.png(300, 150), "ALL", "", "");
        banner(group("ads_room_small", "HEADER_SMALL"), "작은 그림", TestPictures.png(120, 30), "ALL", "", "");
        context.close();
        openPage(new Browser.NewContextOptions().setViewportSize(1280, 900));
        var onTheirWay = new ArrayList<Route>();
        page.route("**/site-images/**", onTheirWay::add);
        page.navigate("/", new Page.NavigateOptions().setWaitUntil(WaitUntilState.DOMCONTENTLOADED));
        page.waitForCondition(() -> onTheirWay.size() >= 3);
        assertThat(page.evaluate("[...document.querySelectorAll('.site-slot img')].map(picture => picture.naturalWidth)").toString())
                .isEqualTo("[0, 0, 0, 0]");
        var before = places();

        page.unroute("**/site-images/**");
        onTheirWay.forEach(Route::resume);
        page.waitForFunction("() => [...document.querySelectorAll('.site-slot img')].every(picture => picture.naturalWidth)");
        assertThat(places()).isEqualTo(before);
        screenshot("ads-room");

        // The header draws a picture as it was made, at most 60px high: neither made larger nor stretched.
        assertThat(size("HEADER_SMALL")).isEqualTo("120x30");
        assertThat(size("HEADER_LARGE")).isEqualTo("300x60");
        assertThat(style(page.locator("[data-slot=HEADER_LARGE] img"), "objectFit")).isEqualTo("contain");
    }

    /** Where the parts of the page are, from its top. */
    private String places() {
        return (String) page.evaluate("""
                () => [...document.querySelectorAll('[id], .site-slot')].filter(part => part.getClientRects().length).map(part => {
                    const { x, y, width, height } = part.getBoundingClientRect();
                    return `${part.id || part.dataset.slot}: ${[x, y, width, height].map(Math.round)}`;
                }).join('\\n')""");
    }

    private String size(String slot) {
        return (String) page.locator("[data-slot=" + slot + "] img").evaluate("picture => `${picture.width}x${picture.height}`");
    }

    private static Locator field(Locator form, String name) {
        return form.locator("input[name=" + name + "]");
    }

    @Test
    void aBannerIsBookedInDaysAndSaysWhatSavingWillDo() throws Exception {
        long group = group("ads_days", "HOME_TOP");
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
        field(form, "imageUpload").setInputFiles(new FilePayload("ad.png", "image/png", TestPictures.png(728, 90)));
        assertThat(errors).isHidden();

        field(form, "linkUrl").fill("www.example.com/sale");
        saveAndClose("#banner-submit", "배너 '한빛메모리 1월'을(를) 등록했습니다.");
        var row = row("한빛메모리 1월");
        assertThat(row).containsText("www.example.com/sale");
        assertThat(row).containsText(Pattern.compile("2099-01-01\\s+~ 2099-02-10까지"));
        assertThat(row.locator(".showing-status")).hasText("예정");
        row.locator(".edit-banner").click();
        assertThat(field(form, "startsDay")).hasValue("2099-01-01");
        assertThat(field(form, "endsDay")).hasValue("2099-02-10");
        assertThat(field(form, "endsTime")).isHidden();
        assertThat(form.locator("[data-unsaved]")).isEmpty();
    }

    private Locator row(String name) {
        return page.locator("tr.banner-row:has-text('" + name + "')");
    }

    private void pick(Locator form, Path file) {
        page.waitForFileChooser(() -> field(form, "imageUpload").click()).setFiles(file);
    }

    /** Saving leaves the window open, from then on for that banner; the list is told once it is closed. */
    @Test
    void aSavedBannerStaysOpenToBeChangedFurther(@TempDir Path folder) throws Exception {
        group("ads_stay", "HOME_TOP");
        page.navigate("/admin/banners");
        page.locator("#open-create").click();
        var form = page.locator("#banner-form");
        var says = form.locator("[data-says]");
        var unsaved = form.locator("[data-unsaved]");
        var close = form.locator("[data-close]");
        var file = Files.write(folder.resolve("ad.png"), TestPictures.png(728, 90));
        field(form, "name").fill("한빛메모리 1월");
        pick(form, file);
        field(form, "startsDay").fill("2099-01-01");
        field(form, "endsDay").fill("2099-01-31");
        assertThat(unsaved).hasText("아직 저장 안 됨");
        assertThat(close).hasText("취소");
        page.locator("#banner-submit").click();
        assertThat(says).hasText("저장했습니다. 2099년 1월 1일(목)부터 2099년 1월 31일(토)까지 첫 화면 맨 위에 나옵니다.");
        assertThat(unsaved).isEmpty();
        assertThat(close).hasText("닫기");
        assertThat(page.locator("#banner-title")).hasText("배너 수정");
        assertThat(page.locator("#banner-submit")).isFocused();
        screenshot("admin-banner-saved");

        // The designer's next try has the same name; what the browser would not tell of is taken all the same.
        var first = field(form, "imageFile").inputValue();
        Files.write(file, TestPictures.png(728, 120));
        pick(form, file);
        assertThat(field(form, "imageFile")).not().hasValue(first);
        assertThat(unsaved).hasText("아직 저장 안 됨");
        field(form, "endsDay").fill("2099-02-10");
        assertThat(says).hasText("저장하면 2099년 1월 1일(목)부터 2099년 2월 10일(화)까지 첫 화면 맨 위에 나옵니다.");
        page.locator("#banner-submit").click();
        assertThat(says).containsText("저장했습니다.");
        // Closing the browser's box without a file changes nothing.
        page.waitForFileChooser(() -> field(form, "imageUpload").click());
        field(form, "imageUpload").evaluate("input => input.dispatchEvent(new Event('cancel', { bubbles: true }))");
        field(form, "imageAlt").press("End");
        assertThat(unsaved).isEmpty();
        assertThat((String) field(form, "imageUpload").evaluate("input => input.files[0].name")).isEqualTo("ad.png");

        // What was not saved is asked about; what was is in the list.
        field(form, "name").fill("버릴 이름");
        assertThat(unsaved).hasText("아직 저장 안 됨");
        page.keyboard().press("Escape");
        assertThat(page.locator(".ask-box")).containsText("저장하지 않고 닫을까요?");
        agree();
        expectNotice("배너 '한빛메모리 1월'을(를) 등록했습니다.");
        assertThat(page.locator("tr.banner-row")).hasCount(1);
        assertThat(page.locator("tr.is-arrived")).containsText(Pattern.compile("한빛메모리 1월[\\s\\S]*~ 2099-02-10까지"));

        // Only looked at: it closes as it always did.
        row("한빛메모리 1월").locator(".edit-banner").click();
        assertThat(page.locator("#banner-dialog")).isVisible(); // It opens once the list was read again; "취소" is there before.
        assertThat(close).hasText("취소");
        page.keyboard().press("Escape");
        assertThat(page.locator("#banner-dialog")).isHidden();
    }

    /** In the list a banner is switched off and on and copied for the next ad, and only those that stand so are looked at. */
    @Test
    void aBannerIsSwitchedCopiedAndLookedForInTheList() throws Exception {
        long group = group("ads_list", "HOME_TOP");
        banner(group, "한빛메모리", "2020-01-01T00:00", "2099-01-01T00:00");
        banner(group, "누리호스팅", "2020-01-01T00:00", "2099-01-01T00:00");
        banner(group, "대한서버", "2020-01-01T00:00", "2020-02-01T00:00");
        page.navigate("/admin/banners");
        var pills = page.locator("[data-show]");
        assertThat(pills).hasText(new String[]{"전체 3", "게시 중 2", "예정 0", "종료 1", "꺼짐 0"});
        assertThat(page.locator("[data-show=SCHEDULED]")).isDisabled();
        assertThat(row("대한서버").locator(".row-on")).hasCount(0); // Past its end.
        page.locator("[data-show=LIVE]").click();
        assertThat(row("대한서버")).isHidden();

        // What was just switched off stays in sight, though only those showing are looked at.
        var ours = row("한빛메모리");
        ours.locator(".row-on").click();
        expectNotice("배너 '한빛메모리'을(를) 껐습니다.");
        assertThat(pills).hasText(new String[]{"전체 3", "게시 중 1", "예정 0", "종료 1", "꺼짐 1"});
        assertThat(page.locator("[data-show=LIVE]")).hasAttribute("aria-pressed", "true");
        assertThat(ours.locator(".showing-status")).hasText("꺼짐");
        assertThat(ours).isInViewport();
        assertThat(row("누리호스팅").locator(".showing-status")).hasText("게시 중");
        screenshot("admin-banner-switched-off");
        page.reload();
        assertThat(ours).isHidden();
        page.locator("[data-show='']").click();
        ours.locator(".row-on").press("Space");
        expectNotice("배너 '한빛메모리'을(를) 켰습니다.");
        assertThat(ours.locator(".showing-status")).hasText("게시 중");
        expectBrokenRequest();
        page.route("**/on", route -> route.abort());
        ours.locator(".row-on").click();
        expectNotice("서버에 연결하지 못했습니다. 로그인 상태를 확인해 주세요.");
        assertThat(ours.locator(".row-on")).isChecked();
        assertThat(ours.locator(".row-on")).isEnabled();

        // The next ad of the same place: its own name, picture and days, so the old one's numbers stay its own.
        row("대한서버").locator(".copy-banner").click();
        var form = page.locator("#banner-form");
        assertThat(page.locator("#banner-title")).hasText("배너 등록");
        assertThat(form.locator("select[name=groupId]")).hasValue(String.valueOf(group));
        assertThat(field(form, "linkUrl")).hasValue("https://www.example.com/event");
        for (var own : List.of("name", "imageFile", "startsDay", "endsDay")) {
            assertThat(field(form, own)).hasValue("");
        }
        assertThat(page.locator("#image-preview")).isHidden();
        assertThat(field(form, "active")).isChecked();
        assertThat(form.locator("[data-unsaved]")).isEmpty();
        field(form, "name").fill("대한서버 봄");
        field(form, "imageUpload").setInputFiles(new FilePayload("ad.png", "image/png", TestPictures.png(728, 90)));
        saveAndClose("#banner-submit", "배너 '대한서버 봄'을(를) 등록했습니다.");
        assertThat(page.locator("tr.banner-row")).hasCount(4);
    }

    /** Of a group in several places, what differs is told with the place's name and what is alike once. */
    @Test
    void aBannerInSeveralPlacesSaysWhatDiffersByPlace() throws Exception {
        long group = group("ads_places", "HOME_TOP", "BOARD_TOP", "SIDEBAR_BOTTOM");
        banner(group, "누리호스팅", "MOBILE", "2099-02-01T00:00", "2099-03-01T00:00");
        page.navigate("/admin/banners");
        page.locator("#open-create").click();
        var form = page.locator("#banner-form");
        var says = form.locator("[data-says]");
        assertThat(says).containsText("지금부터 끌 때까지 계속 첫 화면 맨 위, 사이드바 하단, 게시판 목록 맨 위에 나옵니다.");
        field(form, "startsDay").fill("2099-02-01");
        field(form, "endsDay").fill("2099-02-10");
        assertThat(says).containsText("첫 화면 맨 위, 게시판 목록 맨 위: 이 기간에 누리호스팅도"); // It is for phones, which have no side column.
        assertThat(form.locator("#share-note")).containsText("첫 화면 맨 위, 게시판 목록 맨 위: 번갈아 하나씩 나옵니다.");
        assertThat(form.locator("#share-note")).containsText("사이드바 하단: 이 기간에 이 자리에는 이 배너만 나옵니다.");
        assertThat(form.locator("#image-size")).containsText("· 게시판 목록 맨 위: ");
        screenshot("admin-banner-several-places");
        // The side column is not on a phone: only what is left out is told, the rest still shows.
        form.locator("input[name=device][value=MOBILE], select[name=device]").first().evaluate("""
                one => {
                    if (one.type === "radio") { one.checked = true; } else { one.value = "MOBILE"; }
                    one.dispatchEvent(new Event("input", { bubbles: true }));
                    one.dispatchEvent(new Event("change", { bubbles: true }));
                }""");
        assertThat(says).containsText("첫 화면 맨 위, 게시판 목록 맨 위에 나옵니다(모바일웹·앱에만).");
    }

    /** Leaving a day's box draws the places anew; the press that left it counts all the same. */
    @Test
    void aPlaceIsPressedStraightFromADaysBox() throws Exception {
        long top = group("ads_top", "HOME_TOP");
        long side = group("ads_side", "SIDEBAR_BOTTOM");
        banner(side, "누리호스팅", "2020-01-01T00:00", "2099-01-01T00:00");
        page.navigate("/admin/banners");
        page.locator("#open-create").click();
        var form = page.locator("#banner-form");
        var chosen = form.locator("select[name=groupId]");
        chosen.selectOption(String.valueOf(top));
        var place = page.frameLocator("#banner-preview-screen iframe:last-child").locator(".site-slot[data-slot=SIDEBAR_BOTTOM]");
        assertThat(place.locator("img")).isVisible();
        field(form, "endsDay").fill("2099-01-31");
        place.click();
        page.locator("#place-group").click(); // A group was chosen: the place's own is offered.
        assertThat(chosen).hasValue(String.valueOf(side));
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
        var large = noise(1200, 900);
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
        saveAndClose("#popup-submit", "팝업 '연말 휴무 안내'을(를) 등록했습니다.");
        assertThat(page.locator("tr.popup-row:has-text('연말 휴무 안내')")).containsText("끌 때까지 계속");
    }

    @Test
    void theStatisticsOfAnAdAreItsOwn() throws Exception {
        long group = group("ads_stats", "HOME_TOP");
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
