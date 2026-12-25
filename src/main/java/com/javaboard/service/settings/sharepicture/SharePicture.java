package com.javaboard.service.settings.sharepicture;

import com.javaboard.config.custom.CustomFiles;
import com.javaboard.service.settings.siteicon.SiteIcon;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * The picture that stands for the site in a link preview (Open Graph {@code og:image}) of a page without a picture of
 * its own: the home page and the board lists ({@code fragments/site-share :: site}). Without one, a messenger picks any
 * picture on the page, such as a banner. It is the site repository's own file
 * ({@code custom/static/site-ui/share-picture.png}), else the uploaded site icon, else the bundled javaboard picture.
 * A PNG (KakaoTalk takes no WebP), 1200x630 with the logo in the middle, since KakaoTalk crops it to 2:1.
 */
@Component("sharePicture")
public class SharePicture {

    private static final String FILE = "share-picture.png";
    static final String BUNDLED_URL = "/site-ui/" + FILE;

    private final SiteIcon siteIcon;
    private final boolean siteFile;

    public SharePicture(SiteIcon siteIcon, CustomFiles files) {
        this.siteIcon = siteIcon;
        this.siteFile = files.hasOwn(FILE);
    }

    /** The picture's path on this site; never {@code null}. */
    public String url() {
        return siteFile ? BUNDLED_URL : Optional.ofNullable(siteIcon.url()).orElse(BUNDLED_URL);
    }
}
