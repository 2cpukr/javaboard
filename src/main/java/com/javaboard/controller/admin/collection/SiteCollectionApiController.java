package com.javaboard.controller.admin.collection;

import com.javaboard.domain.security.AdminRoles;
import com.javaboard.dto.collection.SiteCollectionManagerRequest;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.collection.site.SiteCollectionStaff;
import com.javaboard.service.collection.site.SiteCollectionManagers;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;


@AdminMenu(SiteCollectionStaff.MENU)
@RestController
@RequestMapping("/api/admin/site-collections")
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
@Tag(name = "Admin - Site Collections", description = "모음 관리 API")
public class SiteCollectionApiController {

    private final SiteCollectionManagers managers;

    public SiteCollectionApiController(SiteCollectionManagers managers) {
        this.managers = managers;
    }

    @PostMapping(value = "/managers", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "모음 관리자 넣기", description = "닉네임이나 아이디가 똑같은 회원을 넣습니다. CSRF 토큰이 필요합니다.")
    public void add(@RequestBody SiteCollectionManagerRequest request) {
        managers.add(request.member());
    }

    @DeleteMapping("/managers/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "모음 관리자 빼기", description = "그 회원이 넣은 글은 그대로 있습니다. CSRF 토큰이 필요합니다.")
    public void remove(@PathVariable Long userId) {
        managers.remove(userId);
    }
}
