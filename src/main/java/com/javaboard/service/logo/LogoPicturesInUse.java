package com.javaboard.service.logo;

import com.javaboard.repository.logo.SiteLogoRepository;
import com.javaboard.service.banner.BannerFolderUse;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;

/** The logos' pictures, kept in the banner image folder. A deleted or replaced logo's picture goes in the nightly cleanup. */
@Component
class LogoPicturesInUse implements BannerFolderUse {

    private final SiteLogoRepository logos;

    LogoPicturesInUse(SiteLogoRepository logos) {
        this.logos = logos;
    }

    @Override
    public Collection<String> namesInUse() {
        var names = new ArrayList<>(logos.findImageFiles());
        names.addAll(logos.findPhoneImageFiles());
        return names;
    }
}
