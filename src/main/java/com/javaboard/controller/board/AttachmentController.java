package com.javaboard.controller.board;

import com.javaboard.service.app.AppApi;
import com.javaboard.security.DatabaseUserPrincipal;
import io.swagger.v3.oas.annotations.Hidden;
import com.javaboard.service.attachment.AttachmentFileService;
import com.javaboard.service.attachment.ShownPictures;
import com.javaboard.service.board.BoardAccess;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;


/**
 * Sends a post's attachments; the files have no web address of their own. The picture in the post
 * ({@code /image}) needs READ; a file that is not a picture ({@code /files/{id}}, always as a download) and the original image
 * ({@code /original}, where the board offers it) need DOWNLOAD and are recorded. Every response forbids the browser to
 * guess another type or run anything in it (sandbox), so an uploaded HTML or script file cannot act as a page.
 * The member app asks for the same addresses under {@code /api/v1} with its token.
 */
@Hidden
@RestController
public class AttachmentController {

    /** The member app's prefix: the same files, signed in with the app's token. */
    public static final String APP = AppApi.PREFIX;
    /** {@code ?size=small}: the small copy of a picture (picture lists, small screens). */
    public static final String SMALL = "small";

    private final BoardAccess access;
    private final AttachmentFileService files;
    private final ShownPictures pictures;

    public AttachmentController(BoardAccess access, AttachmentFileService files, ShownPictures pictures) {
        this.access = access;
        this.files = files;
        this.pictures = pictures;
    }

    @GetMapping({"/boards/{code}/{id}/files/{fileId}/image", APP + "/boards/{code}/{id}/files/{fileId}/image"})
    public ResponseEntity<Resource> image(@PathVariable String code, @PathVariable Long id, @PathVariable Long fileId,
                                          @RequestParam(required = false) String size,
                                          @AuthenticationPrincipal DatabaseUserPrincipal principal,
                                          Authentication authentication, HttpServletRequest request) {
        var board = access.open(code);
        var file = pictures.image(board, id, fileId, SMALL.equals(size), () -> access.permissions(authentication, board, id),
                requester(principal, request));
        return FileResponses.shown(file);
    }

    @GetMapping({"/boards/{code}/{id}/files/{fileId}/original", APP + "/boards/{code}/{id}/files/{fileId}/original"})
    public ResponseEntity<Resource> original(@PathVariable String code, @PathVariable Long id, @PathVariable Long fileId,
                                             @AuthenticationPrincipal DatabaseUserPrincipal principal,
                                             Authentication authentication, HttpServletRequest request) {
        var board = access.open(code);
        var file = files.original(board, id, fileId, access.permissions(authentication, board, id), requester(principal, request));
        return FileResponses.send(file, ContentDisposition.inline());
    }

    @GetMapping({"/boards/{code}/{id}/files/{fileId}", APP + "/boards/{code}/{id}/files/{fileId}"})
    public ResponseEntity<Resource> download(@PathVariable String code, @PathVariable Long id, @PathVariable Long fileId,
                                             @AuthenticationPrincipal DatabaseUserPrincipal principal,
                                             Authentication authentication, HttpServletRequest request) {
        var board = access.open(code);
        var file = files.download(board, id, fileId, access.permissions(authentication, board, id), requester(principal, request));
        return FileResponses.send(file, ContentDisposition.attachment());
    }

    private static AttachmentFileService.Requester requester(DatabaseUserPrincipal principal, HttpServletRequest request) {
        return new AttachmentFileService.Requester(principal == null ? null : principal.getUserId(),
                request.getRemoteAddr(), request.getHeader(HttpHeaders.USER_AGENT), BoardPages.isAdministrator(principal),
                AttachmentFileService.Asked.of(request.getMethod(), request.getHeader(HttpHeaders.RANGE)));
    }
}
