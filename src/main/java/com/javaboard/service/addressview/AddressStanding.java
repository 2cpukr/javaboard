package com.javaboard.service.addressview;

import com.javaboard.service.block.BlockedAddresses;
import com.javaboard.service.block.IpRange;
import com.javaboard.service.block.ProtectedAddresses;
import com.javaboard.service.ratelimit.RateLimitLogQueryService;
import org.springframework.stereotype.Component;

/** What the site does with an address now: blocked, never to be blocked, or held off by throttling. */
@Component
public class AddressStanding {

    private final BlockedAddresses blocked;
    private final ProtectedAddresses protectedAddresses;
    private final RateLimitLogQueryService rateLimits;

    public AddressStanding(BlockedAddresses blocked, ProtectedAddresses protectedAddresses, RateLimitLogQueryService rateLimits) {
        this.blocked = blocked;
        this.protectedAddresses = protectedAddresses;
        this.rateLimits = rateLimits;
    }

    boolean isBlocked(String address) {
        return blocked.isBlocked(address);
    }

    boolean isProtected(String address) {
        return IpRange.parse(address).flatMap(protectedAddresses::within).isPresent();
    }

    /** {@code null} when it is not held off. */
    AddressOverview.Hold hold(String address) {
        return rateLimits.holding(address).map(row -> new AddressOverview.Hold(
                row.state() == RateLimitLogQueryService.State.SIGN_IN_REFUSED, row.until())).orElse(null);
    }
}
