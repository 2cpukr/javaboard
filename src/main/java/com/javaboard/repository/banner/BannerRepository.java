package com.javaboard.repository.banner;

import com.javaboard.domain.banner.Banner;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;

public interface BannerRepository extends JpaRepository<Banner, Long> {

    /** Every banner with its groups, by its number, the oldest first. */
    @Query("select b from Banner b join fetch b.groups g left join fetch g.spots order by b.sortOrder, b.id")
    List<Banner> findAllInOrder();

    /** The active banners with an active group (the periods of both are checked when shown), with all of their groups. */
    @Query("select b from Banner b join fetch b.groups g left join fetch g.spots where b.active = true "
            + "and exists (select 1 from b.groups one where one.active = true)")
    List<Banner> findLive();

    /** The group's banners with all of their groups, in the order a place shows them. */
    @Query("select b from Banner b join fetch b.groups g left join fetch g.spots "
            + "where exists (select 1 from b.groups one where one.id = :group) order by b.sortOrder, b.id")
    List<Banner> findInGroup(Long group);

    @Query("select b from Banner b join fetch b.groups g left join fetch g.spots where b.id in :ids")
    List<Banner> findAllWithGroups(Collection<Long> ids);

    boolean existsByGroups_Id(Long groupId);

    /** The image files banners use ({@code BannerImagesInUse}). */
    @Query("select b.imageFile from Banner b where b.imageFile is not null")
    List<String> findImageFiles();

    /** Banner count per group id: {@code [groupId, count]}. */
    @Query("select g.id, count(b) from Banner b join b.groups g group by g.id")
    List<Object[]> countByGroup();
}
