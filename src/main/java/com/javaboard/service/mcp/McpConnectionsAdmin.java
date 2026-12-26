package com.javaboard.service.mcp;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.dto.member.LogPersonal;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.app.AppSessionRepository;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * AI apps connected to members' accounts, for the administrators' MCP screen: the {@value #SHOWN} used last (two
 * queries: the connections, the members' names), and ending one, which stops that app at once (its tokens are gone).
 */
@Service
public class McpConnectionsAdmin {

    public static final int SHOWN = 100;

    /** One connection, the member's nickname masked ({@code named}: not someone gone); {@code write}: it may write, too. */
    public record Connection(Long id, String member, boolean named, String app, String connectedAt, String lastUsedAt,
                             boolean write) {
    }

    private final AppSessionRepository signIns;
    private final MemberDisplayNames names;
    private final DisplayTime displayTime;
    private final AuditRecorder audit;

    public McpConnectionsAdmin(AppSessionRepository signIns, MemberDisplayNames names, DisplayTime displayTime,
                               AuditRecorder audit) {
        this.signIns = signIns;
        this.names = names;
        this.displayTime = displayTime;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<Connection> recent() {
        var rows = signIns.findAllMcpSignIns(PageRequest.of(0, SHOWN));
        var people = names.of(rows.stream().map(row -> (Long) row[1]).toList());
        return rows.stream().map(row -> new Connection((Long) row[0], MemberDisplayNames.maskedNameOf(people, (Long) row[1]),
                MemberDisplayNames.knownNameOf(people, (Long) row[1]) != null,
                (String) row[2], displayTime.format((Instant) row[3]), displayTime.format((Instant) row[4]), (Boolean) row[5])).toList();
    }

    /** Whose connection {@code id} is, whole; empty when there is none. */
    @Transactional(readOnly = true)
    public Optional<LogPersonal> personal(long id) {
        return signIns.findMcpSignInOwner(id).stream().findFirst().map(owner -> (Long) owner[0])
                .map(member -> LogPersonal.named(member, names.known(member), null));
    }

    /** Ends a member's AI app connection; audited as {@link AuditAction#MCP_CONNECTION_DELETE}. 404 when there is none. */
    @Transactional
    public void end(Long id) {
        var owner = signIns.findMcpSignInOwner(id).stream().findFirst()
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "연결된 AI 앱을 찾을 수 없습니다."));
        var userId = (Long) owner[0];
        signIns.deleteMcpSignIn(id, userId);
        audit.recordAdminAction(AuditAction.MCP_CONNECTION_DELETE, String.valueOf(userId), "app=" + owner[1]);
    }
}
