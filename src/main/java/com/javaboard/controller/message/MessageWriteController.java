package com.javaboard.controller.message;

import com.javaboard.controller.FormErrors;
import com.javaboard.controller.site.SitePage;
import com.javaboard.dto.message.MessageForm;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.message.MessageQueryService;
import com.javaboard.service.message.MessageService;
import com.javaboard.service.message.MessageSettings;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/**
 * Writing a message ({@code templates/messages/write.html}) to one or more members by exact nickname: {@code to}
 * fills in a receiver (a post's author, the sender being answered) and {@code reply} the title of the message answered.
 */
@SitePage
@RequestMapping("/messages/write")
public class MessageWriteController {

    private static final String VIEW = "messages/write";

    private final MessageService messages;
    private final MessageQueryService queries;
    private final MessageSettings settings;

    public MessageWriteController(MessageService messages, MessageQueryService queries, MessageSettings settings) {
        this.messages = messages;
        this.queries = queries;
        this.settings = settings;
    }

    @GetMapping
    public String form(@AuthenticationPrincipal DatabaseUserPrincipal principal,
                       @RequestParam(required = false) String to, @RequestParam(required = false) Long reply,
                       Model model) {
        String title = reply == null ? null : queries.replyTitle(principal.getUserId(), reply);
        model.addAttribute("form", new MessageForm(to == null ? List.of() : List.of(to), title));
        return show(model);
    }

    @PostMapping
    public String send(@AuthenticationPrincipal DatabaseUserPrincipal principal,
                       @Valid @ModelAttribute("form") MessageForm form, BindingResult result, Model model) {
        if (!result.hasErrors()) {
            try {
                int sent = messages.send(principal.getUserId(), form);
                return "redirect:/messages/sent?sent=" + sent;
            } catch (BusinessException e) {
                FormErrors.reject(result, e);
            }
        }
        return show(model);
    }

    private String show(Model model) {
        model.addAttribute("maxRecipients", MessageForm.MAX_RECIPIENTS);
        model.addAttribute("dailyLimit", settings.dailyLimit());
        model.addAttribute("composeNotice", settings.composeNotice());
        return VIEW;
    }
}
