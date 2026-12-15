package com.javaboard.controller.member;

import com.javaboard.service.member.signin.SignInHistory;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;

/** 마이페이지 "최근 로그인 기록": the member's recent sign-ins and failed attempts ({@code signIns}). */
@Component
public class SignInHistorySection implements MyHomeSection {

    private final SignInHistory signIns;

    public SignInHistorySection(SignInHistory signIns) {
        this.signIns = signIns;
    }

    @Override
    public void show(Long userId, Model model) {
        model.addAttribute("signIns", signIns.recent(userId));
    }
}
