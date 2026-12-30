package com.javaboard.repository.answer;

import com.javaboard.domain.answer.AnswerUse;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.Optional;

public interface AnswerUseRepository extends JpaRepository<AnswerUse, Long> {

    boolean existsByUser_Id(Long userId);

    @Query("select u.asked from AnswerUse u where u.user.id = :userId and u.useDate = :day")
    Optional<Integer> asked(Long userId, LocalDate day);

    /** Everyone's of the day. */
    @Query("select coalesce(sum(u.asked), 0) from AnswerUse u where u.useDate = :day")
    long askedByAll(LocalDate day);

    /** Counts one more of the day unless the member has {@code limit} already; 0 then, and for a member without a row. */
    @Modifying
    @Query("update AnswerUse u set u.asked = case when u.useDate = :day then u.asked + 1 else 1 end, u.useDate = :day "
            + "where u.user.id = :userId and (u.useDate <> :day or u.asked < :limit)")
    int take(Long userId, LocalDate day, int limit);

    /** One of the day's that brought no answer is not counted after all. */
    @Modifying
    @Query("update AnswerUse u set u.asked = u.asked - 1 where u.user.id = :userId and u.useDate = :day and u.asked > 0")
    int giveBack(Long userId, LocalDate day);
}
