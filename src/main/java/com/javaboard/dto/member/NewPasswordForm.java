package com.javaboard.dto.member;

import com.javaboard.dto.common.AccountRules;
import com.javaboard.dto.common.FieldsMatch;
import com.javaboard.dto.common.PasswordField;

/** The row "비밀번호" of 내 정보 ({@code POST /my/password}): a new password, or the first of an account without one. */
@FieldsMatch(field = "newPassword", confirmation = "newPasswordConfirm")
public class NewPasswordForm {

    @PasswordField
    private String newPassword;

    private String newPasswordConfirm;

    public String getNewPassword() { return newPassword; }
    public String getNewPasswordConfirm() { return newPasswordConfirm; }

    public void setNewPassword(String newPassword) { this.newPassword = AccountRules.emptyToNull(newPassword); }
    public void setNewPasswordConfirm(String newPasswordConfirm) { this.newPasswordConfirm = newPasswordConfirm; }

    /** Never expose passwords in logs or exception messages. */
    @Override
    public String toString() {
        return "NewPasswordForm[]";
    }
}
