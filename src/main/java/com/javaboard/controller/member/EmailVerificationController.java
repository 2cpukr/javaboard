package com.javaboard.controller.member;

import com.javaboard.controller.site.SitePage;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.ReauthTarget;
import com.javaboard.service.member.verification.EmailVerificationService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Email verification: the mailed link opens a page whose button confirms it (a POST, so mail scanners opening the
 * link verify nothing), open to everyone since the link is the proof; signed-in members ask for the mail again from
 * the notice on 마이페이지 and 내 정보 ({@code fragments/my :: emailNotice}) and stay on that page.
 */
@SitePage
public class EmailVerificationController {

    private final EmailVerificationService verification;

    public EmailVerificationController(EmailVerificationService verification) {
        this.verification = verification;
    }

    @GetMapping(EmailVerificationService.PATH)
    public String page(@RequestParam(required = false) String token, Model model) {
        model.addAttribute("token", token);
        model.addAttribute("linkValid", verification.valid(token));
        return "verify-email";
    }

    @PostMapping(EmailVerificationService.PATH)
    public String verify(@RequestParam(required = false) String token, Model model) {
        try {
            verification.verify(token);
        } catch (BusinessException e) {
            model.addAttribute("linkValid", false);
            return "verify-email";
        }
        return "redirect:" + EmailVerificationService.PATH + "?done";
    }

    @PostMapping("/my/email-verification")
    public String resend(@AuthenticationPrincipal DatabaseUserPrincipal principal,
                         @RequestParam(defaultValue = "false") boolean home) {
        var page = "redirect:" + (home ? "/my" : ReauthTarget.PAGE);
        try {
            verification.resend(principal.getUserId());
        } catch (BusinessException e) {
            return page + "?verificationRefused=" + (e.getMessage().equals(EmailVerificationService.DAILY)
                    ? "daily" : e.getMessage().equals(EmailVerificationService.WAIT) ? "wait" : "none");
        }
        return page + "?verificationSent";
    }
}
