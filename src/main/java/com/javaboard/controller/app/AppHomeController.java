package com.javaboard.controller.app;

import com.javaboard.dto.app.AppHomeView;
import com.javaboard.service.board.BoardHomeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** The home page in the app, the same posts as the web's ({@link BoardHomeService}): open to everyone. */
@RestController
@Tag(name = "App - Home", description = "회원 앱: 첫 화면")
public class AppHomeController {

    public static final String PATH = "/api/v1/home";

    private final BoardHomeService boards;

    public AppHomeController(BoardHomeService boards) {
        this.boards = boards;
    }

    @GetMapping(value = PATH, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "첫 화면", description = "웹 첫 화면과 같은 글: 읽을 수 있는 게시판의 최근 글(recent), 인기글(popular), "
            + "게시판별 최근 글(groups). 관리자의 첫 화면 배치를 따름. 누구나")
    public AppHomeView home(Authentication authentication) {
        return AppHomeView.of(boards.home(authentication));
    }
}
