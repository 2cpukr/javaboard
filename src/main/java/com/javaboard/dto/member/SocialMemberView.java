package com.javaboard.dto.member;

/** The member someone signing up with an SNS account already is ({@code templates/register-social-member.html}). */
public record SocialMemberView(String nickname, String joined) {

    /** Stands in the place of a picture. */
    public String initial() {
        return MemberCardView.initial(nickname);
    }
}
