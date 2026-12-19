package com.javaboard.service.report;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SettingLines;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * The reasons members pick from when they report a post or comment (site setting {@value #KEY}, one per line, in the
 * order shown), kept by administrators on {@code /admin/reports}. "기타" is always offered after them and is not part of
 * the list. Saved by {@link ReportReasonAdminService}.
 */
@Component
public class ReportReasons implements SiteSettingDefinitions {

    public static final String KEY = "report.reasons";
    /** The reason that is not in the list: the member must type what is wrong. */
    public static final String OTHER = "기타";
    public static final int MAX_REASONS = 20;
    public static final int MAX_LENGTH = 50;
    static final String DEFAULTS = String.join("\n", "스팸·광고", "욕설·비방", "음란·선정적인 내용", "개인정보 노출", "불법 정보", "도배");
    static final String INVALID = "신고 항목은 한 줄에 하나씩, " + MAX_LENGTH + "자 이하로 " + MAX_REASONS
            + "개까지 입력하세요('" + OTHER + "'는 항상 따로 표시됩니다).";

    private final CachedSetting<List<String>> reasons;

    public ReportReasons(SiteSettingRepository repository,
                         @Value("${javaboard.report.reasons-cache-ttl:60s}") Duration cacheTtl) {
        this.reasons = new CachedSetting<>(repository, KEY, ReportReasons::parse, parse(DEFAULTS).orElseThrow(), cacheTtl);
    }

    /**
     * The reasons of a typed list: lines trimmed, in order, without blanks, repeats or "기타"; empty when a reason is
     * too long or there are too many.
     */
    static Optional<List<String>> parse(String value) {
        return SettingLines.parse(value, MAX_REASONS, MAX_LENGTH, reason -> reason.equals(OTHER) ? null : reason);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.REPORT;
    }

    @Override
    public String settingsPage() {
        return "/admin/reports";
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(new SiteSettingDefinition(KEY, "STRING", DEFAULTS,
                "신고 항목 (한 줄에 하나, 관리자 > 신고 관리 화면에서 수정)",
                value -> parse(value).map(SettingLines::join), INVALID));
    }

    /** The reasons now offered, without "기타". */
    @Transactional(readOnly = true)
    public List<String> list() {
        return reasons.get();
    }

    /**
     * The reason to keep for this form: one of the list, or {@code null} for "기타" (which needs text); 400 on the
     * field otherwise.
     */
    public String checked(com.javaboard.dto.report.ReportForm form) {
        boolean other = OTHER.equals(form.getReason());
        if (!other && !list().contains(form.getReason())) {
            throw new com.javaboard.exception.BusinessException(org.springframework.http.HttpStatus.BAD_REQUEST,
                    "reason", "신고 항목을 다시 선택하세요.");
        }
        if (other && form.getDetail() == null) {
            throw new com.javaboard.exception.BusinessException(org.springframework.http.HttpStatus.BAD_REQUEST,
                    "detail", "'기타'를 고르면 신고 사유를 입력해야 합니다.");
        }
        return other ? null : form.getReason();
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        if (KEY.equals(event.key())) {
            reasons.evict();
        }
    }
}
