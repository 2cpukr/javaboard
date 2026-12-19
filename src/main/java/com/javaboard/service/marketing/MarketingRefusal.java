package com.javaboard.service.marketing;

/** A member a sender cannot reach; the message is kept as the failure's reason (shown to administrators). */
public class MarketingRefusal extends RuntimeException {

    public MarketingRefusal(String reason) {
        super(reason, null, false, false);
    }
}
