package com.javaboard.controller.banner;

import com.javaboard.controller.visitor.MarkedVisits;
import com.javaboard.service.banner.BannerImageStore;
import com.javaboard.service.banner.SiteBanners;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import com.javaboard.controller.support.PublicImageResponses;
import com.javaboard.domain.banner.BannerPlace;
import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * What site visitors reach of banners, open to everyone: a click goes through {@code /go/12-HOME_TOP} (banner and place; counted,
 * then sent to the banner's own stored link, never to an address from the request), the browser reports the banners
 * it showed to {@code /go/seen?i=12-HOME_TOP,3-BOARD_TOP} (counted as impressions; no CSRF token), each counted
 * once a day per browser in each place ({@link MarkedVisits}) and images are served from the
 * upload folder ({@code /site-images/}). The older {@code /banners/{id}/click} and {@code /banner-images/} still
 * answer. An image's name never changes, so browsers and proxies may keep it for a year.
 */
@Hidden
@RestController
public class BannerController {

    private final SiteBanners banners;
    private final BannerImageStore images;
    private final MarkedVisits visits;

    public BannerController(SiteBanners banners, BannerImageStore images, MarkedVisits visits) {
        this.visits = visits;
        this.banners = banners;
        this.images = images;
    }

    @GetMapping({SiteBanners.CLICK_PREFIX + "{id}", "/banners/{id}/click"})
    public ResponseEntity<Void> click(@PathVariable("id") BannerPlace place, HttpServletRequest request, HttpServletResponse response) {
        return visits.click(request, response, SiteBanners.CLICK_PREFIX + place, mark -> banners.click(place, mark));
    }

    @PostMapping(SiteBanners.SEEN_PATH)
    public ResponseEntity<Void> seen(@RequestParam(name = "i", defaultValue = "") List<BannerPlace> places,
                                     HttpServletRequest request, HttpServletResponse response) {
        return visits.report(request, response, mark -> banners.seen(places, mark));
    }

    @GetMapping({BannerImageStore.URL_PREFIX + "{name}", BannerImageStore.OLD_URL_PREFIX + "{name}"})
    public ResponseEntity<Resource> image(@PathVariable String name) {
        return PublicImageResponses.of(images, name);
    }
}
