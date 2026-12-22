package com.javaboard.repository.board;

import com.javaboard.domain.board.BoardCategory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;

public interface BoardCategoryRepository extends JpaRepository<BoardCategory, Long> {

    /** The board's categories in their order. */
    @Query("select c from BoardCategory c where c.boardId = :boardId order by c.sortOrder, c.id")
    List<BoardCategory> findOfBoard(Long boardId);

    /** The categories of these boards, each board's in their order. */
    @Query("select c from BoardCategory c where c.boardId in :boardIds order by c.sortOrder, c.id")
    List<BoardCategory> findOfBoards(Collection<Long> boardIds);
}
