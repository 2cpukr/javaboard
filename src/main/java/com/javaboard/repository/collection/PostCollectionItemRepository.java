package com.javaboard.repository.collection;

import com.javaboard.domain.collection.PostCollectionItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PostCollectionItemRepository extends JpaRepository<PostCollectionItem, Long> {

    /** A collection's posts in the member's order (the newest added first among equals). */
    List<PostCollectionItem> findByCollectionIdOrderBySortOrderAscIdDesc(Long collectionId);

    Optional<PostCollectionItem> findByCollectionIdAndArticleId(Long collectionId, Long articleId);

    boolean existsByCollectionIdAndArticleId(Long collectionId, Long articleId);

    /** Whether the post is in a member's collection (its author's). */
    @Query("select count(i) > 0 from PostCollectionItem i join PostCollection c on c.id = i.collectionId "
            + "where i.articleId = :articleId and c.memberId is not null")
    boolean isInMembers(Long articleId);

    /** The posts of the site's collections only (a member's own keeps it). */
    @Modifying
    @Query("delete from PostCollectionItem i where i.articleId = :articleId and i.collectionId in "
            + "(select c.id from PostCollection c where c.memberId is null)")
    int removeFromSites(Long articleId);

    @Modifying
    @Query("delete from PostCollectionItem i where i.collectionId = :collectionId")
    int removeAll(Long collectionId);

    /** [collection id, number of posts] of each. */
    @Query("select i.collectionId, count(i) from PostCollectionItem i where i.collectionId in :collectionIds group by i.collectionId")
    List<Object[]> countIn(Collection<Long> collectionIds);

    long countByCollectionId(Long collectionId);

    @Query("select min(i.sortOrder) from PostCollectionItem i where i.collectionId = :collectionId")
    Optional<Integer> findFirstPlace(Long collectionId);

    @Modifying
    @Query("delete from PostCollectionItem i where i.articleId = :articleId")
    int removeArticle(Long articleId);

    /** A moved post keeps its place in its collections. */
    @Modifying
    @Query("update PostCollectionItem i set i.articleId = :movedId, i.boardId = :boardId where i.articleId = :articleId")
    int follow(Long articleId, Long movedId, Long boardId);
}
