package com.javaboard.service.decoration;

import com.javaboard.domain.decoration.SiteDecoration;
import com.javaboard.repository.decoration.SiteDecorationRepository;
import com.javaboard.service.banner.BannerFolderUse;
import org.springframework.stereotype.Component;

import java.util.Collection;

/** The decorations' pictures, kept in the banner image folder. One no decoration uses any more goes in the nightly cleanup. */
@Component
class DecorationPicturesInUse implements BannerFolderUse {

    private final SiteDecorationRepository decorations;

    DecorationPicturesInUse(SiteDecorationRepository decorations) {
        this.decorations = decorations;
    }

    @Override
    public Collection<String> namesInUse() {
        return decorations.findAll().stream().flatMap(SiteDecoration::images).toList();
    }
}
