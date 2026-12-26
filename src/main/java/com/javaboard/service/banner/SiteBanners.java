package com.javaboard.service.banner;

import com.javaboard.config.PageContentSecurityPolicy;
import com.javaboard.service.visitor.PreviewRequest;
import com.javaboard.service.visitor.VisitorAgent;
import com.javaboard.domain.banner.Banner;
import com.javaboard.domain.banner.BannerGroup;
import com.javaboard.domain.banner.BannerHover;
import com.javaboard.domain.banner.BannerSlot;
import com.javaboard.domain.banner.BannerType;
import com.javaboard.dto.banner.ShownBanner;
import com.javaboard.repository.banner.BannerGroupRepository;
import com.javaboard.repository.banner.BannerRepository;
import com.javaboard.service.board.home.ColumnBanners;
import com.javaboard.service.common.KeptValue;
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
import java.util.concurrent.ThreadLocalRandom;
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
public class SiteBanners implements ColumnBanners {

    /**
     * Where a click on a banner goes first ({@code /go/<id>}); a neutral word, because ad blockers hide links whose
     * address says "banner" or "ad". The older {@code /banners/<id>/click} still answers.
     */
    public static final String CLICK_PREFIX = "/go/";

    /** Where the browser reports the banners it showed ({@link #seen}), beside the clicks for the same reason. */
    public static final String SEEN_PATH = CLICK_PREFIX + "seen";

    private final BannerRepository banners;
    private final BannerGroupRepository groups;
    private final BannerCounter counter;
    private final BannerHoverSettings hovers;
    private final BannerSlotSettings switches;
    private final KeptValue<List<Banner>> kept;

    public SiteBanners(BannerRepository banners, BannerGroupRepository groups, BannerCounter counter,
                       BannerHoverSettings hovers, BannerSlotSettings switches,
                       @Value("${javaboard.banner.cache-ttl:30s}") Duration ttl) {
        this.banners = banners;
        this.groups = groups;
        this.counter = counter;
        this.hovers = hovers;
        this.switches = switches;
        this.kept = new KeptValue<>(ttl);
    }

    /** The most banners one report counts (a page shows a few; more is not a page's report). */
    static final int MAX_REPORTED = 20;

    /**
     * The banners to draw in {@code slot} (a {@link BannerSlot} name) on this request (counted when seen). AdSense
     * units only on a page that lets Google's ad script run (a public page, {@code BannerPageAdvice}).
     */
    @Transactional(readOnly = true)
    public List<ShownBanner> show(String slot) {
        return one(candidates(slot));
    }

    /**
     * The banners of the group {@code code} placed in a home column ({@link BannerSlot#HOME_COLUMN}); none for an
     * unknown code or a group of another slot, which shows in its own place.
     */
    @Transactional(readOnly = true)
    public List<ShownBanner> showInColumn(String code) {
        return one(candidates(columnPlace(code)));
    }

