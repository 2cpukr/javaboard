package com.javaboard.service.collection;

import com.javaboard.repository.collection.PostCollectionImageRepository;
import com.javaboard.service.system.JobLabel;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

/** Removes collections' pictures nobody needs: footer pictures never saved after a day, and a purged member's. */
@Component
class CollectionImageCleaner {

    /** A member is being purged: their collection's pictures go with their files. */
    record MemberGone(Long memberId) {
    }

    static final Duration LOOSE_FOR = Duration.ofDays(1);

    private final PostCollectionImageRepository images;
    private final CollectionImages collectionImages;

    CollectionImageCleaner(PostCollectionImageRepository images, CollectionImages collectionImages) {
        this.images = images;
        this.collectionImages = collectionImages;
    }

    @JobLabel("안 쓰는 글 모음 그림 지우기")
    @Scheduled(fixedDelayString = "${javaboard.editor.cleanup-interval:1h}")
    @Transactional
    public void removeLoose() {
        collectionImages.delete(images.findUnusedBefore(Instant.now().minus(LOOSE_FOR)));
    }

    @EventListener
    void onMemberGone(MemberGone event) {
        collectionImages.delete(images.findByMember(event.memberId()));
    }
}
