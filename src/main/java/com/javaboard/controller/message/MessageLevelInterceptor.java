package com.javaboard.controller.message;

import com.javaboard.security.CheckedAccount;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.member.level.MemberLevelGuard;
import com.javaboard.service.member.level.MemberLevels;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Level-1 members, treated like visitors, may not open messages at all (user decision 2026-12-20): the message
 * pages ({@code /messages/**}) and the app's ({@code /api/v1/messages}, not member blocking) answer 403 "이용이 제한된
 * 회원입니다." — in the message window ({@code MessageErrorAdvice}) or as the app's problem answer. The level is the one
 * this request's sign-in check read ({@link CheckedAccount}), so no extra query.
 */
@Component
public class MessageLevelInterceptor implements HandlerInterceptor {

    private final MemberLevelGuard levels;

    public MessageLevelInterceptor(MemberLevelGuard levels) {
        this.levels = levels;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof DatabaseUserPrincipal principal
                && principal.getAdminUserId() == null) {
            var restricted = CheckedAccount.of(principal.getUserId())
                    .map(account -> account.memberLevel() <= MemberLevels.VISITOR);
            if (restricted.orElseGet(() -> levels.restricted(principal.getUserId()))) {
                levels.requireMember(null);
            }
        }
        return true;
    }
}
