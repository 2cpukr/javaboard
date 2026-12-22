package com.javaboard.controller.board;

import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.attachment.ThumbnailQueue;
import com.javaboard.service.attachment.ThumbnailTarget;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.comment.CommentMedia;
import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Comments' photos, sent like attachments to those who may see the comment ({@link CommentMedia#send}). */
@Hidden
@RestController
public class CommentImageController {

    private final BoardAccess access;
    private final CommentMedia media;
    private final ThumbnailQueue thumbnails;

    public CommentImageController(BoardAccess access, CommentMedia media, ThumbnailQueue thumbnails) {
        this.access = access;
        this.media = media;
        this.thumbnails = thumbnails;
    }

    @GetMapping({"/boards/{code}/{id}/comment-images/{imageId}",
            AttachmentController.APP + "/boards/{code}/{id}/comment-images/{imageId}"})
    public ResponseEntity<Resource> image(@PathVariable String code, @PathVariable Long id, @PathVariable Long imageId,
                                          @RequestParam(required = false) String size,
                                          @AuthenticationPrincipal DatabaseUserPrincipal principal,
                                          Authentication authentication) {
        var board = access.open(code);
        var permissions = access.permissions(authentication, board);
        thumbnails.await(ThumbnailTarget.COMMENT, imageId);
        return FileResponses.shown(media.send(board, id, imageId, AttachmentController.SMALL.equals(size),
                BoardPages.userId(principal), BoardPages.isAdministrator(principal), permissions));
    }
}
