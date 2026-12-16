package com.javaboard.service.banner;

import com.javaboard.service.visitor.VisitorAgent;
import com.javaboard.domain.banner.Banner;
import com.javaboard.domain.banner.BannerSlot;
import com.javaboard.domain.banner.BannerType;
import com.javaboard.dto.banner.ShownBanner;
import com.javaboard.repository.banner.BannerRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * The banners site pages show ({@code @siteBanners} in {@code fragments/banner}). The active banners of active
 * groups are read once and kept for {@code javaboard.banner.cache-ttl} (dropped at once when an administrator changes
 * banners, {@link BannersChangedEvent}); each page then picks the ones inside their period for the visitor's device,
 * and counts an impression for each banner it draws (robots are not counted, {@link VisitorAgent}).
 */
@Service("siteBanners")
public class SiteBanners {

    /**
     * Where a click on a banner goes first ({@code /go/<id>}); a neutral word, because ad blockers hide links whose
     * address says "banner" or "ad". The older {@code /banners/<id>/click} still answers.
     */
    public static final String CLICK_PREFIX = "/go/";

    private record Snapshot(List<Banner> banners, Instant until) {
    }

    private final BannerRepository banners;
    private final BannerCounter counter;
    private final Duration ttl;
    private volatile Snapshot snapshot;

    public SiteBanners(BannerRepository banners, BannerCounter counter,
                       @Value("${javaboard.banner.cache-ttl:30s}") Duration ttl) {
        this.banners = banners;
        this.counter = counter;
        this.ttl = ttl;
    }

    /** The banners to draw in {@code slot} (a {@link BannerSlot} name) on this request, counted as shown. */
    @Transactional(readOnly = true)
    public List<ShownBanner> show(String slot) {
        var place = BannerSlot.valueOf(slot);
        var userAgent = currentRequest().map(request -> request.getHeader(HttpHeaders.USER_AGENT)).orElse(null);
        boolean mobile = VisitorAgent.isMobile(userAgent);
        var now = Instant.now();
        var shown = live().stream()
                .filter(banner -> banner.getGroup().getSlot() == place && banner.isShowingAt(now)
                        && banner.getDevice().shows(mobile))
                .toList();
        if (!VisitorAgent.isRobot(userAgent)) {
            shown.forEach(banner -> counter.impression(banner.getId()));
        }
        return shown.stream().map(SiteBanners::toShown).toList();
    }

    /** Whether any page may show an AdSense unit now, so pages let Google's ad scripts run. */
    @Transactional(readOnly = true)
    public boolean adSenseShowing() {
        var now = Instant.now();
        return live().stream().anyMatch(banner -> banner.getType() == BannerType.ADSENSE && banner.isShowingAt(now));
    }

    /**
     * Where a click on banner {@code id} goes: its link while it is shown (counted once a day per visitor), or still
     * its link when a page shown earlier is clicked after it ended; empty when it has no link.
     */
    @Transactional(readOnly = true)
    public Optional<String> click(Long id) {
        var request = currentRequest();
        var now = Instant.now();
        var live = live().stream().filter(banner -> banner.getId().equals(id)).findFirst();
        if (live.isPresent() && live.get().isShowingAt(now) && live.get().getLinkUrl() != null
                && !VisitorAgent.isRobot(request.map(r -> r.getHeader(HttpHeaders.USER_AGENT)).orElse(null))) {
            counter.click(id, request.map(HttpServletRequest::getRemoteAddr).orElse("-"));
        }
        return live.or(() -> banners.findById(id)).map(Banner::getLinkUrl);
    }

    @TransactionalEventListener
    public void onChanged(BannersChangedEvent event) {
        snapshot = null;
    }

    private List<Banner> live() {
        var now = Instant.now();
        var current = snapshot;
        if (current != null && now.isBefore(current.until())) {
            return current.banners();
        }
        var loaded = banners.findLive();
        if (!ttl.isZero()) {
            snapshot = new Snapshot(loaded, now.plus(ttl));
        }
        return loaded;
    }

    private static ShownBanner toShown(Banner banner) {
        boolean image = banner.getType() == BannerType.IMAGE;
        return new ShownBanner(banner.getId(), image, BannerImageStore.url(banner.getImageFile()),
                banner.getImageAlt() == null ? "" : banner.getImageAlt(),
                image && banner.getLinkUrl() != null ? CLICK_PREFIX + banner.getId() : null,
                banner.isOpenInNewWindow(), banner.getAdsenseClient(), banner.getAdsenseSlot());
    }

    private static Optional<HttpServletRequest> currentRequest() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes
                ? Optional.of(attributes.getRequest()) : Optional.empty();
    }
}
