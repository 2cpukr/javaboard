package com.javaboard.service.banner;

import com.javaboard.config.PageContentSecurityPolicy;
import com.javaboard.service.visitor.VisitorAgent;
import com.javaboard.domain.banner.Banner;
import com.javaboard.domain.banner.BannerGroup;
import com.javaboard.domain.banner.BannerHover;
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
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * The banners site pages show ({@code @siteBanners} in {@code fragments/banner}). The active banners of active
 * groups are read once and kept for {@code javaboard.banner.cache-ttl} (dropped at once when an administrator changes
 * banners, {@link BannersChangedEvent}); each page then picks the ones inside their period for the visitor's device.
 * An impression is counted only when the browser reports the banner took up room on the screen ({@link #seen}, design
 * review 03 R08): a banner the page hides for the screen's width is not counted, a page answered "not modified" (304)
 * still is, and robots are not ({@link VisitorAgent}).
 */
@Service("siteBanners")
public class SiteBanners {

    /**
     * Where a click on a banner goes first ({@code /go/<id>}); a neutral word, because ad blockers hide links whose
     * address says "banner" or "ad". The older {@code /banners/<id>/click} still answers.
     */
    public static final String CLICK_PREFIX = "/go/";

    /** Where the browser reports the banners it showed ({@link #seen}), beside the clicks for the same reason. */
    public static final String SEEN_PATH = CLICK_PREFIX + "seen";

    private record Snapshot(List<Banner> banners, Instant until) {
    }

    private final BannerRepository banners;
    private final BannerCounter counter;
    private final BannerHoverSettings hovers;
    private final Duration ttl;
    private volatile Snapshot snapshot;

    public SiteBanners(BannerRepository banners, BannerCounter counter, BannerHoverSettings hovers,
                       @Value("${javaboard.banner.cache-ttl:30s}") Duration ttl) {
        this.banners = banners;
        this.counter = counter;
        this.hovers = hovers;
        this.ttl = ttl;
    }

    /** The most banners one report counts (a page shows a few; more is not a page's report). */
    static final int MAX_REPORTED = 20;

    /**
     * The banners to draw in {@code slot} (a {@link BannerSlot} name) on this request (counted when seen). AdSense
     * units only on a page that lets Google's ad script run (a public page, {@code BannerPageAdvice}).
     */
    @Transactional(readOnly = true)
    public List<ShownBanner> show(String slot) {
        var place = BannerSlot.valueOf(slot);
        return shown(group -> group.getSlot() == place);
    }

    /**
     * The banners of the group {@code code} placed in a home column ({@link BannerSlot#HOME_COLUMN}); none for an
     * unknown code or a group of another slot, which shows in its own place.
     */
    @Transactional(readOnly = true)
    public List<ShownBanner> showInColumn(String code) {
        return shown(group -> group.getSlot() == BannerSlot.HOME_COLUMN && group.getCode().equals(code));
    }

    /** The banners of these groups to draw on this request: in their period, for the visitor's device. */
    private List<ShownBanner> shown(Predicate<BannerGroup> groups) {
        var request = currentRequest();
        var userAgent = request.map(r -> r.getHeader(HttpHeaders.USER_AGENT)).orElse(null);
        boolean mobile = VisitorAgent.isMobile(userAgent);
        boolean ads = request.map(PageContentSecurityPolicy::adsAllowed).orElse(false);
        var now = Instant.now();
        return live().stream()
                .filter(banner -> groups.test(banner.getGroup()) && banner.isShowingAt(now)
                        && banner.getDevice().shows(mobile) && (ads || banner.getType() != BannerType.ADSENSE))
                .map(SiteBanners::toShown).toList();
    }

    /** The mouse effect of {@code slot}'s banners as the stylesheet names it; {@code null} for none. */
    @Transactional(readOnly = true)
    public String hover(String slot) {
        var hover = hovers.of(BannerSlot.valueOf(slot));
        return hover == BannerHover.NONE ? null : hover.id();
    }

    /**
     * The image banners of {@code place} for the member app (counted when the app reports them as seen): a phone's
     * banners, and no AdSense units (the app runs no ad script).
     */
    @Transactional(readOnly = true)
    public List<ShownBanner> showInApp(BannerSlot place) {
        var now = Instant.now();
        return live().stream()
                .filter(banner -> banner.getGroup().getSlot() == place && banner.isShowingAt(now)
                        && banner.getDevice().shows(true) && banner.getType() == BannerType.IMAGE)
                .map(SiteBanners::toShown).toList();
    }

    /**
     * The browser showed these banners (site-ui/slots.js: each took up room on the screen, once per page): an
     * impression for each one inside its period, unless a robot says so. Only adds to counts; nothing of the visitor
     * is kept.
     */
    @Transactional(readOnly = true)
    public void seen(Collection<Long> ids) {
        if (VisitorAgent.isRobot(currentRequest().map(r -> r.getHeader(HttpHeaders.USER_AGENT)).orElse(null))) {
            return;
        }
        var reported = ids.stream().filter(Objects::nonNull).distinct().limit(MAX_REPORTED).collect(Collectors.toSet());
        var now = Instant.now();
        live().stream().filter(banner -> reported.contains(banner.getId()) && banner.isShowingAt(now))
                .forEach(banner -> counter.impression(banner.getId()));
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
