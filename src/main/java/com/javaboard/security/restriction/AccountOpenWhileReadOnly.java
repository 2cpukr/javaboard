package com.javaboard.security.restriction;

import com.javaboard.controller.board.BoardReadController;
import com.javaboard.security.turnstile.AppHumanCheck;
import com.javaboard.security.turnstile.TurnstileGate;
import com.javaboard.service.banner.SiteBanners;
import com.javaboard.service.linksummary.LinkOpens;
import com.javaboard.service.member.connect.SocialConnectMails;
import com.javaboard.service.member.recovery.AccountRecoveryService;
import com.javaboard.service.member.verification.EmailVerificationService;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * What stays open while the site is read-only: signing in and out, signing up (which has a switch of its own),
 * recovering and protecting an account, leaving the site, taking back a consent, and what the browser or the app
 * sends by itself while reading (seen banners, read notifications, the phone to push to).
 */
@Component
class AccountOpenWhileReadOnly implements OpenWhileReadOnly {

    @Override
    public List<String> paths() {
        return List.of(
                // Signing in and out, and up.
                "/login/**", "/logout", "/register/**", "/api/v1/auth/**", TurnstileGate.CHALLENGE, AppHumanCheck.PAGE,
                // The account's own safety: recovery, the password, sign-ins elsewhere, AI apps taken off.
                "/find-id", "/find-password", AccountRecoveryService.RESET_PATH, EmailVerificationService.PATH, SocialConnectMails.PATH,
                "/my/email-verification", "/my/email-verification/address", "/api/v1/me/email-verification", "/my/reauth/**", "/api/v1/me/reauth/**", "/my/password",
                "/my/sign-ins/**", "/api/v1/me/sign-ins/**", "/api/v1/me/devices/*", "/my/ai/apps/*/delete", "/api/v1/me/ai/apps/*",
                // Leaving, and what a member may take back at any time.
                "/my/withdraw", "/api/v1/me", "/my/consents", "/api/v1/me/consents", "/marketing/*/*/unsubscribe",
                // Sent by itself while reading.
                "/popups/**", SiteBanners.SEEN_PATH, LinkOpens.PATH, BoardReadController.SEEN_PATH, "/notifications/read", "/notifications/read-all",
                "/api/v1/notifications/read-all", "/api/v1/notifications/*/open", "/api/v1/me/push/token");
    }
}
