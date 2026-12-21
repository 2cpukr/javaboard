package com.javaboard.repository.board;

import com.javaboard.domain.board.CommentImage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface CommentImageRepository extends JpaRepository<CommentImage, Long> {

    /** Of these stored names, those a comment's photo has (the folder cleanup's check, by the unique stored name). */
    @Query("select i.storedName from CommentImage i where i.storedName in :names")
    List<String> findStoredNames(Collection<String> names);

    @Modifying
    @Query("update CommentImage i set i.thumbnailName = :name where i.id = :id and i.thumbnailName is null")
    int attachThumbnail(@Param("id") Long id, @Param("name") String name);
}
