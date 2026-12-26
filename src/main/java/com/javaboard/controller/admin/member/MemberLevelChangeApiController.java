package com.javaboard.controller.admin.member;

import com.javaboard.domain.member.MemberLevelChange.Kind;
import com.javaboard.domain.security.AdminRoles;
import com.javaboard.dto.member.MemberView;
import com.javaboard.dto.member.level.LevelUndoView;
import com.javaboard.dto.member.level.MemberLevelBulkRequest;
import com.javaboard.dto.member.level.MemberLevelBulkResult;
import com.javaboard.dto.member.level.MemberLevelUpdateRequest;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.member.level.MemberLevelChangeService;
import com.javaboard.service.member.level.MemberLevelUndoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@AdminMenu("members")
@RestController
@RequestMapping("/api/admin/members")
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
@Tag(name = "Admin - Members", description = "회원 관리 API")
public class MemberLevelChangeApiController {

    private final MemberLevelChangeService service;
    private final MemberLevelUndoService undo;

    public MemberLevelChangeApiController(MemberLevelChangeService service, MemberLevelUndoService undo) {
        this.undo = undo;
        this.service = service;
    }

    @PatchMapping(value = "/{id}/level", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "회원 레벨 변경", description = "레벨은 1부터 최고 레벨까지입니다. 레벨 1은 로그인은 되지만 비회원처럼 다뤄집니다. "
            + "관리자 계정(404)과 탈퇴 회원(409)은 바꿀 수 없습니다. CSRF 토큰이 필요하고 MEMBER_LEVEL_UPDATE로 감사 기록됩니다.")
    public MemberView change(@PathVariable Long id, @Valid @RequestBody MemberLevelUpdateRequest request) {
        return service.change(id, request.level());
    }

    @GetMapping(value = "/levels", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "레벨 일괄 변경으로 바뀔 회원 수", description = "레벨 from 이상인 회원을 to 레벨로 바꾸면 몇 명이 바뀌는지. 아무것도 바꾸지 않습니다.")
    public MemberLevelBulkResult countFrom(@RequestParam int from, @RequestParam int to) {
        return new MemberLevelBulkResult(service.countFrom(from, to));
    }

    @PostMapping(value = "/levels", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "회원 레벨 일괄 변경", description = "레벨 from 이상인 회원(관리자 제외, 탈퇴 회원 포함)을 to 레벨로 바꾸고 바뀐 수를 돌려줍니다. "
            + "CSRF 토큰이 필요하고 MEMBER_LEVEL_BULK_UPDATE로 감사 기록됩니다.")
    public MemberLevelBulkResult changeFrom(@Valid @RequestBody MemberLevelBulkRequest request) {
        return new MemberLevelBulkResult(service.changeFrom(request.from(), request.to()));
    }

    @GetMapping(value = "/levels/undo/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "레벨 일괄 변경을 되돌리면 바뀌는 것", description = "가장 최근 변경이 아니면 409입니다.")
    public LevelUndoView undoPreview(@PathVariable long id) {
        return undo.preview(Kind.BULK, id);
    }

    @PostMapping("/levels/undo/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "레벨 일괄 변경 되돌리기", description = "바뀐 회원을 원래 레벨로 되돌립니다. 그 뒤에 레벨이 따로 바뀐 회원은 그대로 둡니다. "
            + "CSRF 토큰이 필요하고 MEMBER_LEVEL_BULK_UNDO로 감사 기록됩니다.")
    public void undo(@PathVariable long id) {
        undo.undo(Kind.BULK, id);
    }
}
