package com.javaboard.service.mail;

import com.javaboard.domain.mail.MailServiceUsage;
import com.javaboard.repository.common.UpdateOrInsert;
import com.javaboard.repository.mail.MailServiceUsageRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneOffset;

/**
 * How many mails went through each mail service today ({@code mail_service_usage}), test mails too. The services do not
 * tell when a free plan's limit is reached (Brevo keeps the mail until later), so the site counts itself. A day is a UTC
 * one, as the services count: it starts at 9 in the morning in Korea.
 */
@Service
public class MailUsage {

    private static final Logger log = LoggerFactory.getLogger(MailUsage.class);

    private final MailServiceUsageRepository usage;
    private final UpdateOrInsert counters;

    public MailUsage(MailServiceUsageRepository usage, UpdateOrInsert counters) {
        this.usage = usage;
        this.counters = counters;
    }

    /** One mail went out. Never throws: the mail would be sent again. */
    void sent(MailProvider provider) {
        if (!provider.service()) {
            return;
        }
        try {
            var day = today();
            counters.apply(() -> usage.add(provider.id(), day), () -> new MailServiceUsage(provider.id(), day));
        } catch (DataAccessException e) {
            log.warn("A mail through {} was not counted: {}", provider, e.getClass().getSimpleName());
        }
    }

    public long sentToday(MailProvider provider) {
        return provider.service() ? usage.sentOn(provider.id(), today()).orElse(0L) : 0;
    }

    private static LocalDate today() {
        return LocalDate.now(ZoneOffset.UTC);
    }
}
