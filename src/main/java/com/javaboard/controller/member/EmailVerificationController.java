package com.javaboard.controller.member;

import com.javaboard.controller.site.SitePage;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.ReauthTarget;
import com.javaboard.service.member.verification.EmailVerificationService;
import com.javaboard.service.member.verification.MemberMailBounces;
import com.javaboard.service.member.MemberEmailCheck;
import com.javaboard.dto.member.EmailForm;
import jakarta.validation.Valid;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/**
 * Email verification: the mailed link opens a page whose button confirms it (a POST, so mail scanners opening the
 * link verify nothing), open to everyone since the link is the proof; signed-in members ask for the mail again from
 * the notice on 마이페이지 and 내 정보 ({@code fragments/my :: emailNotice}) and stay on that page.
 */
@SitePage
public class EmailVerificationController {

    /** 내 정보 after the email was changed there and its mail went out. */
    static final String SENT_TO_NEW = "redirect:" + ReauthTarget.PAGE + "?verificationSent=new";
    /** Why no mail goes out (flash), until something else is done about it. */
    static final String REFUSED = "verificationRefused";
    /** From when the mail may go again (flash), a short note: the last one is on its way. */
    private static final String WAIT = "verificationWait";

    private final EmailVerificationService verification;
    private final MemberMailBounces bounces;
    private final MemberEmailCheck emailCheck;

    public EmailVerificationController(EmailVerificationService verification, MemberMailBounces bounces,
                                       MemberEmailCheck emailCheck) {
        this.verification = verification;
        this.bounces = bounces;
        this.emailCheck = emailCheck;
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
                         @RequestParam(defaultValue = "false") boolean home, RedirectAttributes back) {
        var page = "redirect:" + (home ? "/my" : ReauthTarget.PAGE);
        try {
            verification.resend(principal.getUserId());
        } catch (BusinessException e) {
            boolean lasting = List.of(EmailVerificationService.DAILY, EmailVerificationService.NOT_NEEDED).contains(e.getMessage());
            back.addFlashAttribute(lasting ? REFUSED : WAIT, e.getMessage());
            return page;
        }
        return page + "?verificationSent";
    }

    /** The address put right in the notice of a mail that came back ({@link MemberMailBounces#fix}). */
    @PostMapping("/my/email-verification/address")
    public String fix(@AuthenticationPrincipal DatabaseUserPrincipal principal, @Valid @ModelAttribute EmailForm form,
                      BindingResult result, @RequestParam(defaultValue = "false") boolean home, RedirectAttributes back) {
        var page = "redirect:" + (home ? "/my" : ReauthTarget.PAGE);
        String wrong = null;
        if (result.hasErrors()) {
            wrong = result.getAllErrors().getFirst().getDefaultMessage();
        } else {
            try {
                emailCheck.requireTakesMail(principal.getUserId(), form.getEmail());
                bounces.fix(principal.getUserId(), form.getEmail());
            } catch (BusinessException e) {
                wrong = e.getMessage();
            }
        }
        if (wrong == null) {
            return page + "?verificationSent";
        }
        back.addFlashAttribute("emailFixWrong", wrong);
        back.addFlashAttribute("emailFixTyped", form.getEmail());
        return page;
    }
}
