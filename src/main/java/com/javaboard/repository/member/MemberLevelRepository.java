package com.javaboard.repository.member;

import com.javaboard.domain.member.MemberLevel;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface MemberLevelRepository extends JpaRepository<MemberLevel, Integer> {

    List<MemberLevel> findAllByOrderByLevelNoAsc();

    List<MemberLevel> findByLevelNoGreaterThan(int levelNo);

    boolean existsByIconFile(String iconFile);

    /** Locks a level's row until the transaction ends: changes of many members' levels run one after another. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l.levelNo from MemberLevel l where l.levelNo = :level")
    Optional<Integer> lockRow(@Param("level") int level);
}
