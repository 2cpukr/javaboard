package com.javaboard.service.board.inquiry;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.member.User;
import com.javaboard.repository.audit.BoardAuditLogRepository;
import com.javaboard.service.member.MemberLookup;
import com.javaboard.service.member.PersonalViewPace;
import com.javaboard.service.settings.AppliedLimit;
import com.javaboard.service.settings.AppliedLimits;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import com.javaboard.service.system.AdminAlertLink;
import com.javaboard.service.system.AdminAlertLinkSource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * How many inquiries' names and contacts one account may see whole ({@link InquiryPersonalInfo}), all boards together
 * and apart from members' ({@link PersonalViewPace}, counted from the boards' audit log): {@value #HOUR_KEY} (30) and
 * {@value #DAY_KEY} (240). Site settings, since a busy desk may need more; only super administrators change them, and
 * that is told by an emergency alert (service/emergency/SuperAdminChangeAlert).
 */
@Component
public class InquiryViewLimit implements SiteSettingDefinitions, AppliedLimits, AdminAlertLinkSource {

    public static final String HOUR_KEY = "board.inquiry_views_per_hour";
    public static final String DAY_KEY = "board.inquiry_views_per_day";
    static final NumberSetting PER_HOUR = new NumberSetting(HOUR_KEY, 30, 1, 10_000);
    static final NumberSetting PER_DAY = new NumberSetting(DAY_KEY, 240, 1, 10_000);

    private static final List<String> ACTIONS = List.of(AuditAction.ARTICLE_PERSONAL_VIEW.name());
    private static final PersonalViewPace.Subject SUBJECT = new PersonalViewPace.Subject("inquiry-",
            "상담 문의의 이름과 연락처는 한 사람이", "건", "상담 문의 개인정보 보기",
            "본인이 한 일이 아니면 계정을 빼앗긴 것일 수 있으니 그 계정의 게시판 '관리' 권한을 빼고, 어느 문의를 봤는지 "
                    + "'게시판 감사 로그'에서 확인하세요. 문의가 많아서라면 최고 관리자가 사이트 설정에서 한도를 늘릴 수 있습니다.");

    private final BoardAuditLogRepository logs;
    private final MemberLookup accounts;
    private final PersonalViewPace pace;
    private final CachedSetting<Integer> perHour;
    private final CachedSetting<Integer> perDay;

    public InquiryViewLimit(BoardAuditLogRepository logs, MemberLookup accounts, PersonalViewPace pace,
                            SettingCache settings) {
        this.logs = logs;
        this.accounts = accounts;
        this.pace = pace;
        this.perHour = settings.number(PER_HOUR);
        this.perDay = settings.number(PER_DAY);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.BOARD;
    }

    /** What stops an account from reading every inquiry's contact. */
    @Override
    public boolean superAdminOnly(String key) {
        return true;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(
                PER_HOUR.definition("상담 문의의 \"개인정보 보기\"를 한 사람이 1시간에 몇 건까지 할 수 있는지 (1~10,000건). 넘으면 막고 긴급 알림",
                        "상담 문의 개인정보 보기 1시간 한도는 1~10000 사이의 정수로 입력하세요."),
                PER_DAY.definition("상담 문의의 \"개인정보 보기\"를 한 사람이 하루(24시간)에 몇 건까지 할 수 있는지 (1~10,000건). 넘으면 막고 긴급 알림",
                        "상담 문의 개인정보 보기 하루 한도는 1~10000 사이의 정수로 입력하세요."));
    }

    @Override
    public List<AppliedLimit> appliedLimits() {
        return List.of(AppliedLimit.feature(191, "상담 문의", "이름·연락처를 본 문의 수", "게시판 관리자마다",
                most().texts(SUBJECT), "개인정보 보기만 거절, 시간이 지나면 풀림", HOUR_KEY));
    }

    /** Refuses (429) one more inquiry than allowed; the caller's transaction writes the audit row counted next time. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void check(User viewer, Long articleId) {
        accounts.hold(viewer.getId());
        pace.check(SUBJECT, most(), viewer.getId(), viewer.getUsername(), articleId,
                since -> logs.findTargetsLastSeen(viewer.getId(), ACTIONS, since));
    }

    private PersonalViewPace.Most most() {
        return new PersonalViewPace.Most(perHour.get(), perDay.get());
    }

    @Override
    public List<AdminAlertLink> adminAlertLinks() {
        return List.of(new AdminAlertLink(PersonalViewPace.KIND, "inquiry-", "board-audit-logs",
                "/admin/board-audit-logs", "게시판 감사 로그 보기"));
    }
}
