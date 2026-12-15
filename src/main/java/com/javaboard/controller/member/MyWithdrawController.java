package com.javaboard.controller.member;

import com.javaboard.controller.FormErrors;
import com.javaboard.controller.site.SitePage;
import com.javaboard.dto.member.WithdrawForm;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.ReauthRequired;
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
 * 회원 탈퇴 ({@code /my/withdraw}, {@code templates/my/withdraw.html}), reached by its button on 마이페이지: after
 * the member confirms who they are once more ({@link MyReauthPage}) it asks for the password (an account without one
 * goes on with that confirmation) and withdraws, which signs the member out and ends the session.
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

    @ReauthRequired(ReauthTarget.WITHDRAW)
    @PostMapping
    public String withdraw(@AuthenticationPrincipal DatabaseUserPrincipal principal,
                           @Valid @ModelAttribute("withdrawForm") WithdrawForm form, BindingResult result, Model model,
                           Authentication authentication, HttpServletRequest request, HttpServletResponse response) {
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
        if (!reauthPage.passed(principal, request, model, ReauthTarget.WITHDRAW)) {
            return MyReauthPage.VIEW;
        }
        model.addAttribute("profile", memberSelfService.profile(principal.getUserId()));
        if (!model.containsAttribute("withdrawForm")) {
            model.addAttribute("withdrawForm", new WithdrawForm());
        }
        return VIEW;
    }
}
