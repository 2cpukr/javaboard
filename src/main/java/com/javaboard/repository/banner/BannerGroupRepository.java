package com.javaboard.repository.banner;

import com.javaboard.domain.banner.BannerGroup;
import com.javaboard.domain.banner.BannerSlot;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface BannerGroupRepository extends JpaRepository<BannerGroup, Long> {

    boolean existsByCode(String code);

    @Query("select count(g) > 0 from BannerGroup g where g.code = :code and :slot member of g.slots")
    boolean existsByCodeAndSlot(String code, BannerSlot slot);

    @EntityGraph(attributePaths = "slots")
    List<BannerGroup> findAllByOrderBySortOrderAscIdAsc();
}
