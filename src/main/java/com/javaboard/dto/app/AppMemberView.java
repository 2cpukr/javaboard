package com.javaboard.dto.app;

import com.javaboard.dto.member.MemberCardView;
import com.javaboard.dto.member.MemberGroupView;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** The member signed in to the app: the site's member card and, while it keeps them from writing, their unverified email. */
@Schema(description = "앱에 로그인한 회원")
public record AppMemberView(
        String username, String nickname, List<MemberGroupView> groups, boolean admin, int level,
        @Schema(description = "이메일을 인증해야 글·댓글·쪽지를 쓸 수 있는 회원이면 그 이메일, 아니면 null") Unverified emailVerification) {

    public AppMemberView(MemberCardView card, Unverified emailVerification) {
        this(card.username(), card.nickname(), card.groups(), card.admin(), card.level(), emailVerification);
    }

    @Schema(description = "인증을 기다리는 이메일")
    public record Unverified(
            @Schema(description = "인증 메일을 보낸 주소") String email,
            @Schema(description = "이날까지 인증하지 않으면 가입이 취소됨. 취소되지 않으면 null", example = "2027-01-24") String cancelDate) {
    }
}
