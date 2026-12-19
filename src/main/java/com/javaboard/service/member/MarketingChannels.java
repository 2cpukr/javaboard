package com.javaboard.service.member;

import com.javaboard.domain.member.MarketingChannel;
import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserConsent;
import com.javaboard.dto.member.MarketingChannelView;
import com.javaboard.repository.member.UserConsentRepository;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * How members receive marketing information (이메일·SMS·알림·쪽지, {@link MarketingChannel}), kept beside the
 * marketing consent ({@link MemberConsentService}): one {@code user_consents} row per way. Withdrawing the consent
 * withdraws every way; agreeing without saying how (sign-up, the app leaving it out) chooses every way.
 */
@Component
class MarketingChannels {

    private final UserConsentRepository consents;

    MarketingChannels(UserConsentRepository consents) {
        this.consents = consents;
    }

    /** Every way, marked as the member chose ({@code stored}: the member's rows by consent type). */
    List<MarketingChannelView> views(Map<String, UserConsent> stored) {
        return Arrays.stream(MarketingChannel.values())
                .map(channel -> new MarketingChannelView(channel.id(), channel.label(), agreed(stored, channel)))
                .toList();
    }

    /** Every way chosen for a member who has just agreed at sign-up. */
    void chooseAll(User user) {
        for (var channel : MarketingChannel.values()) {
            consents.save(new UserConsent(user, channel.consentType(), true));
        }
    }

    /**
     * Sets the ways after the consent changed or was kept: none when {@code marketing} is withdrawn, the ids in
     * {@code wanted} when given, every way when newly agreed without them, unchanged otherwise. Adds what changed to
     * {@code changes} (e.g. {@code marketing.sms=agreed}).
     */
    void update(User user, Map<String, UserConsent> stored, boolean marketing, boolean newlyAgreed,
                Collection<String> wanted, List<String> changes) {
        Set<MarketingChannel> chosen;
        if (!marketing) {
            chosen = EnumSet.noneOf(MarketingChannel.class);
        } else if (wanted != null) {
            chosen = wanted.stream().map(MarketingChannel::of).flatMap(java.util.Optional::stream)
                    .collect(Collectors.toCollection(() -> EnumSet.noneOf(MarketingChannel.class)));
        } else if (newlyAgreed) {
            chosen = EnumSet.allOf(MarketingChannel.class);
        } else {
            return;
        }
        for (var channel : MarketingChannel.values()) {
            boolean want = chosen.contains(channel);
            var consent = stored.get(channel.consentType());
            if (want == agreed(stored, channel)) {
                continue;
            }
            if (consent == null) {
                consents.save(new UserConsent(user, channel.consentType(), true));
            } else {
                consent.updateConsent(want);
            }
            changes.add(channel.consentType() + "=" + (want ? "agreed" : "withdrawn"));
        }
    }

    private static boolean agreed(Map<String, UserConsent> stored, MarketingChannel channel) {
        var consent = stored.get(channel.consentType());
        return consent != null && Boolean.TRUE.equals(consent.getAgreed());
    }
}
