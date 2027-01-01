package com.javaboard.service.member;

import com.javaboard.domain.maillog.MailRequestKind;
import com.javaboard.domain.maillog.MailRequestResult;
import com.javaboard.service.mail.MailTrack;

/**
 * Where the member services record the requests for their mails (이메일 인증, 본인 확인, 아이디 찾기, 비밀번호
 * 재설정) and the notice before idle members are purged: the kind, the member if one matched and the typed address (kept only as a hash). Nothing of the link, code
 * or mail is passed. Implemented by the mail request records ({@code service/mailrequest}).
 */
public interface MailRequestLog {

    /** A mail is queued for this request, in the caller's transaction; pass the track to {@code MailService.send}. */
    MailTrack sending(MailRequestKind kind, Long userId, String email);

    /**
     * No mail goes out ({@link MailRequestResult#LIMITED}, {@link MailRequestResult#NO_MEMBER}); recorded apart from
     * the caller's transaction, which an error answer may roll back.
     */
    void refused(MailRequestKind kind, Long userId, String email, MailRequestResult result);
}
