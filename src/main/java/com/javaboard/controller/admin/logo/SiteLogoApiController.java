package com.javaboard.controller.admin.logo;

import com.javaboard.domain.security.AdminRoles;
import com.javaboard.dto.common.SwitchRequest;
import com.javaboard.dto.logo.OwnLogoRequest;
import com.javaboard.dto.logo.OwnLogoView;
import com.javaboard.dto.logo.SiteLogoAdminView;
import com.javaboard.dto.logo.SiteLogoImageView;
import com.javaboard.dto.logo.SiteLogoRequest;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.logo.SiteLogoAdminService;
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

@AdminMenu(SiteLogoAdminService.MENU)
@RestController
@RequestMapping("/api/admin/site-logos")
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
@Tag(name = "Admin - Site logos", description = "로고 API")
public class SiteLogoApiController {

    private final SiteLogoAdminService service;

    public SiteLogoApiController(SiteLogoAdminService service) {
        this.service = service;
    }

    @PostMapping(value = "/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "로고 그림 올리기", description = "PNG·JPEG·GIF·WebP(내용으로 확인)를 머리글에 맞는 크기의 PNG로 다시 그려 저장합니다. 돌려준 imageFile을 로고 저장 때 보냅니다. CSRF 토큰이 필요합니다.")
    public SiteLogoImageView upload(@RequestParam(name = "file", required = false) MultipartFile file) {
        return service.upload(file);
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "로고 등록", description = "CSRF 토큰이 필요하고 SITE_LOGO_CREATE로 감사 기록됩니다.")
    public SiteLogoAdminView create(@Valid @RequestBody SiteLogoRequest request) {
        return service.create(request);
    }

    @PutMapping(value = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "로고 수정", description = "CSRF 토큰이 필요하고 SITE_LOGO_UPDATE로 감사 기록됩니다.")
    public SiteLogoAdminView update(@PathVariable Long id, @Valid @RequestBody SiteLogoRequest request) {
        return service.update(id, request);
    }

    @PutMapping(value = "/own", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "기본 로고 수정", description = "다른 로고가 없을 때 보이는 그림. 그림을 비우면 사이트의 원래 로고로 돌아갑니다. CSRF 토큰이 필요하고 SITE_LOGO_UPDATE로 감사 기록됩니다.")
    public OwnLogoView updateOwn(@Valid @RequestBody OwnLogoRequest request) {
        return service.updateOwn(request);
    }

    @PutMapping(value = "/{id}/on", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "로고 켜고 끄기", description = "끄면 기간이어도 보이지 않습니다. CSRF 토큰이 필요하고, 바뀌었으면 SITE_LOGO_UPDATE로 감사 기록됩니다.")
    public void turn(@PathVariable Long id, @Valid @RequestBody SwitchRequest request) {
        service.turn(id, request.on());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "로고 삭제", description = "CSRF 토큰이 필요하고 SITE_LOGO_DELETE로 감사 기록됩니다.")
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }
}
