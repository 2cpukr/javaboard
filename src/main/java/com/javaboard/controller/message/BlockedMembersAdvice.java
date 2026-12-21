package com.javaboard.controller.message;

import com.javaboard.controller.site.SitePage;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.message.BlockLimits;
import com.javaboard.service.message.BlockedMembers;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import java.util.Set;

/**
 * The public ids of the members the signed-in account blocked ({@code blockedKeys}, {@link BlockedMembers}): site
 * pages name them "차단한 회원" ({@code fragments/member :: name}, {@code :: plain}) and cover their posts and
 * comments. Empty for visitors. Also whether the account may block anyone now ({@code blockAllowed}, {@link BlockLimits};
 * the member menu offers "차단하기" only then) and whom nobody may block ({@code unblockableKeys}, administrators).
 */
@ControllerAdvice(annotations = SitePage.class)
public class BlockedMembersAdvice {

    private final BlockedMembers blockedMembers;
    private final BlockLimits blockLimits;

    public BlockedMembersAdvice(BlockedMembers blockedMembers, BlockLimits blockLimits) {
        this.blockedMembers = blockedMembers;
        this.blockLimits = blockLimits;
    }

    @ModelAttribute("blockedKeys")
    public Set<String> blockedKeys(Authentication authentication) {
        return blockedMembers.keysOf(userId(authentication));
    }

    @ModelAttribute("blockAllowed")
    public boolean blockAllowed(Authentication authentication) {
        return blockLimits.allows(userId(authentication));
    }

    @ModelAttribute("unblockableKeys")
    public Set<String> unblockableKeys(Authentication authentication) {
        return userId(authentication) == null ? Set.of() : blockLimits.unblockable();
    }

    private static Long userId(Authentication authentication) {
        return authentication != null && authentication.getPrincipal() instanceof DatabaseUserPrincipal principal
                ? principal.getUserId() : null;
    }
}
