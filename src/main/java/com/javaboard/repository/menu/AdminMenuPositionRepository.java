package com.javaboard.repository.menu;

import com.javaboard.domain.menu.AdminMenuPosition;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Set;

public interface AdminMenuPositionRepository extends JpaRepository<AdminMenuPosition, String> {

    /** The menus in a group ({@code null} = above every group) in their order. */
    @Query("SELECT p FROM AdminMenuPosition p WHERE (:groupId IS NULL AND p.groupId IS NULL) OR p.groupId = :groupId "
            + "ORDER BY p.sortOrder, p.menuKey")
    List<AdminMenuPosition> findInGroup(@Param("groupId") Long groupId);

    /** Every menu in its order within its group (one query for the whole sidebar). */
    List<AdminMenuPosition> findAllByOrderBySortOrderAscMenuKeyAsc();

    /** Every placed menu key (one query at startup instead of one per menu, {@code AdminMenuPlacement}). */
    @Query("SELECT p.menuKey FROM AdminMenuPosition p")
    Set<String> findAllKeys();

    /** The keys of the menus hidden from the sidebar. */
    @Query("SELECT p.menuKey FROM AdminMenuPosition p WHERE p.hidden = TRUE")
    Set<String> findHiddenKeys();
}
