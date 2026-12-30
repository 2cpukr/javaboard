package com.javaboard.domain.adcheck;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.LocalDate;

/** How many posts an AI was asked about on a day (V190 {@code ad_check_days}), for the day's limit; nothing of which posts. */
@Entity
@Table(name = "ad_check_days", uniqueConstraints = @UniqueConstraint(name = "uk_ad_check_days", columnNames = "check_date"))
public class AdCheckDay {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Of the site's time zone. */
    @Column(name = "check_date", nullable = false, updatable = false)
    private LocalDate checkDate;

    @Column(nullable = false)
    private int asked;

    protected AdCheckDay() {
    }

    public AdCheckDay(LocalDate checkDate) {
        this.checkDate = checkDate;
    }

    public int getAsked() { return asked; }
}
