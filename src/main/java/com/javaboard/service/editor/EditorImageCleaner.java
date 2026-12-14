package com.javaboard.service.editor;

import com.javaboard.service.system.JobLabel;
import com.javaboard.repository.editor.EditorImageRepository;
import com.javaboard.service.board.BoardDeletingEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

/**
 * Removes editor images nobody needs: those never put into a post after a day ({@code javaboard.editor.cleanup-interval}),
 * including a purged member's (see {@link EditorImageMemberCleaner}), and an empty board's loose ones before it is
 * deleted.
 */
@Component
public class EditorImageCleaner {

    static final Duration LOOSE_FOR = Duration.ofDays(1);

    private final EditorImageRepository images;
    private final EditorImageService imageService;

    public EditorImageCleaner(EditorImageRepository images, EditorImageService imageService) {
        this.images = images;
        this.imageService = imageService;
    }

    @JobLabel("안 쓰는 편집기 이미지 지우기")
    @Scheduled(fixedDelayString = "${javaboard.editor.cleanup-interval:1h}")
    @Transactional
    public void removeLoose() {
        imageService.delete(images.findLooseBefore(Instant.now().minus(LOOSE_FOR)));
    }

    @EventListener
    public void onBoardDeleting(BoardDeletingEvent event) {
        imageService.delete(images.findByBoardIdAndArticleIdIsNull(event.boardId()));
    }
}
