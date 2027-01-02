package com.javaboard.service.logo;

import com.javaboard.domain.common.ShowingStatus;
import com.javaboard.domain.logo.SiteLogo;
import com.javaboard.repository.logo.SiteLogoRepository;
import com.javaboard.service.common.KeptValue;
import com.javaboard.service.settings.siteicon.SiteIconStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * The logo the site's header shows now: {@code ${@siteLogos.url()}} in {@code fragments/header} is the picture of the
 * logo whose period it is (로고 관리), else the one uploaded for the site's own, or {@code null} for the logo in its code; {@code ${@siteLogos.phoneUrl()}} is the
 * one a phone shows instead, when that logo has one. Of two at once the one that started later
 * shows, so a holiday inside a season's logo needs no order. The logos switched on are kept in memory for
 * {@code javaboard.site.logo.cache-ttl} and read again as soon as an administrator changes them. One whose picture is
 * not there (the database was moved without {@code data/}) counts as none.
 */
@Component("siteLogos")
public class SiteLogos {

    /** The one that started last is the greatest; without a start it has always been there. */
    private static final Comparator<SiteLogo> STARTED = Comparator
            .comparing(SiteLogo::getStartsAt, Comparator.nullsFirst(Comparator.naturalOrder())).thenComparing(SiteLogo::getId);

    private final SiteLogoRepository logos;
    private final SiteIconStore pictures;
    private final KeptValue<List<SiteLogo>> kept;
    private final String ownUrl;
    private final int height;
    private final int phoneHeight;

    /**
     * {@code ownUrl}: the picture of the logo in the site's code, for the logo screen (empty: it has none, only its name);
     * {@code height}, {@code phoneHeight}: how tall its header draws a logo, for the preview there.
     */
    public SiteLogos(SiteLogoRepository logos, SiteIconStore pictures,
                     @Value("${javaboard.site.logo.cache-ttl:30s}") Duration ttl,
                     @Value("${javaboard.site.logo.own:}") String ownUrl,
                     @Value("${javaboard.site.logo.height:40}") int height,
                     @Value("${javaboard.site.logo.phone-height:40}") int phoneHeight) {
        this.logos = logos;
        this.pictures = pictures;
        this.kept = new KeptValue<>(ttl);
        this.ownUrl = ownUrl.isBlank() ? null : ownUrl.strip();
        this.height = height;
        this.phoneHeight = phoneHeight;
    }

    /** Where the header takes the logo of now from; {@code null} for the one in the site's code. */
    @Transactional(readOnly = true)
    public String url() {
        return current().map(logo -> pictures.urlOf(logo.getImageFile())).orElse(null);
    }

    /** Where a phone takes that logo from; {@code null} when it shows the same picture as {@link #url()}. */
    @Transactional(readOnly = true)
    public String phoneUrl() {
        return current().map(SiteLogo::getPhoneImageFile).filter(pictures::exists).map(pictures::urlOf).orElse(null);
    }

    /** The logo of now; without one the picture of the site's own, if it has one. */
    private Optional<SiteLogo> current() {
        var on = kept.get(this::read);
        return shown(on.stream().filter(logo -> !logo.isOwn()).toList(), Instant.now())
                .or(() -> on.stream().filter(SiteLogo::isOwn).findFirst());
    }

    /** The one of these the header shows at {@code now}. */
    static Optional<SiteLogo> shown(List<SiteLogo> logos, Instant now) {
        return logos.stream().filter(logo -> statusOf(logo, now) == ShowingStatus.LIVE).max(STARTED);
    }

    static ShowingStatus statusOf(SiteLogo logo, Instant now) {
        return ShowingStatus.of(logo.isActive(), logo.getStartsAt(), logo.getEndsAt(), now);
    }

    @TransactionalEventListener
    public void onChanged(SiteLogosChangedEvent event) {
        kept.clear();
    }

    public String ownUrl() { return ownUrl; }
    public int height() { return height; }
    public int phoneHeight() { return phoneHeight; }

    private List<SiteLogo> read() {
        return logos.findByActiveTrue().stream().filter(logo -> pictures.exists(logo.getImageFile())).toList();
    }
}
