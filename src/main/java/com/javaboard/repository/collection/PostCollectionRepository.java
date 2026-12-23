package com.javaboard.repository.collection;

import com.javaboard.domain.collection.PostCollection;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PostCollectionRepository extends JpaRepository<PostCollection, Long> {

    Optional<PostCollection> findByMemberId(Long memberId);

    Optional<PostCollection> findByPublicKey(String publicKey);

    boolean existsByPublicKey(String publicKey);

    /** The collection that had this address before. */
    @Query("select c from PostCollection c join PostCollectionOldAddress o on o.collectionId = c.id where o.address = :address")
    Optional<PostCollection> findByOldAddress(String address);

    /** Whether the post is in an active member's open collection, and on which board. */
    @Query("select i.boardId from PostCollectionItem i join PostCollection c on c.id = i.collectionId "
            + "join User u on u.id = c.memberId where i.articleId = :articleId and c.open = true "
            + "and u.status = com.javaboard.domain.member.MemberStatus.ACTIVE")
    Optional<Long> findBoardOfOpenItem(Long articleId);

    /** [member id, key] of these members' open collections. */
    @Query("select c.memberId, c.publicKey from PostCollection c join User u on u.id = c.memberId where c.memberId in :memberIds "
            + "and c.open = true and u.status = com.javaboard.domain.member.MemberStatus.ACTIVE")
    List<Object[]> findOpenKeys(Collection<Long> memberIds);

    /** A footer, for the administrator's word search. */
    record FooterText(Long collectionId, String text, String nickname, Instant updatedAt) {
    }

    @Query("select new com.javaboard.repository.collection.PostCollectionRepository$FooterText(c.id, c.footerText, "
            + "p.nickname, c.updatedAt) from PostCollection c join UserProfile p on p.userId = c.memberId "
            + "where c.id < :before and c.footerText is not null order by c.id desc")
    List<FooterText> findFootersBefore(Long before, Limit limit);
}
