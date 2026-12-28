package com.javaboard.repository.point;

import com.javaboard.domain.point.PointOnce;
import com.javaboard.domain.point.PointOnceId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;

public interface PointOnceRepository extends JpaRepository<PointOnce, PointOnceId> {

    /** {@code reasons}: names of {@code PointReason}. */
    @Modifying(flushAutomatically = true)
    @Query("delete from PointOnce o where o.id.refAction in :reasons and o.createdAt < :before")
    int deleteOf(@Param("reasons") Collection<String> reasons, @Param("before") Instant before);
}
