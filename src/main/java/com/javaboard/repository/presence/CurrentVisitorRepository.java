package com.javaboard.repository.presence;

import com.javaboard.domain.presence.CurrentVisitor;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;

public interface CurrentVisitorRepository extends JpaRepository<CurrentVisitor, String> {

    @Modifying
    @Query("update CurrentVisitor v set v.lastSeenAt = :at where v.visitorKey = :key")
    int touch(@Param("key") String key, @Param("at") Instant at);

    long countByLastSeenAtGreaterThanEqual(Instant since);

    @Modifying
    @Query("delete from CurrentVisitor v where v.lastSeenAt < :before")
    int deleteBefore(@Param("before") Instant before);
}
