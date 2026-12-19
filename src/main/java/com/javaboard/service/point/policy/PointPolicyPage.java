package com.javaboard.service.point.policy;

import com.javaboard.service.footer.FooterLink;
import com.javaboard.service.footer.FooterLinkSource;
import com.javaboard.service.point.PointSettings;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * The point policy page ({@value #PATH}): a summary for members made from the current point settings by every
 * {@link PointPolicySection}, linked from the site footer. Only while the point system is on ({@code point.enabled});
 * off, neither the page nor the link exists.
 */
@Service
public class PointPolicyPage implements FooterLinkSource {

    public static final String PATH = "/policies/points";
    public static final String TITLE = "포인트 정책";

    private final PointSettings settings;
    private final List<PointPolicySection> sections;

    public PointPolicyPage(PointSettings settings, List<PointPolicySection> sections) {
        this.settings = settings;
        this.sections = sections.stream().sorted(Comparator.comparingInt(PointPolicySection::order)).toList();
    }

    public boolean enabled() {
        return settings.enabled();
    }

    /** The page's parts as {@code viewer} sees them; empty while points are off. */
    public Optional<List<PointPolicySection.Section>> view(Authentication viewer) {
        if (!enabled()) {
            return Optional.empty();
        }
        return Optional.of(sections.stream().map(section -> section.section(viewer)).flatMap(Optional::stream).toList());
    }

    @Override
    public List<FooterLink> footerLinks() {
        return enabled() ? List.of(new FooterLink(TITLE, PATH, false, 1_000)) : List.of();
    }
}
