package com.javaboard.service.banner;

import com.javaboard.service.settings.sharepicture.SharePicture;
import com.javaboard.service.settings.siteicon.SiteIcon;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Objects;
import java.util.stream.Stream;

/** The uploaded site icon and share picture, kept in the banner image folder too, so the nightly cleanup leaves them. */
@Component
class SitePicturesInUse implements BannerFolderUse {

    private final SiteIcon siteIcon;
    private final SharePicture sharePicture;

    SitePicturesInUse(SiteIcon siteIcon, SharePicture sharePicture) {
        this.siteIcon = siteIcon;
        this.sharePicture = sharePicture;
    }

    @Override
    public Collection<String> namesInUse() {
        return Stream.of(siteIcon.url(), sharePicture.uploadedUrl()).filter(Objects::nonNull)
                .map(url -> url.substring(url.lastIndexOf('/') + 1)).toList();
    }
}
