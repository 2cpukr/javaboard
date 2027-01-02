package com.javaboard.service.collection.site;

import com.javaboard.dto.collection.SiteCollectionPostNote;
import com.javaboard.repository.collection.SiteCollectionRepository;
import com.javaboard.repository.collection.SiteCollectionTakedownRepository;
import com.javaboard.service.board.BoardDirectory;
import com.javaboard.service.collection.SiteCollectionSwitch;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.javaboard.domain.collection.SiteCollection;

/** What an author's own post page says about the site's 모음 ({@code @siteCollectionNote}). */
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

    /** {@code null} for a post not in it and not taken down. */
    @Transactional(readOnly = true)
    public SiteCollectionPostNote of(String boardCode, Long articleId) {
        if (!siteSwitch.enabled() || boards.byCode(boardCode).filter(board -> board.collection()).isEmpty()) {
            return null;
        }
        if (takedowns.isDown(articleId)) {
            return new SiteCollectionPostNote(null, null, true);
        }
        return collections.holds(articleId) ? collections.find().map(site -> new SiteCollectionPostNote(site.getTitle(),
                site.getCollection().isOpen() ? SiteCollection.PATH : null, false)).orElse(null) : null;
    }
}
