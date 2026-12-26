package com.javaboard.controller.admin.banner;

import com.javaboard.domain.security.AdminRoles;
import com.javaboard.dto.banner.BannerAdminView;
import com.javaboard.dto.banner.BannerImageView;
import com.javaboard.dto.banner.BannerRequest;
import com.javaboard.dto.banner.BannerSettingsRequest;
import com.javaboard.dto.common.SwitchRequest;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.banner.BannerAdminService;
import com.javaboard.service.banner.BannerImageStore;
import com.javaboard.service.banner.BannerSettings;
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
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

@AdminMenu(BannerAdminService.MENU)
@RestController
@RequestMapping("/api/admin/banners")
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
@Tag(name = "Admin - Banners", description = "배너 API")
public class BannerApiController {

    private final BannerAdminService service;
    private final BannerImageStore images;
    private final BannerSettings settings;

    public BannerApiController(BannerAdminService service, BannerImageStore images, BannerSettings settings) {
        this.service = service;
        this.images = images;
        this.settings = settings;
    }

    @PostMapping(value = "/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "배너 이미지 올리기", description = "PNG·JPEG·GIF·WebP(내용으로 확인)만 받고 새 이름으로 저장합니다. 돌려준 imageFile을 배너 저장 때 보냅니다. CSRF 토큰이 필요합니다.")
    public BannerImageView upload(@RequestPart("file") MultipartFile file) {
        return images.upload(file);
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "배너 등록", description = "CSRF 토큰이 필요하고 BANNER_CREATE로 감사 기록됩니다.")
    public BannerAdminView create(@Valid @RequestBody BannerRequest request) {
        return service.create(request);
    }

    @PutMapping(value = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "배너 수정", description = "이미지를 바꾸면 이전 이미지 파일은 지웁니다. CSRF 토큰이 필요하고 BANNER_UPDATE로 감사 기록됩니다.")
    public BannerAdminView update(@PathVariable Long id, @Valid @RequestBody BannerRequest request) {
        return service.update(id, request);
    }

    @PutMapping(value = "/{id}/on", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "배너 켜고 끄기", description = "끄면 사이트와 앱에 나오지 않습니다. 배너와 통계는 그대로입니다. CSRF 토큰이 필요하고, 바뀌었으면 BANNER_UPDATE로 감사 기록됩니다.")
    public void turn(@PathVariable Long id, @Valid @RequestBody SwitchRequest request) {
        service.turn(id, request.on());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "배너 삭제", description = "이미지 파일도 함께 지우고 통계는 남깁니다. CSRF 토큰이 필요하고 BANNER_DELETE로 감사 기록됩니다.")
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }

    @PutMapping(value = "/settings", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "배너 통계 반영 주기 저장", description = "노출·클릭 수를 DB에 반영하는 주기(초). 사이트 설정 banner.stats_flush_seconds로 저장되고 SITE_SETTING_UPDATE로 감사 기록됩니다.")
    public Map<String, Integer> updateSettings(@Valid @RequestBody BannerSettingsRequest request) {
        return Map.of("flushSeconds", settings.changeFlushSeconds(request.flushSeconds()));
    }
}
