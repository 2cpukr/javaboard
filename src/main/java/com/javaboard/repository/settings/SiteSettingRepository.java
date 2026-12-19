package com.javaboard.repository.settings;

import com.javaboard.domain.settings.SiteSetting;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Set;

public interface SiteSettingRepository extends JpaRepository<SiteSetting, String> {

    /** The settings of a group ({@code null} = 미분류) in screen order. */
    @Query("SELECT s FROM SiteSetting s WHERE (:groupId IS NULL AND s.groupId IS NULL) OR s.groupId = :groupId "
            + "ORDER BY s.sortOrder, s.settingKey")
    List<SiteSetting> findInGroup(@Param("groupId") Long groupId);

    /** Every setting in screen order within its group (one query for the whole settings screen). */
    List<SiteSetting> findAllByOrderBySortOrderAscSettingKeyAsc();

    boolean existsByGroupIdIsNotNull();

    /** Every setting key (one query at startup instead of one per setting, {@code SiteSettingInitializer}). */
    @Query("SELECT s.settingKey FROM SiteSetting s")
    Set<String> findAllKeys();
}
