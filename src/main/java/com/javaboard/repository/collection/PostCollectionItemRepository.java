package com.javaboard.repository.collection;

import com.javaboard.domain.collection.PostCollectionItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface PostCollectionItemRepository extends JpaRepository<PostCollectionItem, Long> {

    /** A collection's posts in the member's order (the newest added first among equals). */
    List<PostCollectionItem> findByCollectionIdOrderBySortOrderAscIdDesc(Long collectionId);

    Optional<PostCollectionItem> findByArticleId(Long articleId);

    boolean existsByArticleId(Long articleId);

    long countByCollectionId(Long collectionId);

    @Query("select min(i.sortOrder) from PostCollectionItem i where i.collectionId = :collectionId")
    Optional<Integer> findFirstPlace(Long collectionId);

    @Modifying
    @Query("delete from PostCollectionItem i where i.articleId = :articleId")
    int removeArticle(Long articleId);

    /** A moved post keeps its place in the collection. */
    @Modifying
    @Query("update PostCollectionItem i set i.articleId = :movedId, i.boardId = :boardId where i.articleId = :articleId")
    int follow(Long articleId, Long movedId, Long boardId);
}
