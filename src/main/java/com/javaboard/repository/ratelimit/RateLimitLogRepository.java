package com.javaboard.repository.ratelimit;

import com.javaboard.domain.ratelimit.RateLimitLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RateLimitLogRepository extends JpaRepository<RateLimitLog, Long> {

    /** The latest first (index {@code idx_rate_limit_logs_created}). */
    Page<RateLimitLog> findAllByOrderByCreatedAtDescIdDesc(Pageable pageable);

    /** One address's, the latest first (index {@code idx_rate_limit_logs_ip}). */
    Page<RateLimitLog> findByIpAddressOrderByCreatedAtDescIdDesc(String ipAddress, Pageable pageable);
}
