package com.javaboard.db.migration;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** V142 gives the popup menus their own sidebar group above the banners', keeping what administrators arranged. */
class V142PopupMenuGroupTest extends AdminMenuMigrationTestSupport {

    @Test
    void thePopupsGetTheirOwnGroupRightAboveTheBanners() {
        var migrate = site(142, "v142-split", "통계", "배너 팝업", "관리자");
        menus("배너 팝업", "banner-groups", "banners", "popup-stats", "popups");
        migrate.run();
        assertThat(groups()).containsExactly("통계", "팝업", "배너", "관리자");
        assertThat(menusIn("팝업")).containsExactly("popup-stats", "popups");
        assertThat(menusIn("배너")).containsExactly("banner-groups", "banners");
    }

    @Test
    void aRenamedGroupKeepsItsNameAndAnExistingPopupGroupItsPlace() {
        var migrate = site(142, "v142-renamed", "광고", "관리자");
        menus("광고", "banners", "popups", "popup-stats");
        migrate.run();
        assertThat(groups()).containsExactly("팝업", "광고", "관리자");
        assertThat(menusIn("팝업")).containsExactly("popups", "popup-stats");

        migrate = site(142, "v142-taken", "배너", "배너 팝업", "팝업");
        menus("배너 팝업", "banners", "popups");
        migrate.run();
        assertThat(groups()).containsExactly("배너", "배너 팝업", "팝업");
        assertThat(menusIn("팝업")).containsExactly("popups");
    }

    @Test
    void popupsAlreadyMovedAndANewDatabaseAreLeftAlone() {
        var migrate = site(142, "v142-moved", "사이트", "배너");
        menus("사이트", "popups");
        menus("배너", "banners", "popup-stats");
        migrate.run();
        assertThat(groups()).containsExactly("사이트", "배너");
        assertThat(menusIn("사이트")).containsExactly("popups");

        site(142, "v142-new").run();
        assertThat(groups()).isEmpty();
    }
}
