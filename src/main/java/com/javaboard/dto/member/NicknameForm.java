package com.javaboard.dto.member;

import com.javaboard.dto.common.AccountRules;
import com.javaboard.dto.common.NicknameField;

/** The row "닉네임" of 내 정보 ({@code POST /my/nickname}). */
public class NicknameForm {

    @NicknameField
    private String nickname;

    public NicknameForm() {
    }

    public NicknameForm(String nickname) {
        this.nickname = nickname;
    }

    public String getNickname() { return nickname; }

    public void setNickname(String nickname) { this.nickname = AccountRules.normalizeNickname(nickname); }
}
