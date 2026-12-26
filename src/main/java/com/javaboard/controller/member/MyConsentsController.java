package com.javaboard.controller.member;

import com.javaboard.controller.site.SitePage;
import com.javaboard.dto.member.OptionalConsentForm;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.member.MemberConsentService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;

/**
 * The row "소식 받기" of 내 정보 ({@link MyInfoPage}): the optional agreements administrators switched on
 * ({@link MemberConsentService}) and the ways to receive marketing information. Saved without the password, since
 * withdrawing must be as easy as agreeing.
 */
@SitePage
public class MyConsentsController {

    private final MyInfoPage page;
    private final MemberConsentService consents;

    public MyConsentsController(MyInfoPage page, MemberConsentService consents) {
        this.page = page;
        this.consents = consents;
    }

    /**
     * Keeps the checked agreements and withdraws the unchecked ones, where the member changed them; the page always sends the
     * ways, none checked = none.
     */
    @PostMapping("/my/consents")
    public String update(@AuthenticationPrincipal DatabaseUserPrincipal principal,
                         @Valid @ModelAttribute OptionalConsentForm form, BindingResult result,
                         HttpServletRequest request, Model model) {
        if (result.hasErrors()) {
            model.addAttribute("consentError", result.getAllErrors().getFirst().getDefaultMessage());
        }
        return page.save(result, principal, request, model,
                () -> consents.updateOptional(principal.getUserId(), form));
    }

    /** The agreements with the member's answers ({@code consents}). */
    @Component
    static class Section implements MyInfoSection {

        private final MemberConsentService consents;

        Section(MemberConsentService consents) {
            this.consents = consents;
        }

        @Override
        public void show(Long userId, Model model) {
            model.addAttribute("consents", consents.optional(userId));
        }
    }
}
