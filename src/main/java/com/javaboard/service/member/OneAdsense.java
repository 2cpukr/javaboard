package com.javaboard.service.member;

import com.javaboard.repository.member.UserProfileRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The member's choice to see only one AdSense unit on a page (user decision 2026-12-27; every unit until they choose so).
 * Pages read it with the account ({@link MemberCardService}). It changes nothing but the member's own screen, so no log
 * is kept of it.
 */
@Service
public class OneAdsense {

    private final UserProfileRepository profiles;

    public OneAdsense(UserProfileRepository profiles) {
        this.profiles = profiles;
    }

    @Transactional
    public void choose(Long userId, boolean one) {
        profiles.updateOneAdsense(userId, one);
    }
}
