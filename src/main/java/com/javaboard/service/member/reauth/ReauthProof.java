package com.javaboard.service.member.reauth;

/**
 * Whether the member confirmed who they are once more ({@link ReauthService}) for the change being made: the web
 * looks in the browser's session, the app spends the ticket its request carries. Asked only when the change needs it.
 */
@FunctionalInterface
public interface ReauthProof {

    /** Nobody confirmed anything (callers that never make such a change). */
    ReauthProof NONE = userId -> false;

    boolean confirmed(Long userId);
}
