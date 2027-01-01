package com.javaboard.controller.member;

import com.javaboard.controller.site.SitePage;
import com.javaboard.dto.member.EmailForm;
import com.javaboard.dto.member.NewPasswordForm;
import com.javaboard.dto.member.NicknameForm;
import com.javaboard.dto.member.UsernameForm;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.ReauthRequired;
import com.javaboard.security.ReauthSession;
import com.javaboard.security.SessionSignIn;
import com.javaboard.service.app.UsernameChange;
import com.javaboard.service.member.MemberEmailCheck;
import com.javaboard.service.member.MemberSelfService;
import com.javaboard.service.member.verification.EmailVerificationService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Optional;

/**
 * The rows of 내 정보 ({@link MyInfoPage}) that change the account: the nickname, the email, the password and, once, a
 * username generated at SNS sign-up. Each saves only its own value, so one that no longer fits today's rules (a nickname
 * longer than the limit) does not stand in the way of the others. The nickname asks for no password: it is what others
 * read of the member, not what signs in.
 */
@SitePage
@RequestMapping("/my")
public class MyProfileController {

    private final MyInfoPage page;
    private final MemberSelfService members;
    private final MemberEmailCheck emailCheck;
    private final EmailVerificationService verification;
    private final UsernameChange usernameChange;
    private final SessionSignIn sessionSignIn;

    public MyProfileController(MyInfoPage page, MemberSelfService members, MemberEmailCheck emailCheck,
                               EmailVerificationService verification, UsernameChange usernameChange, SessionSignIn sessionSignIn) {
        this.page = page;
        this.members = members;
        this.emailCheck = emailCheck;
        this.verification = verification;
        this.usernameChange = usernameChange;
        this.sessionSignIn = sessionSignIn;
    }

    @PostMapping("/nickname")
    public String nickname(@AuthenticationPrincipal DatabaseUserPrincipal principal,
                           @Valid @ModelAttribute("nicknameForm") NicknameForm form, BindingResult result,
                           HttpServletRequest request, Model model) {
        return page.save(result, principal, request, model, () -> members.changeNickname(principal.getUserId(), form.getNickname()));
    }

    @ReauthRequired
    @PostMapping("/email")
    public String email(@AuthenticationPrincipal DatabaseUserPrincipal principal,
                        @Valid @ModelAttribute("emailForm") EmailForm form, BindingResult result,
                        HttpServletRequest request, Model model, RedirectAttributes back) {
        return page.saveAnd(result, principal, request, model, () -> {
            var userId = principal.getUserId();
            emailCheck.requireTakesMail(userId, form.getEmail());
            var mailed = change(principal, form.getEmail(), null, request) ? verification.mailedTo(userId) : Optional.<Boolean>empty();
            if (mailed.orElse(false)) {
                return EmailVerificationController.SENT_TO_NEW;
            }
            if (mailed.isPresent()) {
                back.addFlashAttribute(EmailVerificationController.REFUSED, EmailVerificationService.DAILY);
            }
            return MyInfoPage.SAVED;
        });
    }

    @ReauthRequired
    @PostMapping("/password")
    public String password(@AuthenticationPrincipal DatabaseUserPrincipal principal,
                           @Valid @ModelAttribute("passwordForm") NewPasswordForm form, BindingResult result,
                           HttpServletRequest request, Model model) {
        return page.save(result, principal, request, model, () -> change(principal, null, form.getNewPassword(), request));
    }

    @ReauthRequired
    @PostMapping("/username")
    public String username(@AuthenticationPrincipal DatabaseUserPrincipal principal,
                           @Valid @ModelAttribute("usernameForm") UsernameForm form, BindingResult result,
                           HttpServletRequest request, HttpServletResponse response, Model model) {
        return page.save(result, principal, request, model, () -> {
            usernameChange.onWeb(principal.getUserId(), form.getUsername(), request.getSession().getId());
            // The session's sign-in carries the username; show the new one from now on.
            sessionSignIn.refresh(request, response, principal.getUserId());
        });
    }

    private boolean change(DatabaseUserPrincipal principal, String email, String newPassword, HttpServletRequest request) {
        return members.updateProfile(principal.getUserId(), email, newPassword,
                userId -> ReauthSession.confirmed(request, userId));
    }
}
