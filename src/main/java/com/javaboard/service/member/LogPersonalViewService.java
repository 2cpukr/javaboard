package com.javaboard.service.member;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.dto.member.LogPersonal;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.common.NewTransaction;
import com.javaboard.security.CurrentAdmin;
import com.javaboard.service.audit.AuditRecorder;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.function.LongFunction;

/**
 * "개인정보 보기" on the log screens: the member and the IP address of one row whole, where the screen shows them masked
 * ({@link MemberMask}). Every request is audited with whose they are and which row it was, never the values
 * ({@code LOG_MEMBER_VIEW}: the member's id; {@code LOG_ADDRESS_VIEW}: the row, when it has no member), and counts
 * within the same limit as a member's details ({@link MemberInfoViewLimit}). What the administrator opened within the hour
 * is shown again without either ({@link OpenedPersonal}).
 */
@Service
public class LogPersonalViewService {

    private final CurrentAdmin currentAdmin;
    private final AuditRecorder auditRecorder;
    private final MemberInfoViewLimit limit;
    private final PersonalViewPace pace;
    private final OpenedPersonal opened;
    private final NewTransaction transaction;

    public LogPersonalViewService(CurrentAdmin currentAdmin, AuditRecorder auditRecorder, MemberInfoViewLimit limit,
                                  PersonalViewPace pace, OpenedPersonal opened, NewTransaction transaction) {
        this.currentAdmin = currentAdmin;
        this.auditRecorder = auditRecorder;
        this.limit = limit;
        this.pace = pace;
        this.opened = opened;
        this.transaction = transaction;
    }

    /**
     * Row {@code id} of the log whose menu is {@code log}, read with {@code row}; 404 when there is none. The
     * transaction ends before an excess is told, so the alert outlives the refusal.
     */
    public LogPersonal show(String log, long id, LongFunction<Optional<LogPersonal>> row) {
        try {
            var seen = transaction.get(() -> read(log, id, row));
            opened.open(seen.adminUserId(), seen.row());
            return seen.row();
        } catch (PersonalViewPace.Exceeded e) {
            pace.tell(e);
            throw e;
        }
    }

    private record Seen(Long adminUserId, LogPersonal row) {
    }

    private Seen read(String log, long id, LongFunction<Optional<LogPersonal>> row) {
        var admin = currentAdmin.require();
        var found = row.apply(id)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "기록을 찾을 수 없습니다."));
        if (opened.covers(admin.getId(), found)) {
            return new Seen(admin.getId(), found);
        }
        var place = log + ":" + id;
        if (found.memberId() != null) {
            limit.check(admin, found.memberId());
            auditRecorder.recordAdminAction(AuditAction.LOG_MEMBER_VIEW, String.valueOf(found.memberId()), "row=" + place);
        } else {
            limit.check(admin, place);
            auditRecorder.recordAdminAction(AuditAction.LOG_ADDRESS_VIEW, place);
        }
        return new Seen(admin.getId(), found);
    }
}
