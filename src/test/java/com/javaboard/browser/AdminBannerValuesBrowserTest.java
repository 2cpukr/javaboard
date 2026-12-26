package com.javaboard.browser;

import com.javaboard.domain.banner.BannerGroup;
import com.javaboard.domain.banner.BannerSpot;
import com.javaboard.repository.banner.BannerGroupRepository;
import com.javaboard.repository.banner.BannerRepository;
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
import java.util.stream.Stream;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

/** The banner group and banner forms show what is stored, however old the list behind them is, and save no more than that. */
@BrowserTest
class AdminBannerValuesBrowserTest extends AdminBrowserTestSupport {

    private static final String FIRST = "browser_value_a";
    private static final String SECOND = "browser_value_b";

    @Autowired
    private BannerGroupRepository groups;

    @Autowired
    private BannerRepository banners;

    @BeforeAll
    void seedABoardForVisitors() {
        boardForVisitors("browser_values", "배너 값 게시판");
    }

    @BeforeEach
    void twoGroups() {
        groups.save(new BannerGroup(FIRST, "값 첫째", "첫 메모", spots("HOME_TOP", "BOARD_TOP"), 3, true));
        groups.save(new BannerGroup(SECOND, "값 둘째", null, spots("HEADER_LARGE"), 4, false));
    }

    @AfterEach
    void withoutThem() {
        for (var code : List.of(FIRST, SECOND)) {
            var group = groups.findAll().stream().filter(one -> one.getCode().equals(code)).findFirst().orElseThrow();
            banners.deleteAll(banners.findAll().stream().filter(one -> one.getGroup().getId().equals(group.getId())).toList());
            groups.delete(group);
        }
    }

