package com.javaboard.controller.app.board;

import com.javaboard.controller.board.AttachmentController;
import com.javaboard.dto.editor.UploadedImage;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.editor.EditorImageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Pictures in the body of a web editor post, uploaded from the app as the web editor does ({@link EditorImageService}:
 * the board's editor and image rules, the photo's location removed). The answer's address is the app's
 * ({@code /api/v1/boards/<code>/images/<id>}, asked with the token); the post's {@code contentDoc} names the image by id.
 */
@RestController
@Tag(name = "App - Posts", description = "회원 앱: 추천, 스크랩, 편집기 이미지")
public class AppEditorImageController {

    private final BoardAccess access;
    private final EditorImageService images;

    public AppEditorImageController(BoardAccess access, EditorImageService images) {
        this.access = access;
        this.images = images;
    }

    @PostMapping(value = AttachmentController.APP + "/boards/{code}/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "편집기 본문 이미지 올리기", description = "multipart file 하나. 편집기 게시판에서만, 웹 편집기와 같은 크기·종류 제한. "
            + "id를 contentDoc의 이미지에 넣습니다")
    public UploadedImage upload(@PathVariable String code, @RequestParam(name = "file", required = false) MultipartFile file,
                                @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        var board = access.open(code);
        var uploaded = images.upload(board, principal.getUserId(), access.permissions(authentication, board), file);
        return new UploadedImage(uploaded.id(), AttachmentController.APP + uploaded.url(), uploaded.width(), uploaded.height());
    }
}
