package com.javaboard.controller.member;

import com.javaboard.controller.site.SitePage;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.ReauthRequired;
import com.javaboard.service.member.icon.MemberIconService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * The nickname icon box of the member page ({@link MemberIconService}): upload a picture or take it away, then back
 * to the page; a refused picture comes back as {@code iconError}. Not found while administrators have icons off.
 */
@SitePage
@ReauthRequired
@RequestMapping("/my/icon")
public class MyIconController {

    private static final String BACK = "redirect:" + MyPageController.EDIT;

    private final MemberIconService icons;

    public MyIconController(MemberIconService icons) {
        this.icons = icons;
    }

    @PostMapping
    public String upload(@AuthenticationPrincipal DatabaseUserPrincipal principal,
                         @RequestParam(value = "file", required = false) MultipartFile file, RedirectAttributes redirect) {
        requireEnabled();
        try {
            icons.upload(principal.getUserId(), file);
            return BACK + "?iconSaved#icon";
        } catch (BusinessException e) {
            redirect.addFlashAttribute("iconError", e.getMessage());
            return BACK + "#icon";
        }
    }

    @PostMapping("/delete")
    public String remove(@AuthenticationPrincipal DatabaseUserPrincipal principal) {
        requireEnabled();
        icons.remove(principal.getUserId());
        return BACK + "?iconRemoved#icon";
    }

    private void requireEnabled() {
        if (!icons.enabled()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }
}
