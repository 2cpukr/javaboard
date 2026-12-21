package com.javaboard.controller.admin.board;

import com.javaboard.domain.security.AdminRoles;
import com.javaboard.dto.board.BoardGroupAdminView;
import com.javaboard.dto.board.BoardGroupRequest;
import com.javaboard.dto.common.MoveRequest;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.board.BoardGroupAdminService;
import com.javaboard.service.board.BoardOrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@AdminMenu(BoardGroupAdminService.MENU)
@RestController
@RequestMapping("/api/admin/board-groups")
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
@Tag(name = "Admin - Board Groups", description = "게시판 그룹 API")
public class BoardGroupApiController {

    private final BoardGroupAdminService service;
    private final BoardOrderService order;

    public BoardGroupApiController(BoardGroupAdminService service, BoardOrderService order) {
        this.service = service;
        this.order = order;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "게시판 그룹 등록", description = "새 그룹은 모든 방문자 읽기, 모든 회원 글쓰기·답글·댓글 권한으로 시작합니다(ACL_UPDATE도 기록). CSRF 토큰이 필요하고 BOARD_GROUP_CREATE로 감사 기록됩니다.")
    public BoardGroupAdminView create(@Valid @RequestBody BoardGroupRequest request) {
        return service.create(request);
    }

    @PutMapping(value = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "게시판 그룹 수정", description = "코드는 바꿀 수 없습니다(보낸 값은 무시). CSRF 토큰이 필요하고 BOARD_GROUP_UPDATE로 감사 기록됩니다.")
    public BoardGroupAdminView update(@PathVariable Long id, @Valid @RequestBody BoardGroupRequest request) {
        return service.update(id, request);
    }

    @PatchMapping(value = "/{id}/place", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "게시판 그룹 순서 바꾸기", description = "direction(UP·DOWN)으로 그룹 목록에서 한 칸 옮깁니다. 이미 맨 위·맨 아래면 그대로입니다. CSRF 토큰이 필요하고 BOARD_GROUP_PLACE로 감사 기록됩니다.")
    public void place(@PathVariable Long id, @Valid @RequestBody MoveRequest request) {
        order.moveGroup(id, request.direction());
    }

    @PatchMapping(value = "/boards/{id}/place", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "그룹 안 게시판 순서 바꾸기", description = "direction(UP·DOWN)으로 게시판을 그 그룹 안에서 한 칸 옮깁니다. 이미 맨 위·맨 아래면 그대로입니다. CSRF 토큰이 필요하고 BOARD_PLACE로 감사 기록됩니다.")
    public void placeBoard(@PathVariable Long id, @Valid @RequestBody MoveRequest request) {
        order.moveBoard(id, request.direction());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "게시판 그룹 삭제", description = "게시판이 있는 그룹은 삭제할 수 없습니다(409). 권한 규칙도 함께 지웁니다. CSRF 토큰이 필요하고 BOARD_GROUP_DELETE로 감사 기록됩니다.")
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }
}
