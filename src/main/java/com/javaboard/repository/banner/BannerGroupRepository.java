package com.javaboard.repository.banner;

import com.javaboard.domain.banner.BannerGroup;
import com.javaboard.domain.banner.BannerSlot;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BannerGroupRepository extends JpaRepository<BannerGroup, Long> {

    boolean existsByCode(String code);

    boolean existsByCodeAndSlot(String code, BannerSlot slot);

    List<BannerGroup> findAllByOrderBySortOrderAscIdAsc();
}
