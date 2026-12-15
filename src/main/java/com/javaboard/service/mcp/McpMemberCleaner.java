package com.javaboard.service.mcp;

import com.javaboard.domain.mcp.McpAuthCode;
import com.javaboard.domain.mcp.McpUsage;
import com.javaboard.service.member.MemberDataCleaner;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * A purged member's waiting AI app codes and MCP call counts are deleted with them (their AI app sign-ins are app
 * sign-ins, see {@code AppSessionMemberCleaner}).
 */
@Component
public class McpMemberCleaner implements MemberDataCleaner {

    private final EntityManager entityManager;

    public McpMemberCleaner(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public List<Class<?>> entities() {
        return List.of(McpAuthCode.class, McpUsage.class);
    }

    @Override
    public void clean(Long userId) {
        MemberDataCleaner.execute(entityManager, userId, "delete from McpAuthCode c where c.userId = :id",
                "delete from McpUsage u where u.userId = :id");
    }
}
