package com.javaboard.service.banner;

import com.javaboard.repository.banner.BannerRepository;
import org.springframework.stereotype.Component;

import java.util.Collection;

/** The images banners show. */
@Component
class BannerImagesInUse implements BannerFolderUse {

    private final BannerRepository banners;

    BannerImagesInUse(BannerRepository banners) {
        this.banners = banners;
    }

    @Override
    public Collection<String> namesInUse() {
        return banners.findImageFiles();
    }
}
