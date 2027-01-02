package com.javaboard.browser;

import com.javaboard.domain.banner.Banner;
import com.javaboard.domain.banner.BannerDevice;
import com.javaboard.domain.banner.BannerGroup;
import com.javaboard.domain.banner.BannerSpot;
import com.javaboard.domain.common.ImageType;
import com.javaboard.repository.banner.BannerGroupRepository;
import com.javaboard.repository.banner.BannerRepository;
import com.javaboard.service.banner.BannerImageStore;
import com.javaboard.service.board.home.HomeLayout;
import com.javaboard.support.BrowserTest;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Route;
import com.microsoft.playwright.assertions.LocatorAssertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static com.javaboard.support.TestPictures.noise;
import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

/** The banner group and banner forms show what is stored, however old the list behind them is, and save no more than that. */
@BrowserTest
class AdminBannerValuesBrowserTest extends AdminBrowserTestSupport {

    private static final String FIRST = "browser_value_a";
    private static final String SECOND = "browser_value_b";
    private static final String COPY = "값 첫째 봄맞이";

    @Autowired
    private BannerGroupRepository groups;

    @Autowired
    private BannerRepository banners;

    @Autowired
    private BannerImageStore images;

    @BeforeAll
    void seedABoardForVisitors() {
        boardForVisitors("browser_values", "배너 값 게시판");
    }

    @BeforeEach
    void twoGroups() {
        groups.save(new BannerGroup(FIRST, "값 첫째", "첫 메모", spots("HOME_TOP", "BOARD_TOP"), true));
        groups.save(new BannerGroup(SECOND, "값 둘째", null, spots("HEADER_LARGE"), false));
    }

    @AfterEach
    void withoutThem() {
        for (var code : List.of(FIRST, SECOND)) {
            var group = groups.findAll().stream().filter(one -> one.getCode().equals(code)).findFirst().orElseThrow();
            banners.deleteAll(banners.findInGroup(group.getId()));
        }
        groups.deleteAll(groups.findAll().stream().filter(one -> List.of(FIRST, SECOND).contains(one.getCode()) || one.getName().equals(COPY)).toList());
    }

    /**
     * One group after the other, chosen over several pages and devices, saved twice without closing, and left without
     * saving. What is chosen on one device is that device's alone.
     */
    @Test
    void eachGroupOpensWithWhatIsStored() {
        page.navigate("/admin/banner-groups");
        var form = open(page, FIRST);
        shows(form, "값 첫째", "첫 메모", true, "HOME_TOP", "BOARD_TOP");
        press("HOME_TOP:PC");
        turnTo("page", "BOARD");
        press("SIDEBAR_BOTTOM:PC");
        turnTo("screen", "phone");
        press("BOARD_TOP:PHONE");
        turnTo("screen", "app");
        press("BOARD_TOP:APP");
        press("BOARD_TOP:APP");
        form.locator("input[name=description]").fill("둘째 메모");
        save(form);
        stored(FIRST, "HOME_TOP:PHONE", "HOME_TOP:APP", "SIDEBAR_BOTTOM:PC", "BOARD_TOP:PC", "BOARD_TOP:APP");
        box(form, "COMMENTS_BOTTOM:APP").check();
        box(form, "HOME_TOP:PHONE").uncheck();
        save(form);
        stored(FIRST, "HOME_TOP:APP", "SIDEBAR_BOTTOM:PC", "BOARD_TOP:PC", "BOARD_TOP:APP", "COMMENTS_BOTTOM:APP");
        leave(page);
        assertThat(row(page, FIRST).locator(".group-slot")).containsText(new String[]{"첫 화면 맨 위 앱", "사이드바 하단 PC 웹",
                "게시판 목록 맨 위 PC 웹 · 앱", "글 보기 댓글 아래 앱"});

        open(page, SECOND);
        shows(form, "값 둘째", "", false, "HEADER_LARGE");
        box(form, "HOME_TOP:PHONE").check();
        box(form, "HEADER_LARGE:PC").uncheck();
        form.locator("input[name=name]").fill("저장 안 할 이름");
        leave(page);
        page.locator(".ask-box-yes").click();
        assertThat(page.locator("#group-dialog")).isHidden();

        open(page, FIRST);
        shows(form, "값 첫째", "둘째 메모", true, "HOME_TOP:APP", "SIDEBAR_BOTTOM:PC", "BOARD_TOP:PC", "BOARD_TOP:APP", "COMMENTS_BOTTOM:APP");
        leave(page);
        open(page, SECOND);
        shows(form, "값 둘째", "", false, "HEADER_LARGE");
        leave(page);
        stored(SECOND, "HEADER_LARGE");
    }

