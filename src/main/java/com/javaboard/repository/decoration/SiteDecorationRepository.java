package com.javaboard.repository.decoration;

import com.javaboard.domain.decoration.SiteDecoration;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SiteDecorationRepository extends JpaRepository<SiteDecoration, Long> {

    /** The ones switched on (their period is checked when shown). */
    List<SiteDecoration> findByActiveTrue();
}
