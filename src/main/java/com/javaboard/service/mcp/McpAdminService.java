package com.javaboard.service.mcp;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.mcp.McpUsage;
import com.javaboard.dto.member.LogPersonal;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.BoardEntry;
import com.javaboard.repository.board.BoardRepository;
import com.javaboard.repository.mcp.McpUsageRepository;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.board.BoardDirectory;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.member.OpenedPersonal;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;

/**
 * The administrator's MCP screen (menu {@value #MENU}): whether the two addresses are open, which boards AI apps may
 * read, and a month of calls by member, visitor address and board. The month's tables cost four queries (three sums,
 * member names); calls still in memory ({@link McpUsageCounter}, at most ten seconds) are not shown yet.
 */
@Service
public class McpAdminService {

    public static final String MENU = "mcp";
    public static final String PAGE = "/admin/" + MENU;
    /** Rows shown in the member and address tables. */
    public static final int TOP = 100;
    private static final int MONTHS = 24;

    public record BoardRow(Long id, String group, String name, String code, boolean open, boolean mcpOpen, boolean mcpWritable) {
    }

    /** A member's calls, the nickname masked ({@code named}: not someone gone), with one of their rows ({@code id}). */
    public record MemberRow(Long id, String name, boolean named, long calls) {
    }

    /** A visitor address's calls, the address masked, with one of its rows ({@code id}). */
    public record AddressRow(Long id, String ipAddress, long calls) {
    }

    public record BoardCalls(String name, long memberCalls, long guestCalls) {
        public long total() {
            return memberCalls + guestCalls;
        }
    }

    public record Month(YearMonth month, List<YearMonth> months, List<MemberRow> members, List<AddressRow> addresses,
                        List<BoardCalls> boards, long memberCalls, long guestCalls) {
    }

    private final BoardDirectory directory;
    private final BoardRepository boards;
    private final McpUsageRepository usage;
    private final MemberDisplayNames names;
    private final McpSettings settings;
    private final AuditRecorder audit;
    private final StorageTimeZone storageTimeZone;
    private final OpenedPersonal opened;

    public McpAdminService(BoardDirectory directory, BoardRepository boards, McpUsageRepository usage,
                           MemberDisplayNames names, McpSettings settings, AuditRecorder audit,
                           StorageTimeZone storageTimeZone, OpenedPersonal opened) {
        this.directory = directory;
        this.boards = boards;
        this.usage = usage;
        this.names = names;
        this.settings = settings;
        this.audit = audit;
        this.storageTimeZone = storageTimeZone;
        this.opened = opened;
    }

    public boolean guestEnabled() {
        return settings.guestEnabled();
    }

    public boolean memberEnabled() {
        return settings.memberEnabled();
    }

    public boolean memberWriteEnabled() {
        return settings.memberWriteEnabled();
    }

    /** Every board in menu order, from the board directory (no query once it is loaded). */
    public List<BoardRow> boards() {
        return directory.all().stream().map(McpAdminService::row).toList();
    }

    private static BoardRow row(BoardEntry board) {
        return new BoardRow(board.id(), board.groupName(), board.name(), board.code(), board.open(), board.mcpOpen(),
                board.mcpWritable());
    }

    /**
     * Lets AI apps read exactly the boards in {@code openIds} and write (for members who allow it) on those of them in
     * {@code writableIds}; others are closed. Only boards whose setting changes are written. Audited as
     * {@link AuditAction#MCP_BOARDS_UPDATE} with how many are open, closed and writable.
     */
    @Transactional
    public List<BoardRow> updateBoards(Collection<Long> openIds, Collection<Long> writableIds) {
        var open = new HashSet<>(openIds);
        var known = directory.all().stream().map(BoardEntry::id).toList();
        if (!known.containsAll(open)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "open", "없는 게시판이 있습니다.");
        }
        if (!known.containsAll(writableIds)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "writable", "없는 게시판이 있습니다.");
        }
        var writable = new HashSet<>(writableIds);
        writable.retainAll(open); // writing needs reading
        var changing = directory.all().stream().filter(board -> board.mcpOpen() != open.contains(board.id())
                        || board.mcpWritable() != writable.contains(board.id()))
                .map(BoardEntry::id).toList();
        if (!changing.isEmpty()) {
            for (Board board : boards.findAllById(changing)) {
                board.changeMcpOpen(open.contains(board.getId()));
                board.changeMcpWritable(writable.contains(board.getId()));
            }
            boards.flush();
        }
        audit.recordAdminAction(AuditAction.MCP_BOARDS_UPDATE, null,
                "open=" + open.size() + ", closed=" + (known.size() - open.size())
                        + ", writable=" + writable.size());
        directory.forget();
        return boards();
    }

    /** The month asked for ({@code yyyy-MM}), or this month when it is missing, malformed or in the future. */
    public YearMonth month(String value) {
        var now = YearMonth.now(storageTimeZone.zone());
        try {
            var month = value == null || value.isBlank() ? now : YearMonth.parse(value.strip());
            return month.isAfter(now) ? now : month;
        } catch (DateTimeParseException e) {
            return now;
        }
    }

    @Transactional(readOnly = true)
    public Month calls(YearMonth month) {
        var first = month.atDay(1);
        var top = PageRequest.of(0, TOP);
        var memberSums = usage.sumByMember(first, top);
        var people = names.of(memberSums.stream().map(row -> (Long) row[0]).toList());
        var members = memberSums.stream()
                .map(row -> new MemberRow((Long) row[2], MemberDisplayNames.maskedNameOf(people, (Long) row[0]),
                        MemberDisplayNames.knownNameOf(people, (Long) row[0]) != null, number(row[1]))).toList();
        var addresses = usage.sumByAddress(first, top).stream()
                .map(row -> new AddressRow((Long) row[2], opened.ip((String) row[0]), number(row[1]))).toList();
        var labels = directory.labels();
        var boardCalls = new ArrayList<BoardCalls>();
        long memberCalls = 0;
        long guestCalls = 0;
        for (var row : usage.sumByBoard(first)) {
            long id = (Long) row[0];
            var calls = new BoardCalls(id == McpUsage.NO_BOARD ? "게시판 없음 (목록·검색 전체 등)"
                    : labels.getOrDefault(id, "지운 게시판 #" + id), number(row[1]), number(row[2]));
            memberCalls += calls.memberCalls();
            guestCalls += calls.guestCalls();
            boardCalls.add(calls);
        }
        var months = new ArrayList<>(usage.months(PageRequest.of(0, MONTHS)).stream().map(YearMonth::from).toList());
        var now = YearMonth.now(storageTimeZone.zone());
        if (!months.contains(now)) {
            months.addFirst(now);
        }
        return new Month(month, months, members, addresses, boardCalls, memberCalls, guestCalls);
    }

    /** Whose calls row {@code id} counts, whole; empty when there is no such row. */
    @Transactional(readOnly = true)
    public Optional<LogPersonal> callerPersonal(long id) {
        return usage.findById(id).map(row -> LogPersonal.named(row.getUserId(), names.known(row.getUserId()),
                row.getIpAddress()));
    }

    private static long number(Object value) {
        return value == null ? 0 : ((Number) value).longValue();
    }
}
