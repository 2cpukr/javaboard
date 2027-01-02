package com.javaboard.browser;

import com.javaboard.domain.member.User;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.service.board.home.HomeLayout;
import com.javaboard.support.BrowserTest;
import com.javaboard.support.TestPictures;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Mouse;
import com.microsoft.playwright.Route;
import com.microsoft.playwright.options.FilePayload;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.regex.Pattern;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

/** Mail, marketing mailings, banners and popup notices. */
@BrowserTest
class AdminMailAndBannersBrowserTest extends AdminBrowserTestSupport {

    private static final byte[] ONE_PIXEL_PNG = java.util.Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==");

    @Autowired
    private UserRepository users;

    /** A board visitors may open, for the banner places on a board's list. */
    @BeforeAll
    void seedABoardForVisitors() {
        boardForVisitors("browser_places", "배너 자리 게시판");
    }

    @Test
    void aMailIsPreviewedAsItsBoxesStandWithoutSaving() {
        page.navigate("/admin/mail#tab-password-reset");
        var form = page.locator("#template-password-reset");
        var saved = form.locator("textarea[name=body]").inputValue();
        form.locator("textarea[name=body]").fill("링크 없는 본문");
        form.locator("[data-preview]").click();
        assertThat(page.locator(".field-tip")).containsText("{재설정링크}");
        assertThat(page.locator("#preview-dialog")).isHidden();

        form.locator("textarea[name=body]").fill("첫 줄\n{재설정링크}");
        form.locator("[data-preview]").click();
        assertThat(page.locator("#preview-title")).hasText("비밀번호 재설정 메일 미리보기");
        assertThat(page.locator("#preview-body")).hasText("첫 줄 https://example.com/reset-password?token=example");
        assertThat(form.locator("[role=alert]")).isHidden();
        screenshot("admin-mail-preview");
        page.locator("#preview-dialog [data-close]").click();
        assertThat(page.locator("#preview-dialog")).isHidden();

        page.locator(".opt-tabs [data-tab=verification]").click();
        page.locator("#verification-form [data-preview]").click();
        assertThat(page.locator("#preview-title")).hasText("가입 이메일 인증 메일 미리보기");
        assertThat(page.locator("#preview-body")).containsText("https://example.com/verify-email?token=example");
        page.locator("#preview-dialog [data-close]").click();
        page.locator("#settings-bar [type=reset]").click();
        page.reload();
        assertThat(form.locator("textarea[name=body]")).hasValue(saved);
    }

    /** One bar saves every tab, so what another tab is refused for is told at its box, and the tab opens (사용자 요청 2027-01-01). */
    @Test
    void aMailOfAnotherTabThatIsRefusedIsOpened() {
        page.navigate("/admin/mail#tab-password-reset");
        var reset = page.locator("#template-password-reset");
        reset.locator("textarea[name=body]").fill("링크 없는 본문");
        page.locator(".opt-tabs [data-tab=verification]").click();
        page.locator("#settings-submit").click();
        assertThat(page.locator(".field-tip")).hasText("본문은 5000자 이내로, {재설정링크}를 넣어 입력하세요.");
        assertThat(reset).isVisible();
        assertThat(page.locator("#verification-form")).isHidden();
        screenshot("admin-mail-other-tab-refused");

        reset.locator("textarea[name=body]").fill("{링크} {재설정링크}");
        page.locator("#settings-submit").click();
        assertThat(page.locator(".field-tip")).hasText(
                "쓸 수 없는 말이 있습니다: {링크}. 넣을 수 있는 말: {사이트이름} {재설정링크} {유효시간}");
        page.locator("#settings-bar [type=reset]").click();
    }

    /**
     * 메일 설정: verification cannot be switched on before a mail server is set, a test mail shows what the server
     * answered (nothing listens on the saved port), and verification is switched on once the server is saved.
     */
    @Test
    void theMailServerIsSavedTestedAndVerificationSwitchedOn() {
        try {
            page.navigate("/admin/dashboard");
            openFromMenu("mail");
            page.waitForURL("**/admin/mail");
            assertThat(page.locator("#mail-state")).hasText("발송 안 됨");
            var verification = page.locator("#verification-form");
            page.locator(".opt-tabs [data-tab=verification]").click();
            verification.locator("input[name=enabled]").check();
            page.locator("#settings-submit").click();
            assertThat(page.locator(".field-tip")).containsText("메일을 보낼 서비스와 보내는 주소");
            page.locator("#settings-bar [type=reset]").click();
            assertThat(page.locator("#settings-bar")).isHidden();
            page.locator(".opt-tabs [data-tab=server]").click();

            var server = page.locator("#server-form");
            // Each service chosen shows its own row, and another mail server its address fields.
            server.locator("select[name=first]").selectOption("resend");
            server.locator("select[name=second]").selectOption("brevo");
            assertThat(page.locator("#mail-services tbody tr:visible")).hasCount(2);
            assertThat(page.locator("#mail-other")).isHidden();
            assertThat(page.locator("#mail-stand-in")).isVisible();
            expectNoSidewaysScroll("admin-mail-services");
            server.locator("select[name=second]").selectOption("none");
            assertThat(page.locator("#mail-services tbody tr:visible")).hasCount(1);
            assertThat(page.locator("#mail-stand-in")).isHidden();
            server.locator("select[name=first]").selectOption("smtp");
            assertThat(page.locator("#mail-services")).isHidden();
            assertThat(page.locator("#mail-other")).isVisible();
            server.locator("input[name=host]").fill("127.0.0.1");
            server.locator("input[name=port]").fill("1");
            server.locator("input[name=security][value=NONE]").check();
            server.locator("input[name=from]").fill("Javaboard <no-reply@example.test>");
            server.locator("input[name=siteUrl]").fill("https://board.example.test");
            page.locator("#settings-submit").click();
            expectNotice("메일 설정을 저장했습니다.");
            assertThat(page.locator("#mail-state")).hasText("발송 가능");

            var test = page.locator("#test-form");
            test.locator("input[name=to]").fill("admin@example.test");
            test.locator("button[type=submit]").click();
            assertThat(page.locator("#test-errors")).containsText("메일 서버에 접속하지 못했습니다.");

            page.locator(".opt-tabs [data-tab=verification]").click();
            verification.locator("input[name=enabled]").check();
            page.locator("#settings-submit").click();
            expectNotice("가입 이메일 인증 설정을 저장했습니다.");
            assertThat(verification.locator("input[name=enabled]")).isChecked();
            screenshot("admin-mail");
            expectNoSidewaysScroll("admin-mail");
        } finally {
            jdbcTemplate.update("UPDATE site_settings SET setting_value = 'false' WHERE setting_key = 'member.email_verification'");
            jdbcTemplate.update("UPDATE site_settings SET setting_value = '' WHERE setting_key IN "
                    + "('mail.host', 'mail.security', 'mail.from', 'mail.site_url')");
            jdbcTemplate.update("UPDATE site_settings SET setting_value = '0' WHERE setting_key = 'mail.port'");
        }
    }

