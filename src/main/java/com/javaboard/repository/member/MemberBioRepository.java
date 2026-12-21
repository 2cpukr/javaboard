package com.javaboard.repository.member;

import com.javaboard.domain.member.MemberBio;
import org.springframework.data.domain.Limit;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface MemberBioRepository extends JpaRepository<MemberBio, Long> {

    /** The text of this member's profile when it is public (only this column). */
    @Query("select b.content from MemberBio b where b.userId = :userId and b.open = true")
    Optional<String> findPublicContent(Long userId);

    /** This member's signature (only this column). */
    @Query("select b.signature from MemberBio b where b.userId = :userId")
    Optional<String> findSignature(Long userId);

    /** Profile texts and signatures below a member id, newest first, with the nickname, for the administrator's word search. */
    @Query("select new com.javaboard.repository.member.BioText(b.userId, concat(coalesce(b.content, ''), ' ', "
            + "coalesce(b.signature, '')), p.nickname, b.updatedAt) from MemberBio b join UserProfile p on p.userId = b.userId "
            + "where b.userId < :before order by b.userId desc")
    List<BioText> findTextsBefore(@Param("before") Long before, Limit limit);
}
