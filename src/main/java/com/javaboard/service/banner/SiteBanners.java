package com.javaboard.service.banner;

import com.javaboard.config.PageContentSecurityPolicy;
import com.javaboard.service.visitor.PreviewRequest;
import com.javaboard.service.visitor.VisitorAgent;
import com.javaboard.domain.banner.Banner;
import com.javaboard.domain.banner.BannerHover;
import com.javaboard.domain.banner.BannerInGroup;
import com.javaboard.domain.banner.BannerPlace;
import com.javaboard.domain.banner.BannerScreen;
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
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The banners site pages show ({@code @siteBanners} in {@code fragments/banner}). The active banners of active
 * groups are read once and kept for {@code javaboard.banner.cache-ttl} (dropped at once when an administrator changes
 * banners, {@link BannersChangedEvent}); each page then picks the ones inside their and their group's period for the visitor's device.
 * An impression is counted only when the browser reports the banner took up room on the screen ({@link #seen}, design
 * review 03 R08): a banner the page hides for the screen's width is not counted, a page answered "not modified" (304)
 * still is, and robots are not ({@link VisitorAgent}).
 */
@Service("siteBanners")
public class SiteBanners implements ColumnBanners {

    /**
     * Where a click on a banner goes first ({@code /go/<id>-<place>}, {@link BannerPlace}); a neutral word, because ad blockers hide links whose
     * address says "banner" or "ad".
     */
    public static final String CLICK_PREFIX = "/go/";

    /** Where the browser reports the banners it showed ({@link #seen}), beside the clicks for the same reason. */
    public static final String SEEN_PATH = CLICK_PREFIX + "seen";

    private final BannerRepository banners;
    private final BannerGroupRepository groups;
    private final BannerImageStore images;
    private final BannerCounter counter;
    private final BannerHoverSettings hovers;
    private final BannerSlotSettings switches;
    private final KeptValue<Live> kept;
    private final List<PaidBanners> paid;

    public SiteBanners(BannerRepository banners, BannerGroupRepository groups, BannerImageStore images,
                       BannerCounter counter, BannerHoverSettings hovers, BannerSlotSettings switches, List<PaidBanners> paid,
                       @Value("${javaboard.banner.cache-ttl:30s}") Duration ttl) {
        this.banners = banners;
        this.groups = groups;
        this.images = images;
        this.counter = counter;
        this.hovers = hovers;
        this.switches = switches;
        this.paid = paid;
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
        var place = BannerSlot.valueOf(slot);
        return one(place, candidates(place, null));
    }

    /**
     * The banners of the group {@code code} placed in a home column ({@link BannerSlot#HOME_COLUMN}); none for an
     * unknown code or a group of another slot, which shows in its own place.
     */
    @Transactional(readOnly = true)
    public List<ShownBanner> showInColumn(String code) {
        return one(BannerSlot.HOME_COLUMN, candidates(BannerSlot.HOME_COLUMN, code));
    }

    /** Whether the group's place in a home column takes room on this page: it has a banner to draw, or places are marked. */
    @Override
    @Transactional(readOnly = true)
    public boolean takesRoomInColumn(String code) {
        return marksPlaces() ? isColumnGroup(code) : !candidates(BannerSlot.HOME_COLUMN, code).isEmpty();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isColumnGroup(String code) {
        return groups.existsByCodeAndSlot(code, BannerSlot.HOME_COLUMN);
    }

    /**
     * The one of these that shows now: the first where the slot keeps it, or each in turn by its share. Behind an
     * administrator's preview always the first. An AdSense unit comes with the image banner of the same place that shows
     * when the visitor's ad blocker blocks it (site-ui/slots.js), chosen the same way.
     */
    private List<ShownBanner> one(BannerSlot slot, List<Banner> banners) {
        if (banners.isEmpty()) {
            return List.of();
        }
        boolean first = marksPlaces() || switches.fixed().contains(slot);
        var chosen = first ? banners.getFirst() : drawn(banners);
        var shown = toShown(chosen, slot);
        var own = chosen.getType() == BannerType.ADSENSE
                ? banners.stream().filter(banner -> banner.getType() == BannerType.IMAGE).toList() : List.<Banner>of();
        return List.of(own.isEmpty() ? shown : shown.orWhenBlocked(toShown(first ? own.getFirst() : drawn(own), slot)));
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

    /**
     * The banners of the slot (of {@code group} alone if given) that can show on this request, in order: in their period,
     * their group put there for the visitor's kind of screen and they for the device. The places phones do not have show on
     * a tablet as wide as a computer: they are the computer's there too.
     */
    private List<Banner> candidates(BannerSlot slot, String group) {
        var request = currentRequest();
        var userAgent = request.map(r -> r.getHeader(HttpHeaders.USER_AGENT)).orElse(null);
        boolean mobile = request.filter(PreviewRequest::is).map(PreviewRequest::phone)
                .orElseGet(() -> VisitorAgent.isMobile(userAgent));
        boolean ads = request.map(PageContentSecurityPolicy::adsAllowed).orElse(false);
        var now = Instant.now();
        return in(slot, mobile && slot.onPhones() ? BannerScreen.PHONE : BannerScreen.PC)
                .filter(one -> (group == null || one.group().getCode().equals(group)) && one.isOnSiteAt(now))
                .map(BannerInGroup::banner).distinct()
                .filter(banner -> banner.getDevice().shows(mobile) && (ads || banner.getType() != BannerType.ADSENSE))
                .toList();
    }

    /** Whether this page marks its places without banners too: only behind an administrator's preview. */
    public boolean marksPlaces() {
        return currentRequest().filter(PreviewRequest::is).isPresent();
    }

    /**
     * Whether the slot's picture waits until it comes into view. One in view as the page opens does not: a waiting picture
     * is left blank at first, even one the browser has kept, so that it would blink at every page.
     */
    public boolean waits(String slot, boolean phone) {
        return !BannerSlot.valueOf(slot).inViewAtFirst(phone ? BannerScreen.PHONE : BannerScreen.PC);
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
        return one(place, in(place, BannerScreen.APP).filter(one -> one.isOnSiteAt(now)).map(BannerInGroup::banner).distinct()
                .filter(banner -> banner.getDevice().shows(true) && banner.getType() == BannerType.IMAGE)
                .toList());
    }

    /**
     * The browser with this day's {@code mark} (service/visitor/DailyMark) showed these banners (site-ui/slots.js: each
     * took up room on the screen): an impression for each one inside its period, once a day in each place.
     */
    @Transactional(readOnly = true)
    public void seen(Collection<BannerPlace> places, String mark) {
        places.stream().filter(Objects::nonNull).distinct().limit(MAX_REPORTED).map(this::shownIn).flatMap(Optional::stream)
                .forEach(place -> counter.impression(place, mark));
    }

    /** Whether any page may show an AdSense unit now, so pages let Google's ad scripts run. */
    @Transactional(readOnly = true)
    public boolean adSenseShowing() {
        var now = Instant.now();
        return live().stream().anyMatch(one -> one.banner().getType() == BannerType.ADSENSE && one.isOnSiteAt(now));
    }

    /**
     * Where a click on the banner goes: its link while it is shown (counted once a day in each place for {@code mark}, not
     * at all when that is {@code null}), or still its link when a page shown earlier is clicked after it ended; empty when it
     * has no link.
     */
    @Transactional(readOnly = true)
    public Optional<String> click(BannerPlace clicked, String mark) {
        var link = kept(clicked.bannerId()).or(() -> banners.findById(clicked.bannerId())).map(Banner::getLinkUrl);
        if (mark != null && link.isPresent()) {
            shownIn(clicked).ifPresent(place -> counter.click(place, mark));
        }
        return link;
    }

    /**
     * Where what is told about a banner counts: the place it names, if the banner shows there now; without a name, the
     * only place its groups have.
     */
    private Optional<BannerPlace> shownIn(BannerPlace told) {
        var now = Instant.now();
        var slots = kept.get(this::read).banners().stream().filter(one -> one.banner().getId().equals(told.bannerId()) && one.isOnSiteAt(now))
                .flatMap(one -> one.group().getSlots().stream()).distinct().toList();
        var slot = told.slot() == null && slots.size() == 1 ? slots.getFirst() : told.slot();
        return slots.contains(slot) && !switches.off().contains(slot)
                ? Optional.of(new BannerPlace(told.bannerId(), slot)) : Optional.empty();
    }

    /** The active banners in each of their active groups, in the order one place shows them, and which of them somebody paid for. */
    private record Live(List<BannerInGroup> banners, Set<Long> paid) {
    }

    private Live read() {
        return new Live(BannerInGroup.inOrder(banners.findLive()).stream().filter(one -> one.group().isActive()).toList(),
                paid.stream().flatMap(each -> each.paidBanners().stream()).collect(Collectors.toSet()));
    }

    private Optional<Banner> kept(Long id) {
        return kept.get(this::read).banners().stream().map(BannerInGroup::banner).filter(banner -> banner.getId().equals(id)).findFirst();
    }

    @TransactionalEventListener
    public void onChanged(BannersChangedEvent event) {
        kept.clear();
    }

    /** Those with a place that is switched on. */
    private List<BannerInGroup> live() {
        var live = kept.get(this::read).banners();
        var off = switches.off();
        return off.isEmpty() ? live : live.stream().filter(one -> !off.containsAll(one.group().getSlots())).toList();
    }

    /** Those the slot shows on such a screen, one at a time; none when it is switched off. */
    private Stream<BannerInGroup> in(BannerSlot slot, BannerScreen screen) {
        return switches.off().contains(slot) ? Stream.empty()
                : kept.get(this::read).banners().stream().filter(one -> one.group().showsIn(slot, screen));
    }

    private ShownBanner toShown(Banner banner, BannerSlot slot) {
        boolean image = banner.getType() == BannerType.IMAGE;
        var place = new BannerPlace(banner.getId(), slot);
        var size = images.sizeOf(banner.getImageFile());
        return new ShownBanner(banner.getId(), place.toString(), image, images.shownUrl(banner.getImageFile()),
                size.map(found -> found.width).orElse(null), size.map(found -> found.height).orElse(null),
                banner.getImageAlt() == null ? "" : banner.getImageAlt(),
                image && banner.getLinkUrl() != null ? CLICK_PREFIX + place : null,
                banner.isOpenInNewWindow(), banner.getAdsenseClient(), banner.getAdsenseSlot(),
                kept.get(this::read).paid().contains(banner.getId()), null);
    }

    private static Optional<HttpServletRequest> currentRequest() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes
                ? Optional.of(attributes.getRequest()) : Optional.empty();
    }
}
