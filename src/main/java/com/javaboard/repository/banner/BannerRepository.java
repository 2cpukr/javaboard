package com.javaboard.repository.banner;

import com.javaboard.domain.banner.Banner;
import com.javaboard.domain.banner.BannerGroup;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface BannerRepository extends JpaRepository<Banner, Long> {

    /** Every banner with its group, in the order one slot shows them (group, then banner). */
    @Query("select b from Banner b join fetch b.group g left join fetch g.spots order by g.id, b.sortOrder, b.id")
    List<Banner> findAllInOrder();

    /** The active banners of active groups (the periods of both are checked when shown), with their groups, in the order one slot shows them. */
    @Query("select b from Banner b join fetch b.group g join fetch g.spots where b.active = true and g.active = true "
            + "order by g.id, b.sortOrder, b.id")
    List<Banner> findLive();

    @Query("select b.group from Banner b where b.id = :id")
    Optional<BannerGroup> findGroupOf(Long id);

    List<Banner> findByGroup_IdOrderBySortOrderAscIdAsc(Long groupId);

    @Query("select b from Banner b join fetch b.group where b.id in :ids")
    List<Banner> findAllWithGroup(Collection<Long> ids);

    boolean existsByGroup_Id(Long groupId);

    /** The image files banners use ({@code BannerImagesInUse}). */
    @Query("select b.imageFile from Banner b where b.imageFile is not null")
    List<String> findImageFiles();

    /** Banner count per group id: {@code [groupId, count]}. */
    @Query("select b.group.id, count(b) from Banner b group by b.group.id")
    List<Object[]> countByGroup();
}
