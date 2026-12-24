package com.javaboard.service.attachment;

import com.javaboard.dto.attachment.UploadUsageTotal;
import com.javaboard.dto.attachment.UploadUsageView;
import com.javaboard.dto.common.DateRange;
import com.javaboard.dto.common.PageNavigation;
import com.javaboard.repository.attachment.UploadUsageRepository;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.settings.AdminListSettings;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

/**
 * Members' daily uploads for administrators (menu {@value #MENU}): each member's files and bytes
 * in a period, most bytes first; a page costs three queries (usage, how many members, names).
 */
@Service
public class UploadUsageQueryService {

    public static final String MENU = "upload-usage";
    static final int DEFAULT_DAYS = 7;
    static final int MAX_DAYS = 366;

    private final UploadUsageRepository usage;
    private final UploadQuota quota;
    private final UploadUsageRetention retention;
    private final MemberDisplayNames names;
    private final AdminListSettings listSettings;

    public UploadUsageQueryService(UploadUsageRepository usage, UploadQuota quota, UploadUsageRetention retention,
                                   MemberDisplayNames names, AdminListSettings listSettings) {
        this.usage = usage;
        this.quota = quota;
        this.retention = retention;
        this.names = names;
        this.listSettings = listSettings;
    }

    /** The period asked for, as {@link DateRange#of}: the last {@value #DEFAULT_DAYS} days unless given. */
    public DateRange period(LocalDate from, LocalDate to) {
        return DateRange.of(from, to, quota.today(), DEFAULT_DAYS, MAX_DAYS);
    }

    public int retentionMonths() {
        return retention.months();
    }

    public int countLimit() {
        return quota.countLimit();
    }

    public int megabytesLimit() {
        return quota.megabytesLimit();
    }

    /** One page (1-based) of the members who uploaded in the period. */
    @Transactional(readOnly = true)
    public Page<UploadUsageView> page(DateRange period, int page) {
        var rows = usage.totals(period.from(), period.to(), PageRequest.of(PageNavigation.index(page), listSettings.pageSize()));
        var people = names.of(rows.getContent().stream().map(UploadUsageTotal::userId).toList());
        return rows.map(row -> new UploadUsageView(MemberDisplayNames.nameOf(people, row.userId()), row.count(),
                AttachmentNames.size(row.bytes())));
    }
}
