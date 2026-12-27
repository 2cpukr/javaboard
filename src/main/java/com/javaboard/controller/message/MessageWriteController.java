package com.javaboard.controller.message;

import com.javaboard.controller.FormErrors;
import com.javaboard.controller.site.SitePage;
import com.javaboard.dto.message.MessageForm;
import com.javaboard.dto.message.MessagePlace;
import com.javaboard.dto.message.MessageReply;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.message.MessagePhotos;
import com.javaboard.service.message.MessageService;
import com.javaboard.service.message.MessageSettings;
import com.javaboard.service.message.MessageWriting;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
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
 * fills in a receiver (a post's author, the sender being answered) and {@code reply} the title of the message answered,
 * which giving up goes back to, as it was opened ({@link MessagePlace}).
 */
@SitePage
@RequestMapping("/messages/write")
public class MessageWriteController {

    private static final String VIEW = "messages/write";

    private final MessageService messages;
    private final MessageWriting writing;
    private final MessageSettings settings;
    private final MessagePhotos photos;
    private final MessageAbout about;

    public MessageWriteController(MessageService messages, MessageWriting writing, MessageSettings settings,
                                  MessagePhotos photos, MessageAbout about) {
        this.about = about;
        this.photos = photos;
        this.messages = messages;
        this.writing = writing;
        this.settings = settings;
    }

    @GetMapping
    public String form(@AuthenticationPrincipal DatabaseUserPrincipal principal,
                       @RequestParam(required = false) String to, @RequestParam(required = false) Long reply,
                       @RequestParam(required = false) String board, @RequestParam(required = false) Long post,
                       @ModelAttribute("place") MessagePlace place, Authentication authentication, Model model) {
        messages.requireOpen(principal.getUserId());
        var answer = reply == null ? MessageReply.NONE : writing.reply(principal.getUserId(), reply);
        var title = reply == null ? about.title(authentication, principal.getUserId(), board, post) : answer.title();
        model.addAttribute("form", new MessageForm(to == null ? List.of() : List.of(to), title));
        return show(principal, reply, answer, model);
    }

    @PostMapping
    public String send(@AuthenticationPrincipal DatabaseUserPrincipal principal,
                       @Valid @ModelAttribute("form") MessageForm form, BindingResult result,
                       @RequestParam(required = false) Long reply, @ModelAttribute("place") MessagePlace place,
                       Model model) {
        if (!result.hasErrors()) {
            try {
                int sent = messages.send(principal.getUserId(), form);
                return "redirect:/messages/sent?sent=" + sent;
            } catch (BusinessException e) {
                FormErrors.reject(result, e);
            }
        }
        return show(principal, reply, answered(principal, reply), model);
    }

    /** The message answered, for a form shown again; nothing to quote once it is gone. */
    private MessageReply answered(DatabaseUserPrincipal principal, Long reply) {
        try {
            return reply == null ? MessageReply.NONE : writing.reply(principal.getUserId(), reply);
        } catch (BusinessException gone) {
            return MessageReply.NONE;
        }
    }

    /** {@code reply}, {@code quote}: the message answered and its text to put in; {@code recent}: receivers to pick, for a new message only. */
    private String show(DatabaseUserPrincipal principal, Long reply, MessageReply answer, Model model) {
        model.addAttribute("reply", reply);
        model.addAttribute("quote", answer.quote());
        model.addAttribute("recent", reply == null ? writing.recent(principal.getUserId()) : List.of());
        model.addAttribute("maxRecipients", MessageForm.MAX_RECIPIENTS);
        model.addAttribute("dailyLimit", settings.dailyLimit());
        model.addAttribute("composeNotice", settings.composeNotice());
        model.addAttribute("photoMax", photos.maxCount());
        model.addAttribute("photoMaxBytes", photos.maxBytes());
        model.addAttribute("photoMaxSize", photos.maxSize());
        return VIEW;
    }
}
