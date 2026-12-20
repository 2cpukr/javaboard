package com.javaboard.service.member.verification;

import com.javaboard.domain.member.UserProfile;
import com.javaboard.service.mail.MailService;
import org.springframework.stereotype.Component;

/**
 * Tells a member by mail that their password or email address was changed, so someone whose account was taken over
 * learns of it: the password notice goes to the account's email, the email notice to the address it had before (the
 * new one is not named). Only a verified address gets a notice (it is known to be the member's; an unverified one
 * may be a typing mistake and somebody else's), and nothing is sent while mail is not set up. The mail is queued in
 * the caller's transaction ({@link MailService}), so a change that is rolled back sends nothing.
 * <p>
 * The words are fixed: they name what changed and what to do, never the account's username or the new values.
 */
@Component
public class AccountChangeNotices {

    static final String PASSWORD_SUBJECT = EmailVerificationSettings.SITE_NAME + " 비밀번호가 변경되었습니다";
    static final String PASSWORD_TEXT = EmailVerificationSettings.SITE_NAME + " 계정의 비밀번호가 방금 변경되었습니다.\n\n"
            + "직접 바꾸셨다면 이 메일은 무시하세요.\n\n직접 바꾸지 않았다면 누군가 내 계정에 로그인한 것입니다. "
            + "로그인 화면의 비밀번호 찾기로 새 비밀번호를 정하고 관리자에게 알리세요.";
    static final String EMAIL_SUBJECT = EmailVerificationSettings.SITE_NAME + " 이메일 주소가 변경되었습니다";
    static final String EMAIL_TEXT = EmailVerificationSettings.SITE_NAME + " 계정의 이메일 주소가 방금 다른 주소로 변경되었습니다. "
            + "이 주소로는 더 이상 아이디·비밀번호 찾기 메일을 받을 수 없습니다.\n\n"
            + "직접 바꾸셨다면 이 메일은 무시하세요.\n\n직접 바꾸지 않았다면 누군가 내 계정에 로그인한 것입니다. "
            + "바로 로그인해 비밀번호와 이메일을 다시 정하고, 로그인할 수 없으면 관리자에게 알리세요.";

    private final MailService mail;
    private final EmailVerificationSettings settings;

    public AccountChangeNotices(MailService mail, EmailVerificationSettings settings) {
        this.mail = mail;
        this.settings = settings;
    }

    /** The account's password changed (by the member, a reset link or an administrator). */
    public void passwordChanged(UserProfile profile) {
        notify(profile, PASSWORD_SUBJECT, PASSWORD_TEXT);
    }

    /** The account's email is about to change: call while {@code profile} still has the old address. */
    public void emailChanging(UserProfile profile) {
        notify(profile, EMAIL_SUBJECT, EMAIL_TEXT);
    }

    private void notify(UserProfile profile, String subject, String text) {
        if (profile != null && profile.getEmail() != null && Boolean.TRUE.equals(profile.getEmailVerified())) {
            mail.send(profile.getEmail(), settings.withSiteName(subject), settings.withSiteName(text));
        }
    }
}
