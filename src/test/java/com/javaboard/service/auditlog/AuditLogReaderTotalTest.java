package com.javaboard.service.auditlog;

import com.javaboard.repository.audit.AdminAuditLogRepository;
import com.javaboard.service.settings.AdminListSettings;
import com.javaboard.service.settings.DisplayTime;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Every audit table's reader reuses its total for a while instead of counting the table on each page. */
class AuditLogReaderTotalTest {

    private final AdminAuditLogRepository repository = mock(AdminAuditLogRepository.class);
    private final AdminListSettings listSettings = mock(AdminListSettings.class);
    private final AdminAuditLogReader service = new AdminAuditLogReader(repository,
            new AuditLogPaging(listSettings, mock(DisplayTime.class), Duration.ofSeconds(30), mock(com.javaboard.service.settings.ServiceTimeZone.class),
            mock(com.javaboard.service.member.MemberRecords.class),
            mock(com.javaboard.service.member.OpenedPersonal.class),
            mock(com.javaboard.service.audit.AuditNames.class)));

    @Test
    void pagesReuseTheTotalInsteadOfCountingTheTableEachTime() {
        when(listSettings.pageSize()).thenReturn(20);
        when(repository.count()).thenReturn(45L);
        when(repository.findPageContentBy(any(Pageable.class))).thenReturn(List.of());

        assertThat(service.findPage(1).getTotalPages()).isEqualTo(3);
        assertThat(service.findPage(2).getTotalElements()).isEqualTo(45);
        assertThat(service.countAll()).isEqualTo(45);
        verify(repository, times(1)).count();
    }
}
