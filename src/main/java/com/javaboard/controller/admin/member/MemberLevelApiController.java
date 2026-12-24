package com.javaboard.controller.admin.member;

import com.javaboard.domain.member.MemberLevelChange.Kind;
import com.javaboard.domain.security.AdminRoles;
import com.javaboard.dto.member.level.HighestLevelRequest;
import com.javaboard.dto.member.level.LevelIconView;
import com.javaboard.dto.member.level.LevelUndoView;
import com.javaboard.dto.member.level.LevelUseView;
import com.javaboard.dto.member.level.MemberLevelRequest;
import com.javaboard.dto.member.level.MemberLevelView;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.member.level.MemberLevelAdminService;
import com.javaboard.service.member.level.MemberLevelUndoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@AdminMenu(MemberLevelPageController.MENU)
@RestController
@RequestMapping("/api/admin/member-levels")
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
@Tag(name = "Admin - Member levels", description = "회원 레벨 API")
public class MemberLevelApiController {

    private final MemberLevelAdminService service;
    private final MemberLevelUndoService undo;

    public MemberLevelApiController(MemberLevelAdminService service, MemberLevelUndoService undo) {
        this.service = service;
        this.undo = undo;
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "회원 레벨 목록", description = "1부터 최고 레벨까지, 레벨마다 회원 수와 함께 돌려줍니다.")
    public List<MemberLevelView> list() {
        return service.list();
    }

    @GetMapping(value = "/highest/{highest}/uses", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "없어지는 레벨을 쓰는 곳", description = "최고 레벨을 highest로 낮추면 없어지는 레벨을 쓰는 회원, 게시판 권한, 예약된 발송, 설정. "
            + "비어 있으면 바로 낮출 수 있습니다.")
    public List<LevelUseView> uses(@PathVariable int highest) {
        return service.usesAbove(highest);
    }

    @PutMapping(value = "/highest", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "최고 레벨 변경", description = "2~100. 낮출 때 없어지는 레벨을 쓰는 곳(회원, 게시판 권한, 예약된 발송, 설정)을 moves에서 고른 레벨로 함께 옮기고, 고르지 않은 곳이 있으면 409로 거부합니다. "
            + "높이면 '레벨 n' 이름으로 레벨이 추가됩니다. CSRF 토큰이 필요하고 LEVEL_HIGHEST_UPDATE로 감사 기록됩니다.")
    public List<MemberLevelView> setHighest(@Valid @RequestBody HighestLevelRequest request) {
        return service.setHighest(request.highest(), request.moves());
    }

    @GetMapping(value = "/highest/undo/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "최고 레벨 낮추기를 되돌리면 바뀌는 것", description = "가장 최근 변경이 아니면 409입니다.")
    public LevelUndoView undoPreview(@PathVariable long id) {
        return undo.preview(Kind.HIGHEST, id);
    }

    @PostMapping("/highest/undo/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "최고 레벨 낮추기 되돌리기", description = "없앤 레벨의 이름·아이콘, 옮긴 회원, 게시판 권한, 예약된 발송, 설정을 되돌립니다. "
            + "그 뒤에 따로 바뀐 것은 그대로 둡니다. CSRF 토큰이 필요하고 LEVEL_HIGHEST_UNDO로 감사 기록됩니다.")
    public void undo(@PathVariable long id) {
        undo.undo(Kind.HIGHEST, id);
    }

    @PutMapping(value = "/{level}", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "레벨 이름·아이콘 변경", description = "iconFile을 비우면 아이콘을 지웁니다. 바꾼 이전 아이콘 파일은 지웁니다. "
            + "CSRF 토큰이 필요하고 LEVEL_UPDATE로 감사 기록됩니다.")
    public MemberLevelView update(@PathVariable int level, @Valid @RequestBody MemberLevelRequest request) {
        return service.update(level, request);
    }

    @PostMapping(value = "/icons", consumes = MediaType.MULTIPART_FORM_DATA_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "레벨 아이콘 올리기", description = "PNG·JPEG·GIF·WebP(내용으로 확인, SVG 불가)만 받고 새 이름으로 저장합니다. "
            + "돌려준 iconFile을 레벨 저장 때 보냅니다. CSRF 토큰이 필요합니다.")
    public LevelIconView upload(@RequestPart("file") MultipartFile file) {
        return service.uploadIcon(file);
    }
}
