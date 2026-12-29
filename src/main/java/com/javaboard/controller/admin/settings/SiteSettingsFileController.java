package com.javaboard.controller.admin.settings;

import com.javaboard.domain.security.AdminRoles;
import com.javaboard.dto.settings.SettingsFile;
import com.javaboard.dto.settings.SettingsFileApplyRequest;
import com.javaboard.dto.settings.SettingsFileComparison;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.settings.DisplayTime;
import com.javaboard.service.settings.SiteSettingsFile;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 사이트 설정 > 내려받기·올리기: the settings as a file. Super administrators only, as it holds the settings only they see. */
@AdminMenu("settings")
@RestController
@RequestMapping("/api/admin/settings/file")
@PreAuthorize(AdminRoles.HAS_SUPER_ADMIN_ROLE)
@Tag(name = "Admin - Site Settings", description = "사이트 설정 관리 API")
public class SiteSettingsFileController {

    private final SiteSettingsFile file;
    private final DisplayTime displayTime;

    public SiteSettingsFileController(SiteSettingsFile file, DisplayTime displayTime) {
        this.file = file;
        this.displayTime = displayTime;
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "설정 파일 내려받기", description = "비밀 값과 약관·방침 본문은 들어 있지 않습니다. 최고 관리자만.")
    public ResponseEntity<SettingsFile> download() {
        var name = "site-settings-" + displayTime.today() + ".json";
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(name).build().toString())
                .body(file.download());
    }

    @PostMapping(value = "/compare", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "설정 파일을 지금 설정과 비교", description = "아무것도 바꾸지 않습니다. 최고 관리자만.")
    public SettingsFileComparison compare(@RequestBody SettingsFile uploaded) {
        return file.compare(uploaded);
    }

    @PutMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "설정 파일에서 고른 설정 바꾸기", description = "하나라도 안 되면 모두 바꾸지 않습니다. 최고 관리자만.")
    public void apply(@Valid @RequestBody SettingsFileApplyRequest request) {
        file.apply(request);
    }
}
