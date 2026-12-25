package com.javaboard.controller.message;

import com.javaboard.controller.board.AttachmentController;
import com.javaboard.controller.board.FileResponses;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.attachment.ThumbnailQueue;
import com.javaboard.service.message.MessagePhotos;
import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Messages' photos (web and app), sent like attachments to the message's sender and receiver ({@link MessagePhotos#send}). */
@Hidden
@RestController
public class MessagePhotoController {

    private final MessagePhotos photos;
    private final ThumbnailQueue thumbnails;

    public MessagePhotoController(MessagePhotos photos, ThumbnailQueue thumbnails) {
        this.photos = photos;
        this.thumbnails = thumbnails;
    }

    @GetMapping({"/messages/{id}/photos/{photoId}", AttachmentController.APP + "/messages/{id}/photos/{photoId}"})
    public ResponseEntity<Resource> photo(@PathVariable Long id, @PathVariable Long photoId,
                                          @RequestParam(required = false) String size,
                                          @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        boolean small = AttachmentController.SMALL.equals(size);
        if (small) {
            thumbnails.await(MessagePhotos.THUMBNAILS, photoId);
        }
        return FileResponses.shown(photos.send(principal.getUserId(), id, photoId, small));
    }
}
