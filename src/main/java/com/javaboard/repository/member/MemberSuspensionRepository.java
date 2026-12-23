package com.javaboard.repository.member;

import com.javaboard.domain.member.MemberSuspension;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;

public interface MemberSuspensionRepository extends JpaRepository<MemberSuspension, Long> {

    /** The members whose block has run out at {@code now}, by id from after {@code afterId}. */
    @Query("select s.userId from MemberSuspension s where s.expiresAt <= :now and s.userId > :afterId order by s.userId")
    List<Long> findEnded(Instant now, long afterId, Pageable limit);
}
