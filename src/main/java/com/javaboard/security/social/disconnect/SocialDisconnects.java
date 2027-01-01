package com.javaboard.security.social.disconnect;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.SecurityFailureAuditor;
import com.javaboard.service.member.SocialDisconnectService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Takes what the SNSs report when a person ended the connection over there ({@code /webhooks/social/<provider>}). Only
 * a notice proven to be the SNS's own ({@link DisconnectNotice}) changes anything; a refused one is in the security log
 * under the usual cap. Nothing of a notice is kept or logged.
 */
@Service
public class SocialDisconnects {

    /** Where the SNSs report to, before the provider's id. */
    public static final String PATH = "/webhooks/social/";

    private final List<DisconnectNotice> notices;
    private final SocialDisconnectService members;
    private final SecurityFailureAuditor auditor;

    SocialDisconnects(List<DisconnectNotice> notices, SocialDisconnectService members, SecurityFailureAuditor auditor) {
        this.notices = List.copyOf(notices);
        this.members = members;
        this.auditor = auditor;
    }

    /**
     * The answer the SNS expects, the same whether or not the person is a member here. 404 for an SNS without notices
     * or without its keys, 403 when the notice is not proven.
     */
    public HttpStatus report(String provider, HttpServletRequest request) {
        var notice = notices.stream().filter(each -> each.provider().equals(provider) && each.configured())
                .findFirst().orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "받지 않는 주소입니다."));
        var ended = notice.read(request);
        if (ended.isEmpty()) {
            auditor.recordFailure(AuditAction.ACCESS_DENIED, PATH + notice.provider(), "SOCIAL_DISCONNECT_UNPROVEN",
                    request.getRemoteAddr(), SecurityFailureAuditor.userAgent(request));
            throw new BusinessException(HttpStatus.FORBIDDEN, "보낸 곳을 확인할 수 없습니다.");
        }
        if (ended.get().user() != null) {
            members.disconnected(notice.provider(), ended.get().user(), ended.get().at());
        }
        return notice.received();
    }
}
