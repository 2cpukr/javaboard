package com.javaboard.repository.editor;

import com.javaboard.domain.editor.EditorImage;
import com.javaboard.repository.attachment.StoredFileRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface EditorImageRepository extends StoredFileRepository<EditorImage> {

    List<EditorImage> findByArticleId(Long articleId);

    /** The images of these posts of one board, oldest first (for picture lists). */
    List<EditorImage> findByBoardIdAndArticleIdInOrderByIdAsc(Long boardId, Collection<Long> articleIds);

    /** Ties the uploader's loose images of the board to a post. */
    @Modifying(flushAutomatically = true)
    @Query("UPDATE EditorImage i SET i.articleId = :articleId WHERE i.id IN :ids AND i.articleId IS NULL "
            + "AND i.uploaderId = :uploaderId AND i.boardId = :boardId")
    int link(@Param("articleId") Long articleId, @Param("ids") Collection<Long> ids, @Param("uploaderId") Long uploaderId,
             @Param("boardId") Long boardId);

    /** Images never tied to a post, uploaded before {@code before}. */
    @Query("SELECT i FROM EditorImage i WHERE i.articleId IS NULL AND i.createdAt < :before")
    List<EditorImage> findLooseBefore(@Param("before") Instant before);

    List<EditorImage> findByBoardIdAndArticleIdIsNull(Long boardId);
}
