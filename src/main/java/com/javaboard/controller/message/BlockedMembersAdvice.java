package com.javaboard.controller.message;

import com.javaboard.controller.site.SitePage;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.message.BlockedMembers;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import java.util.Set;

/**
 * The public ids of the members the signed-in account blocked ({@code blockedKeys}, {@link BlockedMembers}): site
 * pages name them "차단한 회원" ({@code fragments/member :: name}, {@code :: plain}) and cover their posts and
 * comments. Empty for visitors.
 */
@ControllerAdvice(annotations = SitePage.class)
public class BlockedMembersAdvice {

    private final BlockedMembers blockedMembers;

    public BlockedMembersAdvice(BlockedMembers blockedMembers) {
        this.blockedMembers = blockedMembers;
    }

    @ModelAttribute("blockedKeys")
    public Set<String> blockedKeys(Authentication authentication) {
        return blockedMembers.keysOf(authentication != null
                && authentication.getPrincipal() instanceof DatabaseUserPrincipal principal ? principal.getUserId() : null);
    }
}
