package com.javaboard.dto.member;

import com.javaboard.domain.member.MarketingChannel;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Size;

import java.util.ArrayList;
import java.util.List;

/**
 * The agreements of a sign-up form (username or SNS), shown with {@code fragments/form :: policyConsent}: the required
 * terms of service and consent to collecting and using personal data (both must be checked), and the optional
 * agreements administrators switched on ({@code optionalConsents}, the document ids checked; others are ignored), and
 * with the marketing consent the ways to receive it ({@code channels}, at least one).
 */
public abstract class PolicyConsentForm {

    @AssertTrue(message = "이용약관에 동의해 주세요.")
    private boolean agreeTerms;

    @AssertTrue(message = "개인정보 수집·이용에 동의해 주세요.")
    private boolean agreeCollection;

    @Size(max = 20)
    private List<String> optionalConsents = new ArrayList<>();

    /** How marketing information is received, chosen with the marketing consent (MarketingChannel ids). */
    @Size(max = 10)
    private List<String> channels = new ArrayList<>();

    public boolean isAgreeTerms() { return agreeTerms; }
    public boolean isAgreeCollection() { return agreeCollection; }
    public List<String> getOptionalConsents() { return optionalConsents; }
    public List<String> getChannels() { return channels; }

    public void setAgreeTerms(boolean agreeTerms) { this.agreeTerms = agreeTerms; }
    public void setAgreeCollection(boolean agreeCollection) { this.agreeCollection = agreeCollection; }
    public void setOptionalConsents(List<String> optionalConsents) {
        this.optionalConsents = optionalConsents == null ? new ArrayList<>() : optionalConsents;
    }
    public void setChannels(List<String> channels) {
        this.channels = channels == null ? new ArrayList<>() : channels;
    }

    /** Agreeing to marketing means saying how: at least one way (이메일·SMS·알림·쪽지), none chosen for the member. */
    @AssertTrue(message = "마케팅 정보를 받을 방법을 하나 이상 고르세요.")
    @io.swagger.v3.oas.annotations.media.Schema(hidden = true)
    public boolean isChannelsChosen() {
        return !optionalConsents.contains(MarketingChannel.MARKETING)
                || channels.stream().anyMatch(id -> MarketingChannel.of(id).isPresent());
    }
}
