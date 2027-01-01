package com.javaboard.repository.analytics;

import com.javaboard.domain.analytics.GoogleAnalyticsConnection;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface GoogleAnalyticsConnectionRepository extends JpaRepository<GoogleAnalyticsConnection, Long> {

    Optional<GoogleAnalyticsConnection> findFirstByOrderByIdDesc();
}
