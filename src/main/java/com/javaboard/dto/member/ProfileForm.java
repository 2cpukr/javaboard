package com.javaboard.dto.member;

import com.javaboard.dto.common.AccountRules;
import com.javaboard.dto.common.ChangedEmailField;
import com.javaboard.dto.common.FieldsMatch;
import com.javaboard.dto.common.NewPasswordField;
import com.javaboard.dto.common.NicknameField;

/**
 * The profile form in the app ({@code PUT /api/v1/me/profile}); the web changes one thing at a time ({@link NicknameForm},
 * {@link EmailForm}, {@link NewPasswordForm}). Every change needs the current password; an account without one (SNS
 * sign-up) needs the confirmation once more ({@code ReauthService}) for a new email or its first password
 * ({@code MemberSelfService} checks). A blank new password keeps the current one (an account without a password gets its
 * first).
 */
@FieldsMatch(field = "newPassword", confirmation = "newPasswordConfirm")
public class ProfileForm {

    @NicknameField
    private String nickname;

    @ChangedEmailField
    private String email;

    @NewPasswordField
    private String newPassword;

    private String newPasswordConfirm;

    /** Confirms the change for an account with a password. */
    private String currentPassword;

    /** The app's one-time confirmation ticket for an account without a password ({@code POST /api/v1/me/reauth/...}). */
    private String reauthTicket;

    public ProfileForm() {
    }

    /** The form filled with the stored values (passwords stay empty). */
    public ProfileForm(String nickname, String email) {
        this.nickname = nickname;
        this.email = email;
    }

    public String getNickname() { return nickname; }
    public String getEmail() { return email; }
    public String getNewPassword() { return newPassword; }
    public String getNewPasswordConfirm() { return newPasswordConfirm; }
    public String getCurrentPassword() { return currentPassword; }
    public String getReauthTicket() { return reauthTicket; }

    public void setNickname(String nickname) { this.nickname = AccountRules.normalizeNickname(nickname); }
    public void setEmail(String email) { this.email = AccountRules.normalizeEmail(email); }
    public void setNewPassword(String newPassword) { this.newPassword = AccountRules.emptyToNull(newPassword); }
    public void setNewPasswordConfirm(String newPasswordConfirm) { this.newPasswordConfirm = newPasswordConfirm; }
    public void setCurrentPassword(String currentPassword) { this.currentPassword = currentPassword; }
    public void setReauthTicket(String reauthTicket) { this.reauthTicket = reauthTicket; }

    /** Never expose passwords in logs or exception messages. */
    @Override
    public String toString() {
        return "ProfileForm[nickname=" + nickname + ", email=" + email + "]";
    }
}
