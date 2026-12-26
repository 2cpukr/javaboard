package com.javaboard.controller.member;

import com.javaboard.controller.site.SitePage;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.ReauthTarget;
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
 * The row "닉네임 아이콘" of 내 정보 ({@link MyInfoPage}, {@link MemberIconService}): upload a picture or take it away; a
 * refused picture comes back to the row as {@code iconError}. It asks
 * for no password: a picture is easily put back. Not found while administrators have icons off.
 */
@SitePage
@RequestMapping("/my/icon")
public class MyIconController {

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
            return MyInfoPage.SAVED;
        } catch (BusinessException e) {
            redirect.addFlashAttribute("iconError", e.getMessage());
            return "redirect:" + ReauthTarget.PAGE + "?" + ReauthTarget.ROW + "=icon";
        }
    }

    @PostMapping("/delete")
    public String remove(@AuthenticationPrincipal DatabaseUserPrincipal principal) {
        requireEnabled();
        icons.remove(principal.getUserId());
        return MyInfoPage.SAVED;
    }

    private void requireEnabled() {
        if (!icons.enabled()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }
}
