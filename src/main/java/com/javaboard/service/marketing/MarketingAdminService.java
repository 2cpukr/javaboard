package com.javaboard.service.marketing;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.marketing.MarketingAudience;
import com.javaboard.domain.marketing.MarketingCampaign;
import com.javaboard.domain.marketing.MarketingKind;
import com.javaboard.dto.marketing.MarketingRequest;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.marketing.MarketingCampaignRepository;
import com.javaboard.repository.marketing.MarketingFailureRepository;
import com.javaboard.repository.member.UserGroupRepository;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.editor.RichDocuments;
import com.javaboard.service.member.level.MemberLevels;
import com.javaboard.service.settings.DisplayTime;
import com.javaboard.service.settings.SettingChanges;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

/**
 * Site mailings (marketing and notices) on the admin menu {@value #MENU}: saving one (sent later from the queue by {@link MarketingWorker},
 * at its time or at once), canceling one that has not started, stopping one being sent (중지), asking the queue to take
 * back what a finished one sent (회수, {@link MarketingRecaller}) and deleting one that ended (its failures go with it).
 * Each change is audited in the same transaction.
 */
@Service
public class MarketingAdminService {

    public static final String MENU = "marketing";
    /** A time chosen a moment ago may have passed by the time it is saved; an earlier one is a slip and would go out at once. */
    private static final Duration LATE = Duration.ofMinutes(5);

    private final MarketingCampaignRepository campaigns;
    private final MarketingFailureRepository failures;
    private final MarketingSenders senders;
    private final RichDocuments documents;
    private final MemberLevels levels;
    private final UserGroupRepository groups;
    private final DisplayTime displayTime;
    private final AuditRecorder audit;
    private final MarketingFooter footer;
    private final SettingChanges changes;

    public MarketingAdminService(MarketingCampaignRepository campaigns, MarketingFailureRepository failures,
                                 MarketingSenders senders, RichDocuments documents,
                                 MemberLevels levels, UserGroupRepository groups, DisplayTime displayTime,
                                 AuditRecorder audit, MarketingFooter footer, SettingChanges changes) {
        this.footer = footer;
        this.changes = changes;
        this.campaigns = campaigns;
        this.failures = failures;
        this.senders = senders;
        this.documents = documents;
        this.levels = levels;
        this.groups = groups;
        this.displayTime = displayTime;
        this.audit = audit;
    }

