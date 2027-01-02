package com.javaboard.repository.logo;

import com.javaboard.domain.logo.SiteLogo;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface SiteLogoRepository extends JpaRepository<SiteLogo, Long> {

    /** The logos with a period, without the picture of the site's own. */
    List<SiteLogo> findByOwnFalse();

    /** The picture of the site's own logo: one row, or none while it has not been changed. */
    List<SiteLogo> findByOwnTrueOrderById();

    /** The logos switched on (their period is checked when shown), and the picture of the site's own. */
    List<SiteLogo> findByActiveTrue();

    /** The pictures logos use (kept in the banner image folder). */
    @Query("select l.imageFile from SiteLogo l")
    List<String> findImageFiles();

    /** The pictures of their own that logos have for phones. */
    @Query("select l.phoneImageFile from SiteLogo l where l.phoneImageFile is not null")
    List<String> findPhoneImageFiles();
}