    /** Banners paid for come off the site with their place or group only after the administrator was told (BannerSalesDesk). */
    @Test
    void takingPaidBannersOffTheSiteIsAskedAboutFirst() {
        var asked = page.locator(".ask-box");
        paid(answer -> answer
                .replace("data-code=\"" + FIRST + "\"", "data-code=\"" + FIRST + "\" data-sold=\"돈 받은 광고 1개가 이 그룹에 나오고 있습니다(01-13까지).\"")
                .replace("data-name=\"첫 화면 맨 위\"", "data-name=\"첫 화면 맨 위\" data-sold=\"돈 받은 광고 1개가 이 위치에 나오고 있습니다(01-13까지).\""));
        page.navigate("/admin/banner-slots");
        var place = page.locator("tr[data-slot=HOME_TOP]");
        place.locator(".slot-on").click();
        assertThat(asked).containsText("돈 받은 광고 1개가 이 위치에 나오고 있습니다(01-13까지). 끄면 그 광고도 안 나옵니다. 끌까요?");
        page.locator(".ask-box-no").click();
        assertThat(place.locator(".slot-on")).isChecked();
        place.locator(".slot-turns").selectOption("false");
        assertThat(asked).containsText("맨 앞 하나만 고정하면 나머지는 안 나옵니다. 바꿀까요?");
        page.locator(".ask-box-no").click();
        assertThat(place.locator(".slot-turns")).hasValue("true");
        page.reload();
        assertThat(place.locator(".slot-on")).isChecked();

        page.navigate("/admin/banner-groups");
        row(page, FIRST).locator(".row-on").click();
        assertThat(asked).containsText("돈 받은 광고 1개가 이 그룹에 나오고 있습니다(01-13까지). 끄면 그 광고도 안 나옵니다.");
        page.locator(".ask-box-no").click();
        var form = open(page, FIRST);
        form.locator("input[name=name]").fill("값 첫째 새 이름");
        save(form); // Nothing of it goes: not asked.
        box(form, "HOME_TOP:APP").uncheck();
        page.locator("#group-submit").click();
        assertThat(asked).containsText("뺀 자리에는 그 광고도 안 나옵니다. 저장할까요?");
        page.locator(".ask-box-no").click();
        assertThat(page.locator("#group-errors")).hasText("저장하지 않았습니다.");
        box(form, "HOME_TOP:APP").check();
        form.locator("input[name=active]").uncheck();
        page.locator("#group-submit").click();
        assertThat(asked).containsText("그룹을 끄면 그 광고도 안 나옵니다. 저장할까요?");
        page.locator(".ask-box-yes").click();
        expectSaved(form);
        leave(page);
        assertThat(row(page, FIRST).locator(".showing-status")).hasText("꺼짐");
    }

    /** The list's switch: asked before the group goes off the site, not when it comes back. */
    @Test
    void aGroupIsSwitchedOffAndOnInTheList() {
        page.navigate("/admin/banner-groups");
        var row = row(page, FIRST);
        var on = row.locator(".row-on");
        on.click();
        assertThat(page.locator(".ask-box")).containsText("끄면 이 그룹의 배너가 모두 안 나옵니다. 끌까요?");
        screenshot("admin-banner-group-switch");
        page.locator(".ask-box-no").click();
        assertThat(on).isChecked();
        assertThat(row.locator(".showing-status")).hasText("게시 중");

        on.click();
        page.locator(".ask-box-yes").click();
        assertThat(row.locator(".showing-status")).hasText("꺼짐");
        assertThat(on).not().isChecked();

        on.click();
        assertThat(row.locator(".showing-status")).hasText("게시 중");
        assertThat(page.locator(".ask-box")).hasCount(0);
    }