    /**
     * One group after the other, chosen over several pages and devices, saved twice without closing, and left without
     * saving. What is chosen on one device is that device's alone.
     */
    @Test
    void eachGroupOpensWithWhatIsStored() {
        page.navigate("/admin/banner-groups");
        var form = open(page, FIRST);
        shows(form, "값 첫째", "첫 메모", "3", true, "HOME_TOP", "BOARD_TOP");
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
        form.locator("input[name=sortOrder]").fill("9");
        save(form);
        stored(FIRST, "HOME_TOP:APP", "SIDEBAR_BOTTOM:PC", "BOARD_TOP:PC", "BOARD_TOP:APP", "COMMENTS_BOTTOM:APP");
        leave(page);
        assertThat(row(page, FIRST).locator(".group-slot")).containsText(new String[]{"첫 화면 맨 위 앱", "사이드바 하단 PC 웹",
                "게시판 목록 맨 위 PC 웹 · 앱", "글 보기 댓글 아래 앱"});

        open(page, SECOND);
        shows(form, "값 둘째", "", "4", false, "HEADER_LARGE");
        box(form, "HOME_TOP:PHONE").check();
        box(form, "HEADER_LARGE:PC").uncheck();
        form.locator("input[name=name]").fill("저장 안 할 이름");
        leave(page);
        page.locator(".ask-box-yes").click();
        assertThat(page.locator("#group-dialog")).isHidden();

        open(page, FIRST);
        shows(form, "값 첫째", "둘째 메모", "9", true, "HOME_TOP:APP", "SIDEBAR_BOTTOM:PC", "BOARD_TOP:PC", "BOARD_TOP:APP", "COMMENTS_BOTTOM:APP");
        leave(page);
        open(page, SECOND);
        shows(form, "값 둘째", "", "4", false, "HEADER_LARGE");
        leave(page);
        stored(SECOND, "HEADER_LARGE");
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
        shows(form, "다른 탭 이름", "첫 메모", "3", true, "HOME_TOP", "BOARD_TOP:PC", "BOARD_TOP:PHONE");
        form.locator("input[name=description]").fill("이 탭 메모");
        save(form);
        stored(FIRST, "HOME_TOP", "BOARD_TOP:PC", "BOARD_TOP:PHONE");

        // The other tab's form is still open, filled with what was there before this one saved.
        other.locator("input[name=sortOrder]").fill("1");
        tab.locator("#group-submit").click();
        assertThat(tab.locator("#group-errors")).containsText("그사이 다른 창에서 이 그룹이 바뀌었습니다.");
        assertThat(group(FIRST).getSortOrder()).isEqualTo(3);
        leave(tab);
        tab.locator(".ask-box-yes").click();
        open(tab, FIRST);
        shows(other, "다른 탭 이름", "이 탭 메모", "3", true, "HOME_TOP", "BOARD_TOP:PC", "BOARD_TOP:PHONE");
        tab.close();

        // Left without a change, a list that is older than what the form showed is read again.
        leave(page);
        expectNotice("배너 그룹 '다른 탭 이름'을(를) 수정했습니다.");
        change(FIRST, "서버에서 바꾼 이름");
        open(page, FIRST);
        leave(page);
        assertThat(row(page, FIRST)).containsText("서버에서 바꾼 이름");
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
        var gone = groups.save(new BannerGroup("browser_value_c", "값 셋째", null, spots("HOME_TOP"), 5, true));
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
        form.locator("select[name=groupId]").selectOption(String.valueOf(group(FIRST).getId()));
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
        assertThat(tab.locator("#banner-dialog [data-close]")).hasText("닫기");
        tab.close();
        change(FIRST, "값 첫째 새 이름");

        page.locator("tr.banner-row:has-text('값 배너') .edit-banner").click();
        assertThat(form.locator("input[name=name]")).hasValue("값 배너 새 이름");
        assertThat(form.locator("input[name=adsenseSlot]")).hasValue("9876543210");
        assertThat(form.locator("select[name=groupId] option:checked")).containsText("값 첫째 새 이름");
        page.locator("#banner-dialog [data-close]").click();
        // A copy is made of the banner as it is now, too.
        page.locator("tr.banner-row:has-text('값 배너 새 이름') .copy-banner").click();
        assertThat(form.locator("input[name=name]")).hasValue("");
        assertThat(form.locator("input[name=adsenseSlot]")).hasValue("9876543210");
        assertThat(page.locator("#banner-title")).hasText("배너 등록");
    }

    private Locator row(Page tab, String code) {
        return tab.locator("tr.banner-group-row:has-text('" + code + "')");
    }

    private Locator open(Page tab, String code) {
        row(tab, code).locator(".edit-group").click();
        assertThat(tab.locator("#group-form input[name=code]")).hasValue(code);
        return tab.locator("#group-form");
    }

    private void leave(Page tab) {
        tab.locator("#group-dialog [data-close]").click();
    }

    private void save(Locator form) {
        form.locator("#group-submit").click();
        assertThat(form.locator("[data-unsaved]")).hasText("저장했습니다.");
    }

    /** The form's box of a place on one device, e.g. {@code HOME_TOP:PC}. */
    private static Locator box(Locator form, String place) {
        return form.locator("input[name=slots][value='" + place + "']");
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

    private void shows(Locator form, String name, String description, String sortOrder, boolean active, String... places) {
        assertThat(form.locator("input[name=name]")).hasValue(name);
        assertThat(form.locator("input[name=description]")).hasValue(description);
        assertThat(form.locator("input[name=sortOrder]")).hasValue(sortOrder);
        assertThat(form.locator("input[name=active]").isChecked()).isEqualTo(active);
        assertThat(ticked(form)).containsExactlyInAnyOrderElementsOf(spots(places).stream().map(BannerSpot::toString).toList());
    }

    private BannerGroup group(String code) {
        return groups.findAllByOrderBySortOrderAscIdAsc().stream().filter(one -> one.getCode().equals(code)).findFirst().orElseThrow();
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
        group.change(name, group.getDescription(), group.getSpots(), group.getSortOrder(), group.isActive());
        groups.save(group);
    }
}
