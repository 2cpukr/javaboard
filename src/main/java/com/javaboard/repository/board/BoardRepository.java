package com.javaboard.repository.board;

import com.javaboard.domain.board.Board;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface BoardRepository extends JpaRepository<Board, Long> {

    boolean existsByCode(String code);

    /** Whether any open board lets members report posts and comments (마이페이지 "신고"). */
    boolean existsByUseReportTrueAndActiveTrue();

    @Query("select b from Board b join fetch b.group where b.code = :code")
    Optional<Board> findByCode(String code);

    /** The boards using this skin. */
    List<Board> findBySkin(String skin);

    boolean existsByGroup_Id(Long groupId);

    /** Boards in display order: by group (its order), then the board's own order. */
    @Query("select b from Board b join fetch b.group g order by g.sortOrder, g.id, b.sortOrder, b.id")
    List<Board> findAllInOrder();

    /** Every board's id, code, name and group in display order (by group, then its own order), without settings. */
    @Query("select new com.javaboard.repository.board.BoardEntry(b.id, b.code, b.name, b.listScope, b.active, g.id, "
            + "g.name, g.active, b.mcpOpen, b.mcpWritable, b.useReport, b.skin, b.useCollection, b.useRecommend, b.showVotesInList, b.useScrap, b.findAds) from Board b join b.group g order by g.sortOrder, g.id, b.sortOrder, b.id")
    List<BoardEntry> findEntries();

    /** A group's boards in their order there (for the ▲▼ on the 게시판 그룹 screen). */
    List<Board> findByGroup_IdOrderBySortOrderAscIdAsc(Long groupId);

    /** The place after the group's last board (0 for an empty group). */
    @Query("select coalesce(max(b.sortOrder) + 1, 0) from Board b where b.group.id = :groupId")
    int nextSortOrder(Long groupId);

    /** The boards with at least one post (one index look per board, not a count). */
    @Query("select b.id from Board b where exists (select a.id from Article a where a.board = b)")
    Set<Long> findIdsWithPosts();

    /** Number of boards per group id. */
    @Query("select b.group.id, count(b) from Board b group by b.group.id")
    List<Object[]> countByGroup();
}
