package com.javaboard.repository.popup;

import com.javaboard.domain.popup.Popup;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface PopupRepository extends JpaRepository<Popup, Long> {

    /** Every popup in display order. */
    @Query("select p from Popup p order by p.sortOrder, p.id")
    List<Popup> findAllInOrder();

    /** Every popup's id, name and type in display order, without its content (the stats screen). */
    @Query("select new com.javaboard.repository.popup.PopupLabel(p.id, p.name, p.type) from Popup p order by p.sortOrder, p.id")
    List<PopupLabel> findLabelsInOrder();

    /** The background images popups use (kept in the banner image folder). */
    @Query("select p.backgroundImage from Popup p where p.backgroundImage is not null")
    List<String> findBackgroundImages();

    /** The active popups in display order (their period is checked when shown). */
    @Query("select p from Popup p where p.active = true order by p.sortOrder, p.id")
    List<Popup> findLive();
}
