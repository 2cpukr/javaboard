package com.javaboard.repository.ai;

import com.javaboard.domain.ai.AiUsageDay;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;

public interface AiUsageDayRepository extends JpaRepository<AiUsageDay, Long> {

    /** Adds one call to an AI's row of the day; 0 when there is no such row yet. */
    @Modifying
    @Query("update AiUsageDay d set d.calls = d.calls + 1, d.failures = d.failures + :failures, "
            + "d.inputTokens = d.inputTokens + :input, d.outputTokens = d.outputTokens + :output, "
            + "d.costMicros = d.costMicros + :cost where d.usageDate = :day and d.service = :service")
    int add(LocalDate day, String service, long failures, long input, long output, long cost);

    List<AiUsageDay> findByUsageDateBetweenOrderByUsageDateDescIdAsc(LocalDate from, LocalDate to);
}
