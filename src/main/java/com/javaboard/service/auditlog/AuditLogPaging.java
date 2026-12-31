package com.javaboard.service.auditlog;

import com.javaboard.service.audit.AuditNames;
import com.javaboard.service.member.MemberRecords;
import com.javaboard.service.member.OpenedPersonal;
import com.javaboard.service.settings.AdminListSettings;
import com.javaboard.service.settings.DisplayTime;
import com.javaboard.service.settings.ServiceTimeZone;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * What every {@link AuditLogReader} pages with: rows per page ({@code admin.page_size}), the service time zone for
 * times and for the days a filter asks for, and how long a table's total is reused ({@code javaboard.admin.audit-total-cache-ttl}: counting a growing
 * table gets slower, and the total only feeds page numbers and dashboard cards), and what the actions are called.
 */
@Component
public class AuditLogPaging {

    final AdminListSettings listSettings;
    final DisplayTime displayTime;
    final Duration totalCacheTtl;
    final ServiceTimeZone serviceTimeZone;
    final MemberRecords users;
    final OpenedPersonal opened;
    final AuditNames names;

    public AuditLogPaging(AdminListSettings listSettings, DisplayTime displayTime,
                          @Value("${javaboard.admin.audit-total-cache-ttl:30s}") Duration totalCacheTtl,
                          ServiceTimeZone serviceTimeZone, MemberRecords users, OpenedPersonal opened,
                          AuditNames names) {
        this.users = users;
        this.opened = opened;
        this.names = names;
        this.listSettings = listSettings;
        this.displayTime = displayTime;
        this.totalCacheTtl = totalCacheTtl;
        this.serviceTimeZone = serviceTimeZone;
    }
}
