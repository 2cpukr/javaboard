package com.javaboard.service.analytics;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.analytics.UserAgentDailyStat;
import com.javaboard.domain.analytics.UserAgentIpStat;
import com.javaboard.repository.analytics.UserAgentDailyStatRepository;
import com.javaboard.repository.analytics.UserAgentIpStatRepository;
import com.javaboard.service.address.AddressTrail;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** How often an address came and with which User-Agents ({@link UserAgentAddressCounter}); what it asked for is not kept. */
@Component
@Order(5)
public class UserAgentTrail implements AddressTrail {

    /** The rows in links and in the audit log of looked-up addresses. */
    public static final String LOG = "agent-ips";
    public static final String MENU = "agent-search";
    private static final String PLACE = "사이트 접속";
    private static final int MAX_AGENTS = 10;

    private final UserAgentIpStatRepository addresses;
    private final UserAgentDailyStatRepository agents;
    private final StorageTimeZone storageTimeZone;

    public UserAgentTrail(UserAgentIpStatRepository addresses, UserAgentDailyStatRepository agents,
                          StorageTimeZone storageTimeZone) {
        this.addresses = addresses;
        this.agents = agents;
        this.storageTimeZone = storageTimeZone;
    }

    @Override
    public String log() {
        return LOG;
    }

    @Override
    public String menu() {
        return MENU;
    }

    @Override
    public Optional<String> address(long id) {
        return addresses.findById(id).map(UserAgentIpStat::getIpAddress);
    }

    @Override
    public List<Part> parts(String address, Instant since) {
        var from = LocalDate.ofInstant(since, storageTimeZone.zone());
        var sent = addresses.agentsOf(address, from, MAX_AGENTS);
        if (sent.isEmpty()) {
            return List.of(Part.none(PLACE, "없음"));
        }
        var seen = new ArrayList<Seen>();
        Long newest = null;
        for (var one : sent) {
            var agent = agents.findFirstByStatDateGreaterThanEqualAndAgentHashOrderByStatDateDesc(from, one.agentHash());
            agent.map(UserAgentDailyStat::getUserAgent).ifPresent(text -> seen.add(new Seen(text, one.requests())));
            newest = newest == null ? agent.map(UserAgentDailyStat::getId).orElse(null) : newest;
        }
        long requests = sent.stream().mapToLong(UserAgentIpStatRepository.Agent::requests).sum();
        long blocked = sent.stream().mapToLong(UserAgentIpStatRepository.Agent::blocked).sum();
        return List.of(new Part(PLACE, requests,
                sent.stream().map(UserAgentIpStatRepository.Agent::first).min(Comparator.naturalOrder()).orElseThrow(),
                sent.stream().map(UserAgentIpStatRepository.Agent::last).max(Comparator.naturalOrder()).orElseThrow(),
                String.format("요청 %,d, 봇 차단으로 막은 것 %,d", requests, blocked),
                newest == null ? null : "/admin/agent-search/" + newest, seen, List.of(), Set.of()));
    }
}
