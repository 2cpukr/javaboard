package com.javaboard.domain.ai;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.LocalDate;

/** One AI's calls of a day (V189 {@code ai_usage_days}): sums only, nothing of what was asked. The cost is an estimate in millionths of a dollar. */
@Entity
@Table(name = "ai_usage_days", uniqueConstraints = @UniqueConstraint(name = "uk_ai_usage_days", columnNames = {"usage_date", "service"}))
public class AiUsageDay {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Of the storage time zone. */
    @Column(name = "usage_date", nullable = false, updatable = false)
    private LocalDate usageDate;

    @Column(nullable = false, updatable = false, length = 20)
    private String service;

    @Column(nullable = false)
    private long calls;

    @Column(nullable = false)
    private long failures;

    @Column(name = "input_tokens", nullable = false)
    private long inputTokens;

    @Column(name = "output_tokens", nullable = false)
    private long outputTokens;

    @Column(name = "cost_micros", nullable = false)
    private long costMicros;

    protected AiUsageDay() {
    }

    public AiUsageDay(LocalDate usageDate, String service) {
        this.usageDate = usageDate;
        this.service = service;
    }

    public LocalDate getUsageDate() { return usageDate; }
    public String getService() { return service; }
    public long getCalls() { return calls; }
    public long getFailures() { return failures; }
    public long getInputTokens() { return inputTokens; }
    public long getOutputTokens() { return outputTokens; }
    public long getCostMicros() { return costMicros; }
}
