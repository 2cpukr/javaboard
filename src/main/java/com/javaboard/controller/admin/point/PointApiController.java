package com.javaboard.controller.admin.point;

import com.javaboard.domain.security.AdminRoles;
import com.javaboard.dto.common.NameCheck;
import com.javaboard.dto.point.PointBalance;
import com.javaboard.dto.point.PointGrantRequest;
import com.javaboard.dto.point.PointGrantResult;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.point.PointAdminService;
import com.javaboard.service.point.PointQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@AdminMenu(PointQueryService.MENU)
@RestController
@RequestMapping("/api/admin/points")
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
@Tag(name = "Admin - Points", description = "포인트 API")
public class PointApiController {

    private final PointAdminService service;

    public PointApiController(PointAdminService service) {
        this.service = service;
    }

    @GetMapping(value = "/grants/check", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "받을 회원 확인", description = "이 닉네임의 회원에게 포인트를 줄 수 있는지. 안 되면 refused에 이유, 되면 null.")
    public NameCheck check(@RequestParam String nickname) {
        return NameCheck.of(() -> service.requireReceiver(nickname));
    }

    @GetMapping(value = "/grants/balance", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "회원이 지금 가진 포인트", description = "포인트를 주거나 빼기 전에 봅니다. 닉네임이나, 비우면 회원 번호로 찾습니다. 포인트를 줄 수 없는 회원이면 null.")
    public PointBalance balance(@RequestParam(required = false) String nickname, @RequestParam(required = false) Long memberId) {
        return service.balance(nickname, memberId);
    }

    @PostMapping(value = "/grants", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "포인트 지급", description = "회원 한 명에게 포인트를 줍니다(음수는 차감). 유효기간이 적용되고 회원에게 사유와 함께 알림이 갑니다. CSRF 토큰이 필요하고 POINT_GRANT로 감사 기록됩니다.")
    public PointGrantResult grant(@Valid @RequestBody PointGrantRequest request) {
        return service.grant(request);
    }
}
