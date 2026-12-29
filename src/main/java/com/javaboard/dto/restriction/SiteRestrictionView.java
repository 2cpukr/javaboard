package com.javaboard.dto.restriction;

/**
 * The 이용 제한 screen: what is closed now, and what is stored about it.
 *
 * @param closed what is closed now in words ({@code 가입 중단, 읽기 전용}); empty when nothing is
 * @param endsAt as a {@code datetime-local} box takes it; empty without one
 */
public record SiteRestrictionView(boolean signupClosed, boolean readOnly, boolean memberSignInClosed, String closed,
                                  String notice, String endsAt, boolean opensItself) {
}
