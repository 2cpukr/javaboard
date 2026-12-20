package com.javaboard.repository.popup;

import com.javaboard.domain.popup.PopupImage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface PopupImageRepository extends JpaRepository<PopupImage, Long> {

    List<PopupImage> findByPopupId(Long popupId);

    /** Every editor image's stored name, linked or not yet (their own cleanup removes loose ones). */
    @Query("SELECT i.storedName FROM PopupImage i")
    List<String> findStoredNames();

    /** The images of these popups (to draw several popups with one query). */
    List<PopupImage> findByPopupIdIn(Collection<Long> popupIds);

    /** Ties loose images to a popup. */
    @Modifying(flushAutomatically = true)
    @Query("UPDATE PopupImage i SET i.popupId = :popupId WHERE i.id IN :ids AND i.popupId IS NULL")
    int link(@Param("popupId") Long popupId, @Param("ids") Collection<Long> ids);

    /** Images never tied to a popup, uploaded before {@code before}. */
    @Query("SELECT i FROM PopupImage i WHERE i.popupId IS NULL AND i.createdAt < :before")
    List<PopupImage> findLooseBefore(@Param("before") Instant before);
}
