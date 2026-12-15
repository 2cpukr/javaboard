package com.javaboard.controller.admin.settings;

import com.javaboard.domain.security.AdminRoles;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.settings.siteicon.SiteIconService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

/** 사이트 설정 > 사이트 아이콘: upload the site icon (파비콘) or go back to the bundled one. */
@AdminMenu("settings")
@RestController
@RequestMapping("/api/admin/settings/site-icon")
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
public class SiteIconApiController {

    private final SiteIconService service;

    public SiteIconApiController(SiteIconService service) {
        this.service = service;
    }

    /** {@code {"url": "/site-icons/<name>"}}; 400 on field {@code file} for a file it does not take. */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, String> upload(@RequestParam(name = "file", required = false) MultipartFile file) {
        return Map.of("url", service.upload(file));
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove() {
        service.remove();
    }
}
