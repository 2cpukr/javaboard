package com.javaboard.controller.app;

import com.javaboard.dto.app.AppHomeView;
import com.javaboard.service.board.home.AppHomeLayout;
import com.javaboard.service.board.home.BoardHomeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** The home page in the app ({@link BoardHomeService#appHome}), its boards set apart from the web's ({@link AppHomeLayout}): open to everyone. */
@RestController
@Tag(name = "App - Home", description = "회원 앱: 첫 화면")
public class AppHomeController {

    public static final String PATH = "/api/v1/home";

    private final BoardHomeService boards;
    private final AppHomeLayout layout;

    public AppHomeController(BoardHomeService boards, AppHomeLayout layout) {
        this.boards = boards;
        this.layout = layout;
    }

    @GetMapping(value = PATH, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "첫 화면", description = "읽을 수 있는 게시판의 최근 글(recent), 인기글(popular), 게시판별 최근 글(groups). "
            + "groups의 게시판과 글 수는 관리자 앱 설정(app.home_boards, app.home_posts), 게시판을 비우면 웹 첫 화면 배치. 누구나")
    public AppHomeView home(Authentication authentication) {
        return AppHomeView.of(boards.appHome(authentication, layout.boards(), layout.posts()));
    }
}
