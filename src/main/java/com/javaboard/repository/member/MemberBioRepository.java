package com.javaboard.repository.member;

import com.javaboard.domain.member.MemberBio;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface MemberBioRepository extends JpaRepository<MemberBio, Long> {

    /** The text of this member's profile when it is public (only this column). */
    @Query("select b.content from MemberBio b where b.userId = :userId and b.open = true")
    Optional<String> findPublicContent(Long userId);

    /** This member's signature (only this column). */
    @Query("select b.signature from MemberBio b where b.userId = :userId")
    Optional<String> findSignature(Long userId);
}
