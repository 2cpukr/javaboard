package com.javaboard.service.app;

import com.javaboard.dto.app.AppMemberView;
import com.javaboard.service.member.MemberCardService;
import com.javaboard.service.member.UnverifiedMemberCleanup;
import com.javaboard.service.member.level.MemberLevels;
import com.javaboard.service.member.verification.EmailVerificationService;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.stereotype.Service;

import java.util.Optional;

/** Who is signed in to the app ({@link AppMemberView}), told at each sign-in and whenever the app starts. */
@Service
public class AppMembers {

    private final MemberCardService cards;
    private final EmailVerificationService verification;
    private final UnverifiedMemberCleanup cleanup;
    private final DisplayTime displayTime;

    public AppMembers(MemberCardService cards, EmailVerificationService verification, UnverifiedMemberCleanup cleanup,
                      DisplayTime displayTime) {
        this.cards = cards;
        this.verification = verification;
        this.cleanup = cleanup;
        this.displayTime = displayTime;
    }

    /** Empty when the account no longer exists. */
    public Optional<AppMemberView> of(Long userId) {
        // Only a member kept at level 1 can be waiting for the email, so it costs nobody else a query.
        return cards.card(userId, false).map(card -> new AppMemberView(card,
                card.level() == MemberLevels.VISITOR ? unverified(userId) : null));
    }

    private AppMemberView.Unverified unverified(Long userId) {
        return verification.awaited(userId).map(email -> new AppMemberView.Unverified(email,
                cleanup.cancelsAt(userId).map(displayTime::formatDate).orElse(null))).orElse(null);
    }
}
