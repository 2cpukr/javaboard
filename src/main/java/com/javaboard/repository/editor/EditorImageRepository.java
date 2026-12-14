package com.javaboard.repository.editor;

import com.javaboard.domain.editor.EditorImage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface EditorImageRepository extends JpaRepository<EditorImage, Long> {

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

    /** How many images a member uploaded since {@code since} that are not in a post. */
    long countByUploaderIdAndArticleIdIsNullAndCreatedAtAfter(Long uploaderId, Instant since);

    List<EditorImage> findByBoardIdAndArticleIdIsNull(Long boardId);


    /** Puts a smaller copy made later on a file that has none. */
    @Modifying
    @Query("update EditorImage i set i.thumbnailName = :name where i.id = :id and i.thumbnailName is null")
    int attachThumbnail(@Param("id") Long id, @Param("name") String name);
}
