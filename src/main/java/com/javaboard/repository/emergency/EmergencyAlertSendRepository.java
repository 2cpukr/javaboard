package com.javaboard.repository.emergency;

import com.javaboard.domain.emergency.EmergencyAlertSend;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface EmergencyAlertSendRepository extends JpaRepository<EmergencyAlertSend, Long> {

    boolean existsByDedupeKey(String dedupeKey);

    /** The latest first (index {@code idx_emergency_alert_sends_created}). */
    List<EmergencyAlertSend> findAllByOrderByCreatedAtDescIdDesc(Pageable pageable);

    @Modifying
    @Query("DELETE FROM EmergencyAlertSend send WHERE send.createdAt < :before")
    int deleteBefore(@Param("before") Instant before);
}
