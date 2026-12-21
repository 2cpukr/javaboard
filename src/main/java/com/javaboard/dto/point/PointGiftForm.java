package com.javaboard.dto.point;

import com.javaboard.dto.common.AccountRules;
import com.javaboard.dto.common.PlainText;
import com.javaboard.service.wordfilter.NoBannedWords;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Gives points to a member by exact nickname, with a short message if the giver writes one (sent as an ordinary message
 * from the giver). The amount's range is a site setting, checked by the service.
 */
public class PointGiftForm {

    public static final int MAX_MESSAGE = 100;

    @PlainText(message = "닉네임에 줄바꿈이나 제어 문자는 넣을 수 없습니다.")
    @NotBlank(message = "선물받을 회원의 닉네임을 입력하세요.")
    private String nickname;

    @NotNull(message = "선물할 포인트를 입력하세요.")
    private Long points;

    @PlainText(message = "메시지에 줄바꿈이나 제어 문자는 넣을 수 없습니다.")
    @Size(max = MAX_MESSAGE, message = "메시지는 " + MAX_MESSAGE + "자까지 쓸 수 있습니다.")
    @NoBannedWords
    private String message;

    public String getNickname() { return nickname; }
    public void setNickname(String nickname) { this.nickname = AccountRules.normalizeNickname(nickname); }
    public Long getPoints() { return points; }
    public void setPoints(Long points) { this.points = points; }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message == null || message.isBlank() ? null : message.strip(); }
}
