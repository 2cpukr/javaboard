package com.javaboard.service.adcheck;

import com.javaboard.domain.attachment.StoredFile;
import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ArticleComment;
import com.javaboard.repository.attachment.ArticleAttachmentRepository;
import com.javaboard.repository.editor.EditorImageRepository;
import com.javaboard.service.ai.AiImage;
import com.javaboard.service.attachment.AttachmentStore;
import com.javaboard.service.attachment.ThumbnailQueue;
import com.javaboard.service.attachment.ThumbnailTarget;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The photos an AI is shown with a post (its first {@value #MOST}) or a comment (its one), while
 * {@link AdCheckSettings#photos} is on: the copy the page shows, not the upload, which costs more and says no more.
 */
@Component
class PhotosToCheck {

    static final int MOST = 3;
    /** The largest file sent; AIs refuse a picture somewhat above it. */
    static final long MAX_BYTES = 3_500_000;
    private static final Logger log = LoggerFactory.getLogger(PhotosToCheck.class);

    /** A stored picture: the {@link ThumbnailTarget#kind()} of its table and its number. */
    record Photo(String kind, Long id) {
    }

    private final AdCheckSettings settings;
    private final ArticleAttachmentRepository attachments;
    private final EditorImageRepository editorImages;
    private final Map<String, ThumbnailTarget> tables;
    private final ThumbnailQueue copies;
    private final AttachmentStore store;

    PhotosToCheck(AdCheckSettings settings, ArticleAttachmentRepository attachments, EditorImageRepository editorImages,
                  List<ThumbnailTarget> tables, ThumbnailQueue copies, AttachmentStore store) {
        this.settings = settings;
        this.attachments = attachments;
        this.editorImages = editorImages;
        this.tables = tables.stream().collect(Collectors.toMap(ThumbnailTarget::kind, Function.identity()));
        this.copies = copies;
        this.store = store;
    }

    List<Photo> of(Article article) {
        if (!settings.photos()) {
            return List.of();
        }
        var boardId = article.getBoard().getId();
        var ids = List.of(article.getId());
        return Stream.concat(attachments.findImagesOf(boardId, ids).stream().map(file -> new Photo(ThumbnailTarget.ATTACHMENT, file.getId())),
                editorImages.findByBoardIdAndArticleIdInOrderByIdAsc(boardId, ids).stream()
                        .map(image -> new Photo(ThumbnailTarget.EDITOR, image.getId()))).limit(MOST).toList();
    }

    List<Photo> of(ArticleComment comment) {
        return settings.photos() && comment.getImageId() != null
                ? List.of(new Photo(ThumbnailTarget.COMMENT, comment.getImageId())) : List.of();
    }

    /** Reads them; one that is gone or too large is left out. Waits for copies still being made, so not in a transaction. */
    List<AiImage> read(List<Photo> photos) {
        return photos.stream().map(this::read).flatMap(Optional::stream).toList();
    }

    private Optional<AiImage> read(Photo photo) {
        copies.await(photo.kind(), photo.id());
        return tables.get(photo.kind()).file(photo.id()).flatMap(this::sendable).flatMap(path -> {
            try {
                var bytes = Files.readAllBytes(path);
                return AttachmentStore.imageType(path).map(type -> new AiImage(type.mediaType(), bytes));
            } catch (IOException e) {
                log.warn("A photo could not be read to look for advertisements: {}", e.getClass().getSimpleName());
                return Optional.empty();
            }
        });
    }

    private Optional<Path> sendable(StoredFile file) {
        return Stream.of(store.findShown(file.storedName(), file.thumbnailName()), store.findSmall(file.storedName(), file.thumbnailName()))
                .flatMap(Optional::stream).filter(path -> path.toFile().length() <= MAX_BYTES).findFirst();
    }
}
