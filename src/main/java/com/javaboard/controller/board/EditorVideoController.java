package com.javaboard.controller.board;

import com.javaboard.dto.editor.EditorVideo;
import com.javaboard.service.video.TiktokShortLinks;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Which TikTok video a short address is, asked by the web editor (posts, popups, mailings, collections) and by the app
 * for its editor. For signed-in accounts only (SecurityConfig: every address not opened to visitors).
 */
@RestController
@Tag(name = "App - Editor", description = "회원 앱: 웹편집기로 글쓰기")
public class EditorVideoController {

    static final String PATH = "/editor/video";

    private final TiktokShortLinks tiktok;

    public EditorVideoController(TiktokShortLinks tiktok) {
        this.tiktok = tiktok;
    }

    @GetMapping(value = {PATH, AttachmentController.APP + PATH}, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "틱톡 주소의 영상 번호", description = "url: 틱톡 동영상 주소. 휴대폰 공유의 짧은 주소(vt.tiktok.com, "
            + "vm.tiktok.com, tiktok.com/t/)는 서버가 틱톡에 물어 찾습니다. 찾지 못하면 400(url)")
    public EditorVideo video(@RequestParam String url) {
        return new EditorVideo(tiktok.video(url, "url").id());
    }
}
