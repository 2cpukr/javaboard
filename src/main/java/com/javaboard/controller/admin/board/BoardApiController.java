package com.javaboard.controller.admin.board;

import com.javaboard.domain.security.AdminRoles;
import com.javaboard.dto.board.BoardAdminView;
import com.javaboard.dto.board.BoardRequest;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.attachment.BoardFileSizes;
import com.javaboard.service.board.BoardAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@AdminMenu(BoardAdminService.MENU)
@RestController
@RequestMapping("/api/admin/boards")
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
@Tag(name = "Admin - Boards", description = "게시판 API")
public class BoardApiController {

    private final BoardAdminService service;
    private final BoardFileSizes fileSizes;

    public BoardApiController(BoardAdminService service, BoardFileSizes fileSizes) {
        this.service = service;
        this.fileSizes = fileSizes;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "게시판 등록", description = "새 게시판은 자기 권한 없이 그룹의 권한을 따릅니다. CSRF 토큰이 필요하고 BOARD_CREATE로 감사 기록됩니다.")
    public BoardAdminView create(@Valid @RequestBody BoardRequest request) {
        fileSizes.require(null, request);
        return service.create(request);
    }

    @PutMapping(value = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "게시판 수정", description = "코드는 바꿀 수 없습니다(보낸 값은 무시). CSRF 토큰이 필요하고 BOARD_UPDATE로 감사 기록됩니다.")
    public BoardAdminView update(@PathVariable Long id, @Valid @RequestBody BoardRequest request) {
        fileSizes.require(id, request);
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "게시판 삭제", description = "권한 규칙도 함께 지웁니다. CSRF 토큰이 필요하고 BOARD_DELETE로 감사 기록됩니다.")
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }
}
