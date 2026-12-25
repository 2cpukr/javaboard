package com.javaboard.controller.point;

import com.javaboard.controller.FormErrors;
import com.javaboard.controller.site.SitePage;
import com.javaboard.dto.common.AccountRules;
import com.javaboard.dto.common.NameCheck;
import com.javaboard.dto.point.PointGiftForm;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.point.PointQueryService;
import com.javaboard.service.point.gift.PointGiftService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * 포인트 선물하기 ({@code /my/points/gift}, members only, 404 while gifting or the point system is off): the giver's
 * balance and the rules, a form by nickname (filled in from a name's member menu), and back to 내 포인트 when sent.
 */
@SitePage
@RequestMapping(PointGiftController.PATH)
public class PointGiftController {

    public static final String PATH = "/my/points/gift";
    private static final String VIEW = "my/point-gift";

    private final PointGiftService gifts;
    private final PointQueryService points;

    public PointGiftController(PointGiftService gifts, PointQueryService points) {
        this.gifts = gifts;
        this.points = points;
    }

    @GetMapping
    public String form(@AuthenticationPrincipal DatabaseUserPrincipal principal,
                       @RequestParam(required = false) String to, Model model) {
        gifts.requireOpen();
        var form = new PointGiftForm();
        form.setNickname(to);
        model.addAttribute("giftForm", form);
        return show(principal, model);
    }

    /** Whether the member may give to this nickname, asked before the form is sent; the reason is the form's own. */
    @GetMapping("/check")
    @ResponseBody
    public NameCheck check(@AuthenticationPrincipal DatabaseUserPrincipal principal, @RequestParam String nickname) {
        return NameCheck.of(() -> gifts.requireReceiver(principal.getUserId(), AccountRules.normalizeNickname(nickname)));
    }

    @PostMapping
    public String give(@AuthenticationPrincipal DatabaseUserPrincipal principal,
                       @Valid @ModelAttribute("giftForm") PointGiftForm form, BindingResult result, Model model,
                       RedirectAttributes redirect) {
        gifts.requireOpen();
        if (!result.hasErrors()) {
            try {
                var gift = gifts.give(principal.getUserId(), form.getNickname(), form.getPoints(), form.getMessage());
                // Plain values: the flash goes through the stored session.
                redirect.addFlashAttribute("giftedTo", gift.nickname());
                redirect.addFlashAttribute("giftedPoints", gift.points());
                return "redirect:/my/points";
            } catch (BusinessException e) {
                FormErrors.reject(result, e);
            }
        }
        return show(principal, model);
    }

    private String show(DatabaseUserPrincipal principal, Model model) {
        model.addAttribute("rules", gifts.requireOpen());
        model.addAttribute("balance", points.balance(principal.getUserId()).orElse(0L));
        model.addAttribute("giftsLeft", gifts.giftsLeft(principal.getUserId()));
        return VIEW;
    }
}