    @Transactional
    public Long create(MarketingRequest request) {
        boolean notice = request.kind() == MarketingKind.NOTICE;
        if (!senders.ready(request.channel())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "channel",
                    request.channel().label() + " 발송은 아직 준비 중입니다.");
        }
        if (notice && !senders.recallable(request.channel())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "channel", "공지는 알림이나 쪽지로만 보낼 수 있습니다.");
        }
        if (!notice && !senders.consentAsked()) {
            throw new BusinessException(HttpStatus.CONFLICT, "channel",
                    "약관 관리에서 마케팅 정보 수신 동의를 켜야 보낼 수 있습니다.");
        }
        Integer minLevel = null;
        Long groupId = null;
        if (request.audience() == MarketingAudience.LEVEL) {
            if (request.minLevel() == null || !levels.inUse(request.minLevel())) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "minLevel", "회원 레벨을 고르세요.");
            }
            minLevel = request.minLevel();
        } else if (request.audience() == MarketingAudience.GROUP) {
            if (request.groupId() == null || !groups.existsById(request.groupId())) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "groupId", "회원 그룹을 고르세요.");
            }
            groupId = request.groupId();
        }
        var checked = documents.check(request.contentDoc());
        if (!checked.images().isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "contentDoc", "발송 본문에는 이미지를 넣을 수 없습니다.");
        }
        if (checked.text().isBlank()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "contentDoc", "본문을 입력하세요.");
        }
        if (checked.text().length() > MarketingRequest.MAX_CONTENT) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "contentDoc", "본문은 10,000자 이하로 입력하세요.");
        }
        var sendAt = request.sendAt() == null ? Instant.now() : displayTime.toInstant(request.sendAt());
        if (sendAt.isBefore(Instant.now().minus(LATE))) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "sendAt", "이미 지난 때입니다. 보낼 날짜와 시각을 확인해 주세요.");
        }
        var title = request.title().strip();
        MarketingCampaign campaign;
        if (notice) {
            var expiresAt = request.expiresOn() == null ? null
                    : displayTime.toInstant(request.expiresOn().plusDays(1).atStartOfDay());
            if (expiresAt != null && !expiresAt.isAfter(sendAt)) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "expiresOn", "유효기간은 보낼 날 이후로 고르세요.");
            }
            campaign = MarketingCampaign.notice(request.channel(), request.audience(), minLevel, groupId, title,
                    checked.text(), checked.json(), sendAt, expiresAt, MarketingLinks.newKey());
        } else {
            campaign = new MarketingCampaign(request.channel(), request.audience(), minLevel, groupId, null, title,
                    checked.text(), checked.json(), sendAt, MarketingLinks.newKey());
        }
        var saved = campaigns.save(campaign);
        audit.recordAdminAction(AuditAction.MARKETING_CREATE, String.valueOf(saved.getId()),
                "kind=" + saved.getKind().name() + ", channel=" + request.channel().name()
                        + ", audience=" + request.audience().name());
        return saved.getId();
    }

    /** Cancels a mailing that has not started (409 once it has). */
    @Transactional
    public void cancel(Long id) {
        if (!find(id).cancel()) {
            throw new BusinessException(HttpStatus.CONFLICT, "이미 보내기 시작했거나 끝난 발송은 취소할 수 없습니다.");
        }
        audit.recordAdminAction(AuditAction.MARKETING_CANCEL, String.valueOf(id));
    }

    /** Stops a mailing being sent: the queue stops at the next member (409 when it is not being sent). */
    @Transactional
    public void stop(Long id) {
        find(id);
        if (campaigns.stop(id, Instant.now()) == 0) {
            throw new BusinessException(HttpStatus.CONFLICT, "보내는 중인 발송만 중지할 수 있습니다. 시작 전이면 취소하세요.");
        }
        audit.recordAdminAction(AuditAction.MARKETING_STOP, String.valueOf(id));
    }

    /**
     * Asks the queue to take back the notifications or messages a finished (or stopped) mailing sent (409 for another
     * way, while it is sent, or when it was asked back already).
     */
    @Transactional
    public void recall(Long id) {
        var campaign = find(id);
        if (!senders.recallable(campaign.getChannel())) {
            throw new BusinessException(HttpStatus.CONFLICT, campaign.getChannel().label() + " 발송은 회수할 수 없습니다.");
        }
        if (!campaign.requestRecall()) {
            throw new BusinessException(HttpStatus.CONFLICT,
                    "끝났거나 중지한 발송만, 한 번 회수할 수 있습니다. 보내는 중이면 먼저 중지하세요.");
        }
        audit.recordAdminAction(AuditAction.MARKETING_RECALL, String.valueOf(id));
    }

    /** Deletes a mailing that ended, with its failures; its links stop working (409 while it waits or is sent). */
    @Transactional
    public void delete(Long id) {
        var campaign = find(id);
        if (!campaign.getStatus().finished()) {
            throw new BusinessException(HttpStatus.CONFLICT, "예약 중이거나 보내는 중인 발송은 지울 수 없습니다. 먼저 취소하세요.");
        }
        if (campaign.recalling()) {
            throw new BusinessException(HttpStatus.CONFLICT, "회수가 끝난 뒤에 지울 수 있습니다.");
        }
        failures.deleteByCampaign(id);
        campaigns.delete(campaign);
        audit.recordAdminAction(AuditAction.MARKETING_DELETE, String.valueOf(id));
    }

    /** Saves the common footer (audited as a setting change, only when it changed). */
    @Transactional
    public void saveFooter(String text) {
        var value = text == null ? "" : text.strip();
        if (value.length() > MarketingFooter.MAX_LENGTH) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "footer",
                    "공통 문구는 " + MarketingFooter.MAX_LENGTH + "자 이하로 입력하세요.");
        }
        changes.saveIfChanged(MarketingFooter.KEY, footer.text(), value);
    }

    private MarketingCampaign find(Long id) {
        return campaigns.findById(id)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "발송을 찾을 수 없습니다."));
    }
}
