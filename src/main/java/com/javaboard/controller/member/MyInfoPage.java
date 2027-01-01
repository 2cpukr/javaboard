package com.javaboard.controller.member;

import com.javaboard.controller.FormErrors;
import com.javaboard.dto.member.EmailForm;
import com.javaboard.dto.member.MemberProfileView;
import com.javaboard.dto.member.NewPasswordForm;
import com.javaboard.dto.member.NicknameForm;
import com.javaboard.dto.member.UsernameForm;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.ReauthRequiredInterceptor;
import com.javaboard.security.ReauthSession;
import com.javaboard.security.ReauthTarget;
import com.javaboard.service.member.MemberSelfService;
import com.javaboard.service.member.UnverifiedMemberCleanup;
import com.javaboard.service.member.verification.EmailVerificationService;
import com.javaboard.service.member.verification.MemberMailBounces;
import com.javaboard.service.settings.DisplayTime;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.MutablePropertyValues;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 내 정보 ({@code /my/profile}, {@code templates/my/info.html}): one row for each thing of the account. "변경" opens the row's
 * form in its place ({@code ?edit=<row>}, {@code site-ui/my-info.js}) and saves it alone; the first save of what
 * signs in (username, email, password, SNS) asks for the password, and for a while the next ones do not ({@link ReauthRequiredInterceptor}). An account without a password is
 * asked on a page of its own before the form opens ({@link MyReauthPage}). The lines among them lead to other pages
 * ({@link MyInfoLine}). The controllers of the rows save through {@link #save}.
 */
@Component
public class MyInfoPage {

    static final String VIEW = "my/info";
    static final String SAVED = "redirect:" + ReauthTarget.PAGE + "?saved";

    private final MemberSelfService members;
    private final EmailVerificationService verification;
    private final MemberMailBounces bounces;
    private final UnverifiedMemberCleanup cleanup;
    private final DisplayTime displayTime;
    private final MyReauthPage reauth;
    private final List<MyInfoSection> sections;
    private final List<MyInfoLine> lines;

    public MyInfoPage(MemberSelfService members, EmailVerificationService verification, MemberMailBounces bounces, UnverifiedMemberCleanup cleanup,
                      DisplayTime displayTime, MyReauthPage reauth, List<MyInfoSection> sections, List<MyInfoLine> lines) {
        this.members = members;
        this.verification = verification;
        this.bounces = bounces;
        this.cleanup = cleanup;
        this.displayTime = displayTime;
        this.reauth = reauth;
        this.sections = sections;
        this.lines = lines;
    }

    /** What 마이페이지 shows of it: the account, the lines and the notice of an email not verified yet. */
    void summary(Long userId, Model model) {
        summary(userId, members.profile(userId), model, true);
    }

    private void summary(Long userId, MemberProfileView profile, Model model, boolean firstPage) {
        model.addAttribute("profile", profile);
        model.addAttribute("profileLines", lines(userId, true, firstPage));
        model.addAttribute("accountLines", lines(userId, false, firstPage));
        boolean pending = verification.pending(userId);
        model.addAttribute("emailVerificationPending", pending);
        if (pending) {
            bounces.notice(userId).ifPresent(notice -> model.addAttribute("emailBounce", notice));
        }
        cleanup.cancelsAt(userId).ifPresent(at -> model.addAttribute("signupCancelDate", displayTime.formatDate(at)));
    }

    private List<MyInfoLine.Line> lines(Long userId, boolean profile, boolean firstPage) {
        return lines.stream().filter(line -> line.profile() == profile && (firstPage || !line.ownBox()))
                .flatMap(line -> line.of(userId).stream()).toList();
    }

    /** The page with the row open that the request names, if any. */
    String show(DatabaseUserPrincipal principal, HttpServletRequest request, Model model) {
        var userId = principal.getUserId();
        var profile = members.profile(userId);
        var row = request.getParameter(ReauthTarget.ROW);
        boolean confirmed = ReauthSession.confirmed(request, userId);
        if (!profile.hasPassword() && !confirmed) {
            var asked = ReauthTarget.find(row).filter(target -> target != ReauthTarget.INFO);
            if (asked.isPresent()) {
                return reauth.ask(userId, asked.get(), model);
            }
        }
        summary(userId, profile, model, false);
        model.addAttribute("edit", row);
        model.addAttribute("confirmed", confirmed);
        form(model, "usernameForm", UsernameForm::new);
        form(model, "nicknameForm", () -> new NicknameForm(profile.nickname()));
        form(model, "emailForm", () -> new EmailForm(profile.email()));
        form(model, "passwordForm", NewPasswordForm::new);
        sections.forEach(section -> section.show(userId, model));
        return VIEW;
    }

    /** Puts a row's form with what is stored into the model, unless it was just sent or its password was wrong: it keeps what was typed. */
    static void form(Model model, String name, Supplier<Object> stored) {
        if (model.containsAttribute(name)) {
            return;
        }
        var form = stored.get();
        if (model.getAttribute(ReauthRequiredInterceptor.TYPED) instanceof Map<?, ?> typed) {
            new WebDataBinder(form).bind(new MutablePropertyValues(typed));
        }
        model.addAttribute(name, form);
    }

    /** Runs a row's change when its form is right; the row of a refused one stays open with what was typed and why. */
    String save(BindingResult result, DatabaseUserPrincipal principal, HttpServletRequest request, Model model, Runnable change) {
        return saveAnd(result, principal, request, model, () -> {
            change.run();
            return SAVED;
        });
    }

    /** {@link #save} that says itself what became of the change: it returns where to go once it is done. */
    String saveAnd(BindingResult result, DatabaseUserPrincipal principal, HttpServletRequest request, Model model, Supplier<String> change) {
        if (!result.hasErrors()) {
            try {
                return change.get();
            } catch (BusinessException e) {
                FormErrors.reject(result, e);
            }
        }
        return show(principal, request, model);
    }
}
