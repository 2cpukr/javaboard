package com.javaboard.service.banner;

import java.util.Collection;

/**
 * A module that keeps images in the banner image folder ({@code javaboard.banner.upload-dir}): the names it uses, so
 * {@link BannerImageCleanup} leaves them. Banners and popups each provide one; a new kind of image in that folder adds
 * a bean.
 */
public interface BannerFolderUse {

    /** The stored names in use (or about to be, such as an editor image not yet linked). */
    Collection<String> namesInUse();
}
