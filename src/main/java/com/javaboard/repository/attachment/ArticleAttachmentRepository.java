package com.javaboard.repository.attachment;

import com.javaboard.domain.attachment.ArticleAttachment;
import com.javaboard.repository.board.PostText;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ArticleAttachmentRepository extends JpaRepository<ArticleAttachment, Long> {

    /** Of these stored names, those an attachment has (the folder cleanup's check, by the unique stored name). */
    @Query("select a.storedName from ArticleAttachment a where a.storedName in :names")
    List<String> findStoredNames(Collection<String> names);

    /** The post's files in order; the board lets PostgreSQL read one partition. */
    List<ArticleAttachment> findByBoardIdAndArticleIdOrderByPositionAscIdAsc(Long boardId, Long articleId);

    /** The image attachments of these posts of one board, in file order (for picture lists). */
    @Query("select a from ArticleAttachment a where a.boardId = :boardId and a.articleId in :articleIds "
            + "and a.imageType is not null order by a.articleId, a.position, a.id")
    List<ArticleAttachment> findImagesOf(@Param("boardId") Long boardId, @Param("articleIds") Collection<Long> articleIds);

    Optional<ArticleAttachment> findByBoardIdAndArticleIdAndId(Long boardId, Long articleId, Long id);

    /** Counts a download without loading or touching the row otherwise. */
    @Modifying
    @Query("update ArticleAttachment a set a.downloadCount = a.downloadCount + 1 "
            + "where a.boardId = :boardId and a.id = :id")
    int countDownload(@Param("boardId") Long boardId, @Param("id") Long id);

    /** Puts a smaller copy made later on a file that has none. */
    @Modifying
    @Query("update ArticleAttachment a set a.thumbnailName = :name where a.id = :id and a.thumbnailName is null")
    int attachThumbnail(@Param("id") Long id, @Param("name") String name);

    /** Attachments below an id, newest first, with their file names as the text, for the administrator's word search. */
    @Query("select new com.javaboard.repository.board.PostText(f.id, f.originalName, a.id, a.title, b.code, b.name, a.createdAt, "
            + "b.id, a.secret, b.listScope) "
            + "from ArticleAttachment f join Article a on a.id = f.articleId join a.board b where f.id < :before order by f.id desc")
    List<PostText> findNamesBefore(@Param("before") Long before, Limit limit);
}