    /** Whether the group's place in a home column takes room on this page: it has a banner to draw, or places are marked. */
    @Override
    @Transactional(readOnly = true)
    public boolean takesRoomInColumn(String code) {
        return marksPlaces() ? isColumnGroup(code) : !candidates(columnPlace(code)).isEmpty();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isColumnGroup(String code) {
        return groups.existsByCodeAndSlot(code, BannerSlot.HOME_COLUMN);
    }

    /**
     * Where a group's banners show one at a time: its slot, or in the home columns its own place ({@code home.rows} has
     * one for each group).
     */
    static String place(BannerGroup group) {
        return group.getSlot() == BannerSlot.HOME_COLUMN ? columnPlace(group.getCode()) : group.getSlot().name();
    }

    private static String columnPlace(String group) {
        return BannerSlot.HOME_COLUMN + ":" + group;
    }

    /**
     * The one of these that shows now: the first where the slot keeps it, or each in turn by its share. Behind an
     * administrator's preview always the first.
     */
    private List<ShownBanner> one(List<Banner> banners) {
        if (banners.isEmpty()) {
            return List.of();
        }
        boolean first = banners.size() == 1 || marksPlaces() || switches.fixed().contains(banners.getFirst().getGroup().getSlot());
        return List.of(toShown(first ? banners.getFirst() : drawn(banners)));
    }

    private static Banner drawn(List<Banner> banners) {
        int at = ThreadLocalRandom.current().nextInt(banners.stream().mapToInt(Banner::getShare).sum());
        for (var banner : banners) {
            at -= banner.getShare();
            if (at < 0) {
                return banner;
            }
        }
        return banners.getLast();
    }

    /** The banners of the place that can show on this request, in order: in their period, for the visitor's device. */
    private List<Banner> candidates(String place) {
        var request = currentRequest();
        var userAgent = request.map(r -> r.getHeader(HttpHeaders.USER_AGENT)).orElse(null);
        boolean mobile = request.filter(PreviewRequest::is).map(PreviewRequest::phone)
                .orElseGet(() -> VisitorAgent.isMobile(userAgent));
        boolean ads = request.map(PageContentSecurityPolicy::adsAllowed).orElse(false);
        var now = Instant.now();
        return live().stream()
                .filter(banner -> place(banner.getGroup()).equals(place) && banner.isShowingAt(now)
                        && banner.getDevice().shows(mobile) && (ads || banner.getType() != BannerType.ADSENSE))
                .toList();
    }

    /** Whether this page marks its places without banners too: only behind an administrator's preview. */
    public boolean marksPlaces() {
        return currentRequest().filter(PreviewRequest::is).isPresent();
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
        return one(live().stream()
                .filter(banner -> banner.getGroup().getSlot() == place && banner.isShowingAt(now)
                        && banner.getDevice().shows(true) && banner.getType() == BannerType.IMAGE)
                .toList());
    }

    /**
     * The browser with this day's {@code mark} (service/visitor/DailyMark) showed these banners (site-ui/slots.js: each
     * took up room on the screen): an impression for each one inside its period, once a day.
     */
    @Transactional(readOnly = true)
    public void seen(Collection<Long> ids, String mark) {
        var reported = ids.stream().filter(Objects::nonNull).distinct().limit(MAX_REPORTED).collect(Collectors.toSet());
        var now = Instant.now();
        live().stream().filter(banner -> reported.contains(banner.getId()) && banner.isShowingAt(now))
                .forEach(banner -> counter.impression(banner.getId(), mark));
    }

    /** Whether any page may show an AdSense unit now, so pages let Google's ad scripts run. */
    @Transactional(readOnly = true)
    public boolean adSenseShowing() {
        var now = Instant.now();
        return live().stream().anyMatch(banner -> banner.getType() == BannerType.ADSENSE && banner.isShowingAt(now));
    }

    /**
     * Where a click on banner {@code id} goes: its link while it is shown (counted once a day for {@code mark}, not at
     * all when that is {@code null}), or still its link when a page shown earlier is clicked after it ended; empty when it
     * has no link.
     */
    @Transactional(readOnly = true)
    public Optional<String> click(Long id, String mark) {
        var now = Instant.now();
        var live = live().stream().filter(banner -> banner.getId().equals(id)).findFirst();
        if (mark != null && live.isPresent() && live.get().isShowingAt(now) && live.get().getLinkUrl() != null) {
            counter.click(id, mark);
        }
        return live.or(() -> banners.findById(id)).map(Banner::getLinkUrl);
    }

    @TransactionalEventListener
    public void onChanged(BannersChangedEvent event) {
        kept.clear();
    }

    /** Those of the slots that are switched on. */
    private List<Banner> live() {
        var live = kept.get(banners::findLive);
        var off = switches.off();
        return off.isEmpty() ? live : live.stream().filter(banner -> !off.contains(banner.getGroup().getSlot())).toList();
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
