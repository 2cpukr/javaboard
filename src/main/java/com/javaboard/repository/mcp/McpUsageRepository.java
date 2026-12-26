package com.javaboard.repository.mcp;

import com.javaboard.domain.mcp.McpUsage;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public interface McpUsageRepository extends JpaRepository<McpUsage, Long> {

    /** Adds calls to a member's row of the month on a board; 0 when there is no such row yet. */
    @Modifying
    @Query("update McpUsage u set u.calls = u.calls + :calls, u.updatedAt = :now "
            + "where u.usageMonth = :month and u.userId = :userId and u.boardId = :boardId")
    int addMember(LocalDate month, Long userId, Long boardId, long calls, Instant now);

    /** Adds calls to a visitor address's row of the month on a board; 0 when there is no such row yet. */
    @Modifying
    @Query("update McpUsage u set u.calls = u.calls + :calls, u.updatedAt = :now "
            + "where u.usageMonth = :month and u.userId is null and u.ipAddress = :ipAddress and u.boardId = :boardId")
    int addAddress(LocalDate month, String ipAddress, Long boardId, long calls, Instant now);

    /** Members of the month by calls, most first: {@code [userId, calls, one of its rows]}. */
    @Query("select u.userId, sum(u.calls), max(u.id) from McpUsage u where u.usageMonth = :month and u.userId is not null "
            + "group by u.userId order by sum(u.calls) desc, u.userId")
    List<Object[]> sumByMember(LocalDate month, Pageable page);

    /** Visitor addresses of the month by calls, most first: {@code [ipAddress, calls, one of its rows]}. */
    @Query("select u.ipAddress, sum(u.calls), max(u.id) from McpUsage u where u.usageMonth = :month and u.userId is null "
            + "group by u.ipAddress order by sum(u.calls) desc, u.ipAddress")
    List<Object[]> sumByAddress(LocalDate month, Pageable page);

    /** Boards of the month by calls: {@code [boardId, member calls, visitor calls]}. */
    @Query("select u.boardId, sum(case when u.userId is not null then u.calls else 0 end), "
            + "sum(case when u.userId is null then u.calls else 0 end) from McpUsage u where u.usageMonth = :month "
            + "group by u.boardId order by sum(u.calls) desc, u.boardId")
    List<Object[]> sumByBoard(LocalDate month);

    /** Calls added up; {@code count} is 0 and the times are {@code null} for none. */
    record Calls(long count, Instant first, Instant last) {
    }

    /** The calls of a visitor address since the month {@code from} (index {@code idx_mcp_usage_address}). */
    @Query("select new com.javaboard.repository.mcp.McpUsageRepository$Calls(coalesce(sum(u.calls), 0), min(u.createdAt), "
            + "max(u.updatedAt)) from McpUsage u where u.usageMonth >= :from and u.userId is null and u.ipAddress = :address")
    Calls callsOf(String address, LocalDate from);

    /** Months that have calls, newest first. */
    @Query("select distinct u.usageMonth from McpUsage u order by u.usageMonth desc")
    List<LocalDate> months(Pageable page);
}
