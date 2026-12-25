package com.javaboard.service.banner;

import com.javaboard.service.settings.siteicon.SiteIcon;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Optional;

/** The uploaded site icon, kept in the banner image folder too, so the nightly cleanup leaves it. */
@Component
class SiteIconInUse implements BannerFolderUse {

    private final SiteIcon siteIcon;

    SiteIconInUse(SiteIcon siteIcon) {
        this.siteIcon = siteIcon;
    }

    @Override
    public Collection<String> namesInUse() {
        return Optional.ofNullable(siteIcon.url()).map(url -> url.substring(url.lastIndexOf('/') + 1)).stream().toList();
    }
}
