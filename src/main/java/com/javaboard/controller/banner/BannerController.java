package com.javaboard.controller.banner;

import com.javaboard.service.banner.BannerImageStore;
import com.javaboard.service.banner.SiteBanners;
import com.javaboard.controller.support.PublicImageResponses;
import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;

/**
 * What site visitors reach of banners, open to everyone: a click goes through {@code /go/{id}} (counted,
 * then sent to the banner's own stored link, never to an address from the request), the browser reports the banners
 * it showed to {@code /go/seen?i=1,2} (counted as impressions; sendBeacon, no CSRF token) and images are served from the
 * upload folder ({@code /site-images/}). The older {@code /banners/{id}/click} and {@code /banner-images/} still
 * answer. An image's name never changes, so browsers and proxies may keep it for a year.
 */
@Hidden
@RestController
public class BannerController {

    private final SiteBanners banners;
    private final BannerImageStore images;

    public BannerController(SiteBanners banners, BannerImageStore images) {
        this.banners = banners;
        this.images = images;
    }

    /** {@code again}: this browser clicked the banner today already, which is not counted. */
    @GetMapping({SiteBanners.CLICK_PREFIX + "{id}", "/banners/{id}/click"})
    public ResponseEntity<Void> click(@PathVariable Long id, @RequestParam(defaultValue = "false") boolean again) {
        return banners.click(id, !again)
                .map(link -> ResponseEntity.status(HttpStatus.FOUND).location(URI.create(link))
                        .cacheControl(CacheControl.noStore()).<Void>build())
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping(SiteBanners.SEEN_PATH)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void seen(@RequestParam(name = "i", defaultValue = "") List<Long> ids) {
        banners.seen(ids);
    }

    @GetMapping({BannerImageStore.URL_PREFIX + "{name}", BannerImageStore.OLD_URL_PREFIX + "{name}"})
    public ResponseEntity<Resource> image(@PathVariable String name) {
        return PublicImageResponses.of(images, name);
    }
}
