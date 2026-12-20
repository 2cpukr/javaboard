package com.javaboard.dto.member;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * One member in the admin member list. Username, nickname, email and IP are masked ({@code MemberMask}); the whole
 * values come only from {@link MemberPrivateInfo} ("정보 조회", audited).
 *
 * @param id        {@code users.id}
 * @param level     member level (V32)
 * @param createdAt join time formatted as {@code yyyy-MM-dd HH:mm:ss} in the service time zone
 * @param lastLoginAt last form sign-in in the same format, or {@code null} if the member never signed in
 * @param lastLoginIp address of that sign-in
 */
@Schema(description = "회원")
public record MemberView(Long id, String username, String nickname, String email, List<MemberGroupView> groups,
                         @Schema(example = "ACTIVE", allowableValues = {"ACTIVE", "BLOCKED", "WITHDRAWN"}) String status,
                         int level, String createdAt, String lastLoginAt, String lastLoginIp) {

    /** Group codes joined by commas, used by the page script to preselect checkboxes. */
    public String groupCodes() {
        return String.join(",", groups.stream().map(MemberGroupView::code).toList());
    }
}