    /** 복사: a group in the same places with the same banners, off until the first one is; then it takes its place. */
    @Test
    void aGroupIsCopiedAndPutInItsPlace() {
        var group = group(FIRST);
        var banner = new Banner(group, "복사할 배너");
        banner.place(List.of(group), "복사할 배너", BannerDevice.ALL, null, null, 0, 50, true);
        banner.showImage(images.storeWithSmaller(noise(300, 60), ImageType.PNG), "", null, false);
        banners.save(banner);
        page.navigate("/admin/banner-groups");
        row(page, FIRST).locator(".copy-group").click();
        var form = page.locator("#group-form");
        assertThat(page.locator("#group-title")).hasText("그룹 등록");
        shows(form, "값 첫째 (복사)", "첫 메모", false, "HOME_TOP", "BOARD_TOP");
        assertThat(form.locator("input[name=name]")).isFocused();
        assertThat(page.locator("#group-copy-note")).containsText("'값 첫째' 그룹의 자리를 복사하고, 배너 1개는 새로 만들지 않고 함께 씁니다.");
        page.keyboard().type(COPY); // Over the name, which is selected.
        screenshot("admin-banner-group-copy");
        // On beside the first it would meet it in both places, until its days begin after the other's.
        form.locator("input[name=active]").check();
        assertThat(form.locator("#slots-shared")).containsText("자리는 '값 첫째' 그룹도 쓰고 있어 겹칩니다.");
        form.locator("input[name=active]").uncheck();
        assertThat(form.locator("#slots-shared")).isHidden();
        form.locator("input[name=endsDay]").fill("2999-01-31");
        save(form);
        leave(page);

        var copy = page.locator("tr.banner-group-row", new Page.LocatorOptions().setHasText(COPY));
        assertThat(copy.locator(".banner-count")).hasText("1");
        assertThat(copy.locator(".showing-status")).hasText("꺼짐");
        assertThat(copy).containsText("~ 2999-01-31까지");
        expectStatus(409);
        copy.locator(".row-on").click();
        expectNotice("같은 자리를 쓰는 그룹이 켜져 있습니다. 그 그룹을 먼저 꺼 주세요: '값 첫째' 그룹의 첫 화면 맨 위(PC 웹·모바일웹·앱), 게시판 목록 맨 위(PC 웹·모바일웹·앱)");
        assertThat(copy.locator(".row-on")).not().isChecked();
        row(page, FIRST).locator(".row-on").click();
        page.locator(".ask-box-yes").click();
        assertThat(row(page, FIRST).locator(".showing-status")).hasText("꺼짐");
        copy.locator(".row-on").click();
        assertThat(copy.locator(".showing-status")).hasText("게시 중");
        screenshot("admin-banner-group-list");

        // One banner, in both groups: changed or deleted once, and taken out of one by its tick.
        page.navigate("/admin/banners");
        var banners = page.locator("tr.banner-row:has-text('복사할 배너')");
        assertThat(banners).hasCount(1);
        assertThat(banners.locator(".banner-in")).hasText(new Pattern[] {Pattern.compile(COPY + "\\s+첫 화면 맨 위.*", Pattern.DOTALL), Pattern.compile("값 첫째\\s+꺼짐")});
        screenshot("admin-banner-in-groups");
        banners.locator(".delete-banner").click();
        assertThat(page.locator("#delete-dialog")).containsText("그룹에서 모두 없어지고 되돌릴 수 없습니다.");
        page.keyboard().press("Escape");
        banners.locator(".edit-banner").click();
        var groups = page.locator("#banner-groups");
        assertThat(groups.locator("input:checked")).hasCount(2);
        screenshot("admin-banner-groups-ticked");
        groups.locator("input[data-name='" + COPY + "']").uncheck();
        assertThat(page.locator("#banner-form [data-says]")).hasText("꺼 둔 배너 그룹이라 저장해도 보이지 않습니다.");
        groups.locator("input[data-name='값 첫째']").uncheck();
        page.locator("#banner-submit").click();
        assertThat(page.locator(".field-tip")).hasText("하나 이상 골라 주세요.");
        groups.locator("input[data-name='값 첫째']").check();
        assertThat(page.locator(".field-tip")).isHidden();
        saveAndClose("#banner-submit", "배너 '복사할 배너'을(를) 수정했습니다.");
        assertThat(banners.locator(".banner-in")).hasCount(1);
        assertThat(banners.locator(".showing-status")).hasText("그룹 꺼짐");
    }

