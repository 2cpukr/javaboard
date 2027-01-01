package com.javaboard.service.member;

import com.javaboard.dto.member.SocialLinkView;
import com.javaboard.repository.member.UserOAuthAccountRepository;
import com.javaboard.security.social.SocialProvider;
import com.javaboard.security.social.SocialProviders;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** The member's SNS links for their page: every configured provider, linked or not, then links of providers turned off. */
@Service
public class SocialAccountQueryService {

    private final UserOAuthAccountRepository links;
    private final SocialProviders providers;
    private final DisplayTime displayTime;

    public SocialAccountQueryService(UserOAuthAccountRepository links, SocialProviders providers, DisplayTime displayTime) {
        this.links = links;
        this.providers = providers;
        this.displayTime = displayTime;
    }

    @Transactional(readOnly = true)
    public List<SocialLinkView> links(Long userId) {
        var linked = new ArrayList<>(links.findAllByUser_IdOrderByConnectedAtAsc(userId));
        var views = new ArrayList<SocialLinkView>();
        for (SocialProvider provider : providers.enabled()) {
            var link = linked.stream().filter(candidate -> candidate.getProvider().equals(provider.id())).findFirst();
            link.ifPresent(linked::remove);
            views.add(new SocialLinkView(provider.id(), provider.label(), provider.mark(), link.isPresent(),
                    link.map(found -> found.getProviderEmail()).orElse(null),
                    link.map(found -> displayTime.format(found.getConnectedAt())).orElse(null), true));
        }
        for (var link : linked) {
            var mark = providers.find(link.getProvider()).map(SocialProvider::mark).orElse("?");
            views.add(new SocialLinkView(link.getProvider(), providers.label(link.getProvider()), mark, true,
                    link.getProviderEmail(), displayTime.format(link.getConnectedAt()), false));
        }
        return views;
    }

    /** The day, by provider, of links kept although the member ended them at the SNS ({@link SocialDisconnectService}). */
    @Transactional(readOnly = true)
    public Map<String, String> disconnected(Long userId) {
        return links.findAllByUser_IdOrderByConnectedAtAsc(userId).stream().filter(link -> link.getDisconnectedAt() != null)
                .collect(Collectors.toMap(link -> link.getProvider(), link -> displayTime.formatDate(link.getDisconnectedAt())));
    }
}
