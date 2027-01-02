package com.javaboard.repository.banner;

import com.javaboard.domain.banner.BannerGroup;
import com.javaboard.domain.banner.BannerSlot;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface BannerGroupRepository extends JpaRepository<BannerGroup, Long> {

    boolean existsByCode(String code);

    @Query("select count(g) > 0 from BannerGroup g join g.spots spot where g.code = :code and spot.slot = :slot")
    boolean existsByCodeAndSlot(String code, BannerSlot slot);

    @EntityGraph(attributePaths = "spots")
    List<BannerGroup> findAllByOrderByIdAsc();

    /** The active copies that have not taken over from their group yet ({@code BannerGroupHandover}). */
    List<BannerGroup> findByReplacesNotNullAndActiveTrueOrderByIdAsc();

    List<BannerGroup> findByReplaces(Long id);
}
