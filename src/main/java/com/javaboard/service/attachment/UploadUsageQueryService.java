package com.javaboard.service.attachment;

import com.javaboard.domain.attachment.UploadUsage;
import com.javaboard.dto.attachment.UploadUsageView;
import com.javaboard.dto.common.PageNavigation;
import com.javaboard.repository.attachment.UploadUsageRepository;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.settings.AdminListSettings;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

/**
 * Members' daily uploads for administrators (menu {@value #MENU}): one day of the last {@value UploadQuota#KEEP_DAYS},
 * members who uploaded the most bytes first; a page costs two queries (usage, names).
 */
@Service
public class UploadUsageQueryService {

    public static final String MENU = "upload-usage";

    private final UploadUsageRepository usage;
    private final UploadQuota quota;
    private final MemberDisplayNames names;
    private final AdminListSettings listSettings;

    public UploadUsageQueryService(UploadUsageRepository usage, UploadQuota quota, MemberDisplayNames names,
                                   AdminListSettings listSettings) {
        this.usage = usage;
        this.quota = quota;
        this.names = names;
        this.listSettings = listSettings;
    }

    /** The day asked for ({@code yyyy-MM-dd}), or today when it is missing, malformed or in the future. */
    public LocalDate day(String value) {
        var today = quota.today();
        try {
            var day = value == null || value.isBlank() ? today : LocalDate.parse(value.strip());
            return day.isAfter(today) ? today : day;
        } catch (DateTimeParseException e) {
            return today;
        }
    }

    public LocalDate today() {
        return quota.today();
    }

    public int countLimit() {
        return quota.countLimit();
    }

    public int megabytesLimit() {
        return quota.megabytesLimit();
    }

    /** One page (1-based) of the day's usage. */
    @Transactional(readOnly = true)
    public Page<UploadUsageView> page(LocalDate day, int page) {
        var rows = usage.findByUsageDateOrderByUploadBytesDescIdAsc(day,
                PageRequest.of(PageNavigation.index(page), listSettings.pageSize()));
        var people = names.of(rows.getContent().stream().map(UploadUsage::getUserId).toList());
        return rows.map(row -> new UploadUsageView(MemberDisplayNames.nameOf(people, row.getUserId()),
                row.getUploadCount(), row.getUploadBytes(), AttachmentNames.size(row.getUploadBytes())));
    }
}
