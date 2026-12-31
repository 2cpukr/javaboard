package com.javaboard.controller.app.board;

import com.javaboard.dto.board.MenuPick;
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

import java.util.List;

/**
 * 내 게시판 in the member app with everything it can hold ({@link MyBoards}): the menu's boards and the icon shortcuts the app
 * has too. Links the administrator put into the website's menu are left out. Each answer is all of it as it is then.
 */
@RestController
@RequestMapping(value = "/api/v1/me/menu", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "App - Boards", description = "회원 앱: 게시판, 글 목록·읽기·쓰기·수정·삭제")
public class AppMyMenuController {

    private final BoardAccess access;
    private final MyBoards myBoards;

    public AppMyMenuController(BoardAccess access, MyBoards myBoards) {
        this.access = access;
        this.myBoards = myBoards;
    }

    /** {@code board} is the board's code, {@code null} for a shortcut (its key names it: attendance, ranking or a mini game's). */
    public record Pick(String key, String name, String board) {
    }

    public record Group(String name, List<Pick> items) {
    }

    /** {@code most}: how many may be picked. */
    public record MyMenu(int most, List<Pick> picked, List<Group> groups) {
    }

    @GetMapping
    @Operation(summary = "내 게시판과 고를 수 있는 것", description = "picked는 고른 순서대로(웹과 함께 씀), groups는 메뉴의 모든 항목. board가 없으면 바로가기(key: attendance, ranking, 미니 게임)")
    public MyMenu mine(@AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        var menu = access.menu(authentication);
        return new MyMenu(MyBoards.MAX, picks(myBoards.of(principal.getUserId(), menu)), myBoards.groups(menu).stream()
                .map(group -> new Group(group.name(), picks(group.picks()))).filter(group -> !group.items().isEmpty()).toList());
    }

    private static List<Pick> picks(List<MenuPick> picks) {
        return picks.stream().filter(MenuPick::inApp).map(pick -> new Pick(pick.key(), pick.name(), pick.board())).toList();
    }

    @PutMapping
    @Operation(summary = "내 게시판 순서 바꾸기", description = "본문은 key 목록(새 순서). 고르지 않은 key는 무시하고, 빠뜨린 것은 뒤에 남음")
    public MyMenu arrange(@RequestBody List<String> keys, @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        myBoards.arrange(principal.getUserId(), keys);
        return mine(principal, authentication);
    }

    @PutMapping("/{key}")
    @Operation(summary = "내 게시판에 넣기", description = "이미 있으면 그대로. " + MyBoards.MAX + "개를 넘으면 409(detail 문구를 그대로 보여 줌), 메뉴에 없으면 404")
    public MyMenu add(@PathVariable String key, @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        myBoards.turn(principal.getUserId(), key, true, access.menu(authentication));
        return mine(principal, authentication);
    }

    @DeleteMapping("/{key}")
    @Operation(summary = "내 게시판에서 빼기", description = "없으면 그대로")
    public MyMenu remove(@PathVariable String key, @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        myBoards.turn(principal.getUserId(), key, false, access.menu(authentication));
        return mine(principal, authentication);
    }
}
