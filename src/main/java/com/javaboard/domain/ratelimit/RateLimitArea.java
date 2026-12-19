package com.javaboard.domain.ratelimit;

/** Which request limit a client went over (V82 {@code rate_limit_logs.area}, V88). */
public enum RateLimitArea {
    /** The site's request limits ({@code web.rate_limits}, {@code web.write_rate_limits}). */
    WEB("웹 요청"),
    /** Too many of the site's requests ended in 404 ({@code web.not_found_limits}): mostly scanners. */
    WEB_NOT_FOUND("없는 주소 요청"),
    /** The member app's request limits ({@code app.rate_limits}, {@code app.write_rate_limits}). */
    APP("앱 요청"),
    /** The MCP connector's call limits ({@code mcp.guest_rate_limits}, {@code mcp.member_rate_limits}). */
    MCP("MCP 호출"),
    /** Security failures recorded per address per minute (login failures, refused links, the bot check). */
    SECURITY_LOG("보안 실패 기록");

    private final String label;

    RateLimitArea(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
