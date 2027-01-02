package com.javaboard.controller.admin.acl;

import com.javaboard.domain.security.AdminRoles;
import com.javaboard.dto.acl.AclMatrixView;
import com.javaboard.dto.acl.AclRulesRequest;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.acl.AclResourceRef;
import com.javaboard.service.acl.AclRuleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The permission table of any member resource (a board, a board group...), for the admin screens that own them.
 * Which admin menu it belongs to depends on the resource type, so {@link AclRuleService} checks the menu permission.
 */
@AdminMenu(AdminMenu.CHECKED_BY_SERVICE)
@RestController
@RequestMapping("/api/admin/acl/{resourceType}/{resourceKey}")
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
@Tag(name = "Admin - ACL", description = "회원 대상 권한(게시판·게시판 그룹 등) 관리 API")
public class AclApiController {

    private final AclRuleService service;

    public AclApiController(AclRuleService service) {
        this.service = service;
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "권한 표 조회", description = "대상을 관리하는 관리자 메뉴의 보기 권한이 필요합니다. "
            + "규칙이 하나도 없으면 inherited=true(상위 대상의 권한을 따름)입니다.")
    public AclMatrixView get(@PathVariable String resourceType, @PathVariable String resourceKey) {
        return service.matrix(new AclResourceRef(resourceType, resourceKey));
    }

    @GetMapping(value = "/member", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "맡길 회원 찾기", description = "정확한 닉네임의 회원을 권한 표에 넣을 줄로 줍니다. 맡길 수 없으면 400과 이유. "
            + "대상을 관리하는 관리자 메뉴의 관리 권한이 필요합니다.")
    public AclMatrixView.Row member(@PathVariable String resourceType, @PathVariable String resourceKey,
                                    @RequestParam String nickname) {
        return service.member(new AclResourceRef(resourceType, resourceKey), nickname);
    }

    @PutMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "권한 표 저장", description = "체크한 권한 전체로 바꿉니다(빈 목록이거나 상위 대상과 똑같으면 상위 대상의 권한을 따름). "
            + "대상을 관리하는 관리자 메뉴의 관리 권한과 CSRF 토큰이 필요하며 ACL_UPDATE로 감사 기록됩니다.")
    public AclMatrixView put(@PathVariable String resourceType, @PathVariable String resourceKey,
                             @Valid @RequestBody AclRulesRequest request) {
        return service.save(new AclResourceRef(resourceType, resourceKey), request.grants());
    }
}
