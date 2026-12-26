package com.javaboard.service.addressview;

import com.javaboard.domain.ratelimit.AgentKind;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.dto.member.LogPersonal;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.menu.AdminMenuAccess;
import com.javaboard.security.menu.AdminMenuRegistry;
import com.javaboard.service.address.AddressTrail;
import com.javaboard.service.address.AddressTrail.Part;
import com.javaboard.service.address.AddressTrail.Seen;
import com.javaboard.service.auditlog.SecurityTrail;
import com.javaboard.service.member.LogPersonalViewService;
import com.javaboard.service.member.OpenedPersonal;
import com.javaboard.service.ratelimit.RequestAgent;
import com.javaboard.service.settings.DisplayTime;
import com.javaboard.service.visitor.VisitorAgent;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

/**
 * Puts together what one address left in the records ({@link AddressTrail}) of the last {@value #DAYS} days. The address
 * is named by a row of one of them, so it is in no link, and stays masked until the administrator opens it ("개인정보
 * 보기", {@link LogPersonalViewService}). Only records whose menu the administrator may open are read.
 */
@Service
public class AddressOverviewService {

    static final int DAYS = 30;
    private static final int MAX_AGENTS = 10;
    private static final int MAX_PATHS = 20;

    private final List<AddressTrail> trails;
    private final AdminMenuAccess access;
    private final AdminMenuRegistry menus;
    private final AddressStanding standing;
    private final OpenedPersonal opened;
    private final LogPersonalViewService personal;
    private final DisplayTime displayTime;

    public AddressOverviewService(List<AddressTrail> trails, AdminMenuAccess access, AdminMenuRegistry menus,
                                  AddressStanding standing, OpenedPersonal opened, LogPersonalViewService personal,
                                  DisplayTime displayTime) {
        this.trails = trails;
        this.access = access;
        this.menus = menus;
        this.standing = standing;
        this.opened = opened;
        this.personal = personal;
        this.displayTime = displayTime;
    }

    /** The address of row {@code id} of {@code log}; 404 for no such row, 403 without its menu. */
    @Transactional
    public AddressOverview of(String log, long id) {
        var origin = trail(log);
        access.require(origin.menu(), AclPermission.READ);
        var address = origin.address(id).orElseThrow(AddressOverviewService::notFound);
        var since = Instant.now().minus(Duration.ofDays(DAYS));
        var parts = new LinkedHashMap<Part, String>();
        trails.stream().filter(trail -> access.canRead(trail.menu()))
                .forEach(trail -> trail.parts(address, since).forEach(part -> parts.put(part, menus.label(trail.menu()))));

        var agents = sources(parts.keySet(), Part::agents, MAX_AGENTS);
        var sender = agents.isEmpty() ? null
                : RequestAgent.together(agents.stream().map(source -> RequestAgent.of(source.value())).distinct().toList());
        var ip = opened.ip(address);
        return new AddressOverview(log + ":" + id, origin.menu(), menus.label(origin.menu()), "/admin/" + origin.menu(), ip,
                !ip.equals(address), access.canManage(origin.menu()),
                sender == null ? null : RequestAgent.text(sender.kind(), sender.name()), caution(sender),
                agents.stream().map(source -> new AddressOverview.Agent(source.value(), source.where())).toList(),
                robot(agents), time(parts.keySet().stream().map(Part::first).filter(Objects::nonNull).min(Comparator.naturalOrder()).orElse(null)),
                time(parts.keySet().stream().map(Part::last).filter(Objects::nonNull).max(Comparator.naturalOrder()).orElse(null)),
                members(parts.keySet()), standing.hold(address), standing.isBlocked(address), standing.isProtected(address),
                parts.entrySet().stream().map(part -> new AddressOverview.Line(part.getKey().place(), part.getKey().count(),
                        time(part.getKey().last()), part.getKey().summary(), part.getKey().link(), part.getValue())).toList(),
                sources(parts.keySet(), Part::paths, MAX_PATHS).stream()
                        .map(source -> new AddressOverview.Path(source.value(), source.times(), source.places())).toList());
    }

    /** "개인정보 보기" of the screen: the address whole, audited and limited like the row's own. */
    public LogPersonal open(String log, long id) {
        var origin = trail(log);
        access.require(origin.menu(), AclPermission.MANAGE);
        return personal.show(log, id, row -> origin.address(row).map(ip -> LogPersonal.named(null, null, ip)));
    }

    /** An unknown record is refused like one whose menu is not the administrator's. */
    private AddressTrail trail(String log) {
        return trails.stream().filter(trail -> trail.log().equals(log)).findFirst()
                .orElseThrow(() -> new AccessDeniedException("No record " + log));
    }

    /** {@code null} when nobody is known and the sign-ins may not be looked at. */
    private Integer members(Set<Part> parts) {
        var members = new HashSet<Long>();
        parts.forEach(part -> members.addAll(part.members()));
        return members.isEmpty() && !access.canRead(SecurityTrail.MENU) ? null : (Integer) members.size();
    }

    private static String caution(RequestAgent sender) {
        if (sender == null || sender.kind() == AgentKind.BROWSER) {
            return null;
        }
        var caution = RequestAgent.caution(sender.kind(), sender.name());
        return sender.kind() == AgentKind.BROWSERS ? caution
                : (caution == null ? "" : caution + ". ") + "스스로 밝힌 이름이라 거짓일 수도 있습니다";
    }

    /** The name a robot other than a search engine calls itself by; {@code null} without one. */
    private static String robot(List<Source> agents) {
        return agents.stream().map(Source::value).filter(agent -> {
            var sender = RequestAgent.of(agent);
            return sender.kind() == AgentKind.ROBOT && RequestAgent.caution(sender.kind(), sender.name()) == null;
        }).map(VisitorAgent::robotName).findFirst().orElse(null);
    }

    /** A value several records may have, with how often where; {@code times} null when none of them counted it. */
    private record Source(String value, Long times, Map<String, Long> counted, Set<String> placed) {

        Source plus(String place, Seen seen) {
            var counts = new LinkedHashMap<>(counted);
            var places = new LinkedHashSet<>(placed);
            places.add(place);
            if (seen.times() == null) {
                return new Source(value, times, counts, places);
            }
            counts.merge(place, seen.times(), Long::sum);
            return new Source(value, (times == null ? 0 : times) + seen.times(), counts, places);
        }

        String places() {
            return String.join(", ", placed);
        }

        /** {@code 스로틀링 5번, 없는 주소 (404)}. */
        String where() {
            return String.join(", ", placed.stream().map(place -> counted.containsKey(place)
                    ? String.format("%s %,d번", place, counted.get(place)) : place).toList());
        }
    }

    private static List<Source> sources(Set<Part> parts, Function<Part, List<Seen>> values, int max) {
        var sources = new LinkedHashMap<String, Source>();
        parts.forEach(part -> values.apply(part).stream().filter(seen -> seen.value() != null && !seen.value().isBlank())
                .forEach(seen -> sources.put(seen.value(), sources.getOrDefault(seen.value(),
                        new Source(seen.value(), null, Map.of(), Set.of())).plus(part.place(), seen))));
        var sorted = new ArrayList<>(sources.values());
        sorted.sort(Comparator.comparing(source -> source.times() == null ? 0L : -source.times()));
        return List.copyOf(sorted.subList(0, Math.min(max, sorted.size())));
    }

    private String time(Instant time) {
        return displayTime.formatMinutes(time);
    }

    private static BusinessException notFound() {
        return new BusinessException(HttpStatus.NOT_FOUND, "기록을 찾을 수 없습니다.");
    }
}
