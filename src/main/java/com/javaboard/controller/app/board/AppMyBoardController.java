package com.javaboard.controller.app.board;

import com.javaboard.dto.board.BoardMenu;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.MyBoards;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 내 게시판 in the member app: the same boards as on the website ({@link MyBoards}). Each answer is the list as it is then. Only
 * its boards, as the apps before 2026-12-31 know them; {@link AppMyMenuController} has everything.
 */
@RestController
@RequestMapping(value = "/api/v1/me/boards", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "App - Boards", description = "회원 앱: 게시판, 글 목록·읽기·쓰기·수정·삭제")
public class AppMyBoardController {

    private final BoardAccess access;
    private final MyBoards myBoards;

    public AppMyBoardController(BoardAccess access, MyBoards myBoards) {
        this.access = access;
        this.myBoards = myBoards;
    }

    @GetMapping
    @Operation(summary = "내 게시판", description = "별로 고른 게시판을 넣은 순서대로(웹과 함께 씀). 지금 볼 수 없는 게시판은 빠짐")
    public List<BoardMenu.Item> mine(@AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        var menu = access.menu(authentication);
        var boards = menu.stream().flatMap(group -> group.boards().stream()).collect(Collectors.toMap(BoardMenu.Item::code, board -> board));
        return myBoards.of(principal.getUserId(), menu).stream().map(pick -> boards.get(pick.board())).filter(Objects::nonNull).toList();
    }

    @PutMapping
    @Operation(summary = "내 게시판 순서 바꾸기", description = "본문은 게시판 코드 목록(새 순서). 내 게시판에 없는 코드는 무시하고, 빠뜨린 게시판은 뒤에 남음")
    public List<BoardMenu.Item> arrange(@RequestBody List<String> codes, @AuthenticationPrincipal DatabaseUserPrincipal principal,
                                        Authentication authentication) {
        var ids = mine(principal, authentication).stream().filter(board -> codes.contains(board.code()))
                .sorted(Comparator.comparingInt(board -> codes.indexOf(board.code()))).map(board -> board.id().toString()).toList();
        myBoards.arrange(principal.getUserId(), ids);
        return mine(principal, authentication);
    }

    @PutMapping("/{code}")
    @Operation(summary = "내 게시판에 넣기", description = "이미 있으면 그대로. " + MyBoards.MAX + "개까지, 넘으면 409(detail 문구를 그대로 보여 줌)")
    public List<BoardMenu.Item> add(@PathVariable String code, @AuthenticationPrincipal DatabaseUserPrincipal principal,
                                    Authentication authentication) {
        return keep(code, true, principal, authentication);
    }

    @DeleteMapping("/{code}")
    @Operation(summary = "내 게시판에서 빼기", description = "없으면 그대로")
    public List<BoardMenu.Item> remove(@PathVariable String code, @AuthenticationPrincipal DatabaseUserPrincipal principal,
                                       Authentication authentication) {
        return keep(code, false, principal, authentication);
    }

    private List<BoardMenu.Item> keep(String code, boolean mine, DatabaseUserPrincipal principal, Authentication authentication) {
        var board = access.open(code);
        BoardAccess.require(access.permissions(authentication, board).list(), "이 게시판의 목록을 볼 권한이 없습니다.");
        myBoards.keep(principal.getUserId(), board.getId().toString(), mine, access.menu(authentication));
        return mine(principal, authentication);
    }
}
