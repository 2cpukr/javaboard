package com.javaboard.service.linksummary;

import com.javaboard.repository.member.UserProfileRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * "요약 있는 것만" over "오늘의 링크" as each member left it (user decision 2027-01-01), kept with the member like the check
 * buttons over a board's list ({@code ListChoices}); off at first.
 */
@Service
public class TodayLinkChoice {

    private final UserProfileRepository profiles;

    TodayLinkChoice(UserProfileRepository profiles) {
        this.profiles = profiles;
    }

    /** Whether the member left it on. */
    @Transactional(readOnly = true)
    public boolean of(Long userId) {
        return profiles.findLinksToldOnly(userId).orElse(false);
    }

    @Transactional
    public void keep(Long userId, boolean told) {
        profiles.updateLinksToldOnly(userId, told);
    }
}
