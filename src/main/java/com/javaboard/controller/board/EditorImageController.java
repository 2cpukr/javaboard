package com.javaboard.controller.board;

import com.javaboard.dto.editor.UploadedImage;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.attachment.ThumbnailQueue;
import com.javaboard.service.attachment.ThumbnailTarget;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.editor.EditorImageService;
import com.javaboard.service.storage.FileToSend;
import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.Optional;

/**
 * Images of the web editor: uploaded by the post form's script (signed-in members, with the form's CSRF token) and
 * sent like attachments (no web address of their own, nothing in them may run).
 */
@Hidden
@RestController
public class EditorImageController {

    private final BoardAccess access;
    private final EditorImageService images;
    private final ThumbnailQueue thumbnails;

    public EditorImageController(BoardAccess access, EditorImageService images, ThumbnailQueue thumbnails) {
        this.access = access;
        this.images = images;
        this.thumbnails = thumbnails;
    }

    @PostMapping("/boards/{code}/images")
    public UploadedImage upload(@PathVariable String code, @RequestParam(name = "file", required = false) MultipartFile file,
                                @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        var board = access.open(code);
        BoardAccess.require(BoardPages.userId(principal) != null, "로그인한 뒤 이미지를 올릴 수 있습니다.");
        return images.upload(board, principal.getUserId(), access.permissions(authentication, board), file);
    }

    /** {@code size}: "small", or "original" for the picture as its own member uploaded it, which the editor turns. */
    @GetMapping({"/boards/{code}/images/{imageId}", AttachmentController.APP + "/boards/{code}/images/{imageId}"})
    public ResponseEntity<Resource> image(@PathVariable String code, @PathVariable Long imageId,
                                          @RequestParam(required = false) String size,
                                          @AuthenticationPrincipal DatabaseUserPrincipal principal,
                                          Authentication authentication) {
        var board = access.open(code);
        thumbnails.await(ThumbnailTarget.EDITOR, imageId);
        var viewerId = BoardPages.userId(principal);
        var own = "original".equals(size) ? images.ownUpload(board, imageId, viewerId) : Optional.<FileToSend>empty();
        return FileResponses.shown(own.orElseGet(() -> images.send(board, imageId, AttachmentController.SMALL.equals(size),
                viewerId, articleId -> access.permissions(authentication, board, articleId))));
    }

    /** What a click on the picture in a post opens ({@link OriginalLinks}). */
    @GetMapping("/boards/{code}/images/{imageId}" + OriginalLinks.ORIGINAL)
    public ResponseEntity<Resource> original(@PathVariable String code, @PathVariable Long imageId,
                                             @AuthenticationPrincipal DatabaseUserPrincipal principal,
                                             Authentication authentication) {
        var board = access.open(code);
        return FileResponses.send(images.original(board, imageId, BoardPages.userId(principal),
                articleId -> access.permissions(authentication, board, articleId)), ContentDisposition.inline());
    }
}
