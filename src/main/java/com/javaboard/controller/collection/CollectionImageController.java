package com.javaboard.controller.collection;

import com.javaboard.controller.board.BoardPages;
import com.javaboard.controller.board.FileResponses;
import com.javaboard.dto.editor.UploadedImage;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.attachment.ThumbnailQueue;
import com.javaboard.service.collection.CollectionFooters;
import com.javaboard.service.collection.CollectionImages;
import com.javaboard.service.collection.site.SiteCollectionStaff;
import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** The pictures of a collection: sent to whoever may open it, and uploaded by its footer's editor. */
@Hidden
@RestController
public class CollectionImageController {

    private final CollectionImages images;
    private final ThumbnailQueue thumbnails;
    private final SiteCollectionStaff siteStaff;

    public CollectionImageController(CollectionImages images, ThumbnailQueue thumbnails, SiteCollectionStaff siteStaff) {
        this.images = images;
        this.thumbnails = thumbnails;
        this.siteStaff = siteStaff;
    }

    @GetMapping(CollectionImages.SHOWN + "/{imageId}")
    public ResponseEntity<Resource> image(@PathVariable Long imageId,
                                          @AuthenticationPrincipal DatabaseUserPrincipal principal,
                                          Authentication authentication) {
        thumbnails.await(CollectionImages.THUMBNAILS, imageId);
        return FileResponses.shown(images.send(imageId, BoardPages.userId(principal), siteStaff.manages(authentication)));
    }

    @PostMapping(CollectionFooters.UPLOADS)
    public UploadedImage upload(@RequestParam(name = "file", required = false) MultipartFile file,
                                @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        return images.uploadForFooter(principal.getUserId(), file);
    }
}
