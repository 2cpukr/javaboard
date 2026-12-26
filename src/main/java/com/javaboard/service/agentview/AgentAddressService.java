package com.javaboard.service.agentview;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.dto.analytics.AgentTotal;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.analytics.UserAgentDailyStatRepository;
import com.javaboard.repository.analytics.UserAgentIpStatRepository;
import com.javaboard.security.menu.AdminMenuAccess;
import com.javaboard.service.agentview.AgentAddresses.Address;
import com.javaboard.service.agentview.AgentAddresses.Range;
import com.javaboard.service.analytics.UserAgentAddressCounter;
import com.javaboard.service.block.UserAgentRules;
import com.javaboard.service.member.MemberMask;
import com.javaboard.service.member.OpenedPersonal;
import com.javaboard.service.ratelimit.RateLimitLogQueryService;
import com.javaboard.service.ratelimit.RequestAgent;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Where a User-Agent of the statistics came from over the last {@value #DAYS} days, to tell whether to block its name or
 * an address. The addresses are counted by {@link UserAgentAddressCounter} and grouped by their masked form, which is
 * nearly the range they are blocked by.
 */
@Service
public class AgentAddressService {

    static final int DAYS = 30;
    public static final int MAX_ADDRESSES = 500;
    /** Percent of the requests from one address that make it "nearly all". */
    private static final int NEARLY_ALL = 90;
    private static final int MOST = 50;

    private final UserAgentDailyStatRepository agents;
    private final UserAgentIpStatRepository addresses;
    private final RateLimitLogQueryService rateLimits;
    private final UserAgentRules rules;
    private final AdminMenuAccess access;
    private final OpenedPersonal opened;
    private final StorageTimeZone storageTimeZone;
    private final DisplayTime displayTime;

    public AgentAddressService(UserAgentDailyStatRepository agents, UserAgentIpStatRepository addresses,
                               RateLimitLogQueryService rateLimits, UserAgentRules rules, AdminMenuAccess access,
                               OpenedPersonal opened, StorageTimeZone storageTimeZone, DisplayTime displayTime) {
        this.agents = agents;
        this.addresses = addresses;
        this.rateLimits = rateLimits;
        this.rules = rules;
        this.access = access;
        this.opened = opened;
        this.storageTimeZone = storageTimeZone;
        this.displayTime = displayTime;
    }

    /** The User-Agent of row {@code id} of the daily statistics; 404 when there is no such row (any more). */
    @Transactional(readOnly = true)
    public AgentAddresses of(long id) {
        var agent = agents.findById(id)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "기록을 찾을 수 없습니다."));
        var from = LocalDate.now(storageTimeZone.zone()).minusDays(DAYS - 1);
        var since = from.atStartOfDay(storageTimeZone.zone()).toInstant();
        var total = addresses.total(agent.getAgentHash(), from);
        var found = addresses.addresses(agent.getAgentHash(), from, MAX_ADDRESSES);
        var ips = found.stream().map(UserAgentIpStatRepository.Address::ipAddress).toList();
        boolean showsThrottling = access.canRead(RateLimitLogQueryService.MENU);
        var throttled = showsThrottling ? rateLimits.timesOf(ips, since) : null;
        var ranges = found.stream().collect(Collectors.groupingBy(row -> MemberMask.ip(row.ipAddress()), LinkedHashMap::new,
                        Collectors.toList())).entrySet().stream()
                .map(range -> range(range.getKey(), range.getValue(), total.requests(), throttled))
                .sorted(Comparator.comparingLong(Range::requests).reversed()).toList();
        boolean oneSource = !found.isEmpty() && found.getFirst().requests() * 100 >= total.requests() * NEARLY_ALL;

        var userAgent = agent.getUserAgent();
        var sender = RequestAgent.of(userAgent);
        var all = agents.totalOf(from, agent.getAgentHash());
        var rule = rules.match(userAgent).orElse(null);
        return new AgentAddresses(userAgent, sender.described(), sender.trust(), all.map(AgentTotal::requests).orElse(0L),
                all.map(AgentTotal::blocked).orElse(0L), total.requests(), total.addresses(),
                share(found, ranges, total, oneSource), rule, showsThrottling ? rateLimits.heldOff(ips) : null,
                AgentAdvice.of(userAgent, rule != null, oneSource), ranges,
                ranges.isEmpty() ? 0 : ranges.getFirst().requests(), total.addresses() > found.size());
    }

    /** @param throttled how often each address went over a limit; {@code null} when that may not be looked at */
    private Range range(String label, List<UserAgentIpStatRepository.Address> rows, long total, Map<String, Long> throttled) {
        var shown = rows.stream().map(row -> {
            var ip = opened.ip(row.ipAddress());
            return new Address(row.id(), ip, !ip.equals(row.ipAddress()), row.requests(), row.blocked(),
                    throttled == null ? null : throttled.getOrDefault(row.ipAddress(), 0L), displayTime.formatMinutes(row.last()));
        }).toList();
        long requests = shown.stream().mapToLong(Address::requests).sum();
        return new Range(label, requests, percent(requests, total), shown.stream().mapToLong(Address::blocked).sum(),
                throttled == null ? null : shown.stream().mapToLong(Address::throttled).sum(),
                displayTime.formatMinutes(rows.stream().map(UserAgentIpStatRepository.Address::last)
                        .max(Comparator.naturalOrder()).orElseThrow()), shown);
    }

    /** "요청의 96%가 한 대역(203.0.113.*)에서 왔습니다", unless there is only one address or no such range. */
    private static String share(List<UserAgentIpStatRepository.Address> found, List<Range> ranges,
                                UserAgentIpStatRepository.Total total, boolean oneSource) {
        if (found.size() < 2) {
            return null;
        }
        if (oneSource) {
            return "요청의 " + percent(found.getFirst().requests(), total.requests()) + "가 IP 하나에서 왔습니다";
        }
        var top = ranges.getFirst();
        return ranges.size() > 1 && top.addresses().size() > 1 && top.requests() * 100 >= total.requests() * MOST
                ? "요청의 " + top.percent() + "가 한 대역(" + top.label() + ")에서 왔습니다" : null;
    }

    /** Whole percents that never round up to all of it, or down to nothing. */
    private static String percent(long part, long total) {
        long percent = total == 0 ? 0 : part * 100 / total;
        return percent == 0 ? "1% 미만" : percent + "%";
    }
}