    /** A copy left without some of its group's places: where banners paid for come off with it is told once, as it is switched on. */
    @Test
    void aCopyWithFewerPlacesTellsWherePaidBannersComeOff() {
        var first = group(FIRST);
        var row = "data-id=\"" + first.getId() + "\"";
        paid(answer -> answer.replace("banner-group-row\" " + row, "banner-group-row\" " + row + " data-paid=\"7 8\" data-paid-until=\"2999-01-14T00:00\""));
        page.navigate("/admin/banner-groups");
        var asked = page.locator(".ask-box");
        row(page, FIRST).locator(".row-on").click();
        page.locator(".ask-box-yes").click();
        assertThat(row(page, FIRST).locator(".showing-status")).hasText("꺼짐");

        // On at once from the form, without the phone's and the app's places and one of the PC's.
        row(page, FIRST).locator(".copy-group").click();
        var form = page.locator("#group-form");
        form.locator("input[name=name]").fill(COPY);
        for (var place : List.of("HOME_TOP:PHONE", "HOME_TOP:APP", "BOARD_TOP:PHONE", "BOARD_TOP:APP", "BOARD_TOP:PC")) {
            box(form, place).uncheck();
        }
        form.locator("input[name=active]").check();
        page.locator("#group-submit").click();
        assertThat(asked).containsText("돈 받은 광고 2개가 모바일웹·앱, 게시판 목록 맨 위(PC 웹)에는 안 나오게 됩니다. 저장할까요?");
        page.locator(".ask-box-no").click();
        assertThat(page.locator("#group-errors")).hasText("저장하지 않았습니다.");
        box(form, "BOARD_TOP:PC").check();
        form.locator("input[name=active]").uncheck();
        save(form); // Off it takes nobody's place: not asked.
        leave(page);

        // And in the list.
        var copy = page.locator("tr.banner-group-row", new Page.LocatorOptions().setHasText(COPY));
        copy.locator(".row-on").click();
        assertThat(asked).containsText("돈 받은 광고 2개가 모바일웹·앱에는 안 나오게 됩니다. 켤까요?");
        screenshot("admin-banner-group-paid-places");
        page.locator(".ask-box-no").click();
        assertThat(copy.locator(".row-on")).not().isChecked();
        assertThat(copy.locator(".showing-status")).hasText("꺼짐");

        // The first group goes on where the copy is not: nothing comes off.
        open(page, FIRST);
        box(form, "HOME_TOP:PC").uncheck();
        box(form, "BOARD_TOP:PC").uncheck();
        form.locator("input[name=active]").check();
        save(form);
        leave(page);
        copy.locator(".row-on").click();
        assertThat(copy.locator(".showing-status")).hasText("게시 중");
    }

    /** Between the home page's boxes the copy gets places right after the first one's, on the same screens: off, it takes no room. */
    @Test
    void aCopyStandsBesideItsGroupOnTheHomePage() {
        siteSettings().set(HomeLayout.ROWS, "recent 5\nbanner:" + FIRST + ":pc | popular");
        try {
            var group = group(FIRST);
            group.change(group.getName(), null, spots("HOME_COLUMN:PC"), true);
            groups.save(group);
            page.navigate("/admin/banner-groups");
            row(page, FIRST).locator(".copy-group").click();
            var form = page.locator("#group-form");
            assertThat(form.locator("input[name=name]")).isFocused();
            form.locator("input[name=name]").fill(COPY);
            save(form);
            leave(page);
            var copy = groups.findAll().stream().filter(one -> one.getName().equals(COPY)).findFirst().orElseThrow();
            org.assertj.core.api.Assertions.assertThat(jdbcTemplate.queryForObject("SELECT setting_value FROM site_settings WHERE setting_key = ?",
                    String.class, HomeLayout.ROWS))
                    .isEqualTo("recent 5\nbanner:" + FIRST + ":pc | popular\nbanner:" + copy.getCode() + ":pc |");
        } finally {
            siteSettings().set(HomeLayout.ROWS, "");
        }
    }

