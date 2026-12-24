package com.javaboard.controller.point;

import com.javaboard.controller.site.SitePage;
import com.javaboard.repository.member.SessionAccount;
import com.javaboard.security.CheckedAccount;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.point.PointSettings;
import com.javaboard.service.point.PointQueryService;
import com.javaboard.service.point.gift.PointGiftSettings;
import org.springframework.security.core.Authentication;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import java.util.Optional;

/**
 * For signed-in members on site pages while the point system is on: their points ({@code memberPoints}), and whether
 * they may gift points ({@code pointGifts}, for the member menu's "포인트 선물하기", read once per page).
 */
@ControllerAdvice(annotations = SitePage.class)
public class PointAdvice {

    private final PointSettings settings;
    private final PointGiftSettings gifts;
    private final PointQueryService points;

    public PointAdvice(PointSettings settings, PointGiftSettings gifts, PointQueryService points) {
        this.settings = settings;
        this.gifts = gifts;
        this.points = points;
    }

    @ModelAttribute
    public void points(Authentication authentication, Model model) {
        if (authentication != null && authentication.getPrincipal() instanceof DatabaseUserPrincipal principal
                && settings.enabled()) {
            balance(principal.getUserId()).ifPresent(balance -> model.addAttribute("memberPoints", balance));
            if (gifts.open()) {
                model.addAttribute("pointGifts", true);
            }
        }
    }

    /** The member's points; empty while the point system is off. */
    Optional<Long> balance(Long userId) {
        // The session check already read the member's row (CheckedAccount); the app and others ask for it.
        return !settings.enabled() ? Optional.empty()
                : CheckedAccount.countersOf(userId).map(SessionAccount.Counters::points).or(() -> points.balance(userId));
    }
}
