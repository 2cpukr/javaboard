package com.javaboard.domain.mail;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.LocalDate;

/** How many mails went through a mail service on its latest day (V208 {@code mail_service_usage}), a row for each service. */
@Entity
@Table(name = "mail_service_usage", uniqueConstraints = @UniqueConstraint(name = "uk_mail_service_usage", columnNames = "service"))
public class MailServiceUsage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false, length = 20)
    private String service;

    /** The day in UTC, when the services' daily limits start anew. */
    @Column(name = "usage_date", nullable = false)
    private LocalDate usageDate;

    @Column(nullable = false)
    private long sent;

    protected MailServiceUsage() {
    }

    public MailServiceUsage(String service, LocalDate usageDate) {
        this.service = service;
        this.usageDate = usageDate;
        this.sent = 1;
    }

    public String getService() { return service; }
    public LocalDate getUsageDate() { return usageDate; }
    public long getSent() { return sent; }
}