    @Test
    void bannersAreSetUpWithAnUploadedImageAndShownOnTheHomePage() {
        page.navigate("/admin/banner-groups");
        page.locator("#open-create").click();
        var group = page.locator("#group-dialog");
        aGroupsPlacesAreChosenOnTheSitesOwnPage(group);
        group.locator("input[name=code]").fill("browser_side");
        group.locator("input[name=name]").fill("브라우저 옆 그룹");
        saveAndClose("#group-submit", "배너 그룹 '브라우저 옆 그룹'을(를) 등록했습니다.");
        page.locator("#open-create").click();
        for (var device : new String[]{"PC", "PHONE", "APP"}) {
            slot(group, "HOME_TOP:" + device).check();
        }
        assertThat(group.locator("#slots-note")).hasText("");
        group.locator("input[name=code]").fill("browser_banner");
        group.locator("input[name=name]").fill("브라우저 배너 그룹");
        saveAndClose("#group-submit", "배너 그룹 '브라우저 배너 그룹'을(를) 등록했습니다.");

        page.navigate("/admin/banners");
        page.locator("#open-create").click();
        var dialog = page.locator("#banner-dialog");
        assertThat(dialog.locator("#image-fields")).isVisible();
        assertThat(dialog.locator("#adsense-fields")).isHidden();
        // Choosing AdSense shows only its two ids, and back.
        dialog.locator("input[name=type][value=ADSENSE]").check();
        assertThat(dialog.locator("#image-fields")).isHidden();
        assertThat(dialog.locator("input[name=adsenseClient]")).isVisible();
        dialog.locator("input[name=type][value=IMAGE]").check();

        dialog.locator("input[name=name]").fill("브라우저 배너");
        dialog.locator("input[name=imageUpload]").setInputFiles(new FilePayload("not-image.png", "image/png",
                "<svg/>".getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        assertThat(dialog.locator("#image-status")).containsText("PNG, JPEG, GIF, WebP 이미지만 올릴 수 있습니다.");
        dialog.locator("input[name=imageUpload]").setInputFiles(new FilePayload("banner.png", "image/png", ONE_PIXEL_PNG));
        assertThat(dialog.locator("#image-preview")).isVisible();
        assertThat(dialog.locator("input[name=imageFile]")).hasValue(Pattern.compile("[0-9a-f]{32}\\.png"));
        aPlaceIsChosenOnTheSitesOwnPage(dialog);
        dialog.locator("input[name=imageAlt]").fill("브라우저 배너 안내");
        dialog.locator("input[name=linkUrl]").fill("https://example.com/browser");
        screenshot("admin-banner-create");
        saveAndClose("#banner-submit", "배너 '브라우저 배너'을(를) 등록했습니다.");
        var row = page.locator("tr.banner-row:has-text('브라우저 배너')");
        assertThat(row.locator(".showing-status")).hasText("게시 중");

        // Editing keeps the uploaded image.
        row.locator(".edit-banner").click();
        assertThat(dialog.locator("#image-preview")).isVisible();
        assertThat(places().locator(".site-slot[data-slot=HOME_TOP] .slot-item")).hasCount(1); // itself, not twice
        var unsaved = dialog.locator("[data-unsaved]");
        assertThat(unsaved).isEmpty();
        assertThat(dialog.locator("#image-size")).hasText(Pattern.compile("권장 크기: 가로 \\d+px\\(선명하게는 \\d+px\\), 높이는 자유"));
        assertThat(dialog.locator("#order-field")).isHidden(); // Its place's banners take turns.
        assertThat(dialog.locator("#share-note")).hasText("이 기간에 이 자리에는 이 배너만 나옵니다.");
        dialog.locator("input[name=share]").fill("20");
        assertThat(unsaved).hasText("아직 저장 안 됨");
        dialog.locator("input[name=endsDay]").fill("2020-01-01");
        assertThat(page.locator("#banner-preview-status")).hasText("끝나는 날이 지나서 저장해도 보이지 않습니다.");
        dialog.locator("input[name=endsDay]").fill("");
        saveAndClose("#banner-submit", "배너 '브라우저 배너'을(를) 수정했습니다.");
        aSecondBannerSharesThePlaceOrWaitsBehindTheFirst(dialog);

        page.locator("#settings-form input[name=flushSeconds]").fill("2");
        page.locator("#settings-submit").click();
        assertThat(page.locator(".field-tip")).containsText("통계 반영 주기는 5~3600초");
        page.locator("#settings-form input[name=flushSeconds]").fill("60");
        page.locator("#settings-submit").click();
        expectNotice("통계 반영 주기를 60초로 저장했습니다.");

        page.navigate("/");
        assertThat(page.locator(".site-slot[data-slot=HOME_TOP] img[alt='브라우저 배너 안내']")).isVisible();

        // The slot's mouse effect: chosen on the slots screen, it raises the banner under the mouse, and not for
        // people who ask for less motion.
        page.navigate("/admin/banner-slots");
        var effect = page.locator(".slot-hover[data-slot=HOME_TOP]");
        effect.selectOption("lift");
        expectNotice("첫 화면 맨 위의 마우스 효과를 '떠오르기'(으)로 바꿨습니다.");
        page.navigate("/");
        var banner = page.locator(".site-slot[data-slot=HOME_TOP] a.slot-item");
        assertThat(banner).hasCSS("transform", "none");
        banner.hover();
        assertThat(banner).hasCSS("transform", "matrix(1, 0, 0, 1, 0, -4)");
        page.emulateMedia(new Page.EmulateMediaOptions().setReducedMotion(com.microsoft.playwright.options.ReducedMotion.REDUCE));
        assertThat(banner).hasCSS("transform", "none");
        page.emulateMedia(new Page.EmulateMediaOptions().setReducedMotion(com.microsoft.playwright.options.ReducedMotion.NO_PREFERENCE));
        page.navigate("/admin/banner-slots");
        effect.selectOption("none");
        expectNotice("첫 화면 맨 위의 마우스 효과를 '없음'(으)로 바꿨습니다.");
        aSlotIsSwitchedOffAndOn();
        page.navigate("/admin/banner-stats");
        assertThat(page.locator("#banner-totals")).containsText("브라우저 배너");

        page.navigate("/admin/banners");
        page.locator("tr.banner-row:has-text('브라우저 배너') .delete-banner").click();
        page.locator("#delete-confirm").click();
        expectNotice("배너 '브라우저 배너'을(를) 삭제했습니다.");
        page.navigate("/admin/banner-groups");
        page.locator("tr.banner-group-row:has-text('browser_banner') .delete-group").click();
        page.locator("#delete-confirm").click();
        expectNotice("배너 그룹 '브라우저 배너 그룹'을(를) 삭제했습니다.");
        page.locator("tr.banner-group-row:has-text('browser_header') .delete-group").click();
        page.locator("#delete-confirm").click();
        expectNotice("배너 그룹 '브라우저 머리글 그룹'을(를) 삭제했습니다.");
        page.locator("tr.banner-group-row:has-text('board_top') .delete-group").click();
        page.locator("#delete-confirm").click();
        expectNotice("배너 그룹 '게시판 목록 맨 위'을(를) 삭제했습니다.");
        page.locator("tr.banner-group-row:has-text('browser_side') .delete-group").click();
        page.locator("#delete-confirm").click();
        expectNotice("배너 그룹 '브라우저 옆 그룹'을(를) 삭제했습니다.");
    }

    /** What the form says of another banner of the same place while they take turns, and where the first one stays. */
    private void aSecondBannerSharesThePlaceOrWaitsBehindTheFirst(Locator dialog) {
        page.locator("#open-create").click();
        dialog.locator("select[name=groupId]").selectOption(new com.microsoft.playwright.options.SelectOption().setLabel("브라우저 배너 그룹 (첫 화면 맨 위)"));
        dialog.locator("input[name=share]").fill("80");
        assertThat(dialog.locator("#share-note")).hasText("번갈아 하나씩 나옵니다. 이 배너 80%, 브라우저 배너 20%");
        page.navigate("/admin/banner-slots");
        expectTheBrowserAsked();
        var turns = page.locator(".slot-turns[data-slot=HOME_TOP]");
        turns.selectOption("false");
        expectNotice("첫 화면 맨 위에 배너가 여러 개면 '맨 앞 하나만 고정' 나옵니다.");
        page.navigate("/admin/banners");
        page.locator("#open-create").click();
        dialog.locator("select[name=groupId]").selectOption(new com.microsoft.playwright.options.SelectOption().setLabel("브라우저 배너 그룹 (첫 화면 맨 위)"));
        assertThat(dialog.locator("#share-field")).isHidden();
        dialog.locator("input[name=sortOrder]").fill("5");
        assertThat(page.locator("#banner-preview-status")).containsText("앞에 있는 '브라우저 배너' 배너가 나오고 이 배너는 가려집니다.");
        page.navigate("/admin/banner-slots");
        expectTheBrowserAsked();
        turns.selectOption("true");
        expectNotice("첫 화면 맨 위에 배너가 여러 개면 '번갈아 하나씩' 나옵니다.");
        page.navigate("/admin/banners");
    }

    /** The switch on the slots screen, and from there to the group's form. */
    private void aSlotIsSwitchedOffAndOn() {
        page.navigate("/admin/banner-slots");
        var row = page.locator(".banner-slot-row[data-slot=HOME_TOP]");
        row.locator(".slot-on").click();
        expectNotice("첫 화면 맨 위 위치를 껐습니다.");
        assertThat(row.locator(".place-off")).isVisible();
        screenshot("admin-banner-slots-off");
        followNewTab(row.locator(".move-group").first());
        assertThat(page.locator("#group-dialog")).isVisible();
        assertThat(page.locator("#banner-preview-status")).hasText("꺼 둔 위치라 저장해도 나오지 않습니다. 배너 위치 관리에서 '첫 화면 맨 위' 위치를 켜세요.");
        page.navigate("/admin/banner-slots");
        row.locator(".slot-on").click();
        expectNotice("첫 화면 맨 위 위치를 켰습니다.");
        assertThat(row.locator(".slot-on")).isChecked();
    }

    /** The page beside the form; a press in it does nothing while another one is being loaded. */
    private com.microsoft.playwright.FrameLocator places() {
        return page.frameLocator("#banner-preview-screen:not([aria-busy]) iframe:last-child");
    }

    /** The map beside the group form: pressing a place adds it and pressing it again takes it off, on the device shown only. */
    private void aGroupsPlacesAreChosenOnTheSitesOwnPage(Locator group) {
        var status = page.locator("#banner-preview-status");
        var note = group.locator("#slots-note");
        var chosen = group.locator("input[name=slots]:checked");
        assertThat(chosen).hasCount(0);
        assertThat(status).hasText("PC 웹에는 고른 자리가 없습니다. 점선 자리를 누르세요.");
        places().locator(".site-slot[data-slot=SIDEBAR_BOTTOM]").click();
        assertThat(slot(group, "SIDEBAR_BOTTOM:PC")).isChecked();
        assertThat(places().locator(".site-slot[data-slot=SIDEBAR_BOTTOM]")).hasText("✓ 이 그룹의 자리");
        assertThat(status).hasText("PC 웹에 나올 자리를 고르는 중입니다. 누르면 더해지고 다시 누르면 빠집니다. 모바일웹과 앱의 자리는 그대로입니다.");
        assertThat(note).hasText("모바일웹·앱에는 고른 위치가 없어 나오지 않습니다.");
        places().locator(".site-slot[data-slot=HOME_TOP]").click();
        assertThat(slot(group, "SIDEBAR_BOTTOM:PC")).isChecked();
        assertThat(slot(group, "HOME_TOP:PC")).isChecked();
        assertThat(chosen).hasCount(2); // Not on phones or in the app.
        assertThat(note).containsText("칸 크기가 서로 다릅니다(본문 너비, 좁은 옆 칸)");
        // How many each page and device has.
        assertThat(count("page=HOME")).hasText("2");
        assertThat(count("page=BOARD")).hasText("1");
        assertThat(count("screen=pc")).hasText("2");
        assertThat(count("screen=phone")).isHidden();
        assertThat(count("screen=app")).isHidden();
        screenshot("admin-banner-group-places");
        places().locator(".site-slot[data-slot=SIDEBAR_BOTTOM]").click();
        assertThat(slot(group, "SIDEBAR_BOTTOM:PC")).not().isChecked();
        assertThat(places().locator(".site-slot[data-slot=SIDEBAR_BOTTOM]")).hasText("사이드바 하단");
        assertThat(count("page=BOARD")).isHidden();
        assertThat(note).hasText("모바일웹·앱에는 고른 위치가 없어 나오지 않습니다.");
        // The list turns to the device and the page of what it ticks.
        slot(group, "BOARD_TOP:APP").check();
        assertThat(page.locator("#banner-preview [data-screen=app]")).hasAttribute("aria-pressed", "true");
        assertThat(places().locator(".site-slot[data-slot=BOARD_TOP]")).hasText("✓ 이 그룹의 자리");
        assertThat(places().locator(".site-slot[data-slot=HOME_TOP]")).hasCount(0);
        assertThat(count("screen=app")).hasText("1");
        assertThat(count("screen=pc")).hasText("1");
        screenshot("admin-banner-group-app");
        // The top of a board's list is not the top of its posts: each is chosen by itself.
        slot(group, "ARTICLE_TOP:PHONE").check();
        assertThat(page.locator("#banner-preview [data-screen=phone]")).hasAttribute("aria-pressed", "true");
        assertThat(count("page=POST")).hasText("1");
        assertThat(count("page=BOARD")).isHidden();
        slot(group, "BOARD_TOP:PHONE").check();
        slot(group, "ARTICLE_TOP:PHONE").uncheck();
        assertThat(count("page=BOARD")).hasText("1");
        assertThat(count("page=POST")).isHidden();
        slot(group, "BOARD_TOP:PHONE").uncheck();
        assertThat(status).hasText("모바일웹에는 고른 자리가 없습니다. 점선 자리를 누르세요.");
        assertThat(slot(group, "BOARD_TOP:APP")).isChecked();
        // A home column shows only the group its code is written for.
        slot(group, "HOME_COLUMN:PC").check();
        assertThat(status).hasText("PC 웹 첫 화면에는 아직 자리가 없습니다. 상자 사이의 점선 자리를 누르세요.");
        for (var name : new String[]{"HOME_COLUMN:PC", "HOME_TOP:PC", "BOARD_TOP:APP"}) {
            slot(group, name).uncheck();
        }
        slot(group, "SIDEBAR_BOTTOM:PC").check();
        assertThat(chosen).hasCount(1);
    }

    /** The box of a place on one device, e.g. {@code HOME_TOP:PC}. */
    private Locator slot(Locator group, String name) {
        return group.locator("input[name=slots][value='" + name + "']");
    }

    private Locator count(String button) {
        return page.locator("#banner-preview [data-" + button + "] .place-count");
    }

    /** The gaps between the home page's boxes: a wide place and a half one, saved into the site setting home.rows. */
    @Test
    void aBannerGroupIsPutBetweenTheHomePagesBoxes() {
        siteSettings().set(HomeLayout.ROWS, "recent2 5\npopular 5 | recent 3");
        try {
            page.navigate("/admin/banner-groups");
            page.locator("#open-create").click();
            var group = page.locator("#group-dialog");
            group.locator("input[name=name]").fill("첫 화면 배너");
            assertThat(places().locator(".place-gaps")).hasCount(3);
            group.locator("input[name=code]").fill("browser_home");
            gap(1, "WIDE").click(); // Straight from the box: leaving it does not take the press away.
            assertThat(slot(group, "HOME_COLUMN:PC")).isChecked();
            assertThat(slot(group, "HOME_COLUMN:PHONE")).not().isChecked();
            var place = places().locator(".site-slot[data-slot=HOME_COLUMN]");
            assertThat(place).hasText("✓ 이 그룹의 자리");
            org.assertj.core.api.Assertions.assertThat(place.boundingBox().width)
                    .isCloseTo(places().locator("#recent-posts").first().boundingBox().width, org.assertj.core.api.Assertions.within(1.0));
            assertThat(page.locator("#banner-preview-status")).containsText("저장하면 첫 화면 배치(home.rows)에 이 자리가 적힙니다.");
            gap(2, "RIGHT").click();
            assertThat(place).hasCount(2);
            assertThat(group.locator(".slot-places:visible")).hasText("2곳");
            place.first().click(); // Off again.
            assertThat(place).hasCount(1);
            var popular = places().locator("#popular-posts").boundingBox();
            var half = place.boundingBox();
            org.assertj.core.api.Assertions.assertThat(half.x).as("in the right half").isGreaterThan(popular.x + popular.width);
            screenshot("admin-banner-group-home-half");
            // On a phone it has none of them: its own are pressed there.
            page.locator("#banner-preview [data-screen=phone]").click();
            assertThat(places().locator(".place-gap").first()).isVisible();
            assertThat(place).hasCount(0);
            gap(2, "WIDE").click(); // Its page has no boxes, so without a banner there is one place, after them all.
            assertThat(place).hasText("✓ 이 그룹의 자리");
            place.click();
            assertThat(slot(group, "HOME_COLUMN:PHONE")).not().isChecked();
            page.locator("#banner-preview [data-screen=pc]").click();
            assertThat(place).hasText("✓ 이 그룹의 자리");
            saveAndClose("#group-submit", "배너 그룹 '첫 화면 배너'을(를) 등록했습니다.");
            assertThat(group).hasAttribute("data-home-layout", "recent2 5\npopular 5 | recent 3\n| banner:browser_home:pc");

            // Another group sees whose place it is, and Esc closes the dialog from inside the page too.
            page.locator("#open-create").click();
            assertThat(place).hasText("첫 화면 상자 사이 (첫 화면 배너)");
            place.click();
            assertThat(page.locator("#banner-preview-status")).containsText("'첫 화면 배너' 그룹의 자리입니다.");
            page.keyboard().press("Escape");
            assertThat(group).isHidden();

            // One more place; the saved one is taken off, back on and off again before it is saved.
            page.locator("tr.banner-group-row:has-text('browser_home') .edit-group").click();
            assertThat(place).hasText("✓ 이 그룹의 자리");
            gap(0, "LEFT").click();
            assertThat(place).hasText(new String[]{"✓ 더한 자리 (저장 전)", "✓ 이 그룹의 자리"});
            assertThat(group.locator("[data-unsaved]")).hasText("아직 저장 안 됨");
            group.locator("[data-close]").first().click(); // Only the place is new: closing asks first.
            assertThat(page.getByText("저장하지 않은 내용이 있습니다.")).isVisible();
            page.keyboard().press("Escape");
            place.last().click();
            assertThat(place.last()).hasText("뺀 자리 (저장 전)");
            place.last().click();
            assertThat(place.last()).hasText("✓ 이 그룹의 자리");
            place.last().click();
            places().locator(".site-slot[data-slot=HOME_TOP]").click();
            page.locator("#group-submit").click();
            expectSaved(group);
            assertThat(place).hasCount(1); // Still open, on the home page as it is now: one more place there.
            assertThat(place).hasText("✓ 이 그룹의 자리");
            gap(2, "WIDE").click();
            assertThat(place).hasText(new String[]{"✓ 이 그룹의 자리", "✓ 더한 자리 (저장 전)"});
            assertThat(group.locator("[data-unsaved]")).hasText("아직 저장 안 됨");
            saveAndClose("#group-submit", "배너 그룹 '첫 화면 배너'을(를) 수정했습니다.");
            assertThat(group).hasAttribute("data-home-layout", "banner:browser_home:pc |\nrecent2 5\nbanner:browser_home:pc\npopular 5 | recent 3");
            var where = page.locator("tr.banner-group-row:has-text('browser_home') .group-slot");
            assertThat(where).hasText(new String[]{"첫 화면 맨 위 PC 웹", "첫 화면 상자 사이 PC 웹 2곳"});

            // Ticked for phones it gets the same places there, and computers' are taken off without them.
            page.locator("tr.banner-group-row:has-text('browser_home') .edit-group").click();
            assertThat(slot(group, "HOME_COLUMN:PC")).isChecked(); // Filled once the group is read.
            slot(group, "HOME_COLUMN:PHONE").check();
            assertThat(place).hasText(new String[]{"✓ 더한 자리 (저장 전)", "✓ 더한 자리 (저장 전)"});
            place.first().click();
            page.locator("#group-submit").click();
            expectSaved(group);
            assertThat(place).hasText("✓ 이 그룹의 자리");
            slot(group, "HOME_COLUMN:PC").uncheck();
            assertThat(place).hasText(new String[]{"뺀 자리 (저장 전)", "뺀 자리 (저장 전)"});
            saveAndClose("#group-submit", "배너 그룹 '첫 화면 배너'을(를) 수정했습니다.");
            assertThat(group).hasAttribute("data-home-layout", "recent2 5\nbanner:browser_home:phone\npopular 5 | recent 3");
            assertThat(where).hasText(new String[]{"첫 화면 맨 위 PC 웹", "첫 화면 상자 사이 모바일웹"});

            // Without the place in the list the group leaves the home page.
            page.locator("tr.banner-group-row:has-text('browser_home') .edit-group").click();
            assertThat(slot(group, "HOME_COLUMN:PHONE")).isChecked();
            slot(group, "HOME_COLUMN:PHONE").uncheck();
            saveAndClose("#group-submit", "배너 그룹 '첫 화면 배너'을(를) 수정했습니다.");
            assertThat(group).hasAttribute("data-home-layout", "recent2 5\npopular 5 | recent 3");
            page.locator("tr.banner-group-row:has-text('browser_home') .delete-group").click();
            page.locator("#delete-confirm").click();
            expectNotice("배너 그룹 '첫 화면 배너'을(를) 삭제했습니다.");
        } finally {
            siteSettings().set(HomeLayout.ROWS, "");
        }
    }

    /**
     * What is changed is sent or told of as not saved, however slowly the server answers: nothing is taken while a save is
     * under way, and the list left behind does not open what was there before it.
     */
    @Test
    void aSlowServerLosesNoPlaceOfAGroup() {
        page.navigate("/admin/banner-groups");
        page.locator("#open-create").click();
        var group = page.locator("#group-dialog");
        slot(group, "HOME_TOP:PC").check();
        slot(group, "BOARD_TOP:PC").check();
        group.locator("input[name=code]").fill("browser_slow");
        group.locator("input[name=name]").fill("느린 그룹");
        saveAndClose("#group-submit", "배너 그룹 '느린 그룹'을(를) 등록했습니다.");
        var edit = page.locator("tr.banner-group-row:has-text('browser_slow') .edit-group");
        edit.click();
        assertThat(slot(group, "HOME_TOP:PC")).isChecked();
        page.route("**/api/admin/banner-groups/*", route -> {
            // Pressed while the save is on its way.
            page.evaluate("""
                    () => {
                        const box = document.querySelector('#group-dialog input[name=slots][value="BOARD_TOP:PC"]').getBoundingClientRect();
                        const hit = document.elementFromPoint(box.x + box.width / 2, box.y + box.height / 2);
                        window.heldFast = !hit?.closest('#group-form');
                    }""");
            route.resume();
        });
        slot(group, "HOME_TOP:PC").uncheck();
        page.locator("#group-submit").click();
        expectSaved(group);
        org.assertj.core.api.Assertions.assertThat(page.evaluate("window.heldFast")).as("held while saving").isEqualTo(true);
        assertThat(page.locator("#group-submit")).isFocused();
        slot(group, "BOARD_TOP:PC").scrollIntoViewIfNeeded();

        // Closed, and 수정 pressed before the list is there again.
        expectNotice("배너 그룹 '느린 그룹'을(를) 수정했습니다.");
        leaveForTheList(() -> org.assertj.core.api.Assertions.assertThat((String) page.evaluate("""
                () => {
                    document.querySelector('#group-dialog [data-close]').click();
                    return new Promise(done => document.querySelector('#group-dialog').addEventListener('close', () => {
                        const row = [...document.querySelectorAll('tr.banner-group-row')].find(one => one.textContent.includes('browser_slow'));
                        const button = row.querySelector('.edit-group');
                        const at = button.getBoundingClientRect();
                        document.elementFromPoint(at.x + at.width / 2, at.y + at.height / 2)?.closest('button')?.click();
                        done(document.querySelector('#group-dialog').open ? 'open' : 'closed');
                    }));
                }""")).isEqualTo("closed"));
        edit.click();
        assertThat(slot(group, "BOARD_TOP:PC")).isChecked();
        assertThat(slot(group, "HOME_TOP:PC")).not().isChecked();
        page.reload();
        page.locator("tr.banner-group-row:has-text('browser_slow') .delete-group").click();
        page.locator("#delete-confirm").click();
        expectNotice("배너 그룹 '느린 그룹'을(를) 삭제했습니다.");
    }

    private Locator gap(int row, String side) {
        return places().locator(".place-gap[data-row='%d'][data-side=%s]".formatted(row, side));
    }

    /** The preview beside the banner form: every place marked on the real page, the banner drawn in the chosen one. */
    private void aPlaceIsChosenOnTheSitesOwnPage(Locator dialog) {
        var group = dialog.locator("select[name=groupId]");
        var status = page.locator("#banner-preview-status");
        assertThat(places().locator(".site-slot[data-slot=HOME_TOP] .place-draft img")).hasAttribute("src", Pattern.compile("[0-9a-f]{32}\\.png$"));
        assertThat(places().locator(".site-slot[data-slot=HEADER_LARGE]")).hasText("머리글 큰 배너");
        // The small header banner is right beside the large one, and at the right end without it.
        org.assertj.core.api.Assertions.assertThat((String) places().locator(".header-slots").evaluate("""
                row => {
                    const [small, large] = ["small", "large"].map(size => row.querySelector(`.header-slot-${size}`));
                    const edge = box => Math.round(box.getBoundingClientRect().right);
                    const gap = Math.round(large.getBoundingClientRect().left) - edge(small);
                    const end = edge(large);
                    const slot = large.firstElementChild;
                    slot.remove();
                    const alone = edge(small);
                    large.append(slot);
                    return `${gap > 0 && gap <= 20} ${Math.abs(alone - end) <= 1}`;
                }""")).isEqualTo("true true");
        // A place no group shows in says so and keeps the choice.
        places().locator(".site-slot[data-slot=HEADER_LARGE]").click();
        assertThat(status).containsText("'머리글 큰 배너' 자리에는 배너 그룹이 없습니다.");
        var before = group.inputValue();
        aGroupMadeInAnotherTabIsInTheList(dialog);
        places().locator(".site-slot[data-slot=HEADER_LARGE]").click();
        assertThat(places().locator(".site-slot[data-slot=HEADER_LARGE] .place-draft")).isVisible();
        anEmptyPlaceJoinsTheGroupOrGetsItsOwn(group);
        // Once a group is chosen, the place of another one is its alone: that one is offered, and nothing changes until it is taken.
        var chosen = group.inputValue();
        places().locator(".site-slot[data-slot=SIDEBAR_BOTTOM]").click();
        assertThat(status).hasText("PC 웹의 '사이드바 하단' 자리는 '브라우저 옆 그룹' 그룹이 씁니다. 이 배너를 여기에 내려면 그룹을 바꾸세요.");
        assertThat(page.locator("#place-add")).isHidden();
        assertThat(group).hasValue(chosen);
        // Drawn anew for another field, the page still says it.
        dialog.locator("input[name=sortOrder]").dispatchEvent("input");
        assertThat(page.locator("#place-group")).hasText("'브라우저 옆 그룹' 그룹으로 바꾸기");
        page.locator("#place-group").click();
        assertThat(page.locator("#place-group")).isHidden();
        assertThat(places().locator(".site-slot[data-slot=SIDEBAR_BOTTOM] .place-draft")).isVisible();
        assertThat(places().locator(".site-slot[data-slot=HOME_TOP]")).hasText("첫 화면 맨 위");
        org.assertj.core.api.Assertions.assertThat(group.inputValue()).isNotEqualTo(before);
        // The group has no place on phones; the site's links lead nowhere from here.
        page.locator("#banner-preview [data-screen=phone]").click();
        assertThat(status).hasText("모바일웹에는 고른 자리가 없습니다. 점선 자리를 누르세요.");
        places().locator(".site-slot[data-slot=HOME_TOP]").click();
        assertThat(page.locator("#place-group")).hasText("'브라우저 배너 그룹' 그룹으로 바꾸기");
        page.locator("#place-group").click();
        assertThat(places().locator(".site-slot[data-slot=HOME_TOP] .place-draft")).isVisible();
        assertThat(group).hasValue(before);
        dialog.locator("input[name=device][value=PC]").check();
        assertThat(status).hasText("보일 기기를 PC로 골라서 이 화면에는 나오지 않습니다.");
        dialog.locator("input[name=device][value=ALL]").check();
        // The app has the place too, drawn, with the banner in it; AdSense does not go there.
        page.locator("#banner-preview [data-screen=app]").click();
        assertThat(places().locator(".site-slot[data-slot=HOME_TOP] .place-draft img")).isVisible();
        dialog.locator("input[name=type][value=ADSENSE]").check();
        assertThat(status).hasText("앱에는 애드센스 배너가 나오지 않습니다.");
        dialog.locator("input[name=type][value=IMAGE]").check();
        page.locator("#banner-preview [data-screen=pc]").click();
        places().locator("#site-header a").first().click();
        assertThat(places().locator(".place-draft")).isVisible();
    }

    /** Beside an empty place: the chosen group shows there too, or a new group without a code; the form keeps what was filled in. */
    private void anEmptyPlaceJoinsTheGroupOrGetsItsOwn(Locator group) {
        places().locator(".site-slot[data-slot=HEADER_SMALL]").click();
        assertThat(page.locator("#place-add")).hasText("'브라우저 머리글 그룹' 그룹에 이 자리 더하기");
        page.locator("#place-add").click();
        assertThat(page.locator(".site-toast")).containsText("'브라우저 머리글 그룹' 그룹에 PC 웹의 '머리글 작은 배너' 자리를 더했습니다.");
        assertThat(places().locator(".header-slots .place-draft")).hasCount(2);
        assertThat(page.locator("#image-size")).containsText("· 머리글 작은 배너: 234×60px");
        page.locator("#banner-preview button[data-page=BOARD]").click();
        places().locator(".site-slot[data-slot=BOARD_TOP]").click();
        page.locator("#place-group").click();
        assertThat(page.locator(".site-toast")).containsText("배너 그룹 '게시판 목록 맨 위'을(를) 만들었습니다. PC 웹에만 나옵니다.");
        assertThat(group.locator("option:checked")).hasText("게시판 목록 맨 위 (게시판 목록 맨 위)");
        assertThat(places().locator(".site-slot[data-slot=BOARD_TOP] .place-draft")).isVisible();
        assertThat(page.locator("#banner-form input[name=name]")).hasValue("브라우저 배너");
        page.locator("#banner-preview button[data-page=HOME]").click();
    }

    /** A group made in another tab is in the list back in this one, and nothing filled in is lost. */
    private void aGroupMadeInAnotherTabIsInTheList(Locator dialog) {
        var tab = page.context().newPage();
        tab.navigate("/admin/banner-groups");
        tab.locator("#open-create").click();
        tab.locator("#group-form input[name=slots][value='HEADER_LARGE:PC']").check();
        tab.locator("#group-form input[name=code]").fill("browser_header");
        tab.locator("#group-form input[name=name]").fill("브라우저 머리글 그룹");
        tab.locator("#group-submit").click();
        expectSaved(tab.locator("#group-dialog"));
        tab.close();
        var before = dialog.locator("select[name=groupId]").inputValue();
        // A headless browser never hides a tab.
        page.evaluate("document.dispatchEvent(new Event('visibilitychange'))");
        assertThat(dialog.locator("select[name=groupId] option:has-text('브라우저 머리글 그룹')")).hasCount(1);
        assertThat(dialog.locator("select[name=groupId]")).hasValue(before);
        assertThat(dialog.locator("input[name=name]")).hasValue("브라우저 배너");
    }

    /** 닫기 and 이대로 저장 are in sight without scrolling, also in 크게 보기; 닫기 asks once something was written. */
    @Test
    void thePopupFormIsLeftWithoutScrolling() {
        page.setViewportSize(1280, 700);
        page.navigate("/admin/popups/new");
        assertThat(page.locator("#popup-submit")).isInViewport();
        page.locator("#popup-enlarge").click();
        assertThat(page.locator("#popup-large #popup-submit")).isInViewport();
        page.locator("#popup-enlarge").click();
        assertThat(page.locator("#popup-large #popup-submit")).hasCount(0);

        page.locator("#popup-form input[name=name]").fill("그만둘 팝업");
        page.locator("#popup-cancel").click();
        assertThat(page.locator(".ask-box")).containsText("저장하지 않고 닫을까요?");
        page.keyboard().press("Escape");
        assertThat(page.locator("#popup-form input[name=name]")).hasValue("그만둘 팝업");

        // Another menu's link offers to save it; one that cannot be saved yet keeps the page.
        page.locator("header .menus-link").click();
        assertThat(page.locator(".ask-box")).containsText("바꾼 내용을 저장할까요?");
        page.locator(".ask-box-yes").click();
        assertThat(page.locator(".field-tip")).isVisible();
        page.locator("header .menus-link").click();
        page.locator(".ask-box button:text-is('저장 안 함')").click();
        page.waitForURL("**/admin/menus");
        page.navigate("/admin/popups/new");
        page.locator("#popup-form input[name=name]").fill("그만둘 팝업");
        page.reload();
        expectTheBrowserAsked();
        page.locator("#popup-cancel").click();
        page.waitForURL("**/admin/popups");
    }

    /** ▲▼ in the popup list: the first popup there is the one on top on the site. */
    @Test
    void thePopupOnTopIsChosenInTheList() {
        for (var name : new String[]{"아래 팝업", "위 팝업"}) {
            page.navigate("/admin/popups/new");
            page.locator("#popup-form input[name=name]").fill(name);
            page.locator("#popup-form textarea[name=plainText]").fill(name + " 내용");
            saveAndClose("#popup-submit", "팝업 '" + name + "'을(를) 등록했습니다.");
        }
        assertThat(page.locator(".popup-row")).containsText(new String[]{"위 팝업", "아래 팝업"});
        page.navigate("/");
        onTop("위 팝업 내용");
        page.navigate("/admin/popups");
        page.locator(".popup-row:has-text('아래 팝업') .move-popup[data-direction=UP]").click();
        assertThat(page.locator(".popup-row")).containsText(new String[]{"아래 팝업", "위 팝업"});
        page.navigate("/");
        onTop("아래 팝업 내용");
        for (var name : new String[]{"아래 팝업", "위 팝업"}) {
            page.navigate("/admin/popups");
            deletePopup(page.locator("tr.popup-row:has-text('" + name + "')"), name);
        }
    }

    /** Both layers overlap in the middle of the screen; the one there is {@code text}'s, and has the focus. */
    private void onTop(String text) {
        assertThat(page.locator("dialog.site-popup[open]")).hasCount(2);
        org.assertj.core.api.Assertions.assertThat((String) page.evaluate(
                "() => document.elementFromPoint(innerWidth / 2, innerHeight / 2).closest('dialog').textContent")).contains(text);
        assertThat(page.locator("dialog.site-popup:has-text('" + text + "') .popup-close")).isFocused();
    }

    @Test
    void aPopupIsWrittenWithTheEditorAndOpensAsALayerUntilHiddenForToday() {
        page.navigate("/admin/popups");
        page.locator("#open-create").click();
        var form = page.locator("#popup-form");
        form.locator("input[name=name]").fill("브라우저 팝업");
        assertThat(page.locator("#rich-fields")).isHidden();
        form.locator("input[name=contentFormat][value=RICH]").check();
        assertThat(page.locator("#text-fields")).isHidden();
        page.locator("#rich-fields .ProseMirror").click();
        page.keyboard().type("브라우저 팝업 본문");
        page.locator("#rich-fields .rich-editor input[type=file]").setInputFiles(new FilePayload("notice.png", "image/png", ONE_PIXEL_PNG));
        assertThat(page.locator("#rich-fields .ProseMirror img.rich-image")).hasCount(1);
        // A strip on top of the site has neither a size nor a place.
        var type = form.locator("input[name=type]:checked").inputValue();
        form.locator("input[name=type][value=TOP_BAR]").check();
        assertThat(page.locator("#popup-size")).isHidden();
        assertThat(page.locator("#popup-position")).isHidden();
        form.locator("input[name=type][value=" + type + "]").check();
        assertThat(page.locator("#popup-size")).isVisible();
        form.locator("input[name=positionTop]").fill("30");
        form.locator("input[name=offsetX]").fill("-400");
        // The button's words lie under the file box, and say whether there is a picture already.
        assertThat(page.getByText("그림 고르기")).isVisible();
        form.locator("input[name=backgroundUpload]").setInputFiles(new FilePayload("bg.png", "image/png", ONE_PIXEL_PNG));
        assertThat(page.locator("#background-preview")).isVisible();
        assertThat(page.getByText("그림 고르기")).isHidden();
        assertThat(page.getByText("다른 그림")).isVisible();
        aDraftIsSeenOnAPhoneAndAPcBeforeItIsSaved(form);
        screenshot("admin-popup-create");
        page.locator("#popup-submit").click();
        aSavedPopupIsWrittenOn();
        saveAndClose("#popup-submit", "팝업 '브라우저 팝업'을(를) 수정했습니다.");
        aPopupIsSwitchedOffAndOn(page.locator("tr.popup-row:has-text('브라우저 팝업')"));

        page.navigate("/");
        var layer = page.locator("dialog.site-popup:has-text('브라우저 팝업 본문')");
        assertThat(layer).isVisible();
        assertThat(layer).hasCSS("top", "30px");
        assertThat(layer).hasCSS("left", "40px");
        assertThat(layer).hasCSS("width", "400px");
        assertThat(layer.locator("img[src^='/popup-images/']")).hasCount(1);
        assertThat(layer.locator(".popup-close")).isFocused();
        screenshot("site-popup-layer");
        layer.locator(".popup-hide").check();
        layer.locator(".popup-close").click();
        assertThat(layer).isHidden();
        jdbcTemplate.update("UPDATE popups SET sort_order = 1, updated_at = updated_at + INTERVAL '1' MINUTE");
        page.reload(); // An edited popup stays hidden for whoever chose "다시 보지 않기".
        assertThat(page.locator("dialog.site-popup:has-text('브라우저 팝업 본문')")).isHidden();

        page.navigate("/admin/popups");
        // 미리보기: at its own size and place, though this browser hid it for today.
        var tab = page.context().waitForPage(() -> page.locator("tr.popup-row:has-text('브라우저 팝업') .preview-popup").click());
        var saved = tab.locator("dialog.site-popup");
        assertThat(saved).containsText("브라우저 팝업 본문");
        assertThat(saved).hasCSS("width", "400px");
        assertThat(saved).hasCSS("height", "400px");
        assertThat(saved).hasCSS("left", "40px");
        tab.close();
        aCopyIsSeenByThoseWhoHidTheFirst();
        for (var name : new String[]{"브라우저 팝업 (복사)", "브라우저 팝업"}) {
            page.navigate("/admin/popups");
            deletePopup(page.locator("tr.popup-row:has-text('브라우저 팝업')").first(), name);
        }
    }

    /** 복사: the new form is filled in like the popup, saved as another one. */
    private void aCopyIsSeenByThoseWhoHidTheFirst() {
        page.locator("tr.popup-row:has-text('브라우저 팝업') .copy-popup").click();
        assertThat(page.locator("h1")).hasText("팝업 등록");
        assertThat(page.locator("#popup-form input[name=name]")).hasValue("브라우저 팝업 (복사)");
        var picture = page.locator("#rich-fields .ProseMirror img.rich-image");
        assertThat(picture).hasJSProperty("complete", true);
        assertThat(picture).not().hasJSProperty("naturalWidth", 0);
        page.locator("#popup-submit").click();
        assertThat(page).hasURL(Pattern.compile("/admin/popups/\\d+/edit$"));
        assertThat(page.locator("h1")).hasText("팝업 수정");
        page.navigate("/");
        assertThat(page.locator("dialog.site-popup[open]:has-text('브라우저 팝업 본문') img")).hasCount(1);
    }

    /** Saved, the page is that popup's: what is written then changes it, and undoing brings back a picture saved without. */
    private void aSavedPopupIsWrittenOn() {
        var says = page.locator("#popup-actions [data-says]");
        var unsaved = page.locator("#popup-actions [data-unsaved]");
        assertThat(says).hasText("지금부터 끌 때까지 계속 첫 화면에 뜹니다.");
        assertThat(page).hasURL(Pattern.compile("/admin/popups/\\d+/edit$"));
        assertThat(page).hasTitle(Pattern.compile("^팝업 수정"));
        assertThat(page.locator("h1")).hasText("팝업 수정");
        assertThat(page.locator("#popup-submit")).isFocused();
        screenshot("admin-popup-saved");
        var pictures = page.locator("#rich-fields .ProseMirror img.rich-image");
        pictures.click();
        assertThat(unsaved).isEmpty(); // Looked at, not changed.
        page.keyboard().press("Delete");
        assertThat(pictures).hasCount(0);
        assertThat(unsaved).hasText("아직 저장 안 됨");
        assertThat(says).hasText("저장하면 지금부터 끌 때까지 계속 첫 화면에 뜹니다.");
        var reads = new ArrayList<Route>();
        var form = Pattern.compile("/admin/popups/\\d+/edit$");
        page.route(form, route -> {
            reads.add(route);
            if (reads.size() == 1) {
                route.resume(); // Whether it was changed elsewhere, before it is saved.
            }
        });
        page.locator("#popup-submit").click();
        expectSaved(page.locator("#popup-actions"));
        page.locator("#rich-fields .ProseMirror").press("ControlOrMeta+z");
        assertThat(pictures).hasCount(1);
        assertThat(unsaved).hasText("아직 저장 안 됨");
        reads.getLast().resume(); // Only now does the page know what was stored, which that is not.
        assertThat(page.locator("#popup-submit")).isEnabled();
        assertThat(unsaved).hasText("아직 저장 안 됨");
        page.unroute(form);
        page.locator("#popup-submit").click();
        expectSaved(page.locator("#popup-actions"));
        page.reload(); // The same popup, with its picture.
        assertThat(pictures).hasJSProperty("complete", true);
        assertThat(pictures).not().hasJSProperty("naturalWidth", 0);
        assertThat(page.locator("#popup-cancel")).hasText("닫기");
    }

    /** The list's switch, and what the list says to those who no longer see a popup they closed for the day. */
    private void deletePopup(Locator row, String name) {
        assertThat(row.locator(".delete-popup")).isDisabled();
        row.locator(".row-on").click();
        agree();
        expectNotice("팝업 '" + name + "'을(를) 껐습니다.");
        row.locator(".delete-popup").click();
        page.locator("#delete-confirm").click();
        expectNotice("팝업 '" + name + "'을(를) 삭제했습니다.");
    }

    private void aPopupIsSwitchedOffAndOn(Locator row) {
        assertThat(row.locator(".showing-status")).hasText("게시 중");
        assertThat(page.locator("main")).containsText("시크릿 창으로 사이트를 열면 보입니다.");
        row.locator(".row-on").click();
        assertThat(page.locator(".ask-box-text")).hasText("끄면 이 팝업이 멈추고 사이트에 더 나오지 않습니다. 끌까요?");
        page.keyboard().press("Escape");
        assertThat(row.locator(".row-on")).isChecked();
        assertThat(row.locator(".showing-status")).hasText("게시 중");
        row.locator(".row-on").click();
        agree();
        expectNotice("팝업 '브라우저 팝업'을(를) 껐습니다.");
        assertThat(row.locator(".showing-status")).hasText("꺼짐");
        row.locator(".row-on").click();
        expectNotice("팝업 '브라우저 팝업'을(를) 켰습니다.");
        assertThat(row.locator(".showing-status")).hasText("게시 중");
    }

    /** A popup of one picture: its own size, filling the popup, and the popup in the picture's proportions; never a scroll bar. */
    @Test
    void aPopupTakesItsPictureInEitherWay() throws Exception {
        page.navigate("/admin/popups/new");
        var form = page.locator("#popup-form");
        assertThat(page.locator("#popup-fit")).isHidden();
        form.locator("input[name=width]").fill("400");
        form.locator("input[name=height]").fill("400");
        form.locator("input[name=positionTop]").fill("20");
        form.locator("input[name=offsetX]").fill("-300");
        form.locator("input[name=backgroundUpload]").setInputFiles(new FilePayload("wide.png", "image/png", TestPictures.png(600, 300)));
        assertThat(page.locator("#popup-fit")).isVisible();
        page.locator("#popup-preview [data-screen=pc]").click();
        var drawn = page.frameLocator("#popup-preview-screen iframe:last-child").locator("dialog.site-popup");
        assertThat(drawn.locator(".popup-body")).hasCSS("background-size", "auto");
        assertThat(drawn).hasCSS("left", "140px"); // (1280 - 400) / 2 - 300

        page.locator("#popup-fill").click();
        assertThat(drawn.locator(".popup-body")).hasCSS("background-size", "cover");
        assertThat(form.locator("input[name=height]")).hasValue("400");
        page.locator("#popup-ratio").click();
        assertThat(page.locator("#popup-fill")).hasAttribute("aria-pressed", "true");
        assertThat(form.locator("input[name=width]")).hasValue("400");
        assertThat(form.locator("input[name=height]")).hasValue(Pattern.compile("2(39|4[0-2])")); // 200 and the bar
        assertThat(drawn).hasCSS("height", Pattern.compile("2(39|4[0-2])px"));

        page.locator("#popup-preview [data-screen=phone]").click();
        assertThat(drawn).hasCSS("width", "374px");
        assertThat(drawn).hasCSS("left", "8px"); // A phone shows it in the middle.
        var body = drawn.locator(".popup-body");
        org.assertj.core.api.Assertions.assertThat((boolean) body.evaluate(
                "b => Math.abs(b.clientWidth / b.clientHeight - 2) < 0.05 && b.scrollHeight === b.clientHeight")).isTrue();
    }

    /** On the real home page, which cannot be used there; 크게 보기 and back; 가운데로; and the place typed again. */
    private void aDraftIsDraggedToItsPlaceOnTheHomePage(Locator form, Locator drawn) {
        var top = form.locator("input[name=positionTop]");
        var across = form.locator("input[name=offsetX]");
        var place = page.locator("#popup-place");
        var home = page.frameLocator("#popup-preview-screen iframe:last-child");
        assertThat(home.locator("#site-header")).isVisible();
        assertThat(home.locator("#site-top")).hasAttribute("inert", "");

        page.locator("#popup-enlarge").click();
        assertThat(page.locator("#popup-large #popup-preview")).isVisible();
        assertThat(drawn).hasCSS("left", "40px");
        assertThat(drawn).hasCSS("cursor", "move");
        var before = drawn.boundingBox();
        double scale = before.width / 400;
        page.mouse().move(before.x + 30, before.y + 30);
        page.mouse().down();
        page.mouse().move(before.x + 30 + 200 * scale, before.y + 30 + 100 * scale, new Mouse.MoveOptions().setSteps(4));
        page.mouse().up();
        assertThat(place).hasText(Pattern.compile("위 1(29|30|31)px · 가운데에서 왼쪽 (199|200|201)px"));
        assertThat(drawn).hasCSS("left", 440 + Integer.parseInt(across.inputValue()) + "px"); // from the middle: (1280 - 400) / 2
        screenshot("admin-popup-place");

        page.locator("#popup-preview [data-screen=wide]").click();
        assertThat(drawn).hasCSS("left", 760 + Integer.parseInt(across.inputValue()) + "px"); // the same part of the page
        page.locator("#popup-center").click();
        assertThat(place).hasText("가운데");
        assertThat(drawn).hasCSS("left", "760px"); // (1920 - 400) / 2
        page.keyboard().press("Escape");
        assertThat(page.locator("#popup-large")).isHidden();
        assertThat(page.locator("#popup-preview [data-screen=wide]")).isHidden();
        assertThat(drawn).hasCSS("left", "440px"); // (1280 - 400) / 2
        top.fill("30");
        across.fill("-400");
        assertThat(place).hasText("위 30px · 가운데에서 왼쪽 400px");
        assertThat(drawn).hasCSS("left", "40px");
    }

    /** The preview beside the popup form: drawn as it is written, without taking the focus or saving anything. */
    private void aDraftIsSeenOnAPhoneAndAPcBeforeItIsSaved(Locator form) {
        var drawn = page.frameLocator("#popup-preview-screen iframe:last-child").locator("dialog.site-popup");
        assertThat(drawn).containsText("브라우저 팝업 본문");
        assertThat(drawn).hasCSS("width", "374px"); // 390 less 8 on each side
        assertThat(drawn.locator("img[src^='/popup-images/']")).hasCount(1);

        page.locator("#popup-preview [data-screen=pc]").click();
        assertThat(drawn).hasCSS("width", "400px");
        assertThat(drawn).hasCSS("left", "40px");
        aDraftIsDraggedToItsPlaceOnTheHomePage(form, drawn);
        var width = form.locator("input[name=width]");
        width.fill("4");
        assertThat(page.locator("#popup-preview-status")).containsText("너비: 팝업 크기는 100~2000px이어야 합니다.");
        assertThat(drawn).hasCSS("width", "400px"); // the last drawing stays
        width.fill("500");
        assertThat(drawn).hasCSS("width", "500px");
        assertThat(width).isFocused();
        width.fill("400");
        assertThat(drawn).hasCSS("width", "400px");
    }

    @Test
    void theMailingSettingsAreSavedInADialogWhileAMailingIsWritten() {
        siteSettings().set("policy.marketing.enabled", "true");
        siteSettings().keep("marketing.footer", "marketing.consent_notice_subject", "marketing.consent_notice_body");
        page.navigate("/admin/marketing");
        page.locator("#marketing-form input[name=title]").fill("쓰던 제목");
        page.locator("#marketing-form input[name=kind][value=MARKETING]").check();
        page.locator("#open-settings").click();
        var form = page.locator("#settings-form");
        form.locator("button[aria-label='마케팅 동의 2년 안내 설명']").click();
        assertThat(form.locator(".admin-head-note")).containsText("매월 15일");
        assertThat(form.locator(".admin-head-note")).isVisible();
        page.keyboard().press("Escape");
        assertThat(form.locator(".admin-head-note")).isHidden();
        assertThat(page.locator("#settings-dialog")).isVisible();
        form.locator("input[name=subject]").fill("미리 보는 제목");
        page.locator("#notice-preview").click();
        var preview = page.locator("#notice-preview-dialog");
        assertThat(preview).containsText("사이트에서 보낸 안내입니다.");
        assertThat(preview.locator(".notice-preview-subject")).hasText(new String[]{"미리 보는 제목", "미리 보는 제목"});
        assertThat(page.locator("#notice-preview-body")).containsText("받는 방법: 알림, 쪽지");
        screenshot("admin-consent-notice-preview");
        preview.locator("[data-close]").click();
        assertThat(preview).isHidden();

        form.locator("textarea[name=body]").fill("날짜 없는 본문");
        page.locator("#notice-preview").click();
        assertThat(page.locator(".field-tip")).containsText("{동의날짜}");
        assertThat(preview).isHidden();
        form.locator("textarea[name=footer]").fill("브라우저 공통 문구");
        page.locator("#settings-submit").click();
        assertThat(page.locator(".field-tip")).containsText("{동의날짜}");
        assertThat(page.locator("#settings-errors")).isHidden();
        assertThat(page.locator(".marketing-footer")).not().hasText("브라우저 공통 문구");
        form.locator("textarea[name=body]").fill("{동의날짜}에 동의하셨습니다. {그만받는곳}에서 바꿀 수 있습니다.");
        page.locator("#settings-submit").click();
        // It stays open, and the form behind it shows the new footer and keeps what was being written.
        assertThat(page.locator(".marketing-footer")).hasText("브라우저 공통 문구");
        assertThat(page.locator("#settings-errors")).isHidden();
        assertThat(page.locator("#settings-dialog")).isVisible();
        screenshot("admin-marketing-settings");
        page.locator("#settings-dialog [data-close]").click();
        assertThat(page.locator("#settings-dialog")).isHidden();
        assertThat(page.locator("#marketing-form input[name=title]")).hasValue("쓰던 제목");
    }

    @Test
    void aMarketingMailingIsWrittenWithTheEditorQueuedAndCanceled() {
        siteSettings().set("policy.marketing.enabled", "true");
        page.navigate("/admin/marketing");
        var form = page.locator("#marketing-form");
        form.locator("input[name=kind][value=MARKETING]").check();
        assertThat(form.locator("input[name=channel][value=EMAIL]")).isDisabled();
        assertThat(form.locator("input[name=channel][value=SMS]")).isDisabled();
        form.locator("button[aria-label='보낼 방법 설명']").click();
        assertThat(page.locator("#sender-field")).isVisible();
        assertThat(page.locator("#sender-field")).containsText("사이트 이름");
        form.locator("input[name=channel][value=NOTIFICATION]").check();
        assertThat(page.locator("#sender-field")).isHidden();
        assertThat(page.locator("#level-field")).isHidden();
        form.locator("input[name=audience][value=LEVEL]").check();
        assertThat(page.locator("#level-field")).isVisible();
        form.locator("input[name=title]").fill("브라우저 소식");
        page.locator("#marketing-form .ProseMirror").click();
        page.keyboard().type("브라우저 소식 본문");
        form.locator("input[name=when][value=LATER]").check();
        form.locator("input[name=sendDay]").fill("2099-01-01");
        form.locator("input[name=sendTime]").fill("09:00");
        screenshot("admin-marketing-create");
        page.locator("#marketing-submit").click();
        expectNotice("'브라우저 소식' 발송을 예약했습니다.");
        var row = page.locator("tr.campaign-row:has-text('브라우저 소식')");
        assertThat(row.locator(".campaign-status")).hasText("예약");
        assertThat(page.locator("#marketing-form input[name=title]")).hasValue("");
        screenshot("admin-marketing");

        // Canceling loads the page again; what was being written for the next one is still there.
        page.locator("#marketing-form input[name=title]").fill("다음 소식");
        page.locator("#marketing-form .ProseMirror").click();
        page.keyboard().type("다음 소식 본문");
        row.locator(".cancel-campaign").click();
        page.locator("#cancel-confirm").click();
        expectNotice("'브라우저 소식' 발송을 취소했습니다.");
        assertThat(row).hasCount(0);
        assertThat(page.locator("#marketing-form input[name=title]")).hasValue("다음 소식");
        assertThat(page.locator("#marketing-form .ProseMirror")).containsText("다음 소식 본문");

        page.navigate("/admin/marketing-stats");
        assertThat(row.locator(".campaign-status")).hasText("취소");
        assertThat(row.locator(".campaign-rate")).hasText("-");
        screenshot("admin-marketing-stats");
        page.locator(".opt-tabs a:has-text('못 받은 회원')").click();
        assertThat(page.locator(".opt-tabs [aria-current=page]")).containsText("못 받은 회원");
        page.locator(".opt-tabs a:has-text('발송별')").click();
        row.locator(".delete-campaign").click();
        page.locator("#delete-confirm").click();
        expectNotice("'브라우저 소식' 발송을 삭제했습니다.");
        assertThat(row).hasCount(0);
    }

    @Test
    void aNoticeShowsOnlyItsWaysAndALastDay() {
        page.navigate("/admin/marketing");
        var form = page.locator("#marketing-form");
        form.locator("input[name=kind][value=MARKETING]").check();
        assertThat(page.locator("#expires-field")).isHidden();
        assertThat(page.locator("#footer-note")).isVisible();
        form.locator("input[name=kind][value=NOTICE]").check();
        assertThat(page.locator("#expires-field")).isVisible();
        assertThat(page.locator("#footer-note")).isHidden();
        assertThat(form.locator("input[name=channel][value=EMAIL]")).isHidden();
        assertThat(form.locator("input[name=channel][value=MESSAGE]")).isVisible();
        assertThat(form.locator("input[name=channel][value=NOTIFICATION]")).isVisible();
        form.locator("input[name=title]").fill("[공지] 1월 5일 새벽 2시~4시 서버 점검 안내");
        page.locator("#marketing-form .ProseMirror").click();
        page.keyboard().type("서버 점검으로 1월 5일 새벽 2시부터 4시까지 사이트를 쓸 수 없습니다.");
        form.locator("input[name=when][value=LATER]").check();
        form.locator("input[name=sendDay]").fill("2099-01-01");
        form.locator("input[name=sendTime]").fill("09:00");
        form.locator("input[name=expiresOn]").fill("2099-01-30");
        screenshot("admin-notice-create");
        page.locator("#marketing-submit").click();
        expectNotice("'[공지] 1월 5일 새벽 2시~4시 서버 점검 안내' 발송을 예약했습니다.");
        var row = page.locator("tr.campaign-row:has-text('서버 점검 안내')");
        assertThat(row.locator(".campaign-kind")).hasText("공지");
        assertThat(row.locator(".campaign-expires")).hasText("~ 2099-01-30까지");
        screenshot("admin-notice-list");
        row.locator(".cancel-campaign").click();
        page.locator("#cancel-confirm").click();
        assertThat(row).hasCount(0);
    }

    /** A day without its time was taken for "right away" and went to every member. */
    @Test
    void aMailingSaysWhenAndToHowManyItGoesAndAsksBeforeGoingAtOnce() {
        users.save(new User("browser-mailed", "-"));
        page.navigate("/admin/marketing");
        var form = page.locator("#marketing-form");
        var says = page.locator("#marketing-says");
        assertThat(form.locator("input[name=kind][value=NOTICE]")).isChecked();
        assertThat(says).hasText(Pattern.compile("지금 바로 공지 쪽지가 회원 [\\d,]+명에게 갑니다\\."));
        assertThat(page.locator("#marketing-submit")).hasText("지금 보내기");
        form.locator("input[name=title]").fill("[공지] 언제 가나");
        page.locator("#marketing-form .ProseMirror").click();
        page.keyboard().type("언제 가는지 보는 공지");

        // The day without its time: nothing is sent, and the box says what is missing.
        form.locator("input[name=when][value=LATER]").check();
        assertThat(page.locator("#marketing-submit")).hasText("발송 예약");
        form.locator("input[name=sendDay]").fill("2099-01-05");
        assertThat(says).hasText("보낼 시각을 정해 주세요.");
        page.locator("#marketing-submit").click();
        assertThat(page.locator(".field-tip")).containsText("보낼 시각을 정해 주세요.");
        assertThat(form.locator("input[name=sendTime]")).hasClass(Pattern.compile("admin-invalid"));
        form.locator("input[name=sendTime]").fill("02:00");
        assertThat(says).hasText(Pattern.compile(
                "2099년 1월 5일\\(월\\) 오전 2시에 공지 쪽지가 회원 [\\d,]+명에게 갑니다\\. 그 전까지는 취소할 수 있습니다\\."));
        form.locator("input[name=sendDay]").fill("2020-01-05");
        assertThat(says).containsText("이미 지난 때입니다.");
        screenshot("admin-marketing-says");

        form.locator("input[name=when][value=NOW]").check();
        page.locator("#marketing-submit").click();
        assertThat(page.locator(".ask-box-text")).containsText("지금 보냅니다. 보낼까요?");
        page.locator(".ask-box-no").click();
        assertThat(page.locator("#marketing-submit")).isEnabled();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM marketing_campaigns WHERE title = '[공지] 언제 가나'", Integer.class)).isZero();
        page.locator("#marketing-submit").click();
        page.locator(".ask-box-yes").click();
        expectNotice("'[공지] 언제 가나' 발송을 시작합니다. 1분 안에 나갑니다.");
        jdbcTemplate.update("UPDATE marketing_campaigns SET status = 'CANCELED' WHERE title = '[공지] 언제 가나' "
                + "AND status = 'SCHEDULED'");
    }
}
