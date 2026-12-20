package com.javaboard.dto.mail;

import io.swagger.v3.oas.annotations.media.Schema;

/** The subjects of the members' other mails, on 메일 설정. */
@Schema(description = "본인 확인 코드·아이디 찾기·비밀번호 재설정 메일 제목(한 줄, 150자까지). 치환어: {사이트이름}")
public record MailSubjectsRequest(
        @Schema(example = "[{사이트이름}] 본인 확인 코드") String reauth,
        @Schema(example = "[{사이트이름}] 아이디 안내") String findUsername,
        @Schema(example = "[{사이트이름}] 비밀번호 재설정") String passwordReset) {

    public MailSubjectsRequest {
        reauth = reauth == null ? "" : reauth;
        findUsername = findUsername == null ? "" : findUsername;
        passwordReset = passwordReset == null ? "" : passwordReset;
    }
}
