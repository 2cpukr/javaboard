package com.javaboard.security.mcp;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.domain.ratelimit.RateLimitArea;
import com.javaboard.security.RateLimiter;
import com.javaboard.service.ratelimit.RateLimitRecorder;
import com.javaboard.service.mcp.McpSettings;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * How many MCP calls one visitor address ({@value #GUEST_KEY}) or one member ({@value #MEMBER_KEY}) may make, apart
 * from the web and app limits: an AI app calls several tools for one question, and visitors are where crawling comes
 * from, so they get the tighter rules. Going over refuses that address or member for {@value #BLOCK_KEY} minutes (429).
 * Tests start without limits ({@code javaboard.mcp.default-rate-limits=false}).
 */
@Component
public class McpRateLimit implements SiteSettingDefinitions {

    public static final String GUEST_KEY = "mcp.guest_rate_limits";
    public static final String MEMBER_KEY = "mcp.member_rate_limits";
    public static final String BLOCK_KEY = "mcp.rate_block_minutes";
    public static final String DEFAULT_GUEST = "1분 30\n1시간 300\n1일 1000";
    public static final String DEFAULT_MEMBER = "1분 60\n1시간 1000";
    static final int DEFAULT_BLOCK_MINUTES = 10;

    private final String defaultGuest;
    private final String defaultMember;
    private final RateLimiter limiter;
    private final RateLimiter.Limit guest;
    private final RateLimiter.Limit member;

    private final RateLimitRecorder recorder;

    public McpRateLimit(SiteSettingRepository repository, RateLimitRecorder recorder,
                        @Value("${javaboard.mcp.default-rate-limits:true}") boolean defaultLimits,
                        @Value("${javaboard.mcp.settings-cache-ttl:30s}") Duration cacheTtl) {
        this.recorder = recorder;
        this.defaultGuest = defaultLimits ? DEFAULT_GUEST : "";
        this.defaultMember = defaultLimits ? DEFAULT_MEMBER : "";
        this.limiter = new RateLimiter(repository, BLOCK_KEY, DEFAULT_BLOCK_MINUTES, cacheTtl, Clock.systemUTC());
        this.guest = limiter.limit(GUEST_KEY, defaultGuest);
        this.member = limiter.limit(MEMBER_KEY, defaultMember);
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
                RateLimiter.blockSetting(BLOCK_KEY, DEFAULT_BLOCK_MINUTES,
                        "MCP 호출 한도를 넘으면 막는 시간(분, 0~1440): 그동안 그 IP(또는 회원)의 MCP 호출을 모두 거절. 0이면 넘은 기간이 끝날 때까지만"));
    }

    /** Counts one call of a visitor address; how long it must wait when refused. */
    public Optional<Duration> guest(String address) {
        return counted(limiter.refusal("ip:" + address, List.of(guest)), address, null);
    }

    /** Counts one call of a member (from {@code address}); how long they must wait when refused. */
    public Optional<Duration> member(Long userId, String address) {
        return counted(limiter.refusal("member:" + userId, List.of(member)), address, userId);
    }

    /** Records going over ({@link RateLimitRecorder}, once each time). */
    private Optional<Duration> counted(Optional<RateLimiter.Refusal> refused, String address, Long userId) {
        refused.filter(RateLimiter.Refusal::started).ifPresent(over -> recorder.wentOver(RateLimitArea.MCP, address, userId));
        return refused.map(RateLimiter.Refusal::retryAfter);
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        limiter.onSaved(event.key());
    }
}
