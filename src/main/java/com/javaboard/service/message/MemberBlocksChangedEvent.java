package com.javaboard.service.message;

/** A member blocked or unblocked someone ({@link MessageBlockService}); {@link BlockedMembers} forgets their list. */
public record MemberBlocksChangedEvent(Long blockerId) {
}
