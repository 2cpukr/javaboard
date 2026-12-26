package com.javaboard.service.message;

import com.javaboard.dto.common.PageNavigation;
import com.javaboard.repository.message.MessageBlockRepository;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.settings.AdminListSettings;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * 회원끼리 차단 for administrators: members by how many members blocked them (most first), and one member's blocks with
 * when and the reasons given. Who blocked whom is not shown (the least the screen needs).
 */
@Service
public class MemberBlockAdminService {

    public static final String MENU = "member-blocks";

    /** A blocked member: how many blocked them and the latest. */
    public record Blocked(Long userId, String name, long count, String latest) {
    }

    /** One block of a member: when, and the reason ({@code null} if none was given). */
    public record Entry(String time, String reason) {
    }

    private final MessageBlockRepository blocks;
    private final MemberDisplayNames names;
    private final DisplayTime displayTime;
    private final AdminListSettings listSettings;

    public MemberBlockAdminService(MessageBlockRepository blocks, MemberDisplayNames names, DisplayTime displayTime,
                                   AdminListSettings listSettings) {
        this.blocks = blocks;
        this.names = names;
        this.displayTime = displayTime;
        this.listSettings = listSettings;
    }

    /** One page (1-based) of blocked members, most blocked first. */
    @Transactional(readOnly = true)
    public Page<Blocked> page(int page) {
        var rows = blocks.mostBlocked(PageRequest.of(PageNavigation.index(page), listSettings.pageSize()));
        var people = names.of(rows.getContent().stream().map(row -> (Long) row[0]).toList());
        return rows.map(row -> new Blocked((Long) row[0], MemberDisplayNames.nameOf(people, (Long) row[0]),
                ((Number) row[1]).longValue(), displayTime.format((Instant) row[2])));
    }

    /** The member's name, for the page of their blocks. */
    @Transactional(readOnly = true)
    public String name(Long userId) {
        return MemberDisplayNames.nameOf(names.of(List.of(userId)), userId);
    }

    /** One page (1-based) of the blocks of {@code userId}, newest first. */
    @Transactional(readOnly = true)
    public Page<Entry> entries(Long userId, int page) {
        return blocks.reasonsFor(userId, PageRequest.of(PageNavigation.index(page), listSettings.pageSize()))
                .map(row -> new Entry(displayTime.format((Instant) row[0]), (String) row[1]));
    }
}
