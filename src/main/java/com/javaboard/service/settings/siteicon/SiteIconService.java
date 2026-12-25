package com.javaboard.service.settings.siteicon;

import com.javaboard.domain.common.ImageType;
import com.javaboard.service.storage.UploadedPicture;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.Set;

/**
 * Uploads the site icon (사이트 설정 > 사이트 아이콘). An upload is a PNG, JPEG, GIF or WebP up to
 * {@value #MAX_KB}KB; the site redraws it as a {@value #SIZE}px square PNG (a non-square picture is centred on a
 * transparent square), which browsers use for tabs, bookmarks and phone home screens. It replaces the old one ({@link PictureUploads}).
 */
@Service
public class SiteIconService {

    static final int MAX_KB = 1024;
    static final int SIZE = 192;
    private static final int MAX_SIDE = 4_000;
    private static final Set<ImageType> ACCEPTED = Set.of(ImageType.PNG, ImageType.JPEG, ImageType.GIF, ImageType.WEBP);

    private final PictureUploads uploads;
    private final SiteIcon siteIcon;

    public SiteIconService(PictureUploads uploads, SiteIcon siteIcon) {
        this.uploads = uploads;
        this.siteIcon = siteIcon;
    }

    /** Replaces the icon with the uploaded picture (400 on field {@code file} when it is not one we take). */
    @Transactional
    public String upload(MultipartFile file) {
        var picture = UploadedPicture.read(file, "아이콘", MAX_KB * 1024L, ACCEPTED, MAX_SIDE);
        byte[] png = UploadedPicture.png(UploadedPicture.fit(picture, SIZE, SIZE, SIZE, SIZE));
        return uploads.replace(SiteIcon.KEY, siteIcon.url(), png, ImageType.PNG);
    }
}
