package com.javaboard.controller.admin.board;

import com.javaboard.domain.security.AdminRoles;
import com.javaboard.dto.board.BoardWriteTexts;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.board.BoardAdminService;
import com.javaboard.service.board.text.BoardWriteTextService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@AdminMenu(BoardAdminService.MENU)
@RestController
@RequestMapping("/api/admin/boards/{id}/write-texts")
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
@Tag(name = "Admin - Boards", description = "게시판 API")
public class BoardWriteTextApiController {

    private final BoardWriteTextService service;

    public BoardWriteTextApiController(BoardWriteTextService service) {
        this.service = service;
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "게시판 글쓰기 양식·안내문 조회", description = "새 글 본문에 넣는 양식과 글 위·아래, 글쓰기 화면 맨 위에 보이는 안내문.")
    public BoardWriteTexts find(@PathVariable Long id) {
        return service.find(id);
    }

    @PutMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "게시판 글쓰기 양식·안내문 저장", description = "일반 텍스트(양식 5,000자, 안내문 3,000자 이하). 켜려면 글이 있어야 하고(400), CSRF 토큰이 필요하며 BOARD_WRITE_TEXTS_UPDATE로 감사 기록됩니다(글 내용은 기록하지 않음).")
    public BoardWriteTexts save(@PathVariable Long id, @Valid @RequestBody BoardWriteTexts request) {
        return service.save(id, request);
    }
}
