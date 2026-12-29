package com.javaboard.controller.admin.settings;

import com.javaboard.dto.settings.SettingsFile;
import com.javaboard.dto.settings.SettingsFileApplyRequest;
import com.javaboard.dto.settings.SettingsFileCompareRequest;
import com.javaboard.dto.settings.SettingsFileComparison;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.settings.DisplayTime;
import com.javaboard.service.settings.SettingsFilePart.Upload;
import com.javaboard.service.settings.SettingsFileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.Set;

/** 설정 파일: downloading what was chosen, comparing an uploaded file, applying it. */
@AdminMenu(SettingsFileService.MENU)
@RestController
@RequestMapping("/api/admin/settings-file")
@Tag(name = "Admin - Settings File", description = "설정 파일 API(최고 관리자)")
public class SettingsFileApiController {

    private final SettingsFileService file;
    private final DisplayTime displayTime;

    public SettingsFileApiController(SettingsFileService file, DisplayTime displayTime) {
        this.file = file;
        this.displayTime = displayTime;
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "설정 파일 내려받기", description = "group은 사이트 설정 그룹 번호(0은 미분류), part는 settingGroups·adminMenus·"
            + "boards·emailDomainBlocks·ipBlocks. 비밀 값과 약관·방침 본문은 들어 있지 않습니다. SITE_SETTING_FILE_DOWNLOAD로 감사 기록됩니다.")
    public ResponseEntity<SettingsFile> download(@RequestParam(name = "group", defaultValue = "") Set<Long> groups,
                                                 @RequestParam(name = "part", defaultValue = "") Set<String> parts) {
        var name = "site-settings-" + displayTime.today() + ".json";
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(name).build().toString())
                .body(file.download(groups, parts));
    }

    @PostMapping(value = "/compare", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "설정 파일을 지금 사이트와 비교", description = "아무것도 바꾸지 않습니다.")
    public SettingsFileComparison compare(@Valid @RequestBody SettingsFileCompareRequest body, HttpServletRequest request) {
        return file.compare(body.file(), new Upload(request.getRemoteAddr(), body.boards()));
    }

    @PutMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "설정 파일 적용", description = "비교에서 보인 것을 모두 바꿉니다. 하나라도 안 되면 아무것도 바꾸지 않습니다. 차단은 더하기만 합니다.")
    public void apply(@Valid @RequestBody SettingsFileApplyRequest body, HttpServletRequest request) {
        file.apply(body, new Upload(request.getRemoteAddr(), body.boards()));
    }
}
