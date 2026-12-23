package com.javaboard.service.collection.site;

import com.javaboard.dto.collection.SiteCollectionPostNote;
import com.javaboard.repository.collection.SiteCollectionRepository;
import com.javaboard.repository.collection.SiteCollectionTakedownRepository;
import com.javaboard.service.board.BoardDirectory;
import com.javaboard.service.collection.SiteCollectionSwitch;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/** What an author's own post page says about site collections ({@code @siteCollectionNote}). */
@Component("siteCollectionNote")
public class SiteCollectionNote {

    private final SiteCollectionSwitch siteSwitch;
    private final BoardDirectory boards;
    private final SiteCollectionRepository collections;
    private final SiteCollectionTakedownRepository takedowns;

    public SiteCollectionNote(SiteCollectionSwitch siteSwitch, BoardDirectory boards, SiteCollectionRepository collections,
                              SiteCollectionTakedownRepository takedowns) {
        this.siteSwitch = siteSwitch;
        this.boards = boards;
        this.collections = collections;
        this.takedowns = takedowns;
    }

    /** {@code null} for a post in none and not taken down. */
    @Transactional(readOnly = true)
    public SiteCollectionPostNote of(String boardCode, Long articleId) {
        if (!siteSwitch.enabled() || boards.byCode(boardCode).filter(board -> board.collection()).isEmpty()) {
            return null;
        }
        if (takedowns.isDown(articleId)) {
            return new SiteCollectionPostNote(null, null, true);
        }
        var holding = collections.findHolding(articleId);
        // An open one first: its page can be shown.
        var named = holding.stream().filter(site -> site.getCollection().isOpen()).findFirst();
        return named.or(() -> holding.stream().findFirst()).map(site -> new SiteCollectionPostNote(site.getTitle(),
                Optional.of(site).filter(shown -> shown.getCollection().isOpen()).map(shown -> shown.path()).orElse(null),
                false)).orElse(null);
    }
}
