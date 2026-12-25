package com.javaboard.controller.admin.settings;

import com.javaboard.domain.security.AdminRoles;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.settings.sharepicture.SharePictureService;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

/** 사이트 설정 > 사이트 공유 그림: upload the picture link previews show; a new upload replaces it. */
@AdminMenu("settings")
@RestController
@RequestMapping("/api/admin/settings/share-picture")
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
public class SharePictureApiController {

    private final SharePictureService service;

    public SharePictureApiController(SharePictureService service) {
        this.service = service;
    }

    /** {@code {"url": "/site-icons/<name>"}}; 400 on field {@code file} for a file it does not take. */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, String> upload(@RequestParam(name = "file", required = false) MultipartFile file) {
        return Map.of("url", service.upload(file));
    }
}
