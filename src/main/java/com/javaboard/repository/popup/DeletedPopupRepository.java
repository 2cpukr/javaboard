package com.javaboard.repository.popup;

import com.javaboard.domain.popup.DeletedPopup;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface DeletedPopupRepository extends JpaRepository<DeletedPopup, Long> {

    /** The deleted ones among these ids, latest first. */
    List<DeletedPopup> findByIdInOrderByDeletedAtDescIdDesc(Collection<Long> ids);
}
