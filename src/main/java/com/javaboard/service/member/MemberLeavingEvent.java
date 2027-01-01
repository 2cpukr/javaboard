package com.javaboard.service.member;

/**
 * A member withdraws, is withdrawn by an administrator, or their unfinished sign-up is cancelled. Published in the same
 * transaction, while their rows are still there.
 */
public record MemberLeavingEvent(Long userId) {
}
