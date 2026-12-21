package com.javaboard.repository.board;

import com.javaboard.domain.board.BoardGroup;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface BoardGroupRepository extends JpaRepository<BoardGroup, Long> {

    boolean existsByCode(String code);

    List<BoardGroup> findAllByOrderBySortOrderAscIdAsc();

    /** The place after the last group (0 when there is none). */
    @Query("select coalesce(max(g.sortOrder) + 1, 0) from BoardGroup g")
    int nextSortOrder();
}
