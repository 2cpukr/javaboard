package com.javaboard.controller.admin.editor;

import com.javaboard.dto.editor.EditorPhoneToolsRequest;
import com.javaboard.dto.editor.EditorPolicyRequest;
import com.javaboard.dto.editor.EditorPolicyView;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.editor.EditorPolicyAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@AdminMenu(EditorPolicyAdminService.MENU)
@RestController
@RequestMapping("/api/admin/editor")
@Tag(name = "Admin - Editor", description = "웹편집기 허용·금지 정책 API")
public class EditorPolicyApiController {

    private final EditorPolicyAdminService service;

    public EditorPolicyApiController(EditorPolicyAdminService service) {
        this.service = service;
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "웹편집기 정책 조회", description = "켜고 끄는 기능과 허용 여부, 언제나 허용·금지되는 규칙")
    public EditorPolicyView find() {
        return service.view();
    }

    @PutMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "웹편집기 허용 기능 저장", description = "목록에 없는 기능은 금지됩니다. 새 글에서 지워지고 이미 쓴 글에서도 보이지 않습니다"
            + "(저장된 문서는 그대로, 다시 허용하면 보임). SITE_SETTING_UPDATE로 감사 기록됩니다. CSRF 토큰이 필요합니다.")
    public EditorPolicyView update(@Valid @RequestBody EditorPolicyRequest request) {
        return service.update(request);
    }

    @PutMapping(value = "/phone-tools", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "휴대폰에 먼저 보일 편집기 단추 저장", description = "모바일 웹과 앱의 편집기 도구 줄에 이 순서로 보이고, 나머지는 \"더보기\" 안에 나옵니다. "
            + "쓸 수 있는 서식은 바뀌지 않습니다. SITE_SETTING_UPDATE로 감사 기록됩니다. CSRF 토큰이 필요합니다.")
    public EditorPolicyView updatePhoneTools(@Valid @RequestBody EditorPhoneToolsRequest request) {
        return service.updatePhoneTools(request);
    }
}
