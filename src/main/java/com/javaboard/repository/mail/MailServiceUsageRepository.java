package com.javaboard.repository.mail;

import com.javaboard.domain.mail.MailServiceUsage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.Optional;

public interface MailServiceUsageRepository extends JpaRepository<MailServiceUsage, Long> {

    /** Counts one mail, from 1 again on a new day; 0 when the service has no row yet. */
    @Modifying
    @Query("update MailServiceUsage u set u.sent = case when u.usageDate = :day then u.sent + 1 else 1 end, u.usageDate = :day "
            + "where u.service = :service")
    int add(String service, LocalDate day);

    @Query("select u.sent from MailServiceUsage u where u.service = :service and u.usageDate = :day")
    Optional<Long> sentOn(String service, LocalDate day);
}
