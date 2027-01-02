package com.javaboard.controller.admin.banner;

import com.javaboard.domain.security.AdminRoles;
import com.javaboard.domain.banner.BannerSpot;
import com.javaboard.dto.banner.BannerGroupAdminView;
import com.javaboard.dto.banner.BannerGroupRequest;
import com.javaboard.dto.banner.GroupBannerView;
import com.javaboard.dto.common.SwitchRequest;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.banner.BannerGroupAdminService;
import com.javaboard.service.banner.BannerGroupPreview;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@AdminMenu(BannerGroupAdminService.MENU)
@RestController
@RequestMapping("/api/admin/banner-groups")
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
@Tag(name = "Admin - Banner Groups", description = "배너 그룹 API")
public class BannerGroupApiController {

    private final BannerGroupAdminService service;
    private final BannerGroupPreview preview;

    public BannerGroupApiController(BannerGroupAdminService service, BannerGroupPreview preview) {
        this.service = service;
        this.preview = preview;
    }

    @GetMapping(value = "/{id}/banners", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "배너 그룹 미리보기", description = "지금 기간 안이고 켜 둔 배너를 나오는 순서대로 답합니다. 꺼 둔 그룹이면 켰을 때 나올 배너입니다. 노출로 세지 않습니다.")
    public List<GroupBannerView> banners(@PathVariable Long id) {
        return preview.banners(id);
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "배너 그룹 등록", description = "표시 위치(slots)를 하나 이상 정해 그룹을 만듭니다. 한 자리(위치와 화면)에는 그룹이 하나만 들어가므로 다른 그룹이 쓰는 자리는 409입니다. homePlaces를 보내면 첫 화면 배치(home.rows)에 자리를 적습니다(그사이 배치가 바뀌었으면 409). CSRF 토큰이 필요하고 BANNER_GROUP_CREATE로 감사 기록됩니다.")
    public BannerGroupAdminView create(@Valid @RequestBody BannerGroupRequest request) {
        return service.create(request);
    }

    @PutMapping(value = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "배너 그룹 수정", description = "코드는 바꿀 수 없습니다(보낸 값은 무시). 새로 더하는 자리를 다른 그룹이 쓰고 있으면 409입니다(그 그룹에서 먼저 뺍니다). 표시 위치를 비우면 이 그룹의 배너는 어디에도 나오지 않습니다. CSRF 토큰이 필요하고 BANNER_GROUP_UPDATE로 감사 기록됩니다.")
    public BannerGroupAdminView update(@PathVariable Long id, @Valid @RequestBody BannerGroupRequest request) {
        return service.update(id, request);
    }

    @PutMapping(value = "/{id}/slots/{place}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "배너 그룹에 위치 더하기", description = "그룹의 다른 위치는 그대로 두고 한 곳을 더합니다(이미 있으면 그대로). HOME_TOP:PC처럼 화면(PC, PHONE, APP)까지 쓰면 그 화면에만, HOME_TOP만 쓰면 그 위치가 있는 모든 화면에 더합니다. 다른 그룹이 쓰는 자리는 409입니다. CSRF 토큰이 필요하고 BANNER_GROUP_UPDATE로 감사 기록됩니다.")
    public BannerGroupAdminView addPlace(@PathVariable Long id, @PathVariable BannerSpot place) {
        return service.addPlace(id, place);
    }

    @PutMapping(value = "/{id}/on", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "배너 그룹 켜고 끄기", description = "끄면 이 그룹의 배너가 사이트와 앱에 모두 나오지 않습니다. 배너와 표시 위치는 그대로입니다. CSRF 토큰이 필요하고, 바뀌었으면 BANNER_GROUP_UPDATE로 감사 기록됩니다.")
    public void turn(@PathVariable Long id, @Valid @RequestBody SwitchRequest request) {
        service.turn(id, request.on());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "배너 그룹 삭제", description = "배너가 있는 그룹은 삭제할 수 없습니다(409). CSRF 토큰이 필요하고 BANNER_GROUP_DELETE로 감사 기록됩니다.")
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }
}
