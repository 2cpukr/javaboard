package com.javaboard.repository.attachment;

import com.javaboard.domain.attachment.UploadUsage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Optional;

public interface UploadUsageRepository extends JpaRepository<UploadUsage, Long> {

    /**
     * Adds {@code count} uploads of {@code bytes} in all to the member's day when both stay within the limits (one statement, so
     * uploads at the same moment cannot pass them together); 0 when there is no row yet or a limit would be passed.
     */
    @Modifying
    @Query("update UploadUsage u set u.uploadCount = u.uploadCount + :count, u.uploadBytes = u.uploadBytes + :bytes "
            + "where u.userId = :userId and u.usageDate = :day and u.uploadCount + :count <= :maxCount "
            + "and u.uploadBytes + :bytes <= :maxBytes")
    int add(@Param("userId") Long userId, @Param("day") LocalDate day, @Param("count") int count, @Param("bytes") long bytes,
            @Param("maxCount") int maxCount, @Param("maxBytes") long maxBytes);

    Optional<UploadUsage> findByUserIdAndUsageDate(Long userId, LocalDate day);

    @Modifying
    @Query("delete from UploadUsage u where u.usageDate < :before")
    int deleteBefore(@Param("before") LocalDate before);

    /** One day's usage, most bytes first (administrators' screen). */
    Page<UploadUsage> findByUsageDateOrderByUploadBytesDescIdAsc(LocalDate day, Pageable page);
}
