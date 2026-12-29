package com.javaboard.repository.board;

import com.javaboard.domain.board.CommentImage;
import com.javaboard.repository.attachment.StoredFileRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface CommentImageRepository extends StoredFileRepository<CommentImage> {

    /** Of these photos: {@code [id, width, height]}. */
    @Query("select i.id, i.imageWidth, i.imageHeight from CommentImage i where i.id in :ids")
    List<Object[]> findSizes(@Param("ids") Collection<Long> ids);
}
