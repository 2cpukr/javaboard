package com.javaboard.service.app;

import com.javaboard.service.member.reauth.ReauthService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 본인 재확인 in the app ({@link ReauthService}): once confirmed, the app gets a one-time ticket that its next request
 * carries ({@code reauthTicket}), kept with the sign-in codes ({@code app_sign_in_codes}, kind {@value #KIND}) for
 * {@link ReauthService#LIFETIME}.
 */
@Service
public class AppReauthTickets {

    static final String KIND = "reauth";

    private final AppSignInCodeService codes;

    public AppReauthTickets(AppSignInCodeService codes) {
        this.codes = codes;
    }

    /** A one-time ticket for the app's next request ({@link ReauthService#LIFETIME}). */
    @Transactional
    public String issue(Long userId) {
        return codes.issueTicket(userId, KIND, ReauthService.LIFETIME);
    }

    /** Spends an app ticket; whether it was the member's and still good. */
    @Transactional
    public boolean take(Long userId, String ticket) {
        return codes.takeTicket(ticket, KIND).filter(userId::equals).isPresent();
    }
}
