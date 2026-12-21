package com.javaboard.controller.app;

import com.javaboard.domain.banner.BannerSlot;
import com.javaboard.dto.app.AppBannerList;
import com.javaboard.dto.app.AppPopupList;
import com.javaboard.service.banner.SiteBanners;
import com.javaboard.service.popup.SitePopups;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The site's banners and popup notices in the app, open to everyone: the same ones as the web's pages
 * ({@link SiteBanners}, {@link SitePopups}). The app reports what it showed to the web's own addresses
 * ({@code /go/seen}, {@code /popups/{id}/seen}), so both are counted in one place.
 */
@RestController
@Tag(name = "App - Banners and popups", description = "회원 앱: 배너, 팝업 공지")
public class AppSiteNoticeController {

    public static final String BANNERS_PATH = "/api/v1/banners";
    public static final String POPUPS_PATH = "/api/v1/popups";

    private final SiteBanners banners;
    private final SitePopups popups;

    public AppSiteNoticeController(SiteBanners banners, SitePopups popups) {
        this.banners = banners;
        this.popups = popups;
    }

    @GetMapping(value = BANNERS_PATH, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "배너", description = "한 위치(slot: HOME_TOP, BOARD_TOP, COMMENTS_BOTTOM 등)에 게시 중인 이미지 배너. "
            + "모바일에 보이는 것만, 애드센스는 없음. 누구나")
    public AppBannerList banners(@RequestParam BannerSlot slot) {
        return AppBannerList.of(banners.showInApp(slot), SiteBanners.SEEN_PATH);
    }

    @GetMapping(value = POPUPS_PATH, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "팝업 공지", description = "지금 이 사람(회원·비회원)에게 열 팝업. home=true면 첫 화면 팝업도. 누구나")
    public AppPopupList popups(@RequestParam(defaultValue = "false") boolean home) {
        return AppPopupList.of(popups.show(home));
    }
}
