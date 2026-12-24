package com.javaboard.repository.banner;

import com.javaboard.domain.banner.DeletedBanner;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface DeletedBannerRepository extends JpaRepository<DeletedBanner, Long> {

    /** The deleted ones among these ids, latest first. */
    List<DeletedBanner> findByIdInOrderByDeletedAtDescIdDesc(Collection<Long> ids);
}
