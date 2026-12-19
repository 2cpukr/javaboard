package com.javaboard.service.giveaway;

import com.javaboard.domain.giveaway.Giveaway;
import com.javaboard.domain.giveaway.GiveawayEntry;
import com.javaboard.repository.giveaway.GiveawayEntryRepository;
import com.javaboard.service.member.MemberDataCleaner;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * A purged member's applications go (a winner's name leaves the post's list). Their own giveaways stay with their
 * posts, which outlive them and keep pointing at the empty former member.
 */
@Component
public class GiveawayMemberCleaner implements MemberDataCleaner {

    private final GiveawayEntryRepository entries;

    public GiveawayMemberCleaner(GiveawayEntryRepository entries) {
        this.entries = entries;
    }

    @Override
    public List<Class<?>> entities() {
        return List.of(GiveawayEntry.class, Giveaway.class);
    }

    @Override
    public void clean(Long userId) {
        entries.deleteByUser(userId);
    }
}