    /** 미리보기: the group's places alone with the banners running in them, one after the other, also while it is switched off. */
    @Test
    void aGroupIsLookedAtInItsPlaces() {
        var group = group(FIRST);
        var pictures = List.of(images.storeWithSmaller(noise(300, 60), ImageType.PNG), images.storeWithSmaller(noise(300, 60), ImageType.PNG));
        for (var name : List.of("미리 하나", "미리 둘")) {
            var banner = new Banner(group, name);
            banner.place(List.of(group), name, name.endsWith("둘") ? BannerDevice.PC : BannerDevice.ALL, null, null, 0, 50, true);
            banner.showImage(pictures.get(name.endsWith("둘") ? 1 : 0), "", null, false);
            banners.save(banner);
        }
        page.navigate("/admin/banner-groups");
        var row = row(page, FIRST);
        assertThat(row.locator("a", new Locator.LocatorOptions().setHasText("통계"))).hasAttribute("href", Pattern.compile("/admin/banner-stats\\?group=.+"));
        row.locator(".look-group").click();
        var look = page.locator("#look-dialog");
        assertThat(look.locator("h3")).hasText("'값 첫째' 미리보기");
        var place = page.frameLocator("#look-preview-screen:not([aria-busy]) iframe:last-child").locator(".site-slot:not(.place-unseen)");
        assertThat(place).hasCount(1);
        assertThat(place.locator("img")).hasAttribute("src", images.shownUrl(pictures.getFirst()));
        assertThat(look.locator("#look-name")).hasText("미리 하나 (1/2)");
        assertThat(look.locator("#look-preview-status")).hasText("게시 중인 배너 2개가 번갈아 나옵니다.");
        look.locator("[data-turn='1']").click();
        assertThat(look.locator("#look-name")).hasText("미리 둘 (2/2)");
        assertThat(place.locator("img")).hasAttribute("src", images.shownUrl(pictures.getLast()));
        place.dispatchEvent("click"); // Only looked at.
        assertThat(look.locator("#look-preview-status")).hasText("게시 중인 배너 2개가 번갈아 나옵니다.");
        screenshot("admin-banner-group-look");
        look.locator("[data-screen=app]").click();
        assertThat(look.locator("#look-name")).hasText("미리 하나 (1/1)");
        assertThat(look.locator("[data-turn='1']")).isDisabled();
        assertThat(place.locator("img")).hasCount(1);
        page.keyboard().press("Escape");
        assertThat(look).isHidden();

        row(page, SECOND).locator(".look-group").click();
        assertThat(look.locator("#look-preview-status")).hasText("PC 웹에 지금 나올 배너가 없습니다.");
        assertThat(place).hasText("머리글 큰 배너");
        look.locator("[data-screen=app]").click();
        assertThat(look.locator("#look-preview-status")).hasText("앱에는 이 그룹의 자리가 없습니다.");
        look.locator("[data-close]").click();
        assertThat(look).isHidden();
        open(page, FIRST); // The form's own map is beside it as before.
        assertThat(placeInSight("HOME_TOP")).hasText("✓ 이 그룹의 자리");
        leave(page);
    }

    /** The list was opened before another tab changed the group: the form shows the change, and saving keeps it. */
    @Test
    void anOlderListBringsNoOlderValuesBack() {
        page.navigate("/admin/banner-groups");
        var tab = page.context().newPage();
        tab.navigate("/admin/banner-groups");
        var other = open(tab, FIRST);
        box(other, "BOARD_TOP:APP").uncheck();
        other.locator("input[name=name]").fill("다른 탭 이름");
        save(other);

        var form = open(page, FIRST);
        shows(form, "다른 탭 이름", "첫 메모", true, "HOME_TOP", "BOARD_TOP:PC", "BOARD_TOP:PHONE");
        form.locator("input[name=description]").fill("이 탭 메모");
        save(form);
        stored(FIRST, "HOME_TOP", "BOARD_TOP:PC", "BOARD_TOP:PHONE");

        // The other tab's form is still open, filled with what was there before this one saved.
        other.locator("input[name=description]").fill("다른 탭 메모");
        tab.locator("#group-submit").click();
        assertThat(tab.locator("#group-errors")).containsText("그사이 다른 창에서 값이 바뀌어 저장하지 않았습니다.");
        assertThat(group(FIRST).getDescription()).isEqualTo("이 탭 메모");
        leave(tab);
        tab.locator(".ask-box-yes").click();
        open(tab, FIRST);
        shows(other, "다른 탭 이름", "이 탭 메모", true, "HOME_TOP", "BOARD_TOP:PC", "BOARD_TOP:PHONE");
        tab.close();

        // Left without a change, a list that is older than what the form showed is read again.
        expectNotice("배너 그룹 '다른 탭 이름'을(를) 수정했습니다.");
        leaveForTheList(() -> leave(page));
        change(FIRST, "서버에서 바꾼 이름");
        open(page, FIRST);
        leave(page);
        assertThat(row(page, FIRST)).containsText("서버에서 바꾼 이름");
    }

