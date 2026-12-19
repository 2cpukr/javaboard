package com.javaboard.dto.member;

import com.javaboard.dto.policy.PolicyDocumentView;

import java.util.List;

/**
 * An optional agreement on the member page: the document, whether the member agrees and since when (service time
 * zone). For marketing information also how the member receives it ({@code channels}, empty for other documents).
 */
public record MemberConsentView(PolicyDocumentView document, boolean agreed, String agreedAt,
                                List<MarketingChannelView> channels) {
}
