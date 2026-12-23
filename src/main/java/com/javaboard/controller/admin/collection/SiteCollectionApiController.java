package com.javaboard.controller.admin.collection;

import com.javaboard.domain.security.AdminRoles;
import com.javaboard.dto.collection.SiteCollectionCreateRequest;
import com.javaboard.dto.collection.SiteCollectionManagerRequest;
import com.javaboard.dto.collection.SiteCollectionManagerView;
import com.javaboard.dto.common.MoveRequest;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.collection.site.SiteCollectionAdmin;
import com.javaboard.service.collection.site.SiteCollectionManagers;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@AdminMenu(SiteCollectionAdmin.MENU)
@RestController
@RequestMapping("/api/admin/site-collections")
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
@Tag(name = "Admin - Site Collections", description = "사이트 모음 관리 API (최고 관리자)")
public class SiteCollectionApiController {

    private final SiteCollectionAdmin admin;
    private final SiteCollectionManagers managers;

    public SiteCollectionApiController(SiteCollectionAdmin admin, SiteCollectionManagers managers) {
        this.admin = admin;
        this.managers = managers;
    }

    @GetMapping(value = "/managers", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "담당자로 정할 회원 찾기", description = "닉네임이나 아이디가 똑같은 회원을 찾습니다.")
    public List<SiteCollectionManagerView> findManagers(@RequestParam String q) {
        return managers.find(q);
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "사이트 모음 만들기", description = "닫힌 채로 만들어집니다. CSRF 토큰이 필요합니다.")
    public Map<String, Long> create(@Valid @RequestBody SiteCollectionCreateRequest request) {
        return Map.of("id", admin.create(request));
    }

    @PutMapping(value = "/{id}/manager", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "담당자 정하기", description = "manager를 비우면 담당자가 없어집니다. CSRF 토큰이 필요합니다.")
    public void assign(@PathVariable Long id, @RequestBody SiteCollectionManagerRequest request) {
        admin.assign(id, request.manager());
    }

    @PatchMapping(value = "/{id}/place", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "사이트 모음 순서 바꾸기", description = "direction(UP·DOWN)으로 한 칸 옮깁니다. CSRF 토큰이 필요합니다.")
    public void place(@PathVariable Long id, @Valid @RequestBody MoveRequest request) {
        admin.move(id, request.direction());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "사이트 모음 없애기", description = "게시판의 글은 그대로 있습니다. CSRF 토큰이 필요합니다.")
    public void delete(@PathVariable Long id) {
        admin.delete(id);
    }
}