    /** A place another group has says whose it is, in the list and on the page, and leads there: nothing is taken off it from here. */
    @Test
    void aPlaceAnotherGroupHasIsTakenOffThereFirst() {
        var second = group(SECOND);
        second.turn(true);
        groups.save(second);
        page.navigate("/admin/banner-groups");
        var form = open(page, SECOND);
        var ask = page.locator(".ask-box");
        assertThat(form.locator("#slots-taken")).hasText("이름이 적힌 칸은 다른 그룹이 쓰는 자리입니다.");
        assertThat(owner(form, "HOME_TOP:PC")).hasText("값 첫째");
        assertThat(box(form, "HOME_TOP:PC")).isHidden();
        assertThat(box(form, "SIDEBAR_BOTTOM:PC")).isVisible();
        owner(form, "HOME_TOP:PC").click();
        assertThat(ask).containsText("'값 첫째' 그룹이 쓰는 자리입니다.");
        assertThat(ask).containsText("그 그룹을 끄거나 거기서 이 자리를 빼야 고를 수 있습니다.");
        screenshot("admin-banner-group-taken");
        page.locator(".ask-box-no").click();
        assertThat(placeInSight("HOME_TOP")).hasText("'값 첫째' 그룹의 자리");
        placeInSight("HOME_TOP").click();
        assertThat(page.locator(".ask-box-yes")).hasText("그 그룹 열기");
        page.keyboard().press("Escape");
        assertThat(ask).hasCount(0);
        assertThat(ticked(form)).containsExactly("HEADER_LARGE:PC");

        // Its form comes in this one's stead, on the page with the place; what was not saved here is given up knowingly.
        form.locator("input[name=description]").fill("버릴 메모");
        placeInSight("HOME_TOP").click();
        assertThat(page.locator(".ask-box-yes")).hasText("저장 안 하고 그 그룹 열기");
        page.locator(".ask-box-yes").click();
        assertThat(form.locator("input[name=code]")).hasValue(FIRST);
        assertThat(form.locator("#slots-note")).hasText("'값 첫째' 그룹입니다. 첫 화면 맨 위(PC 웹) 자리를 비우려면 체크를 풀고 저장하세요.");
        assertThat(box(form, "HOME_TOP:PC")).isFocused();
        shows(form, "값 첫째", "첫 메모", true, "HOME_TOP", "BOARD_TOP");
        assertThat(form.locator("[data-unsaved]")).isEmpty();
        assertThat(owner(form, "HEADER_LARGE:PC")).hasText("값 둘째");
        box(form, "HOME_TOP:PC").uncheck();
        save(form);
        leave(page);

        open(page, SECOND);
        shows(form, "값 둘째", "", true, "HEADER_LARGE");
        press("HOME_TOP:PC");
        save(form);
        stored(FIRST, "HOME_TOP:PHONE", "HOME_TOP:APP", "BOARD_TOP");
        stored(SECOND, "HOME_TOP:PC", "HEADER_LARGE");
        leave(page);
    }

    /** Those that were put in one place before are told so over the button, which saves all the same; one taken off is not back. */
    @Test
    void groupsThatShareAPlaceAreToldAndSaved() {
        var both = group(SECOND);
        both.change(both.getName(), null, spots("HEADER_LARGE", "HOME_TOP:PC", "HOME_TOP:PHONE"), true);
        groups.save(both);
        page.navigate("/admin/banner-groups");
        var form = open(page, SECOND);
        var shared = form.locator("#slots-shared");
        assertThat(shared).hasText("첫 화면 맨 위(PC 웹·모바일웹) 자리는 '값 첫째' 그룹도 쓰고 있어 겹칩니다. 그 그룹을 끄거나, 기간이 겹치지 않게 하거나, 둘 가운데 하나에서 빼 주세요.");
        assertThat(placeInSight("HOME_TOP")).hasText("✓ 이 그룹의 자리 ('값 첫째' 그룹과 겹침)");
        screenshot("admin-banner-group-shared");
        form.locator("input[name=description]").fill("겹친 채 저장");
        save(form);
        assertThat(shared).isVisible();
        box(form, "HOME_TOP:PC").uncheck();
        assertThat(shared).containsText("첫 화면 맨 위(모바일웹) 자리는");
        box(form, "HOME_TOP:PHONE").uncheck();
        assertThat(shared).isHidden();
        assertThat(box(form, "HOME_TOP:PC")).isVisible(); // Until it is saved the change can be taken back.
        save(form);
        assertThat(owner(form, "HOME_TOP:PC")).hasText("값 첫째");
        stored(SECOND, "HEADER_LARGE");
        leave(page);
        open(page, FIRST);
        assertThat(shared).isHidden();
        leave(page);
    }

