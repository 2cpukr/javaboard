package com.javaboard.repository.board;

import com.javaboard.domain.board.BoardListChoice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.Optional;
import java.util.Set;

public interface BoardListChoiceRepository extends JpaRepository<BoardListChoice, Long> {

    Optional<BoardListChoice> findByUserIdAndBoardId(Long userId, Long boardId);

    /** Of these boards, those whose list the member narrowed with "일반판매". */
    @Query("select c.boardId from BoardListChoice c where c.userId = :userId and c.general = true and c.boardId in :boardIds")
    Set<Long> findGeneral(Long userId, Collection<Long> boardIds);

    @Modifying
    @Query("update BoardListChoice c set c.state = :state, c.general = :general where c.userId = :userId and c.boardId = :boardId")
    int change(Long userId, Long boardId, String state, boolean general);

    @Modifying
    @Query("delete from BoardListChoice c where c.userId = :userId and c.boardId = :boardId")
    int deleteMine(Long userId, Long boardId);
}
