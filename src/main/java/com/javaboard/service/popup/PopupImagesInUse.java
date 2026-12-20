package com.javaboard.service.popup;

import com.javaboard.repository.popup.PopupImageRepository;
import com.javaboard.repository.popup.PopupRepository;
import com.javaboard.service.banner.BannerFolderUse;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;

/**
 * The popup images in the banner image folder ({@link PopupImageStore}): backgrounds and editor images. Editor images
 * not linked to a popup are removed by their own cleanup ({@link PopupImageService}), so all rows count as used here.
 */
@Component
class PopupImagesInUse implements BannerFolderUse {

    private final PopupRepository popups;
    private final PopupImageRepository images;

    PopupImagesInUse(PopupRepository popups, PopupImageRepository images) {
        this.popups = popups;
        this.images = images;
    }

    @Override
    public Collection<String> namesInUse() {
        var names = new ArrayList<>(popups.findBackgroundImages());
        names.addAll(images.findStoredNames());
        return names;
    }
}