    /** The only place of a group can be taken off it, for another one to have. */
    @Test
    void aGroupIsLeftWithoutAPlace() {
        page.navigate("/admin/banner-groups");
        var form = open(page, SECOND);
        press("HEADER_LARGE:PC");
        assertThat(form.locator("#slots-note")).hasText("고른 위치가 없어 이 그룹의 배너는 나오지 않습니다.");
        form.locator("input[name=active]").check();
        save(form);
        stored(SECOND);
        leave(page);
        assertThat(row(page, SECOND).locator("td").first()).hasText("나올 곳 없음");
        open(page, SECOND);
        shows(form, "값 둘째", "", true);
        leave(page);
        open(page, FIRST);
        press("HEADER_LARGE:PC");
        save(form);
        expectNotice("배너 그룹 '값 첫째'을(를) 수정했습니다.");
        leaveForTheList(() -> leave(page));

        // A banner of a group in no place says where to choose one.
        page.navigate("/admin/banners");
        page.locator("#open-create").click();
        page.locator("#banner-groups input[value='" + group(SECOND).getId() + "']").check();
        assertThat(page.locator("#banner-form [data-says]")).hasText("자리가 없는 배너 그룹이라 저장해도 보이지 않습니다. 배너 그룹 수정 창에서 자리를 고르세요.");
    }

    /** The page on the screen until another device's is there takes no press: it would count for that device. */
    @Test
    void aPlaceIsPressedOnTheDeviceInSight() {
        page.navigate("/admin/banner-groups");
        var form = open(page, FIRST);
        press("HOME_TOP:PC");
        var held = new ArrayList<Route>();
        page.route("**/*", route -> {
            if ("phone".equals(route.request().headerValue("X-Javaboard-Preview"))) {
                held.add(route);
            } else {
                route.resume();
            }
        });
        page.locator("#banner-preview button[data-screen=phone]").click();
        placeInSight("HOME_TOP").click();
        assertThat(ticked(form)).contains("HOME_TOP:PHONE").doesNotContain("HOME_TOP:PC");
        page.waitForCondition(() -> !held.isEmpty());
        held.forEach(Route::resume);
        assertThat(page.locator("#banner-preview-screen[aria-busy]")).hasCount(0);
        press("HOME_TOP:PHONE");
        page.unroute("**/*");
    }

    /** Nothing older is shown when the page cannot be read, or when the group is gone. */
    @Test
    void aGroupThatCannotBeReadIsNotOpened() {
        page.navigate("/admin/banner-groups");
        // Signed out meanwhile: the answer is another page.
        page.route("**/admin/banner-groups", route -> route.fulfill(new Route.FulfillOptions().setContentType("text/html").setBody("<p>로그인</p>")));
        row(page, FIRST).locator(".edit-group").click();
        expectNotice("서버에 연결하지 못했습니다. 로그인 상태를 확인해 주세요.");
        assertThat(page.locator("#group-dialog")).isHidden();
        page.unroute("**/admin/banner-groups");
        var gone = groups.save(new BannerGroup("browser_value_c", "값 셋째", null, spots("SIDEBAR_BOTTOM"), true));
        page.reload();
        groups.delete(gone);
        row(page, "browser_value_c").locator(".edit-group").click();
        expectNotice("그사이 목록에서 없어졌습니다. 목록을 새로 불러왔습니다.");
        assertThat(row(page, "browser_value_c")).hasCount(0);
    }

    /** The banner form too: another tab changed the banner, and made its group's name another. */
    @Test
    void theBannerFormShowsWhatIsStored() {
        page.navigate("/admin/banners");
        page.locator("#open-create").click();
        var form = page.locator("#banner-form");
        form.locator("#banner-groups input[value='" + group(FIRST).getId() + "']").check();
        form.locator("input[name=name]").fill("값 배너");
        form.locator("input[name=type][value=ADSENSE]").check();
        form.locator("input[name=adsenseClient]").fill("ca-pub-1234567890123456");
        form.locator("input[name=adsenseSlot]").fill("1234567890");
        saveAndClose("#banner-submit", "배너 '값 배너'을(를) 등록했습니다.");

        var tab = page.context().newPage();
        tab.navigate("/admin/banners");
        tab.locator("tr.banner-row:has-text('값 배너') .edit-banner").click();
        tab.locator("#banner-form input[name=name]").fill("값 배너 새 이름");
        tab.locator("#banner-form input[name=adsenseSlot]").fill("9876543210");
        tab.locator("#banner-submit").click();
        expectSaved(tab.locator("#banner-dialog"));
        tab.close();
        change(FIRST, "값 첫째 새 이름");

        page.locator("tr.banner-row:has-text('값 배너') .edit-banner").click();
        assertThat(form.locator("input[name=name]")).hasValue("값 배너 새 이름");
        assertThat(form.locator("input[name=adsenseSlot]")).hasValue("9876543210");
        assertThat(form.locator("#banner-groups label:has(:checked)")).containsText("값 첫째 새 이름");
        page.locator("#banner-dialog [data-close]").click();
        // A copy is made of the banner as it is now, too.
        page.locator("tr.banner-row:has-text('값 배너 새 이름') .copy-banner").click();
        assertThat(form.locator("input[name=name]")).hasValue("");
        assertThat(form.locator("input[name=adsenseSlot]")).hasValue("9876543210");
        assertThat(page.locator("#banner-title")).hasText("배너 등록");
    }

