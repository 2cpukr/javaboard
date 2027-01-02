package com.javaboard.service.decoration;

import com.javaboard.domain.common.ShownForPeriod;
import com.javaboard.domain.decoration.SiteDecoration;
import com.javaboard.dto.decoration.ShownDecoration;
import com.javaboard.repository.decoration.SiteDecorationRepository;
import com.javaboard.service.common.KeptValue;
import com.javaboard.service.settings.siteicon.SiteIconStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * The holiday pictures site pages show now ({@code ${@siteDecorations.now()}} in {@code fragments/decoration}): those of the
 * decoration whose period it is (명절 장식). The ones switched on are kept in memory for
 * {@code javaboard.site.decoration.cache-ttl} and read again as soon as an administrator changes them. A picture that is not
 * there (the database was moved without {@code data/}) is left out.
 */
@Component("siteDecorations")
public class SiteDecorations {

    private final SiteDecorationRepository decorations;
    private final SiteIconStore pictures;
    private final KeptValue<List<SiteDecoration>> kept;

    public SiteDecorations(SiteDecorationRepository decorations, SiteIconStore pictures,
                           @Value("${javaboard.site.decoration.cache-ttl:30s}") Duration ttl) {
        this.decorations = decorations;
        this.pictures = pictures;
        this.kept = new KeptValue<>(ttl);
    }

    /** {@code null} when nothing hangs now. */
    @Transactional(readOnly = true)
    public ShownDecoration now() {
        return ShownForPeriod.shown(kept.get(decorations::findByActiveTrue), Instant.now())
                .map(one -> new ShownDecoration(url(one.getTopImage()), url(one.getTopPhoneImage()),
                        side(one.getLeftImage(), one.getLeftDown(), one.getLeftAcross()),
                        side(one.getRightImage(), one.getRightDown(), one.getRightAcross()))).orElse(null);
    }

    private ShownDecoration.Side side(String image, Integer down, Integer across) {
        var url = url(image);
        return url == null ? null : new ShownDecoration.Side(url, down, across);
    }

    private String url(String image) {
        return image != null && pictures.exists(image) ? pictures.urlOf(image) : null;
    }

    @TransactionalEventListener
    public void onChanged(SiteDecorationsChangedEvent event) {
        kept.clear();
    }
}
