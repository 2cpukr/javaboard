package com.javaboard.dto.message;

import com.javaboard.dto.common.PlainText;
import com.javaboard.dto.common.AccountRules;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Blocks a member by exact nickname, with a reason if the member gives one (seen by administrators only). */
public class BlockForm {

    @PlainText(message = "닉네임에 줄바꿈이나 제어 문자는 넣을 수 없습니다.")
    @NotBlank(message = "차단할 회원의 닉네임을 입력하세요.")
    private String nickname;

    @PlainText(message = "차단 사유에 줄바꿈이나 제어 문자는 넣을 수 없습니다.")
    @Size(max = 200, message = "차단 사유는 200자까지 쓸 수 있습니다.")
    private String reason;

    public String getNickname() { return nickname; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason == null || reason.isBlank() ? null : reason.strip(); }
    public void setNickname(String nickname) { this.nickname = AccountRules.normalizeNickname(nickname); }
}
