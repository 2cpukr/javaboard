package com.javaboard.service.message;

/**
 * How blocking is paid for in points ({@link BlockLimits}), given by the point feature so this package need not
 * depend on it.
 */
public interface BlockPayment {

    /** Whether the point system is on (off, blocking is free and no point rule applies). */
    boolean pointsOn();

    /** Takes {@code points} from {@code memberId} for blocking {@code blockedId}; 403 when they have too few. */
    void charge(Long memberId, long points, Long blockedId);
}
