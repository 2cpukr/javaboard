package com.javaboard.dto.member;

import com.javaboard.dto.common.AccountRules;
import com.javaboard.dto.common.EmailField;

/** The row "이메일" of 내 정보 ({@code POST /my/email}). */
public class EmailForm {

    @EmailField
    private String email;

    public EmailForm() {
    }

    public EmailForm(String email) {
        this.email = email;
    }

    public String getEmail() { return email; }

    public void setEmail(String email) { this.email = AccountRules.normalizeEmail(email); }
}
