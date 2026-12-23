package com.javaboard.service.mcp;

import com.javaboard.service.partition.RetainedLogs;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Keeps the AI connection (MCP) call statistics ({@code mcp_usage}) for {@value #KEY} months; older monthly partitions
 * are dropped on the 15th with the other logs (사용자 결정 2026-12-20).
 */
@Component
public class McpUsageRetention implements RetainedLogs {

    public static final String KEY = "log.mcp_usage_retention_months";

    @Override
    public List<Period> retainedLogs() {
        return List.of(new Period(KEY, List.of("mcp_usage"), DEFAULT_MONTHS, LEAST_MONTHS,
                "AI 연결(MCP) 호출 통계를 보관할 개월 수 (3~120)"));
    }
}
