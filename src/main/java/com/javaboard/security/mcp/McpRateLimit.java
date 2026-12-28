package com.javaboard.security.mcp;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.domain.ratelimit.RateLimitArea;
import com.javaboard.security.RateLimiter;
import com.javaboard.service.ratelimit.RateLimitRecorder;
import com.javaboard.service.settings.AppliedLimit;
import com.javaboard.service.settings.AppliedLimits;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * How many MCP calls one visitor address ({@value #GUEST_KEY}) or one member ({@value #MEMBER_KEY}) may make, apart
 * from the web and app limits: an AI app calls several tools for one question, and visitors are where crawling comes
 * from, so they get the tighter rules. What an AI app writes for a member counts against its own tighter rules, too
 * ({@value #WRITE_KEY}): going over refuses writing only. Going over the others refuses that address or member for {@value #BLOCK_KEY} minutes (429).
 * Tests start without limits ({@code javaboard.mcp.default-rate-limits=false}).
 */
@Component
public class McpRateLimit implements SiteSettingDefinitions, AppliedLimits {

    public static final String GUEST_KEY = "mcp.guest_rate_limits";
    public static final String MEMBER_KEY = "mcp.member_rate_limits";
    public static final String WRITE_KEY = "mcp.member_write_rate_limits";
    public static final String BLOCK_KEY = "mcp.rate_block_minutes";
    public static final String DEFAULT_GUEST = "1분 30\n1시간 300\n1일 1000";
    public static final String DEFAULT_MEMBER = "1분 60\n1시간 1000\n1일 5000";
    public static final String DEFAULT_WRITE = "1분 2\n1시간 10\n1일 30";
    static final int DEFAULT_BLOCK_MINUTES = 10;

    private final String defaultGuest;
    private final String defaultMember;
    private final String defaultWrite;
    private final RateLimiter limiter;
    private final RateLimiter.Limit guest;
    private final RateLimiter.Limit member;
    private final RateLimiter.Limit write;

    private final RateLimitRecorder recorder;

    public McpRateLimit(SettingCache cache, RateLimitRecorder recorder,
                        @Value("${javaboard.mcp.default-rate-limits:true}") boolean defaultLimits) {
        this.recorder = recorder;
        this.defaultGuest = defaultLimits ? DEFAULT_GUEST : "";
        this.defaultMember = defaultLimits ? DEFAULT_MEMBER : "";
        this.defaultWrite = defaultLimits ? DEFAULT_WRITE : "";
        this.limiter = new RateLimiter(cache, BLOCK_KEY, DEFAULT_BLOCK_MINUTES, Clock.systemUTC());
        this.guest = limiter.limit(GUEST_KEY, defaultGuest);
        this.member = limiter.limit(MEMBER_KEY, defaultMember);
        this.write = limiter.limit(WRITE_KEY, defaultWrite);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.RATE_LIMIT;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(
                RateLimiter.rulesSetting(GUEST_KEY, defaultGuest,
                        "비회원 MCP 호출 한도(IP마다, 한 줄에 '기간 개수', 예: 1분 30). 웹·앱 한도와 따로 셈. 비우면 제한 없음"),
                RateLimiter.rulesSetting(MEMBER_KEY, defaultMember,
                        "회원 MCP 호출 한도(계정마다, 한 줄에 '기간 개수', 예: 1분 60). 비우면 제한 없음"),
                RateLimiter.rulesSetting(WRITE_KEY, defaultWrite,
                        "회원 MCP 쓰기 한도: AI 앱이 회원 한 명의 이름으로 올리는 새 글과 댓글을 합한 수(한 줄에 '기간 개수', 예: 1시간 10). 넘으면 쓰기만 막힘. 비우면 제한 없음"),
                RateLimiter.blockSetting(BLOCK_KEY, DEFAULT_BLOCK_MINUTES,
                        "MCP 호출 한도를 넘으면 막는 시간(분, 0~1440): 그동안 그 IP(또는 회원)의 MCP 호출을 모두 거절. 넘은 기간(예: 1일)이 더 남았으면 그 끝까지 거절하고, 0이면 그 끝까지만"));
    }

    @Override
    public List<AppliedLimit> appliedLimits() {
        var outcome = limiter.outcome("MCP 호출");
        return List.of(
                AppliedLimit.throttle(30, RateLimitArea.MCP.label(), "비회원 AI 앱 호출", AppliedLimit.PER_ADDRESS, guest.texts(), outcome, GUEST_KEY),
                AppliedLimit.throttle(31, RateLimitArea.MCP.label(), "회원 AI 앱 호출", AppliedLimit.PER_MEMBER, member.texts(), outcome, MEMBER_KEY),
                AppliedLimit.throttle(32, RateLimitArea.MCP.label(), "회원 AI 앱이 쓰는 글·댓글", AppliedLimit.PER_MEMBER, write.texts(), limiter.outcome("MCP 쓰기"), WRITE_KEY));
    }

    /** Counts one call of a visitor address; how long it must wait when refused. */
    public Optional<Duration> guest(String address) {
        return counted(limiter.refusal("ip:" + address, List.of(guest)), address, null);
    }

    /** Counts one call of a member (from {@code address}); how long they must wait when refused. */
    public Optional<Duration> member(Long userId, String address) {
        return counted(limiter.refusal("member:" + userId, List.of(member)), address, userId);
    }

    /** Counts one post or comment an AI app writes for a member; how long it must wait when refused. */
    public Optional<Duration> write(Long userId, String address) {
        return counted(limiter.refusal("write:" + userId, List.of(write)), address, userId);
    }

    /** Records going over ({@link RateLimitRecorder}, once each time) and counts what is refused. */
    private Optional<Duration> counted(Optional<RateLimiter.Refusal> refused, String address, Long userId) {
        refused.filter(RateLimiter.Refusal::started)
                .ifPresent(over -> recorder.wentOver(RateLimitArea.MCP, address, userId, over.retryAfter()));
        refused.ifPresent(over -> recorder.refused(RateLimitArea.MCP, address, userId));
        return refused.map(RateLimiter.Refusal::retryAfter);
    }
}
