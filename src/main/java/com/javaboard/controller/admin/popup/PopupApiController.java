package com.javaboard.controller.admin.popup;

import com.javaboard.domain.security.AdminRoles;
import com.javaboard.dto.common.MoveRequest;
import com.javaboard.dto.common.SwitchRequest;
import com.javaboard.dto.popup.PopupAdminView;
import com.javaboard.dto.popup.PopupImageView;
import com.javaboard.dto.popup.PopupRequest;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.popup.PopupAdminService;
import com.javaboard.service.popup.PopupImageStore;
import com.javaboard.service.popup.SitePopups;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.ModelAndView;

@AdminMenu(PopupAdminService.MENU)
@RestController
@RequestMapping("/api/admin/popups")
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
@Tag(name = "Admin - Popups", description = "팝업 API")
public class PopupApiController {

    private final PopupAdminService service;
    private final SitePopups sitePopups;
    private final PopupImageStore images;

    public PopupApiController(PopupAdminService service, SitePopups sitePopups, PopupImageStore images) {
        this.service = service;
        this.sitePopups = sitePopups;
        this.images = images;
    }

    @PostMapping(value = "/backgrounds", consumes = MediaType.MULTIPART_FORM_DATA_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "팝업 배경 이미지 올리기", description = "PNG·JPEG·GIF·WebP(내용으로 확인)만 받고 새 이름으로 저장합니다. 돌려준 imageFile을 팝업 저장 때 backgroundImage로 보냅니다. CSRF 토큰이 필요합니다.")
    public PopupImageView upload(@RequestPart("file") MultipartFile file) {
        return images.upload(file);
    }

    @PostMapping(value = "/draft", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "저장하기 전 팝업 그리기", description = "보낸 값으로 저장하면 보일 모습을 작은 사이트 화면(HTML)으로 돌려줍니다. 아무것도 저장하거나 세지 않습니다. id는 고치는 팝업(없으면 새 팝업). CSRF 토큰이 필요합니다.")
    public ModelAndView draft(@RequestParam(required = false) Long id, @Valid @RequestBody PopupRequest request) {
        return new ModelAndView("popup/draft", "popup", sitePopups.draft(id, request));
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "팝업 등록", description = "CSRF 토큰이 필요하고 POPUP_CREATE로 감사 기록됩니다.")
    public PopupAdminView create(@Valid @RequestBody PopupRequest request) {
        return service.create(request);
    }

    @PutMapping(value = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "팝업 수정", description = "배경 이미지를 바꾸면 이전 파일은 지우고, 본문에서 뺀 편집기 이미지는 다음 정리 때 지웁니다. CSRF 토큰이 필요하고 POPUP_UPDATE로 감사 기록됩니다.")
    public PopupAdminView update(@PathVariable Long id, @Valid @RequestBody PopupRequest request) {
        return service.update(id, request);
    }

    @PutMapping(value = "/{id}/on", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "팝업 켜고 끄기", description = "끄면 사이트와 앱에 뜨지 않습니다. 팝업과 통계는 그대로입니다. CSRF 토큰이 필요하고, 바뀌었으면 POPUP_UPDATE로 감사 기록됩니다.")
    public void turn(@PathVariable Long id, @Valid @RequestBody SwitchRequest request) {
        service.turn(id, request.on());
    }

    @PatchMapping(value = "/{id}/place", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "팝업 순서 바꾸기", description = "목록에서 한 칸 위(UP)나 아래(DOWN)로 옮깁니다. 목록에서 위에 있는 팝업이 화면에서도 맨 위에 보입니다. 이미 끝이면 그대로입니다. CSRF 토큰이 필요하고 POPUP_PLACE로 감사 기록됩니다.")
    public void move(@PathVariable Long id, @Valid @RequestBody MoveRequest request) {
        service.move(id, request.direction());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "팝업 삭제", description = "이미지도 함께 지우고 통계는 남깁니다. CSRF 토큰이 필요하고 POPUP_DELETE로 감사 기록됩니다.")
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }
}
