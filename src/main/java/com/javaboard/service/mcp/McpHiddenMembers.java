package com.javaboard.service.mcp;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.repository.member.UserProfileRepository;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.common.KeptValue;
import com.javaboard.service.member.MemberLookup;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.util.HashSet;
import java.util.Set;

/**
 * Members who keep their posts and comments away from AI apps (마이페이지 "AI에 내 글 보이지 않기"): the MCP connector
 * leaves their posts out of lists and search and shows their comments without text. The web is not affected. The few
 * ids are kept in memory for {@code javaboard.mcp.hidden-cache-ttl} (10 minutes) and read again at once on this server
 * when a member changes the choice; another server picks it up when its copy runs out.
 */
@Service
public class McpHiddenMembers {

    private record Snapshot(Set<Long> ids, Set<String> keys) {
    }

    private final UserProfileRepository profiles;
    private final MemberLookup members;
    private final AuditRecorder auditRecorder;
    private final KeptValue<Snapshot> kept;

    public McpHiddenMembers(UserProfileRepository profiles, MemberLookup members, AuditRecorder auditRecorder,
                            @Value("${javaboard.mcp.hidden-cache-ttl:10m}") Duration ttl) {
        this.profiles = profiles;
        this.members = members;
        this.auditRecorder = auditRecorder;
        this.kept = new KeptValue<>(ttl);
    }

    /** Whether the member keeps their writing away from AI apps. */
    public boolean hidden(Long userId) {
        return userId != null && snapshot().ids().contains(userId);
    }

    /** Whether the author with this public id ({@code authorKey} of lists and comments) keeps their writing away. */
    public boolean hiddenKey(String authorKey) {
        return authorKey != null && snapshot().keys().contains(authorKey);
    }

    private Snapshot snapshot() {
        return kept.get(this::read);
    }

    private Snapshot read() {
        var ids = new HashSet<Long>();
        var keys = new HashSet<String>();
        for (var row : profiles.findMcpHidden()) {
            ids.add((Long) row[0]);
            if (row[1] != null) {
                keys.add((String) row[1]);
            }
        }
        return new Snapshot(Set.copyOf(ids), Set.copyOf(keys));
    }

    /** The member's own choice as stored. */
    @Transactional(readOnly = true)
    public boolean choice(Long userId) {
        return profiles.findMcpHidden(userId).orElse(false);
    }

    /** Saves the member's choice; audited as MEMBER_MCP_HIDDEN_UPDATE. */
    @Transactional
    public void choose(Long userId, boolean hidden) {
        var user = members.requireActive(userId);
        profiles.updateMcpHidden(userId, hidden);
        auditRecorder.recordMemberAction(AuditAction.MEMBER_MCP_HIDDEN_UPDATE, user, "hidden=" + hidden);
        kept.clear();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    kept.clear();
                }
            });
        }
    }
}
