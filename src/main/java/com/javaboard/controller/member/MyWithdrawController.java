package com.javaboard.controller.member;

import com.javaboard.controller.FormErrors;
import com.javaboard.controller.site.SitePage;
import com.javaboard.dto.member.WithdrawForm;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.ReauthSession;
import com.javaboard.security.ReauthTarget;
import com.javaboard.service.member.MemberSelfService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;

/**
 * 회원 탈퇴 ({@code /my/withdraw}, {@code templates/my/withdraw.html}), reached by its link at the foot of 내 정보: it asks for
 * the password, every time and only once; an account without one confirms who they are first ({@link MyReauthPage}).
 * Withdrawing signs the member out and ends the session.
 */
@SitePage
@RequestMapping("/my/withdraw")
public class MyWithdrawController {

    private static final String VIEW = "my/withdraw";

    private final MemberSelfService memberSelfService;
    private final MyReauthPage reauthPage;

    public MyWithdrawController(MemberSelfService memberSelfService, MyReauthPage reauthPage) {
        this.memberSelfService = memberSelfService;
        this.reauthPage = reauthPage;
    }

    @GetMapping
    public String page(@AuthenticationPrincipal DatabaseUserPrincipal principal, Model model, HttpServletRequest request) {
        return show(principal, model, request);
    }

    @PostMapping
    public String withdraw(@AuthenticationPrincipal DatabaseUserPrincipal principal,
                           @Valid @ModelAttribute("withdrawForm") WithdrawForm form, BindingResult result, Model model,
                           Authentication authentication, HttpServletRequest request, HttpServletResponse response) {
        if (!memberSelfService.profile(principal.getUserId()).hasPassword() && !ReauthSession.confirmed(request, principal.getUserId())) {
            return "redirect:" + ReauthTarget.WITHDRAW.path("reauthExpired");
        }
        if (!result.hasErrors()) {
            try {
                memberSelfService.withdraw(principal.getUserId(), form, userId -> ReauthSession.confirmed(request, userId));
                // Signs out and ends the session (the session row is removed from the store).
                new SecurityContextLogoutHandler().logout(request, response, authentication);
                return "redirect:/login?withdrawn";
            } catch (BusinessException e) {
                FormErrors.reject(result, e);
            }
        }
        return show(principal, model, request);
    }

    private String show(DatabaseUserPrincipal principal, Model model, HttpServletRequest request) {
        var profile = memberSelfService.profile(principal.getUserId());
        if (!profile.hasPassword() && !ReauthSession.confirmed(request, principal.getUserId())) {
            return reauthPage.ask(principal.getUserId(), ReauthTarget.WITHDRAW, model);
        }
        model.addAttribute("profile", profile);
        if (!model.containsAttribute("withdrawForm")) {
            model.addAttribute("withdrawForm", new WithdrawForm());
        }
        return VIEW;
    }
}
