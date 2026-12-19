package com.javaboard.dto.member;

/** One way to receive marketing information on the member page: its key, label and whether the member chose it. */
public record MarketingChannelView(String id, String label, boolean chosen) {
}
