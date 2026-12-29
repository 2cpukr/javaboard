package com.javaboard.repository.minigame.vote;

import com.javaboard.domain.minigame.vote.DailyVoteQuestion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface DailyVoteQuestionRepository extends JpaRepository<DailyVoteQuestion, Long> {

    /** The next one to hang. */
    Optional<DailyVoteQuestion> findFirstByUsedOnIsNullOrderByPositionAscIdAsc();

    /** Those that wait, the next one first. */
    List<DailyVoteQuestion> findByUsedOnIsNullOrderByPositionAscIdAsc();

    /** Those that were hung, the latest first. */
    List<DailyVoteQuestion> findByUsedOnIsNotNullOrderByUsedOnDescIdDesc();

    @Query("select q.id from DailyVoteQuestion q where q.usedOn is null order by q.position, q.id")
    List<Long> waitingIds();

    /** The one that asks the same, whichever side is which. */
    @Query("select q from DailyVoteQuestion q where (lower(q.choiceA) = :a and lower(q.choiceB) = :b) "
            + "or (lower(q.choiceA) = :b and lower(q.choiceB) = :a)")
    List<DailyVoteQuestion> findSame(@Param("a") String lowerA, @Param("b") String lowerB);

    @Query("select coalesce(min(q.position), 0) from DailyVoteQuestion q")
    int firstPosition();

    @Query("select coalesce(max(q.position), 0) from DailyVoteQuestion q")
    int lastPosition();

    @Modifying
    @Query("update DailyVoteQuestion q set q.position = :position where q.id = :id and q.position <> :position")
    int place(@Param("id") Long id, @Param("position") int position);

    /** Changes the words of a waiting one that still says what the administrator saw. */
    @Modifying
    @Query("update DailyVoteQuestion q set q.choiceA = :a, q.choiceB = :b "
            + "where q.id = :id and q.usedOn is null and q.choiceA = :seenA and q.choiceB = :seenB")
    int reword(@Param("id") Long id, @Param("a") String a, @Param("b") String b, @Param("seenA") String seenA, @Param("seenB") String seenB);

    @Modifying
    @Query("update DailyVoteQuestion q set q.usedOn = :day where q.id = :id and q.usedOn is null")
    int use(@Param("id") Long id, @Param("day") LocalDate day);

    /** A used one waits again, at that position. */
    @Modifying
    @Query("update DailyVoteQuestion q set q.usedOn = null, q.position = :position where q.id = :id and q.usedOn is not null")
    int useAgain(@Param("id") Long id, @Param("position") int position);

    /** All of them wait again, in the order they had. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update DailyVoteQuestion q set q.usedOn = null")
    int useAllAgain();

    @Modifying
    @Query("delete from DailyVoteQuestion q where q.id = :id and q.usedOn is null")
    int deleteWaiting(@Param("id") Long id);
}
