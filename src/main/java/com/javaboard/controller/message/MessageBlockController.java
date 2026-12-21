package com.javaboard.controller.message;

import com.javaboard.controller.FormErrors;
import com.javaboard.controller.site.SitePage;
import com.javaboard.dto.message.BlockForm;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.message.BlockLimits;
import com.javaboard.service.message.MessageBlockService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * 차단 관리 on the member page ({@code /my/blocks}, {@code templates/my/blocks.html}): the members the viewer blocked
 * (no messages either way, their posts and comments covered), block by nickname (also from a received message, which
 * {@code message} brings back to) while the viewer may block ({@code blockAllowed}; the block rules are shown), and unblock (at its cost:
 * some days after blocking, some points; {@code unblockCost}). It started with messages only, so it lives with them in code.
 */
@SitePage
@RequestMapping("/my/blocks")
public class MessageBlockController {

    private static final String VIEW = "my/blocks";

    private final MessageBlockService blocks;
    private final BlockLimits limits;

    public MessageBlockController(MessageBlockService blocks, BlockLimits limits) {
        this.blocks = blocks;
        this.limits = limits;
    }

    @GetMapping
    public String list(@AuthenticationPrincipal DatabaseUserPrincipal principal,
                       @RequestParam(required = false) String nickname, Model model) {
        var form = new BlockForm();
        // From a name's member menu ("차단하기"): the nickname filled in, blocked only when the form is sent.
        form.setNickname(nickname);
        model.addAttribute("blockForm", form);
        return show(principal, model);
    }

    @PostMapping
    public String block(@AuthenticationPrincipal DatabaseUserPrincipal principal,
                        @Valid @ModelAttribute("blockForm") BlockForm form, BindingResult result,
                        @RequestParam(required = false) Long message, Model model) {
        if (!result.hasErrors()) {
            try {
                blocks.block(principal.getUserId(), form.getNickname(), form.getReason());
                return message != null ? "redirect:/messages/" + message + "?blocked" : "redirect:/my/blocks?blocked";
            } catch (BusinessException e) {
                FormErrors.reject(result, e);
            }
        }
        return show(principal, model);
    }

    /** Unblocks the member with this public id (pages never carry the numeric id). */
    @PostMapping("/{member}/delete")
    public String unblock(@AuthenticationPrincipal DatabaseUserPrincipal principal, @PathVariable String member,
                          @RequestParam(required = false) Long message, Model model) {
        try {
            blocks.unblock(principal.getUserId(), member);
        } catch (BusinessException e) {
            // Too soon after blocking, or too few points: the block list says why.
            model.addAttribute("blockForm", new BlockForm());
            model.addAttribute("unblockError", e.getMessage());
            return show(principal, model);
        }
        return message != null ? "redirect:/messages/" + message + "?unblocked" : "redirect:/my/blocks?unblocked";
    }

    private String show(DatabaseUserPrincipal principal, Model model) {
        model.addAttribute("blocks", blocks.blocked(principal.getUserId()));
        model.addAttribute("blockRules", limits.ruleLines());
        model.addAttribute("unblockCost", limits.unblockCost());
        return VIEW;
    }
}
