package com.javaboard.dto.member;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * One member in the admin member list. Username, nickname, email, IP, join and sign-in times are masked ({@code MemberMask}); the whole
 * values come only from {@link MemberPrivateInfo} ("개인정보 보기", audited).
 *
 * @param id        {@code users.id}
 * @param level     member level (V32)
 * @param createdAt join time, every digit of {@code yyyy-MM-dd HH:mm:ss} masked
 * @param lastLoginAt last form sign-in in the same format, or {@code null} if the member never signed in
 * @param lastLoginIp address of that sign-in
 * @param blockReason why an administrator blocked the member, {@code null} unless blocked with one
 * @param blockedUntil the last blocked day ({@code yyyy-MM-dd}, service time zone), {@code null} for no end
 * @param emailPending whether the member waits on level 1 until their email is verified
 * @param iconBanned whether an administrator took nickname icons away from the member
 * @param signInLockedUntil when a member kept out by wrong passwords may try again ({@code yyyy-MM-dd HH:mm:ss}, service time zone), else {@code null}
 * @param emailBounce why a mail to the member's email came back ({@code MailBounce} label), else {@code null}
 * @param emailBouncedAt when (as {@code signInLockedUntil})
 */
@Schema(description = "회원")
public record MemberView(Long id, String username, String nickname, String email, List<MemberGroupView> groups,
                         @Schema(example = "ACTIVE", allowableValues = {"ACTIVE", "BLOCKED", "WITHDRAWN"}) String status,
                         int level, String createdAt, String lastLoginAt, String lastLoginIp,
                         String blockReason, String blockedUntil, boolean emailPending, boolean iconBanned, String signInLockedUntil,
                         String emailBounce, String emailBouncedAt) {

    /** Group codes joined by commas, used by the page script to preselect checkboxes. */
    public String groupCodes() {
        return String.join(",", groups.stream().map(MemberGroupView::code).toList());
    }
}
