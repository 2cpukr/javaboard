package com.javaboard.controller.admin.decoration;

import com.javaboard.domain.security.AdminRoles;
import com.javaboard.dto.common.SwitchRequest;
import com.javaboard.dto.decoration.SiteDecorationAdminView;
import com.javaboard.dto.decoration.SiteDecorationImageView;
import com.javaboard.dto.decoration.SiteDecorationRequest;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.decoration.DecorationPlace;
import com.javaboard.service.decoration.SiteDecorationAdminService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@AdminMenu(SiteDecorationAdminService.MENU)
@RestController
@RequestMapping("/api/admin/site-decorations")
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
@Tag(name = "Admin - Site decorations", description = "명절 장식 API")
public class SiteDecorationApiController {

    private final SiteDecorationAdminService service;

    public SiteDecorationApiController(SiteDecorationAdminService service) {
        this.service = service;
    }

    @PostMapping(value = "/images/{place}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "장식 그림 올리기", description = "PNG·JPEG·GIF·WebP(내용으로 확인)를 자리(TOP 맨 위, TOP_PHONE 휴대폰 맨 위, SIDE 본문 양옆)에 맞는 크기의 PNG로 다시 그려 저장합니다. 돌려준 imageFile을 장식 저장 때 보냅니다. CSRF 토큰이 필요합니다.")
    public SiteDecorationImageView upload(@PathVariable DecorationPlace place,
                                          @RequestParam(name = "file", required = false) MultipartFile file) {
        return service.upload(place, file);
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "장식 등록", description = "CSRF 토큰이 필요하고 SITE_DECORATION_CREATE로 감사 기록됩니다.")
    public SiteDecorationAdminView create(@Valid @RequestBody SiteDecorationRequest request) {
        return service.create(request);
    }

    @PutMapping(value = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "장식 수정", description = "CSRF 토큰이 필요하고 SITE_DECORATION_UPDATE로 감사 기록됩니다.")
    public SiteDecorationAdminView update(@PathVariable Long id, @Valid @RequestBody SiteDecorationRequest request) {
        return service.update(id, request);
    }

    @PutMapping(value = "/{id}/on", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "장식 켜고 끄기", description = "끄면 기간이어도 보이지 않습니다. CSRF 토큰이 필요하고, 바뀌었으면 SITE_DECORATION_UPDATE로 감사 기록됩니다.")
    public void turn(@PathVariable Long id, @Valid @RequestBody SwitchRequest request) {
        service.turn(id, request.on());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "장식 삭제", description = "CSRF 토큰이 필요하고 SITE_DECORATION_DELETE로 감사 기록됩니다.")
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }
}
