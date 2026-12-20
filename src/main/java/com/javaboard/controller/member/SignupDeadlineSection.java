package com.javaboard.controller.member;

import com.javaboard.service.member.UnverifiedMemberCleanup;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;

/**
 * 마이페이지 email verification notice: the day an unverified sign-up is cancelled ({@code signupCancelDate}, in the
 * service time zone), when it will be ({@link UnverifiedMemberCleanup}).
 */
@Component
public class SignupDeadlineSection implements MyHomeSection {

    private final UnverifiedMemberCleanup cleanup;
    private final DisplayTime displayTime;

    public SignupDeadlineSection(UnverifiedMemberCleanup cleanup, DisplayTime displayTime) {
        this.cleanup = cleanup;
        this.displayTime = displayTime;
    }

    @Override
    public void show(Long userId, Model model) {
        cleanup.cancelsAt(userId).ifPresent(at -> model.addAttribute("signupCancelDate", displayTime.formatDate(at)));
    }
}
