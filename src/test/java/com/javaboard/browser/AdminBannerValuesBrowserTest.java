package com.javaboard.browser;

import com.javaboard.domain.banner.BannerGroup;
import com.javaboard.domain.banner.BannerSlot;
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

import java.util.List;

import static com.javaboard.domain.banner.BannerSlot.BOARD_TOP;
import static com.javaboard.domain.banner.BannerSlot.COMMENTS_BOTTOM;
import static com.javaboard.domain.banner.BannerSlot.HEADER_LARGE;
import static com.javaboard.domain.banner.BannerSlot.HOME_TOP;
import static com.javaboard.domain.banner.BannerSlot.SIDEBAR_BOTTOM;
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
        groups.save(new BannerGroup(FIRST, "값 첫째", "첫 메모", List.of(HOME_TOP, BOARD_TOP), 3, true));
        groups.save(new BannerGroup(SECOND, "값 둘째", null, List.of(HEADER_LARGE), 4, false));
    }

    @AfterEach
    void withoutThem() {
        for (var code : List.of(FIRST, SECOND)) {
            var group = groups.findAll().stream().filter(one -> one.getCode().equals(code)).findFirst().orElseThrow();
            banners.deleteAll(banners.findAll().stream().filter(one -> one.getGroup().getId().equals(group.getId())).toList());
            groups.delete(group);
        }
    }

    /** One group after the other, chosen over several pages, saved twice without closing, and left without saving. */
    @Test
    void eachGroupOpensWithWhatIsStored() {
        page.navigate("/admin/banner-groups");
        var form = open(page, FIRST);
        shows(form, "값 첫째", "첫 메모", "3", true, HOME_TOP, BOARD_TOP);
        press(HOME_TOP);
        page.locator("#banner-preview button[data-page=BOARD]").click();
        press(SIDEBAR_BOTTOM);
        page.locator("#banner-preview [data-screen=phone]").click();
        press(BOARD_TOP);
        form.locator("input[name=description]").fill("둘째 메모");
        save(form);
        stored(FIRST, SIDEBAR_BOTTOM);
        slot(form, COMMENTS_BOTTOM).check();
        form.locator("input[name=sortOrder]").fill("9");
        save(form);
        stored(FIRST, SIDEBAR_BOTTOM, COMMENTS_BOTTOM);
        leave(page);

        open(page, SECOND);
        shows(form, "값 둘째", "", "4", false, HEADER_LARGE);
        slot(form, HOME_TOP).check();
        slot(form, HEADER_LARGE).uncheck();
        form.locator("input[name=name]").fill("저장 안 할 이름");
        leave(page);
        page.locator(".ask-box-yes").click();
        assertThat(page.locator("#group-dialog")).isHidden();

        open(page, FIRST);
        shows(form, "값 첫째", "둘째 메모", "9", true, SIDEBAR_BOTTOM, COMMENTS_BOTTOM);
        leave(page);
        open(page, SECOND);
        shows(form, "값 둘째", "", "4", false, HEADER_LARGE);
        leave(page);
        stored(SECOND, HEADER_LARGE);
    }

    /** The list was opened before another tab changed the group: the form shows the change, and saving keeps it. */
    @Test
    void anOlderListBringsNoOlderValuesBack() {
        page.navigate("/admin/banner-groups");
        var tab = page.context().newPage();
        tab.navigate("/admin/banner-groups");
        var other = open(tab, FIRST);
        slot(other, BOARD_TOP).uncheck();
        other.locator("input[name=name]").fill("다른 탭 이름");
        save(other);

        var form = open(page, FIRST);
        shows(form, "다른 탭 이름", "첫 메모", "3", true, HOME_TOP);
        form.locator("input[name=description]").fill("이 탭 메모");
        save(form);
        stored(FIRST, HOME_TOP);

        // The other tab's form is still open, filled with what was there before this one saved.
        other.locator("input[name=sortOrder]").fill("1");
        tab.locator("#group-submit").click();
        assertThat(tab.locator("#group-errors")).containsText("그사이 다른 창에서 이 그룹이 바뀌었습니다.");
        assertThat(group(FIRST).getSortOrder()).isEqualTo(3);
        leave(tab);
        tab.locator(".ask-box-yes").click();
        open(tab, FIRST);
        shows(other, "다른 탭 이름", "이 탭 메모", "3", true, HOME_TOP);
        tab.close();

        // Left without a change, a list that is older than what the form showed is read again.
        leave(page);
        expectNotice("배너 그룹 '다른 탭 이름'을(를) 수정했습니다.");
        change(FIRST, "서버에서 바꾼 이름");
        open(page, FIRST);
        leave(page);
        assertThat(row(page, FIRST)).containsText("서버에서 바꾼 이름");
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
        var gone = groups.save(new BannerGroup("browser_value_c", "값 셋째", null, List.of(HOME_TOP), 5, true));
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

    private Locator slot(Locator form, BannerSlot slot) {
        return form.locator("input[name=slots][value=" + slot + "]");
    }

    /** Presses the place on the page beside the form. */
    private void press(BannerSlot slot) {
        var box = slot(page.locator("#group-form"), slot);
        boolean on = box.isChecked();
        page.frameLocator("#banner-preview-screen iframe:last-child").locator(".site-slot[data-slot=" + slot + "]").click();
        assertThat(box).isChecked(new LocatorAssertions.IsCheckedOptions().setChecked(!on));
    }

    private void shows(Locator form, String name, String description, String sortOrder, boolean active, BannerSlot... slots) {
        assertThat(form.locator("input[name=name]")).hasValue(name);
        assertThat(form.locator("input[name=description]")).hasValue(description);
        assertThat(form.locator("input[name=sortOrder]")).hasValue(sortOrder);
        assertThat(form.locator("input[name=active]").isChecked()).isEqualTo(active);
        assertThat(form.locator("input[name=slots]:checked").all()).extracting(Locator::inputValue)
                .containsExactlyInAnyOrder(List.of(slots).stream().map(Enum::name).toArray(String[]::new));
    }

    private BannerGroup group(String code) {
        return groups.findAllByOrderBySortOrderAscIdAsc().stream().filter(one -> one.getCode().equals(code)).findFirst().orElseThrow();
    }

    private void stored(String code, BannerSlot... slots) {
        assertThat(group(code).getSlots()).containsExactlyInAnyOrder(slots);
    }

    private void change(String code, String name) {
        var group = group(code);
        group.change(name, group.getDescription(), group.getSlots(), group.getSortOrder(), group.isActive());
        groups.save(group);
    }
}
