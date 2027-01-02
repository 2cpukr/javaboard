package com.javaboard.controller.member;

import com.javaboard.controller.site.SitePage;
import com.javaboard.dto.member.BioForm;
import com.javaboard.dto.member.SignatureForm;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.member.MemberBioService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.server.ResponseStatusException;

/**
 * The rows of 내 정보 ({@link MyInfoPage}) for what others read about the member: 자기소개 and 서명 ({@link MemberBioService}).
 * Empty text is allowed and shows nothing. They ask for no password: a text is easily put back. Not found while administrators have them off.
 */
@SitePage
@RequestMapping("/my")
public class MyTextsController {

    private final MyInfoPage page;
    private final MemberBioService bios;

    public MyTextsController(MyInfoPage page, MemberBioService bios) {
        this.page = page;
        this.bios = bios;
    }

    /** Saves the profile text and whether others see it. */
    @PostMapping("/bio")
    public String bio(@AuthenticationPrincipal DatabaseUserPrincipal principal,
                      @Valid @ModelAttribute("bioForm") BioForm form, BindingResult result,
                      HttpServletRequest request, Model model) {
        requireOn(bios.enabled());
        return page.save(result, principal, request, model, () -> bios.save(principal.getUserId(), form));
    }

    /** Saves the signature shown under the member's posts. */
    @PostMapping("/signature")
    public String signature(@AuthenticationPrincipal DatabaseUserPrincipal principal,
                            @Valid @ModelAttribute("signatureForm") SignatureForm form, BindingResult result,
                            HttpServletRequest request, Model model) {
        requireOn(bios.signaturesEnabled());
        return page.save(result, principal, request, model, () -> bios.saveSignature(principal.getUserId(), form));
    }

    private static void requireOn(boolean on) {
        if (!on) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }

    /** The stored texts ({@code bioForm}, {@code signatureForm}), each only while it is on. */
    @Component
    static class Section implements MyInfoSection {

        private final MemberBioService bios;

        Section(MemberBioService bios) {
            this.bios = bios;
        }

        @Override
        public void show(Long userId, Model model) {
            if (bios.enabled()) {
                MyInfoPage.form(model, "bioForm", () -> bios.form(userId));
                model.addAttribute("bioEditor", bios.editor((BioForm) model.getAttribute("bioForm")));
            }
            if (bios.signaturesEnabled()) {
                MyInfoPage.form(model, "signatureForm", () -> bios.signatureForm(userId));
            }
        }
    }
}
