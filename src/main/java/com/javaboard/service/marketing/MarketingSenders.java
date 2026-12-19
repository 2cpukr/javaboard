package com.javaboard.service.marketing;

import com.javaboard.domain.member.MarketingChannel;
import com.javaboard.dto.policy.PolicyDocumentView;
import com.javaboard.service.policy.PolicyDocumentService;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** The senders by way ({@link MarketingSender} beans), and whether the site asks for marketing consent at all. */
@Component
public class MarketingSenders {

    private final Map<MarketingChannel, MarketingSender> senders = new EnumMap<>(MarketingChannel.class);
    private final PolicyDocumentService policies;

    public MarketingSenders(List<MarketingSender> senders, PolicyDocumentService policies) {
        senders.forEach(sender -> this.senders.put(sender.channel(), sender));
        this.policies = policies;
    }

    public Optional<MarketingSender> of(MarketingChannel channel) {
        return Optional.ofNullable(senders.get(channel));
    }

    public boolean ready(MarketingChannel channel) {
        return senders.containsKey(channel);
    }

    /** Whether what this way sent can be taken back (회수). */
    public boolean recallable(MarketingChannel channel) {
        return of(channel).map(MarketingSender::recallable).orElse(false);
    }

    /** Whether the marketing consent is switched on (약관 관리); off, nothing is sent. */
    public boolean consentAsked() {
        return policies.enabledOptional().stream().map(PolicyDocumentView::id).anyMatch(MarketingChannel.MARKETING::equals);
    }
}
