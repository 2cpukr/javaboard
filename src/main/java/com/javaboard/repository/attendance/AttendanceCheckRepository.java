package com.javaboard.repository.attendance;

import com.javaboard.domain.attendance.AttendanceCheck;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface AttendanceCheckRepository extends JpaRepository<AttendanceCheck, Long> {

    Optional<AttendanceCheck> findByUser_IdAndCheckDate(Long userId, LocalDate checkDate);

    /** Every attendance of the day, deleted ones too (they keep their arrival slot). */
    long countByCheckDate(LocalDate checkDate);

    /** The days of the month the member attended (deleted greetings are not attendance). */
    @Query("select c.checkDate from AttendanceCheck c where c.user.id = :userId and c.deletedAt is null "
            + "and c.checkDate between :from and :to order by c.checkDate")
    List<LocalDate> findDays(@Param("userId") Long userId, @Param("from") LocalDate from, @Param("to") LocalDate to);

    /** The greetings shown, newest first (without their accounts: the names are read apart, by id). */
    Page<AttendanceCheck> findByDeletedAtIsNullOrderByIdDesc(Pageable pageable);

    /** The greetings of one day for administrators, deleted ones too, in arrival order. */
    @EntityGraph(attributePaths = "user")
    List<AttendanceCheck> findByCheckDateOrderByArrivalRankAsc(LocalDate checkDate);

    /**
     * The week's ranking: user id, attendance points, days attended and the first attendance's id (earlier first on a
     * tie), best first.
     */
    @Query("select c.user.id, sum(c.points), count(c), min(c.id) from AttendanceCheck c where c.deletedAt is null "
            + "and c.checkDate between :from and :to group by c.user.id "
            + "order by sum(c.points) desc, count(c) desc, min(c.id) asc")
    List<Object[]> ranking(@Param("from") LocalDate from, @Param("to") LocalDate to, Pageable pageable);

    boolean existsByCheckDateAndIpHash(LocalDate checkDate, String ipHash);

    /** Clears the address hashes of days before {@code day} (AttendanceIpPurge). */
    @Modifying
    @Query("update AttendanceCheck c set c.ipHash = null where c.checkDate < :day and c.ipHash is not null")
    int clearAddressHashes(@Param("day") LocalDate day);

    /** One day's attendance in arrival order (without accounts: the names are read apart, by id). */
    Page<AttendanceCheck> findByCheckDateAndDeletedAtIsNullOrderByArrivalRankAsc(LocalDate checkDate, Pageable pageable);

    /** One day's rock-paper-scissors results: result and count. */
    @Query("select c.rpsResult, count(c) from AttendanceCheck c where c.checkDate = :day and c.deletedAt is null "
            + "and c.rpsResult is not null group by c.rpsResult")
    List<Object[]> rpsResults(@Param("day") LocalDate day);

    long countByCheckDateAndDeletedAtIsNull(LocalDate checkDate);

    /**
     * The week's longest rock-paper-scissors runs: user id, days in a row, result, id; longest first, earlier first on
     * a tie (the caller keeps each member's best).
     */
    @Query("select c.user.id, c.streakDays, c.rpsResult, c.id from AttendanceCheck c where c.deletedAt is null "
            + "and c.rpsResult is not null and c.checkDate between :from and :to order by c.streakDays desc, c.id asc")
    List<Object[]> rpsRuns(@Param("from") LocalDate from, @Param("to") LocalDate to, Pageable pageable);
}
