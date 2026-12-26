package com.javaboard.service.member;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.member.MarketingChannel;
import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserConsent;
import com.javaboard.domain.member.UserConsentId;
import com.javaboard.dto.member.MarketingChannelView;
import com.javaboard.dto.member.MemberConsentView;
import com.javaboard.dto.member.OptionalConsentForm;
import com.javaboard.dto.member.PolicyConsentForm;
import com.javaboard.dto.policy.PolicyDocumentView;
import com.javaboard.repository.member.UserConsentRepository;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.policy.PolicyDocumentService;
import com.javaboard.service.policy.PolicyDocuments;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Members' agreements to the policy documents ({@link PolicyDocuments}). At sign-up: the terms of service
 * ({@code users.terms_agreed_at}), the consent to collecting and using personal data and the optional agreements
 * checked ({@code user_consents}, one row per document id). Afterwards members keep or withdraw the optional ones
 * switched on now; a change is audited as {@code MEMBER_CONSENT_UPDATE} (detail e.g. {@code marketing=agreed,
 * third_party=withdrawn}). Agreements to an optional document switched off later stay stored but are not shown.
 * With marketing information the member also chooses how to receive it ({@link MarketingChannels}).
 */
@Service
public class MemberConsentService {

    private final UserConsentRepository consents;
    private final PolicyDocumentService policies;
    private final MemberLookup members;
    private final AuditRecorder auditRecorder;
    private final DisplayTime displayTime;
    private final MarketingChannels channels;

    public MemberConsentService(UserConsentRepository consents, PolicyDocumentService policies, MemberLookup members,
                                AuditRecorder auditRecorder, DisplayTime displayTime, MarketingChannels channels) {
        this.channels = channels;
        this.consents = consents;
        this.policies = policies;
        this.members = members;
        this.auditRecorder = auditRecorder;
        this.displayTime = displayTime;
    }

    /** Records a new member's agreements (the form was validated: the required ones are checked). */
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordSignup(User user, PolicyConsentForm form) {
        var now = Instant.now();
        user.agreeToTerms(now);
        consents.save(new UserConsent(user, PolicyDocuments.COLLECTION, true));
        for (var document : policies.enabledOptional()) {
            if (form.getOptionalConsents().contains(document.id())) {
                consents.save(new UserConsent(user, document.id(), true));
                if (MarketingChannel.MARKETING.equals(document.id())) {
                    channels.choose(user, form.getChannels());
                }
            }
        }
    }

    /** The ways to receive marketing information on a sign-up form, marked as {@code chosen} (ids) says. */
    public List<MarketingChannelView> signupChannels(Collection<String> chosen) {
        return channels.choices(chosen);
    }

    /** The optional agreements switched on now, with the member's answer. */
    @Transactional(readOnly = true)
    public List<MemberConsentView> optional(Long userId) {
        var stored = stored(userId);
        return policies.enabledOptional().stream().map(document -> {
            var consent = stored.get(document.id());
            boolean agreed = consent != null && Boolean.TRUE.equals(consent.getAgreed());
            return new MemberConsentView(document, agreed, agreed && consent.getAgreedAt() != null
                    ? displayTime.format(consent.getAgreedAt()) : null,
                    MarketingChannel.MARKETING.equals(document.id()) ? channels.views(stored) : List.of());
        }).toList();
    }

    /**
     * Keeps the checked optional agreements and withdraws the others (only those switched on now), and sets how the
     * member receives marketing information. What the form left as it was opened with stays as it is stored now
     * ({@link MemberEditMerge}).
     */
    @Transactional
    public void updateOptional(Long userId, OptionalConsentForm form) {
        var user = members.requireActive(userId);
        var stored = stored(userId);
        var agreedNow = stored.values().stream().filter(consent -> Boolean.TRUE.equals(consent.getAgreed()))
                .map(consent -> consent.getId().getConsentType()).toList();
        var agreed = MemberEditMerge.choices(form.getAgreed(), form.getAgreedBefore(), agreedNow);
        var marketingChannels = form.getChannels() == null ? null
                : MemberEditMerge.choices(form.getChannels(), form.getChannelsBefore(), channels.chosen(stored));
        var changes = new ArrayList<String>();
        for (PolicyDocumentView document : policies.enabledOptional()) {
            boolean wanted = agreed.contains(document.id());
            var consent = stored.get(document.id());
            boolean had = consent != null && Boolean.TRUE.equals(consent.getAgreed());
            if (wanted != had) {
                if (consent == null) {
                    consents.save(new UserConsent(user, document.id(), true));
                } else {
                    consent.updateConsent(wanted);
                }
                changes.add(document.id() + "=" + (wanted ? "agreed" : "withdrawn"));
            }
            if (MarketingChannel.MARKETING.equals(document.id())) {
                channels.update(user, stored, wanted, wanted && !had, marketingChannels, changes);
            }
        }
        if (!changes.isEmpty()) {
            auditRecorder.recordMemberAction(AuditAction.MEMBER_CONSENT_UPDATE, user, String.join(", ", changes));
        }
    }

    /**
     * Stops marketing by one way for a member, e.g. from the 수신거부 link in a marketing message (no sign-in: the
     * sender checks the link, the member is the actor). The other ways and the marketing consent stay. Audited as
     * {@code MEMBER_CONSENT_UPDATE} ({@code marketing.sms=withdrawn}). Returns whether anything changed: false when
     * the member had not chosen that way.
     */
    @Transactional
    public boolean refuseMarketing(long userId, MarketingChannel channel) {
        var consent = consents.findById(new UserConsentId(userId, channel.consentType())).orElse(null);
        if (consent == null || !Boolean.TRUE.equals(consent.getAgreed())) {
            return false;
        }
        consent.updateConsent(false);
        auditRecorder.recordMemberAction(AuditAction.MEMBER_CONSENT_UPDATE, consent.getUser(),
                channel.consentType() + "=withdrawn");
        return true;
    }

    /**
     * Withdraws the marketing consent and every way of receiving it, for a member the two-yearly reminder cannot reach
     * (only email or SMS chosen; javaboard sends the reminder by notification or message). Audited as
     * {@code MEMBER_CONSENT_UPDATE} with the reason ({@code marketing=withdrawn, reason=consent_notice}); nothing when the
     * member had not agreed.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void withdrawMarketingUnreachable(Long userId) {
        var stored = stored(userId);
        var marketing = stored.get(MarketingChannel.MARKETING);
        if (marketing == null || !Boolean.TRUE.equals(marketing.getAgreed())) {
            return;
        }
        var changes = new ArrayList<String>();
        changes.add(MarketingChannel.MARKETING + "=withdrawn");
        marketing.updateConsent(false);
        for (var channel : MarketingChannel.values()) {
            var consent = stored.get(channel.consentType());
            if (consent != null && Boolean.TRUE.equals(consent.getAgreed())) {
                consent.updateConsent(false);
                changes.add(channel.consentType() + "=withdrawn");
            }
        }
        changes.add("reason=consent_notice");
        auditRecorder.recordMemberAction(AuditAction.MEMBER_CONSENT_UPDATE, marketing.getUser(), String.join(", ", changes));
    }

    private Map<String, UserConsent> stored(Long userId) {
        return consents.findByUserId(userId).stream()
                .collect(Collectors.toMap(consent -> consent.getId().getConsentType(), Function.identity()));
    }
}
