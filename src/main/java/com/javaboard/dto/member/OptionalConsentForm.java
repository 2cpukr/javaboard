package com.javaboard.dto.member;

import com.javaboard.domain.member.MarketingChannel;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Size;

import java.util.ArrayList;
import java.util.List;

/**
 * The optional agreements a member keeps on their page: the ids of the documents checked (unchecked = withdrawn),
 * and how they receive marketing information ({@code channels}: {@link MarketingChannel} ids; {@code null} when not
 * sent — the app may leave it out — which keeps the choice, or chooses every way when marketing is newly agreed to).
 */
public class OptionalConsentForm {

    @Size(max = 20)
    private List<String> agreed = new ArrayList<>();

    @Size(max = 10)
    private List<String> channels;

    public List<String> getAgreed() { return agreed; }

    public void setAgreed(List<String> agreed) {
        this.agreed = agreed == null ? new ArrayList<>() : agreed;
    }

    public List<String> getChannels() { return channels; }

    public void setChannels(List<String> channels) {
        this.channels = channels == null ? null : channels.stream().filter(id -> id != null && !id.isBlank()).toList();
    }

    /** Agreeing to marketing information with the ways sent takes at least one. */
    @AssertTrue(message = "마케팅 정보를 받을 방법을 하나 이상 고르세요.")
    public boolean isChannelsChosen() {
        return !agreed.contains(MarketingChannel.MARKETING) || channels == null
                || channels.stream().anyMatch(id -> MarketingChannel.of(id).isPresent());
    }
}
