package com.javaboard.repository.board;

import com.javaboard.domain.board.BoardListChoice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface BoardListChoiceRepository extends JpaRepository<BoardListChoice, Long> {

    Optional<BoardListChoice> findByUserIdAndBoardId(Long userId, Long boardId);

    @Modifying
    @Query("update BoardListChoice c set c.state = :state, c.general = :general where c.userId = :userId and c.boardId = :boardId")
    int change(Long userId, Long boardId, String state, boolean general);

    @Modifying
    @Query("delete from BoardListChoice c where c.userId = :userId and c.boardId = :boardId")
    int deleteMine(Long userId, Long boardId);
}
