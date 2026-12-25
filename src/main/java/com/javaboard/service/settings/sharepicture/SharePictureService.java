package com.javaboard.service.settings.sharepicture;

import com.javaboard.domain.common.ImageType;
import com.javaboard.service.settings.siteicon.PictureUploads;
import com.javaboard.service.storage.UploadedPicture;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.Set;

/**
 * Uploads the site's share picture (사이트 설정 > 사이트 공유 그림). An upload is a PNG, JPEG, GIF or WebP up to
 * {@value #MAX_KB}KB; the site redraws it as a {@value #WIDTH}x{@value #HEIGHT} JPEG, whole and in the middle of a white
 * canvas, so no messenger cuts it and KakaoTalk (which takes no WebP) shows it.
 */
@Service
public class SharePictureService {

    static final int MAX_KB = 5 * 1024;
    static final int WIDTH = 1200;
    static final int HEIGHT = 630;
    private static final int MAX_SIDE = 6_000;
    private static final Set<ImageType> ACCEPTED = Set.of(ImageType.PNG, ImageType.JPEG, ImageType.GIF, ImageType.WEBP);

    private final PictureUploads uploads;
    private final SharePicture sharePicture;

    public SharePictureService(PictureUploads uploads, SharePicture sharePicture) {
        this.uploads = uploads;
        this.sharePicture = sharePicture;
    }

    /** Replaces the share picture with the uploaded one (400 on field {@code file} when it is not one we take). */
    @Transactional
    public String upload(MultipartFile file) {
        var picture = UploadedPicture.read(file, "공유", MAX_KB * 1024L, ACCEPTED, MAX_SIDE);
        byte[] jpeg = UploadedPicture.jpeg(UploadedPicture.fit(picture, WIDTH, HEIGHT, WIDTH, HEIGHT));
        return uploads.replace(SharePicture.KEY, sharePicture.uploadedUrl(), jpeg, ImageType.JPEG);
    }
}
