package com.javaboard.controller.admin.restriction;

import com.javaboard.dto.restriction.SiteRestrictionRequest;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.restriction.SiteRestrictionAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@AdminMenu(SiteRestrictionAdminService.MENU)
@RestController
@Tag(name = "Admin - Restrictions", description = "이용 제한 API (최고 관리자)")
public class RestrictionApiController {

    private final SiteRestrictionAdminService service;

    public RestrictionApiController(SiteRestrictionAdminService service) {
        this.service = service;
    }

    @PutMapping(value = "/api/admin/restrictions", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "이용 제한 저장", description = "회원가입 중단, 읽기 전용, 회원 로그인 막기를 하나씩 켜고 끕니다. "
            + "바뀐 값마다 SITE_SETTING_UPDATE로 감사 기록됩니다(값은 남기지 않음).")
    public void save(@RequestBody SiteRestrictionRequest request) {
        service.save(request);
    }
}
