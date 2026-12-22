package com.javaboard.repository.request;

import com.javaboard.domain.request.RequestKey;
import com.javaboard.domain.request.RequestKeyId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;

public interface RequestKeyRepository extends JpaRepository<RequestKey, RequestKeyId> {

    @Modifying(flushAutomatically = true)
    @Query("update RequestKey k set k.answer = :answer where k.id = :id")
    int answer(@Param("id") RequestKeyId id, @Param("answer") String answer);

    @Modifying
    @Query("delete from RequestKey k where k.createdAt < :before")
    int deleteBefore(@Param("before") Instant before);
}
