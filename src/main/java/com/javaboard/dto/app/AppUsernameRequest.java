package com.javaboard.dto.app;

import com.javaboard.dto.member.UsernameForm;
import io.swagger.v3.oas.annotations.media.Schema;

/** A new username from the app, with the member proving again who they are ({@link AppOwnerConfirmation}'s fields). */
public record AppUsernameRequest(
        @Schema(description = "새 아이디") String username,
        @Schema(description = "지금 비밀번호") String password,
        @Schema(description = "비밀번호가 없는 계정의 본인 재확인 티켓(/api/v1/me/reauth, 10분·한 번)") String reauthTicket) {

    /** The web form, checked with its rules. */
    public UsernameForm toForm() {
        var form = new UsernameForm();
        form.setUsername(username);
        return form;
    }

    @Override
    public String toString() {
        return "AppUsernameRequest[]";
    }
}
