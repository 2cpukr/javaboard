package com.javaboard.service.online;

import com.javaboard.domain.mcp.McpClient;
import com.javaboard.dto.common.PageNavigation;
import com.javaboard.dto.member.LogPersonal;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.mcp.McpClientRepository;
import com.javaboard.service.mcp.McpActiveCallers;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.member.OpenedPersonal;
import com.javaboard.service.presence.LiveVisitors;
import com.javaboard.service.settings.AdminListSettings;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 현재 접속자 for administrators: who is on the site ({@link LiveVisitors}) and who reads it with an AI app
 * ({@link McpActiveCallers}), the last seen first. Members show a masked nickname , guests only
 * their masked IP address; "개인정보 보기" asks for one row's ({@link #personal}). Both sources are this server's memory; only the names on the shown page are read.
 */
@Service
public class CurrentVisitorList {

    public static final String MENU = "current-visitors";

    /** What a row is; an AI app's caller is {@code MCP} whether a member or not. */
    public enum Kind {
        MEMBER("회원"), GUEST("비회원"), ROBOT("봇"), MCP("MCP");

        private final String label;

        Kind(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    public record Counts(long members, long guests, long robots, long mcp) {

        public long all() {
            return members + guests + robots + mcp;
        }

        public long of(Kind kind) {
            return switch (kind) {
                case MEMBER -> members;
                case GUEST -> guests;
                case ROBOT -> robots;
                case MCP -> mcp;
            };
        }
    }

    /**
     * A row; {@code nickname} (masked) only for a member and {@code ip} (masked unless the administrator opened it) only
     * for anyone else, {@code screen} not for {@code MCP}. {@code masked}: "개인정보 보기" shows more.
     */
    public record Row(long id, Kind kind, String nickname, String screen, String browser, String ip,
                      boolean masked) {
    }

    private record Entry(long row, Kind kind, Long userId, String screen, String browser, String ipAddress, Long clientId,
                         Instant at) {
    }

    private final LiveVisitors visitors;
    private final McpActiveCallers callers;
    private final McpClientRepository clients;
    private final MemberDisplayNames names;
    private final AdminListSettings listSettings;
    private final OpenedPersonal opened;

    public CurrentVisitorList(LiveVisitors visitors, McpActiveCallers callers, McpClientRepository clients,
                              MemberDisplayNames names, AdminListSettings listSettings, OpenedPersonal opened) {
        this.visitors = visitors;
        this.callers = callers;
        this.clients = clients;
        this.names = names;
        this.listSettings = listSettings;
        this.opened = opened;
    }

    public Counts counts() {
        var kinds = entries().collect(Collectors.groupingBy(Entry::kind, Collectors.counting()));
        return new Counts(kinds.getOrDefault(Kind.MEMBER, 0L), kinds.getOrDefault(Kind.GUEST, 0L),
                kinds.getOrDefault(Kind.ROBOT, 0L), kinds.getOrDefault(Kind.MCP, 0L));
    }

    /** One page (1-based) of {@code kind}, or of everyone when {@code null}. */
    @Transactional(readOnly = true)
    public Page<Row> page(Kind kind, int page) {
        var found = entries().filter(entry -> kind == null || entry.kind() == kind)
                .sorted(Comparator.comparing(Entry::at).reversed()).toList();
        var request = PageRequest.of(PageNavigation.index(page), listSettings.pageSize());
        var shown = found.stream().skip(request.getOffset()).limit(request.getPageSize()).toList();
        return new PageImpl<>(rows(shown), request, found.size());
    }

    /** What row {@code id} masks: a member's nickname, anyone else's IP address. Gone with the visitor. */
    @Transactional(readOnly = true)
    public Optional<LogPersonal> personal(long id) {
        var entry = entries().filter(found -> found.row() == id).findFirst().orElseThrow(() ->
                new BusinessException(HttpStatus.NOT_FOUND, "이미 나간 접속자입니다. 새로 고치면 지금 접속자가 보입니다."));
        return Optional.of(LogPersonal.named(entry.userId(),
                entry.userId() == null ? null : names.known(entry.userId()), entry.ipAddress()));
    }

    private List<Row> rows(List<Entry> entries) {
        var userIds = entries.stream().map(Entry::userId).filter(Objects::nonNull).distinct().toList();
        var people = names.of(userIds);
        var clientIds = entries.stream().map(Entry::clientId).filter(Objects::nonNull).distinct().toList();
        var apps = clients.findAllById(clientIds).stream().collect(Collectors.toMap(McpClient::getId, McpClient::getClientName));
        return entries.stream().map(entry -> row(entry, people, apps)).toList();
    }

    private Row row(Entry entry, Map<Long, String> people, Map<Long, String> apps) {
        boolean member = entry.userId() != null;
        var ip = opened.ip(entry.ipAddress());
        return new Row(entry.row(), entry.kind(),
                member ? MemberDisplayNames.maskedNameOf(people, entry.userId()) : null, entry.screen(),
                apps.getOrDefault(entry.clientId(), entry.browser()), ip,
                member ? MemberDisplayNames.knownNameOf(people, entry.userId()) != null : !Objects.equals(ip, entry.ipAddress()));
    }

    private Stream<Entry> entries() {
        return Stream.concat(
                visitors.now().stream().map(visitor -> new Entry(visitor.row(),
                        visitor.robot() ? Kind.ROBOT : visitor.userId() != null ? Kind.MEMBER : Kind.GUEST,
                        visitor.userId(), visitor.screen(), visitor.browser(), visitor.ipAddress(), null, visitor.at())),
                callers.list().stream().map(caller -> new Entry(caller.row(), Kind.MCP, caller.userId(), null,
                        caller.agent(), caller.ipAddress(), caller.clientId(), caller.at())));
    }
}
