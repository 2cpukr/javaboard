package com.javaboard.dto.app;

import io.swagger.v3.oas.annotations.media.Schema;

/** The signed-in member proving again who they are before a change to how the account is signed in to. */
public record AppOwnerConfirmation(
        @Schema(description = "지금 비밀번호") String password,
        @Schema(description = "비밀번호가 없는 계정(SNS 가입)의 본인 재확인 티켓(/api/v1/me/reauth, 10분·한 번)") String reauthTicket) {

    @Override
    public String toString() {
        return "AppOwnerConfirmation[]";
    }
}