    private Locator row(Page tab, String code) {
        return tab.locator("tr.banner-group-row:has(.edit-group[data-code='" + code + "'])");
    }

    private Locator open(Page tab, String code) {
        row(tab, code).locator(".edit-group").click();
        assertThat(tab.locator("#group-form input[name=code]")).hasValue(code);
        return tab.locator("#group-form");
    }

    /** No module sells banners here: the pages come as they would with one that does. */
    private void paid(UnaryOperator<String> telling) {
        page.route("**/admin/banner-*", route -> {
            if (!route.request().method().equals("GET")) {
                route.resume();
                return;
            }
            var answer = route.fetch();
            route.fulfill(new Route.FulfillOptions().setResponse(answer).setBody(telling.apply(answer.text())));
        });
    }

    private void leave(Page tab) {
        tab.locator("#group-dialog [data-close]").click();
    }

    private void save(Locator form) {
        form.locator("#group-submit").click();
        expectSaved(form);
    }

    /** The form's box of a place on one device, e.g. {@code HOME_TOP:PC}. */
    private static Locator box(Locator form, String place) {
        return form.locator("input[name=slots][value='" + place + "']");
    }

    /** What is in that box's stead when another group has the place: its name. */
    private static Locator owner(Locator form, String place) {
        return form.locator("td:has(input[value='" + place + "']) .slot-owner");
    }

    private static List<String> ticked(Locator form) {
        return form.locator("input[name=slots]:checked").all().stream().map(Locator::inputValue).toList();
    }

    /** Shows another page or device beside the form. */
    private void turnTo(String what, String name) {
        page.locator("#banner-preview button[data-" + what + "=" + name + "]").click();
        assertThat(page.locator("#banner-preview-screen[aria-busy]")).hasCount(0);
    }

    /** Presses the place on the page beside the form, which shows its device: only that box changes. */
    private void press(String place) {
        var form = page.locator("#group-form");
        var wanted = new TreeSet<>(ticked(form));
        boolean on = !wanted.remove(place);
        if (on) {
            wanted.add(place);
        }
        placeInSight(place.substring(0, place.indexOf(':'))).click();
        assertThat(box(form, place)).isChecked(new LocatorAssertions.IsCheckedOptions().setChecked(on));
        assertThat(ticked(form)).containsExactlyInAnyOrderElementsOf(wanted);
    }

    private Locator placeInSight(String slot) {
        return page.frameLocator("#banner-preview-screen iframe:last-child").locator(".site-slot[data-slot=" + slot + "]");
    }

    private void shows(Locator form, String name, String description, boolean active, String... places) {
        assertThat(form.locator("input[name=name]")).hasValue(name);
        assertThat(form.locator("input[name=description]")).hasValue(description);
        assertThat(form.locator("input[name=active]").isChecked()).isEqualTo(active);
        assertThat(ticked(form)).containsExactlyInAnyOrderElementsOf(spots(places).stream().map(BannerSpot::toString).toList());
    }

    private BannerGroup group(String code) {
        return groups.findAllByOrderByIdAsc().stream().filter(one -> one.getCode().equals(code)).findFirst().orElseThrow();
    }

    /** {@code HOME_TOP:PC}, or {@code HOME_TOP} on every device that has it. */
    private static List<BannerSpot> spots(String... places) {
        return BannerSpot.each(Stream.of(places).map(BannerSpot::valueOf).toList());
    }

    private void stored(String code, String... places) {
        assertThat(group(code).getSpots()).isEqualTo(spots(places));
    }

    private void change(String code, String name) {
        var group = group(code);
        group.change(name, group.getDescription(), group.getSpots(), group.isActive());
        groups.save(group);
    }
}
