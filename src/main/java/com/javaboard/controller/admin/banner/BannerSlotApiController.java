package com.javaboard.controller.admin.banner;

import com.javaboard.domain.security.AdminRoles;
import com.javaboard.dto.banner.BannerHoverRequest;
import com.javaboard.dto.banner.BannerSlotTurnsRequest;
import com.javaboard.dto.banner.BlockedAdNoticeRequest;
import com.javaboard.dto.common.SwitchRequest;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.banner.BannerHoverAdmin;
import com.javaboard.service.banner.BannerSlotSwitches;
import com.javaboard.service.banner.BlockedAdNotice;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@AdminMenu(BannerSlotPageController.MENU)
@RestController
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
@Tag(name = "Admin - Banner Slots", description = "배너 위치 API")
public class BannerSlotApiController {

    private final BannerHoverAdmin hovers;
    private final BannerSlotSwitches switches;
    private final BlockedAdNotice blockedAdNotice;

    public BannerSlotApiController(BannerHoverAdmin hovers, BannerSlotSwitches switches, BlockedAdNotice blockedAdNotice) {
        this.hovers = hovers;
        this.switches = switches;
        this.blockedAdNotice = blockedAdNotice;
    }

    @PutMapping(value = "/api/admin/banner-slots/{slot}/hover", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "배너 위치의 마우스 효과 고르기",
            description = "그 위치의 링크 있는 이미지 배너에 마우스를 올렸을 때의 효과를 정합니다. SITE_SETTING_UPDATE로 감사 기록됩니다. CSRF 토큰이 필요합니다.")
    public void changeHover(@PathVariable String slot, @Valid @RequestBody BannerHoverRequest request) {
        hovers.change(slot, request.hover());
    }

    @PutMapping(value = "/api/admin/banner-slots/{slot}/on", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "배너 위치 켜고 끄기",
            description = "끄면 그 위치의 배너가 사이트와 앱에 나오지 않습니다. 그룹과 배너는 그대로입니다. SITE_SETTING_UPDATE로 감사 기록됩니다. CSRF 토큰이 필요합니다.")
    public void turn(@PathVariable String slot, @Valid @RequestBody SwitchRequest request) {
        switches.change(slot, request.on());
    }

    @PutMapping(value = "/api/admin/banner-slots/{slot}/turns", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "배너 위치에 배너가 여러 개일 때 보이는 방법 고르기",
            description = "노출 비율대로 번갈아 하나씩, 또는 맨 앞 하나만. SITE_SETTING_UPDATE로 감사 기록됩니다. CSRF 토큰이 필요합니다.")
    public void changeTurns(@PathVariable String slot, @Valid @RequestBody BannerSlotTurnsRequest request) {
        switches.changeTurns(slot, request.turns());
    }

    @PutMapping(value = "/api/admin/banner-slots/blocked-notice", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "애드센스가 막힌 자리의 부탁 문구 저장",
            description = "광고 차단기가 애드센스를 막고 그 자리에 이미지 배너도 없을 때 보이는 한 줄. 비우면 보이지 않습니다. SITE_SETTING_UPDATE로 감사 기록됩니다. CSRF 토큰이 필요합니다.")
    public void changeBlockedNotice(@Valid @RequestBody BlockedAdNoticeRequest request) {
        blockedAdNotice.change(request.text());
    }
}
